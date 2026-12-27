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
import java.net.InetSocketAddress
import java.net.Socket
import java.io.OutputStream
import java.util.UUID

/** What the Settings screen shows about the connection attempt. */
object ObdStatus { val text = MutableStateFlow("") }

/** Tyre-pressure probe: asks the car's other computers (read-only requests) and shows the raw answers on screen. */
object TpmsProbe {
    val result = MutableStateFlow("")
    @Volatile var request = false
}

/**
 * Reads the car through a Bluetooth ELM327 OBD-II adapter (classic SPP profile).
 *
 * Standard (SAE J1979) PIDs are read here. Modern-car extras (gear, cruise, seatbelts, hybrid...)
 * come from [ExtendedPids] which is where manufacturer specific requests are plugged in.
 */
class Elm327Source(
    private val ctx: Context,
    private val address: String,
    private val extended: ExtendedPids? = null,
    private val retry: Boolean = true
) : VehicleSource {

    private val _state = MutableStateFlow(VehicleState())
    override val state: StateFlow<VehicleState> = _state.asStateFlow()

    private var job: Job? = null
    private var socket: BluetoothSocket? = null
    private var netSocket: Socket? = null
    private var fastOk = true
    private var fastEver = false
    private var fastFail = 0
    private var bondAsked = false
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val io = Mutex()
    private var lastDtcScan = 0L
    private var lastVinTry = 0L
    private var wantRescan = false

    override fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    ObdStatus.text.value = "جارٍ الاتصال..."
                    connect()
                    ObdStatus.text.value = "متصل"
                    readLoop()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(connected = false, speedKmh = 0, rpm = 0) }
                    close()
                    if (!retry) { ObdStatus.text.value = "فشل الاتصال: ${e.message ?: "غير معروف"}. اضغط «اتصل الآن»"; break }
                    ObdStatus.text.value = "فشل الاتصال (${e.message ?: "غير معروف"}). إعادة المحاولة بعد ثوانٍ..."
                    delay(3000)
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

    private fun connect() {
        if (address.startsWith("wifi:")) openWifi() else openBluetooth()
        send("ATZ"); Thread.sleep(600)
        send("ATE0"); send("ATL0"); send("ATS0"); send("ATH0"); send("ATAT2"); send("ATSP0")
        val saved = ctx.getSharedPreferences("sakina_vin", Context.MODE_PRIVATE).getString("vin_$address", null)
        val vin = readVin()?.also { ctx.getSharedPreferences("sakina_vin", Context.MODE_PRIVATE).edit().putString("vin_$address", it).apply() } ?: saved
        _state.update { it.copy(connected = true, vin = vin ?: "") }
        extended?.init { cmd -> send(cmd) }
    }

    @SuppressLint("MissingPermission")
    private fun openBluetooth() {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = mgr.adapter ?: error("لا يوجد بلوتوث")
        val dev = adapter.getRemoteDevice(address)
        adapter.cancelDiscovery()
        val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        val makers = listOf<() -> BluetoothSocket>(
            { dev.createRfcommSocketToServiceRecord(uuid) },
            { dev.createInsecureRfcommSocketToServiceRecord(uuid) },
            { dev.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(dev, 1) as BluetoothSocket }
        )
        var last: Exception? = null
        for (make in makers) {
            var s: BluetoothSocket? = null
            try {
                s = make(); s.connect()
                socket = s; input = s.inputStream; output = s.outputStream
                return
            } catch (e: Exception) {
                last = e; runCatching { s?.close() }; Thread.sleep(300)
            }
        }
        // not paired yet: ask Android to pair once, the next retry will use it
        if (retry && !bondAsked && dev.bondState == android.bluetooth.BluetoothDevice.BOND_NONE) {
            bondAsked = true
            ObdStatus.text.value = "جارٍ طلب الاقتران (الرمز 1234 أو 0000)..."
            runCatching { dev.createBond() }
        }
        throw last ?: IllegalStateException("تعذّر فتح اتصال بلوتوث")
    }

    private fun openWifi() {
        val parts = address.removePrefix("wifi:").split(":")
        val host = parts.getOrNull(0)?.ifBlank { null } ?: "192.168.0.10"
        val port = parts.getOrNull(1)?.toIntOrNull() ?: 35000
        val sock = WifiLink.network?.socketFactory?.createSocket() ?: Socket()
        sock.connect(InetSocketAddress(host, port), 5000)
        sock.tcpNoDelay = true
        netSocket = sock; input = sock.getInputStream(); output = sock.getOutputStream()
    }

    /**
     * Speed and RPM are read on every cycle (fast, one-response requests). Everything else is read one item per cycle,
     * round-robin, so a slow item can never freeze the needles.
     */
    private suspend fun readLoop() = coroutineScope {
        fun u(f: (VehicleState) -> VehicleState) = _state.update(f)
        fun two(it: List<Int>) = it[0] * 256 + it.getOrElse(1) { 0 }
        val tasks: List<() -> Unit> = listOf(
            { pid("0111")?.let { v -> u { it.copy(throttlePct = v[0] * 100 / 255) } } },
            { pid("0105")?.let { v -> u { it.copy(coolantC = v[0] - 40) } } },
            { pid("0104")?.let { v -> u { it.copy(loadPct = v[0] * 100 / 255) } } },
            { batteryVoltage()?.let { v -> u { it.copy(batteryV = v) } } },
            { pid("010B")?.let { v -> u { it.copy(mapKpa = v[0]) } } },
            { pid("015C")?.let { v -> u { it.copy(oilC = v[0] - 40) } } },
            { pid("010F")?.let { v -> u { it.copy(intakeC = v[0] - 40) } } },
            { pid("0146")?.let { v -> u { it.copy(ambientC = v[0] - 40) } } },
            { pid("012F")?.let { v -> u { it.copy(fuelPct = v[0] * 100 / 255) } } },
            { pid("0142")?.let { v -> u { it.copy(ecuV = two(v) / 1000.0) } } },
            { pid("0133")?.let { v -> u { it.copy(baroKpa = v[0]) } } },
            { pid("0110")?.let { v -> u { it.copy(mafGs = two(v) / 100.0) } } },
            { pid("010E")?.let { v -> u { it.copy(timingDeg = v[0] / 2.0 - 64) } } },
            { pid("0106")?.let { v -> u { it.copy(stftPct = (v[0] - 128) * 100.0 / 128) } } },
            { pid("0107")?.let { v -> u { it.copy(ltftPct = (v[0] - 128) * 100.0 / 128) } } },
            { pid("0123")?.let { v -> u { it.copy(fuelRailKpa = two(v) * 10) } } },
            { pid("0114")?.let { v -> u { it.copy(o2V = v[0] / 200.0) } } },
            { pid("011F")?.let { v -> u { it.copy(runtimeMin = two(v) / 60) } } },
            {
                val now = System.currentTimeMillis()
                if (wantRescan || now - lastDtcScan > 30_000) {
                    wantRescan = false; lastDtcScan = now
                    val mil = readMil(); val d = readDtcs(mil)
                    u { it.copy(milOn = mil, dtcs = d) }
                }
            },
            {
                if (TpmsProbe.request) { TpmsProbe.request = false; runTpmsProbe() }
            },
            {
                // the car did not give the VIN at connect time (ECU asleep / busy): keep trying every 20 s, never erase a good one
                val now = System.currentTimeMillis()
                if (_state.value.vin.isNullOrBlank() && now - lastVinTry > 20_000) {
                    lastVinTry = now
                    readVin()?.let { v ->
                        ctx.getSharedPreferences("sakina_vin", Context.MODE_PRIVATE).edit().putString("vin_$address", v).apply()
                        u { it.copy(vin = v) }
                    }
                }
            },
            { extended?.read { cmd -> send(cmd) }?.let { x -> u { x.applyTo(it) } } }
        )
        var idx = 0
        while (isActive) {
            io.withLock {
                pid("010D", fast = true)?.let { v -> u { it.copy(speedKmh = v[0], connected = true) } }
                pid("010C", fast = true)?.let { v -> u { it.copy(rpm = two(v) / 4, connected = true) } }
                tasks[idx % tasks.size]()
                idx++
            }
            yield()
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
            } else Thread.sleep(2)
        }
        return sb.toString().split('\r', '\n').map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("SEARCHING") && it != cmd }
    }

    /**
     * Returns the data bytes of a mode 01 response, or null when the car has no data.
     * With [fast] the adapter is told to expect one reply ("1" at the end) so it answers without waiting for a timeout.
     */
    private fun pid(cmd: String, fast: Boolean = false): List<Int>? {
        val wire = if (fast && fastOk) cmd + "1" else cmd
        val lines = send(wire)
        val prefix = "41" + cmd.substring(2)
        for (l in lines) {
            val hex = l.replace(" ", "").uppercase()
            val i = hex.indexOf(prefix)
            if (i >= 0) {
                val data = hex.substring(i + prefix.length)
                val out = data.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }.takeIf { it.isNotEmpty() }
                if (fast && fastOk && out != null) { fastEver = true; fastFail = 0 }
                return out
            }
        }
        if (fast && fastOk && !fastEver && ++fastFail >= 6) fastOk = false   // adapter does not like the shortcut
        return null
    }

    private fun batteryVoltage(): Double? =
        send("ATRV").firstOrNull()?.replace("V", "", true)?.trim()?.toDoubleOrNull()

    private fun readMil(): Boolean {
        val b = pid("0101") ?: return false
        return (b[0] and 0x80) != 0
    }

    private var pendingCodes: Set<String> = emptySet()

    private fun hexBytes(h: String): List<Int> = h.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }

    /**
     * Stored fault codes (mode 03). Only clean hex lines are used (adapter messages like "UNABLE TO CONNECT" or "CAN ERROR"
     * can look like hex and used to create fake codes), only engine/transmission "P" codes are kept (mode 03 is the emissions
     * list; fake C/B/U codes were showing a false ABS fault), and without the check-engine light a code must show up in two
     * scans in a row before it is reported.
     */
    private fun readDtcs(mil: Boolean): List<Dtc> {
        val lines = send("03").map { it.replace(" ", "").uppercase() }
            .filter { it.isNotEmpty() && it.all { ch -> ch in '0'..'9' || ch in 'A'..'F' || ch == ':' } }
        val label = Regex("^[0-9A-F]:")
        val labelled = lines.filter { label.containsMatchIn(it) }
        val frames = ArrayList<List<Int>>()
        if (labelled.isNotEmpty()) frames.add(hexBytes(labelled.joinToString("") { it.substring(2) }))
        lines.filter { !label.containsMatchIn(it) && it.length > 3 }.forEach { frames.add(hexBytes(it)) }

        val found = LinkedHashSet<String>()
        for (f in frames) {
            if (f.isEmpty() || f[0] != 0x43) continue
            var data = f.drop(1)
            if (data.size % 2 == 1) data = data.drop(1)                    // CAN count byte
            data.chunked(2).forEach { p ->
                if (p.size == 2 && !(p[0] == 0 && p[1] == 0)) {
                    val letter = "PCBU"[(p[0] shr 6) and 3]
                    if (letter == 'P') {
                        val d1 = (p[0] shr 4) and 3
                        found.add("%c%d%X%02X".format(letter, d1, p[0] and 0xF, p[1]))
                    }
                }
            }
        }
        val confirmed = if (mil) found else found.filter { it in pendingCodes }.toSet()
        pendingCodes = found
        return confirmed.map { DtcDescriptions.describe(it) }
    }

    private fun readVin(): String? {
        repeat(4) {
            val v = try { parseVin(send("0902")) } catch (_: Throwable) { null }
            if (v != null) return v
            Thread.sleep(400)
        }
        return null
    }

    private fun parseVin(lines: List<String>): String? {
        val bytes = ArrayList<Int>()
        for (raw in lines) {
            var l = raw.replace(" ", "").uppercase()
            if (l.isEmpty() || l.contains("NODATA") || l.contains("UNABLE") || l.contains("ERROR") || l.contains("?")) continue
            val numbered = Regex("^[0-9A-F]:").containsMatchIn(l)
            l = l.replace(Regex("^[0-9A-F]:"), "")
            if (!numbered && l.length <= 3) continue            // CAN length line like "014"
            val hex = l.filter { it in '0'..'9' || it in 'A'..'F' }
            val body = if (hex.startsWith("4902")) hex.drop(6) else hex   // skip 49 02 NN
            body.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }.forEach { bytes.add(it) }
        }
        val chars = bytes.filter { (it in 0x30..0x39) || (it in 0x41..0x5A) }.map { it.toChar() }.joinToString("")
        return if (chars.length >= 17) chars.take(17) else null
    }

    /**
     * Read-only probe (services 21/22 = "read data") of the modules that usually hold tyre pressure. Nothing is written to the car.
     * The decoded numbers differ per make, so the raw answers are shown for us to decode for your model.
     */
    private fun runTpmsProbe() {
        val out = StringBuilder()
        val heads = listOf("7A0", "750", "7B0", "7C0", "7E2", "7E4", "7D0", "7E0")
        val reqs = listOf("22C00B", "2100", "2101", "2121", "22F190")
        var any = false
        TpmsProbe.result.value = "جارٍ الفحص… خلّ السيارة واقفة (حوالي نصف دقيقة)"
        try {
            for (h in heads) {
                send("ATSH$h")
                for (r in reqs) {
                    val lines = try { send(r) } catch (e: Throwable) { listOf("ERR") }
                    val ok = lines.filter { l ->
                        val u = l.replace(" ", "").uppercase()
                        (u.startsWith("61") || u.startsWith("62") || u.contains(":")) && !u.contains("NODATA") && !u.contains("UNABLE") && !u.contains("ERROR") && !u.contains("?")
                    }
                    if (ok.isNotEmpty()) { any = true; out.append("$h $r → ${ok.joinToString(" | ")}\n") }
                }
            }
        } finally {
            runCatching { send("ATSH7DF") }
        }
        TpmsProbe.result.value = if (any) "ردّت هذي الوحدات (صوّر الشاشة وابعثها لي):\n$out" else "ما ردّت أي وحدة. غالباً هذي السيارة ما تعطي ضغط الكفرات عبر جهاز OBD."
    }

    private fun close() {
        runCatching { socket?.close() }; runCatching { netSocket?.close() }
        socket = null; netSocket = null; input = null; output = null
    }
}
