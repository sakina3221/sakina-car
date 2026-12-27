package com.sakina.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.*

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(16.dp)).clickable(onClick = onBack),
            contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = p.text) }
        Text(title, color = p.text, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing()
    }
}

// ------------------------------------------------------------ حالة السيارة

@Composable
fun StatusScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val s by vm.state.collectAsState()
    val cfg by vm.settings.flow.collectAsState()
    val trips by vm.trips.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("حالة السيارة", back)

        if (cfg.demoMode) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.warn.copy(alpha = 0.12f)).border(1.dp, p.warn.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = p.warn)
                Text("وضع تجريبي: البيانات محاكاة. اختر قطعة OBD من الإعدادات وأطفئ الوضع التجريبي للقراءة الحقيقية.", color = p.text, fontSize = 14.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // faults
            Panel(Modifier.weight(1.4f)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الأعطال", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (s.milOn) Chip("لمبة فحص المحرك: مضاءة", null, p.bad)
                    }
                    if (s.dtcs.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = p.good)
                            Text("لا توجد أعطال مسجّلة", color = p.good, fontSize = 16.sp)
                        }
                    }
                    s.dtcs.forEach { d ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(p.accent.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(d.code, color = p.accent2, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(d.titleAr, color = p.text, fontSize = 15.sp)
                                Text("مخزّن · ${d.severity.ar}", color = if (d.severity == Severity.URGENT) p.bad else p.textDim, fontSize = 12.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Chip("افحص الآن", Icons.Rounded.Search, p.text, onClick = { vm.rescan() })
                        Chip("مسح الرموز", Icons.Rounded.DeleteSweep, p.bad, onClick = { if (vm.isUnlocked()) vm.clearFaults() })
                    }
                }
            }
            // connection
            Panel(Modifier.weight(1f)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Bluetooth, null, tint = p.accent)
                        Text("OBDII", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(if (s.connected) "متصل" else "غير متصل", color = if (s.connected) p.good else p.bad, fontSize = 14.sp)
                    val vinNow = s.vin
                    Text(
                        "رقم الهيكل: " + when { !s.connected -> "—"; vinNow == null -> "جاري القراءة…"; vinNow.isBlank() -> "غير متوفر في هذه السيارة"; else -> vinNow },
                        color = p.textDim, fontSize = 14.sp, fontWeight = FontWeight.Medium
                    )
                    run {
                        val cfgNow by vm.settings.flow.collectAsState()
                        val maker = com.sakina.car.data.VinDecoder.maker(s.vin) ?: com.sakina.car.data.Brands.find(cfgNow.brand)?.ar
                        var model = cfgNow.carName
                        if (maker != null) model = model.removePrefix(maker).trim()
                        Text("الشركة المصنعة: " + (maker ?: "—"), color = p.textDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("اسم السيارة: " + model.ifBlank { "—" }, color = p.textDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        TirePanel(vm, s)

        // live readings
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("القراءات المباشرة", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                data class T(val l: String, val v: String, val u: String, val i: ImageVector)
                @Composable
                fun group(title: String, tiles: List<T>) {
                    Text(title, color = p.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    tiles.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { StatTile(it.l, it.v, it.u, it.i, null, p.accent, Modifier.weight(1f)) }
                            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                fun d(x: Double?, f: String = "%.1f") = x?.let { f.format(it) }
                group("درجات الحرارة", listOfNotNull(
                    s.coolantC?.let { T("حرارة ماء الرديتر", "$it", "°م", Icons.Rounded.Thermostat) },
                    s.oilC?.let { T("حرارة زيت المحرك", "$it", "°م", Icons.Rounded.Opacity) },
                    s.gearOilC?.let { T("حرارة زيت القير", "$it", "°م", Icons.Rounded.Settings) },
                    s.intakeC?.let { T("حرارة الهواء الداخل", "$it", "°م", Icons.Rounded.Air) },
                    s.ambientC?.let { T("حرارة الجو", "$it", "°م", Icons.Rounded.WbSunny) }
                ))
                group("الضغط والهواء والوقود", listOfNotNull(
                    s.mapKpa?.let { T("ضغط هواء المحرك (MAP)", "$it", "kPa", Icons.Rounded.Compress) },
                    s.baroKpa?.let { T("الضغط الجوي", "$it", "kPa", Icons.Rounded.Compress) },
                    d(s.mafGs)?.let { T("تدفق الهواء (MAF)", it, "g/s", Icons.Rounded.Air) },
                    s.fuelRailKpa?.let { T("ضغط الوقود", "$it", "kPa", Icons.Rounded.LocalGasStation) },
                    s.fuelPct?.let { T("الوقود", "$it", "٪", Icons.Rounded.LocalGasStation) },
                    s.fuelPct?.let { T("المدى المتبقي", "${it * 545 / 100}", "كم", Icons.Rounded.Timeline) },
                    d(s.stftPct)?.let { T("تعديل الوقود قصير المدى", it, "٪", Icons.Rounded.Timeline) },
                    d(s.ltftPct)?.let { T("تعديل الوقود طويل المدى", it, "٪", Icons.Rounded.Timeline) }
                ))
                group("المحرك والكهرباء", listOfNotNull(
                    T("السرعة", "${s.speedKmh}", "كم/س", Icons.Rounded.Speed),
                    T("دورات المحرك", "${s.rpm}", "rpm", Icons.Rounded.Timeline),
                    s.loadPct?.let { T("حمل المحرك", "$it", "٪", Icons.Rounded.Settings) },
                    s.throttlePct?.let { T("دواسة الوقود", "$it", "٪", Icons.Rounded.Speed) },
                    d(s.timingDeg)?.let { T("تقدّم الإشعال", it, "°", Icons.Rounded.Timeline) },
                    d(s.o2V, "%.2f")?.let { T("حساس الأكسجين", it, "v", Icons.Rounded.Bolt) },
                    s.batteryV?.let { T("بطارية 12 فولت", "%.1f".format(it), "v", Icons.Rounded.Bolt) },
                    s.ecuV?.let { T("جهد كمبيوتر السيارة", "%.1f".format(it), "v", Icons.Rounded.Memory) },
                    s.runtimeMin?.let { T("منذ تشغيل المحرك", "$it", "دقيقة", Icons.Rounded.Timer) }
                ))
                group("المسافات والصيانة", listOf(
                    T("عداد المسافة", "%,d".format(trips.odo.toInt()), "كم", Icons.Rounded.Straighten),
                    T("Trip A", "%.1f".format(trips.a), "كم", Icons.Rounded.Timeline),
                    T("Trip B", "%.1f".format(trips.b), "كم", Icons.Rounded.Timeline),
                    T("باقي لزيت المحرك", "%,d".format(vm.oilLeftKm().toInt().coerceAtLeast(0)), "كم", Icons.Rounded.Opacity),
                    T("باقي لزيت القير", "%,d".format(vm.gearOilLeftKm().toInt().coerceAtLeast(0)), "كم", Icons.Rounded.Settings)
                ))
            }
        }

        // hybrid
        s.hybrid?.let { h ->
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الهايبرد", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("بطارية الهايبرد", "${h.socPct}", "٪", Icons.Rounded.BatteryChargingFull, h.socPct / 100f, p.good, Modifier.weight(1f))
                        StatTile(if (h.powerKw < 0) "شحن عكسي" else "القدرة", "%.0f".format(kotlin.math.abs(h.powerKw)), "kW", Icons.Rounded.Bolt, null, p.accent, Modifier.weight(1f))
                        StatTile("الجهد العالي", h.hvVoltage?.let { "%.0f".format(it) } ?: "--", "v", Icons.Rounded.Bolt, null, p.accent, Modifier.weight(1f))
                        StatTile("حرارة البطارية", h.hvTempC?.toString() ?: "--", "°م", Icons.Rounded.Thermostat, null, p.accent, Modifier.weight(1f))
                        StatTile("وضع التشغيل", if (h.evMode) "EV" else "HV", if (h.engineRunning) "بنزين يعمل" else "بنزين متوقف", Icons.Rounded.Eco, null, p.good, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
