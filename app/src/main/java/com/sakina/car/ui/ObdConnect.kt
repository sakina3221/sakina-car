package com.sakina.car.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.ObdStatus
import com.sakina.car.data.WifiLink

private data class BtItem(val name: String, val addr: String, val bonded: Boolean)
private data class WifiItem(val ssid: String, val secured: Boolean, val level: Int)

private fun looksObd(n: String) = Regex("obd|elm|vlink|v-link|vgate|icar|konnwei|viecar|scan|diag", RegexOption.IGNORE_CASE).containsMatchIn(n)

/** Settings panel: search Bluetooth / Wi-Fi OBD parts, pair, and keep a direct connection to the chosen one. */
@SuppressLint("MissingPermission")
@Composable
fun ObdConnectPanel(vm: SakinaViewModel) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    val s by vm.state.collectAsState()
    val status by ObdStatus.text.collectAsState()

    val btAdapter = remember { (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter }
    val wifi = remember { ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }
    val bt = remember { mutableStateListOf<BtItem>() }
    val wf = remember { mutableStateListOf<WifiItem>() }
    var btScanning by remember { mutableStateOf(false) }
    var wfScanning by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var wifiPass by remember { mutableStateOf("") }
    var wifiHost by remember { mutableStateOf("192.168.0.10") }
    var wifiPort by remember { mutableStateOf("35000") }
    var pendingSsid by remember { mutableStateOf<String?>(null) }

    fun addBt(d: BluetoothDevice) {
        val it = BtItem(d.name ?: "جهاز بدون اسم", d.address, d.bondState == BluetoothDevice.BOND_BONDED)
        val i = bt.indexOfFirst { x -> x.addr == it.addr }
        if (i >= 0) bt[i] = it else bt.add(it)
    }
    fun readWifi() {
        wf.clear()
        val res = try { wifi?.scanResults ?: emptyList() } catch (e: SecurityException) { emptyList() }
        res.filter { it.SSID.isNotBlank() }.groupBy { it.SSID }.forEach { (ssid, l) ->
            val best = l.maxBy { it.level }
            wf.add(WifiItem(ssid, best.capabilities.contains("WPA") || best.capabilities.contains("WEP"), best.level))
        }
        wf.sortWith(compareByDescending<WifiItem> { looksObd(it.ssid) }.thenByDescending { it.level })
    }

    // receivers live as long as this panel is on screen
    DisposableEffect(Unit) {
        val rc = object : BroadcastReceiver() {
            @Suppress("DEPRECATION")
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val d = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                                else i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        d?.let { addBt(it) }
                        if (i.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                            when (i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)) {
                                BluetoothDevice.BOND_BONDED -> note = "تم الاقتران بنجاح"
                                BluetoothDevice.BOND_NONE -> note = "لم يتم الاقتران. جرّب الرمز 1234 أو 0000، أو اختر القطعة مباشرة (غالبًا تتصل بدون اقتران)"
                            }
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> btScanning = false
                    WifiManager.SCAN_RESULTS_AVAILABLE_ACTION -> { readWifi(); wfScanning = false }
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND); addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED); addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        }
        ContextCompat.registerReceiver(ctx, rc, f, ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(rc) }; runCatching { btAdapter?.cancelDiscovery() } }
    }

    fun startBt() {
        val a = btAdapter ?: run { note = "هذا الجهاز لا يدعم البلوتوث"; return }
        if (!a.isEnabled) { note = "شغّل البلوتوث من إعدادات الجهاز أولًا"; return }
        bt.clear(); a.bondedDevices?.forEach { addBt(it) }
        if (a.isDiscovering) a.cancelDiscovery()
        btScanning = a.startDiscovery()
        note = if (btScanning) "جارٍ البحث عن قطع البلوتوث..." else "تعذّر بدء البحث، تأكد من الصلاحيات"
    }
    @Suppress("DEPRECATION")
    fun startWifi() {
        val w = wifi ?: run { note = "هذا الجهاز لا يدعم الواي فاي"; return }
        if (!w.isWifiEnabled) { note = "شغّل الواي فاي من إعدادات الجهاز أولًا"; return }
        wfScanning = true; note = "جارٍ البحث عن شبكات الواي فاي..."
        if (!w.startScan()) { wfScanning = false; readWifi(); note = "عرضت آخر نتائج البحث (النظام يحدّد عدد مرات البحث)" }
    }

    var want by remember { mutableStateOf("") }   // "bt" or "wifi": what to start once permissions are granted
    val perms = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= 31) { add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT) }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val ok = res.values.all { it }
        if (!ok) note = "لازم تسمح بصلاحيات البحث (بلوتوث/الموقع) من إعدادات التطبيق"
        else if (want == "bt") startBt() else if (want == "wifi") startWifi()
    }
    fun need(kind: String, go: () -> Unit) {
        val missing = perms.any { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing) { want = kind; launcher.launch(perms) } else go()
    }

    fun choose(address: String, name: String) {
        vm.update { it.copy(obdAddress = address, obdName = name, demoMode = false) }
        note = "تم اختيار «$name»"
    }
    fun pair(a: String) {
        val d = btAdapter?.getRemoteDevice(a) ?: return
        btAdapter?.cancelDiscovery()
        if (d.bondState == BluetoothDevice.BOND_BONDED) { note = "القطعة مقترنة مسبقًا"; return }
        note = "تم إرسال طلب الاقتران. إذا طلب رمز اكتب 1234 أو 0000"
        if (!d.createBond()) note = "تعذّر بدء الاقتران، اختر القطعة مباشرة وجرّب الاتصال"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---- current state
        val connectedNow = s.connected && !cfg.demoMode
        Text(
            when {
                cfg.demoMode -> "الوضع التجريبي: بيانات محاكاة"
                cfg.obdAddress.isBlank() -> "لم تُختر قطعة بعد"
                connectedNow -> "متصل بـ «${cfg.obdName.ifBlank { cfg.obdAddress }}»"
                else -> status.ifBlank { "غير متصل" }
            },
            color = if (connectedNow) p.good else p.text, fontSize = 15.sp
        )
        if (note.isNotBlank()) Text(note, color = p.accent2, fontSize = 13.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(if (btScanning) "جارٍ البحث..." else "بحث بلوتوث", Icons.Rounded.Bluetooth, p.accent, onClick = { need("bt") { startBt() } })
            Chip(if (wfScanning) "جارٍ البحث..." else "بحث واي فاي", Icons.Rounded.Wifi, p.accent, onClick = { need("wifi") { startWifi() } })
            if (cfg.obdAddress.isNotBlank() && !cfg.demoMode) Chip("اتصل الآن", Icons.Rounded.Refresh, p.good, onClick = { vm.reconnectNow() })
        }

        // ---- bluetooth results
        if (bt.isNotEmpty()) Text("أجهزة البلوتوث", color = p.textDim, fontSize = 13.sp)
        bt.sortedWith(compareByDescending<BtItem> { looksObd(it.name) }.thenByDescending { it.bonded }).forEach { d ->
            val chosen = cfg.obdAddress == d.addr && !cfg.demoMode
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panelAlt).border(1.dp, if (chosen) p.accent else p.border, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(d.name + if (looksObd(d.name)) "  ★ يشبه قطعة OBD" else "", color = p.text, fontSize = 15.sp)
                    Text(d.addr + if (d.bonded) "  ·  مقترن" else "", color = p.textDim, fontSize = 11.sp)
                }
                if (!d.bonded) Chip("اقتران", Icons.Rounded.Link, p.warn, onClick = { pair(d.addr) })
                Chip(if (chosen) "مختارة" else "اختيار", Icons.Rounded.Check, if (chosen) p.good else p.accent, onClick = { choose(d.addr, d.name) })
            }
        }

        // ---- wifi results
        if (wf.isNotEmpty()) Text("شبكات الواي فاي (قطع OBD عادةً تظهر باسم WiFi_OBDII أو V-LINK)", color = p.textDim, fontSize = 13.sp)
        wf.take(12).forEach { w ->
            val sel = pendingSsid == w.ssid
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panelAlt).border(1.dp, if (sel) p.accent else p.border, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(w.ssid + if (looksObd(w.ssid)) "  ★ يشبه قطعة OBD" else "", color = p.text, fontSize = 15.sp)
                    Text(if (w.secured) "بكلمة مرور" else "مفتوحة", color = p.textDim, fontSize = 11.sp)
                }
                Chip("انضمام", Icons.Rounded.Wifi, p.accent, onClick = {
                    if (w.secured && !sel) { pendingSsid = w.ssid; note = "اكتب كلمة مرور ${w.ssid} ثم اضغط انضمام" }
                    else {
                        note = "جارٍ الانضمام إلى ${w.ssid}..."
                        val main = android.os.Handler(android.os.Looper.getMainLooper())
                        WifiLink.connect(ctx, w.ssid, if (w.secured) wifiPass else null) { ok, msg ->
                            main.post { note = msg; if (ok) { pendingSsid = null; choose("wifi:$wifiHost:$wifiPort", w.ssid) } }
                        }
                    }
                })
            }
        }
        if (pendingSsid != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(12.dp)) {
                BasicTextField(wifiPass, { wifiPass = it }, singleLine = true, textStyle = TextStyle(color = p.text, fontSize = 16.sp),
                    cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> if (wifiPass.isEmpty()) Text("كلمة مرور الشبكة", color = p.textDim, fontSize = 14.sp); inner() })
            }
        }
        if (wf.isNotEmpty() || cfg.obdAddress.startsWith("wifi:")) {
            Text("عنوان القطعة على الواي فاي (غالبًا 192.168.0.10 والمنفذ 35000)", color = p.textDim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    BasicTextField(wifiHost, { wifiHost = it }, singleLine = true, textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.width(100.dp).clip(RoundedCornerShape(12.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    BasicTextField(wifiPort, { wifiPort = it.filter { c -> c.isDigit() }.take(5) }, singleLine = true, textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth())
                }
                Chip("حفظ", Icons.Rounded.Check, p.good, onClick = {
                    choose("wifi:${wifiHost.trim()}:${wifiPort.ifBlank { "35000" }}", cfg.obdName.ifBlank { "OBD WiFi" })
                })
            }
            Chip("فتح إعدادات الواي فاي (إذا ما نجح الانضمام التلقائي)", Icons.Rounded.Settings, p.textDim, onClick = {
                ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
        }

        // ---- direct connection
        if (cfg.obdAddress.isNotBlank()) {
            SwitchRow(
                "اتصال مباشر على «${cfg.obdName.ifBlank { cfg.obdAddress }}»",
                "يقترن ويتصل تلقائيًا كل ما تشتغل السيارة، ويعيد المحاولة بنفسه بدون ما تفتح الإعدادات",
                cfg.directConnect
            ) { v -> vm.update { it.copy(directConnect = v) } }
            Chip("نسيان القطعة", Icons.Rounded.Delete, p.bad, onClick = {
                WifiLink.disconnect(ctx)
                vm.update { it.copy(obdAddress = "", obdName = "") }
                Toast.makeText(ctx, "تم نسيان القطعة", Toast.LENGTH_SHORT).show()
            })
        }
    }
}
