package com.sakina.car.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Reads the car through a Bluetooth ELM327 OBD-II adapter (classic SPP profile).
 *
 * Standard (SAE J1979) PIDs are read here. Modern-car extras (gear, cruise, seatbelts, hybrid...)
 * come from [ExtendedPids] which is where manufacturer specific requests are plugged in.
 */
class Elm327Source(
    private val ctx: Context,
    private val address: String,
    private val extended: ExtendedPids? = null
) : VehicleSource {

    private val _state = MutableStateFlow(VehicleState())
    override val state: StateFlow<VehicleState> = _state.asStateFlow()

    private var job: Job? = null
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val io = Mutex()
    private var lastDtcScan = 0L
    private var wantRescan = false

    override fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    connect()
                    readLoop()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(connected = false, speedKmh = 0, rpm = 0) }
                    close()
                    delay(4000)
                }
            }
        }
    }

    override fun stop() {
        job?.cancel()
        close()
    }

    override suspend fun rescanFaults() { wantRescan = true }

    override suspend fun clearFaults() = withContext(Dispatchers.IO) {
        io.withLock { runCatching { send("04") } }
        wantRescan = true
    }

    @SuppressLint("MissingPermission")
    private fun connect() {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = mgr.adapter ?: error("no bluetooth")
        val dev = adapter.getRemoteDevice(address)
        adapter.cancelDiscovery()
        val s = dev.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
        s.connect()
        socket = s; input = s.inputStream; output = s.outputStream

        send("ATZ"); Thread.sleep(600)
        send("ATE0"); send("ATL0"); send("ATS0"); send("ATH0"); send("ATSP0")
        val vin = readVin()
        _state.update { it.copy(connected = true, vin = vin) }
        extended?.init { cmd -> send(cmd) }
    }

    private suspend fun readLoop() = coroutineScope {
        var cycle = 0
        while (isActive) {
            io.withLock {
                val s = _state.value
                var n = s
                // fast PIDs every cycle
                pid("010D")?.let { n = n.copy(speedKmh = it[0]) }
                pid("010C")?.let { n = n.copy(rpm = (it[0] * 256 + it.getOrElse(1) { 0 }) / 4) }
                pid("010B")?.let { n = n.copy(mapKpa = it[0]) }
                // medium PIDs every 3rd cycle
                if (cycle % 3 == 0) {
                    pid("0105")?.let { n = n.copy(coolantC = it[0] - 40) }
                    pid("0111")?.let { n = n.copy(throttlePct = it[0] * 100 / 255) }
                    pid("0104")?.let { n = n.copy(loadPct = it[0] * 100 / 255) }
                    batteryVoltage()?.let { n = n.copy(batteryV = it) }
                }
                // slow PIDs every 10th cycle
                if (cycle % 10 == 0) {
                    pid("015C")?.let { n = n.copy(oilC = it[0] - 40) }
                    pid("010F")?.let { n = n.copy(intakeC = it[0] - 40) }
                    pid("0146")?.let { n = n.copy(ambientC = it[0] - 40) }
                    pid("012F")?.let { n = n.copy(fuelPct = it[0] * 100 / 255) }
                    pid("0142")?.let { n = n.copy(ecuV = (it[0] * 256 + it.getOrElse(1) { 0 }) / 1000.0) }
                    pid("010B")?.let { n = n.copy(mapKpa = it[0]) }
                    pid("0133")?.let { n = n.copy(baroKpa = it[0]) }
                    pid("0110")?.let { n = n.copy(mafGs = (it[0] * 256 + it.getOrElse(1) { 0 }) / 100.0) }
                    pid("010E")?.let { n = n.copy(timingDeg = it[0] / 2.0 - 64) }
                    pid("0106")?.let { n = n.copy(stftPct = (it[0] - 128) * 100.0 / 128) }
                    pid("0107")?.let { n = n.copy(ltftPct = (it[0] - 128) * 100.0 / 128) }
                    pid("0123")?.let { n = n.copy(fuelRailKpa = (it[0] * 256 + it.getOrElse(1) { 0 }) * 10) }
                    pid("0114")?.let { n = n.copy(o2V = it[0] / 200.0) }
                    pid("011F")?.let { n = n.copy(runtimeMin = (it[0] * 256 + it.getOrElse(1) { 0 }) / 60) }
                }
                // fault codes every 30 s (or on demand)
                val now = System.currentTimeMillis()
                if (wantRescan || now - lastDtcScan > 30_000) {
                    wantRescan = false
                    lastDtcScan = now
                    n = n.copy(milOn = readMil(), dtcs = readDtcs())
                }
                // modern-car extras
                extended?.read { cmd -> send(cmd) }?.let { n = it.applyTo(n) }
                _state.value = n.copy(connected = true)
            }
            cycle++
            delay(60)
        }
    }

    // ---------- low level ----------

    private fun send(cmd: String): List<String> {
        val out = output ?: error("closed")
        val inp = input ?: error("closed")
        out.write((cmd + "\r").toByteArray()); out.flush()
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < end) {
            if (inp.available() > 0) {
                val c = inp.read()
                if (c == -1) error("eof")
                if (c.toChar() == '>') break
                sb.append(c.toChar())
            } else Thread.sleep(8)
        }
        return sb.toString().split('\r', '\n').map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("SEARCHING") && it != cmd }
    }

    /** Returns the data bytes of a mode 01 response, or null when the car has no data. */
    private fun pid(cmd: String): List<Int>? {
        val lines = send(cmd)
        val prefix = "41" + cmd.substring(2)
        for (l in lines) {
            val hex = l.replace(" ", "").uppercase()
            val i = hex.indexOf(prefix)
            if (i >= 0) {
                val data = hex.substring(i + prefix.length)
                return data.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private fun batteryVoltage(): Double? =
        send("ATRV").firstOrNull()?.replace("V", "", true)?.trim()?.toDoubleOrNull()

    private fun readMil(): Boolean {
        val b = pid("0101") ?: return false
        return (b[0] and 0x80) != 0
    }

    private fun readDtcs(): List<Dtc> {
        val lines = send("03").filter { !it.contains("NO DATA", true) }
        val bytes = ArrayList<Int>()
        for (raw in lines) {
            var l = raw.replace(" ", "").uppercase()
            if (l.length == 3) continue                       // multi-frame length header such as 00A
            l = l.replace(Regex("^[0-9A-F]:"), "")            // multi-frame labels 0: 1: 2:
            l.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }.forEach { bytes.add(it) }
        }
        val i = bytes.indexOf(0x43)
        if (i < 0) return emptyList()
        var data = bytes.drop(i + 1)
        if (data.isNotEmpty() && data.size % 2 == 1) data = data.drop(1)   // CAN count byte
        val out = ArrayList<Dtc>()
        data.chunked(2).forEach { p ->
            if (p.size == 2 && !(p[0] == 0 && p[1] == 0)) {
                val letter = "PCBU"[(p[0] shr 6) and 3]
                val d1 = (p[0] shr 4) and 3
                val code = "%c%d%X%02X".format(letter, d1, p[0] and 0xF, p[1])
                out.add(DtcDescriptions.describe(code))
            }
        }
        return out.distinctBy { it.code }
    }

    private fun readVin(): String? {
        val lines = send("0902")
        val bytes = ArrayList<Int>()
        for (raw in lines) {
            var l = raw.replace(" ", "").uppercase()
            if (l.length == 3) continue
            l = l.replace(Regex("^[0-9A-F]:"), "")
            l.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }.forEach { bytes.add(it) }
        }
        val i = bytes.indices.firstOrNull { it + 1 < bytes.size && bytes[it] == 0x49 && bytes[it + 1] == 0x02 } ?: return null
        val chars = bytes.drop(i + 3).filter { it in 0x30..0x5A }.map { it.toChar() }
        return chars.joinToString("").takeLast(17).takeIf { it.length == 17 }
    }

    private fun close() {
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }
}
