package com.sakina.car.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.Launcher
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.*
import java.time.LocalDate

// ------------------------------------------------------------ small form helpers

@Composable
fun SectionTitle(t: String) {
    Text(t, color = LocalPalette.current.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 17.sp)
            if (sub != null) Text(sub, color = p.textDim, fontSize = 12.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
    }
}

@Composable
fun TextRow(label: String, value: String, hint: String = "", onChange: (String) -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textDim, fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent),
                decorationBox = { inner -> if (value.isEmpty()) Text(hint, color = p.textDim, fontSize = 16.sp); inner() })
        }
    }
}

/** A number box with its own "حفظ" button (so typing never fights with the live value). */
@Composable
fun NumberEditRow(label: String, current: String, unit: String, hint: String = "", onSave: (Double) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(current) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textDim, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(text, { text = it.take(10) }, Modifier.weight(1f), singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    decorationBox = { inner -> if (text.isEmpty()) Text(hint, color = p.textDim, fontSize = 16.sp); inner() })
                Text(unit, color = p.textDim, fontSize = 13.sp)
            }
            Chip("حفظ", Icons.Rounded.Check, p.good, onClick = {
                val n = parseNumber(text)
                if (n == null) Toast.makeText(ctx, "اكتب رقم صحيح", Toast.LENGTH_SHORT).show()
                else { onSave(n); Toast.makeText(ctx, "تم الحفظ", Toast.LENGTH_SHORT).show() }
            })
        }
    }
}

/** Accepts Arabic-Indic digits and the Arabic decimal comma too. */
fun parseNumber(raw: String): Double? {
    val t = buildString {
        for (ch in raw.trim()) when (ch) {
            in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
            in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
            ',', '\u066B', '\u060C' -> append('.')
            else -> append(ch)
        }
    }
    return t.toDoubleOrNull()?.takeIf { it >= 0.0 && it.isFinite() }
}

@Composable
fun <T> ChoiceRow(label: String, options: List<Pair<String, T>>, selected: T, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = p.textDim, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (name, v) ->
                val sel = v == selected
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.accent else p.panelAlt).border(1.dp, if (sel) p.accent else p.border, RoundedCornerShape(50))
                    .clickable { onPick(v) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(name, color = if (sel) Color.White else p.text, fontSize = 14.sp)
                }
            }
        }
    }
}

// ------------------------------------------------------------ settings

@Composable
fun SettingsScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    val s by vm.state.collectAsState()

    // safe while driving: settings only work when the car is stopped
    if (s.speedKmh > 5) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Lock, null, tint = p.warn, modifier = Modifier.size(64.dp))
                Text("الإعدادات مقفلة أثناء القيادة", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("توقف تمامًا ثم افتحها من جديد", color = p.textDim, fontSize = 15.sp)
                Chip("رجوع", null, p.text, onClick = back)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("الإعدادات", back)

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("المظهر — 5 أنماط")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Themes.forEachIndexed { i, t ->
                        val sel = i == cfg.themeIndex
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(t.bg).border(if (sel) 3.dp else 1.dp, if (sel) t.accent else t.border, RoundedCornerShape(18.dp))
                            .clickable { vm.update { it.copy(themeIndex = i) } }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(t.accent, t.accent2, t.panel).forEach { Box(Modifier.size(22.dp).clip(CircleShape).background(it)) }
                            }
                            Text(t.nameAr, color = t.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("السيارة")
                TextRow("اسم السيارة (يُنطق عند تشغيل التطبيق وفي تنبيه الحزام)", cfg.carName, "مثال: تويوتا كامري 2025") { v -> vm.update { it.copy(carName = v) } }
                SwitchRow("سيارة هايبرد", "يظهر قسم الهايبرد الكامل", cfg.isHybrid) { v -> vm.update { it.copy(isHybrid = v) } }
                SwitchRow("تفعيل التطبيق تلقائي", "يفتح التطبيق مباشرة عند تشغيل السيارة", cfg.autoStart) { v ->
                    vm.update { it.copy(autoStart = v) }
                    if (v && !Launcher.canDrawOverlays(ctx)) { Toast.makeText(ctx, "فعّل «الظهور فوق التطبيقات» ليفتح تلقائيًا", Toast.LENGTH_LONG).show(); Launcher.requestOverlay(ctx) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip(if (Launcher.canDrawOverlays(ctx)) "صلاحية الفتح التلقائي: مفعّلة" else "تفعيل صلاحية الفتح التلقائي", Icons.Rounded.Layers,
                        if (Launcher.canDrawOverlays(ctx)) p.good else p.warn, onClick = { Launcher.requestOverlay(ctx) })
                    Chip("إذن قراءة اسم الأغنية", Icons.Rounded.MusicNote, p.textDim, onClick = { Launcher.openNotificationAccess(ctx) })
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("قطعة OBD")
                SwitchRow("الوضع التجريبي", "بيانات محاكاة لتجربة كل الميزات بدون قطعة", cfg.demoMode) { v -> vm.update { it.copy(demoMode = v) } }
                ObdConnectPanel(vm)
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("التنبيهات")
                Text("حد السرعة: ${if (cfg.speedLimit == 0) "بدون" else "${cfg.speedLimit} كم/س"}", color = p.text, fontSize = 16.sp)
                Slider(cfg.speedLimit / 10f, { v -> vm.update { it.copy(speedLimit = (v.toInt()) * 10) } }, valueRange = 0f..24f, steps = 23,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                Text("تنبيه حرارة المحرك عند: ${cfg.maxCoolantC}°", color = p.text, fontSize = 16.sp)
                Slider(cfg.maxCoolantC.toFloat(), { v -> vm.update { it.copy(maxCoolantC = v.toInt()) } }, valueRange = 95f..120f,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                Text("تنبيه حرارة الزيت عند: ${cfg.maxOilC}°", color = p.text, fontSize = 16.sp)
                Slider(cfg.maxOilC.toFloat(), { v -> vm.update { it.copy(maxOilC = v.toInt()) } }, valueRange = 110f..150f,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                Text("تنبيه الوقود عند: ${cfg.lowFuelPct}٪", color = p.text, fontSize = 16.sp)
                Slider(cfg.lowFuelPct.toFloat(), { v -> vm.update { it.copy(lowFuelPct = v.toInt()) } }, valueRange = 5f..30f,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                SectionTitle("البنزين")
                Text("إذا سيارتك ما ترسل مستوى البنزين، التطبيق يحسبه تقديريًا من استهلاك المحرك.", color = p.textDim, fontSize = 13.sp)
                Text("سعة الخزان: ${cfg.tankL} لتر", color = p.text, fontSize = 16.sp)
                Slider(cfg.tankL.toFloat(), { v -> vm.update { it.copy(tankL = v.toInt()) } }, valueRange = 30f..110f,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                Text("مستوى البنزين الحالي (اضبطه بعد التعبئة):", color = p.text, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (q in listOf(100, 75, 50, 25, 10)) {
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(14.dp))
                            .clickable { vm.setFuel(q) }.padding(horizontal = 16.dp, vertical = 10.dp)) { Text("$q%", color = p.text, fontSize = 15.sp) }
                    }
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("الأصوات")
                SwitchRow("دعاء السفر", "يشتغل الدعاء تلقائيًا عند تشغيل السيارة", cfg.duaOn) { v -> vm.update { it.copy(duaOn = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("تجربة الدعاء", Icons.Rounded.PlayArrow, p.accent, onClick = { com.sakina.car.Sounds.dua(ctx) })
                    Chip("إيقاف", Icons.Rounded.Stop, p.textDim, onClick = { com.sakina.car.Sounds.stopDua() })
                }
                SwitchRow("جرس التحذير 120", "يطلع صوت جرس لما توصل السرعة 120 كم/س", cfg.bellOn) { v -> vm.update { it.copy(bellOn = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("تجربة الجرس", Icons.Rounded.NotificationsActive, p.accent, onClick = { com.sakina.car.Sounds.bell(ctx) })
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("العداد والصيانة (عدّل الأرقام واضغط حفظ)")
                val trips = vm.trips.value
                NumberEditRow("عداد المسافة الكلي", trips.odo.toInt().toString(), "كم", "مثال: 86000") { v -> vm.setOdometer(v.toInt().coerceIn(0, 9_999_999)) }
                NumberEditRow("Trip A", "%.1f".format(java.util.Locale.US, trips.a), "كم", "0") { v -> vm.setTrip('A', v) }
                NumberEditRow("Trip B", "%.1f".format(java.util.Locale.US, trips.b), "كم", "0") { v -> vm.setTrip('B', v) }
                NumberEditRow("المتبقي لتغيير زيت المحرك (التغيير كل ${cfg.oilInterval} كم)", vm.oilLeftKm().toInt().coerceAtLeast(0).toString(), "كم", "مثال: 3000") { v -> vm.setOilLeft(v.toInt().coerceIn(0, 999_999)) }
                NumberEditRow("المتبقي لتغيير زيت القير (التغيير كل ${cfg.gearOilInterval} كم)", vm.gearOilLeftKm().toInt().coerceAtLeast(0).toString(), "كم", "مثال: 25000") { v -> vm.setGearOilLeft(v.toInt().coerceIn(0, 999_999)) }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("الوجهات والملاحة")
                ChoiceRow("تطبيق الملاحة", listOf("خرائط قوقل" to "google", "Waze" to "waze"), cfg.navApp) { v -> vm.update { it.copy(navApp = v) } }
                TextRow("اسم وجهة 1", cfg.homeLabel) { v -> vm.update { it.copy(homeLabel = v) } }
                TextRow("عنوان وجهة 1", cfg.homeAddr, "مثال: حي النرجس، الرياض") { v -> vm.update { it.copy(homeAddr = v) } }
                TextRow("اسم وجهة 2", cfg.workLabel) { v -> vm.update { it.copy(workLabel = v) } }
                TextRow("عنوان وجهة 2", cfg.workAddr, "مثال: طريق الملك فهد، الرياض") { v -> vm.update { it.copy(workAddr = v) } }
                TextRow("تطبيق كاميرا 360 (اسم الحزمة)", cfg.cameraPackage, "مثال: com.vendor.avm") { v -> vm.update { it.copy(cameraPackage = v.trim()) } }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("تحديث التطبيق")
                val scope = rememberCoroutineScope()
                var upMsg by remember { mutableStateOf("") }
                var upInfo by remember { mutableStateOf<com.sakina.car.data.Updater.Info?>(null) }
                var busyUp by remember { mutableStateOf(false) }
                Text(upMsg.ifBlank { "تحقق إذا فيه نسخة جديدة ونزّلها وثبّتها من هنا بدون ما تفتح الرابط" }, color = p.textDim, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip(if (busyUp) "جاري العمل…" else "تحقق من التحديث", Icons.Rounded.Refresh, p.accent, onClick = {
                        if (!busyUp) scope.launch {
                            busyUp = true; upMsg = "جاري التحقق…"
                            val i = withContext(Dispatchers.IO) { com.sakina.car.data.Updater.check() }
                            upInfo = i
                            upMsg = when {
                                i == null -> "تعذر الاتصال بـ GitHub. تأكد من الإنترنت."
                                i.builtMs > com.sakina.car.data.Updater.installedMs(ctx) + 60_000 -> "فيه نسخة جديدة (${"%.0f".format(java.util.Locale.US, i.sizeMb)} ميجا)"
                                else -> "أنت على آخر نسخة"
                            }
                            busyUp = false
                        }
                    })
                    val i = upInfo
                    if (i != null && i.builtMs > com.sakina.car.data.Updater.installedMs(ctx) + 60_000 && !busyUp)
                        Chip("نزّل وثبّت", Icons.Rounded.Download, p.good, onClick = {
                            scope.launch {
                                busyUp = true; upMsg = "جاري التنزيل 0%"
                                val f = withContext(Dispatchers.IO) { com.sakina.car.data.Updater.download(ctx, i.url) { pr -> upMsg = "جاري التنزيل $pr%" } }
                                busyUp = false
                                if (f == null) upMsg = "فشل التنزيل، حاول مرة ثانية"
                                else if (!com.sakina.car.data.Updater.install(ctx, f)) upMsg = "اسمح للتطبيق بتثبيت التطبيقات من الشاشة اللي انفتحت، ثم ارجع واضغط «نزّل وثبّت» مرة ثانية"
                                else upMsg = "افتح شاشة التثبيت واضغط تثبيت"
                            }
                        })
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("كار بلاي")
                var pick by remember { mutableStateOf(false) }
                val pm = ctx.packageManager
                val appName = remember(cfg.carplayPackage) { if (cfg.carplayPackage.isBlank()) "" else try { pm.getApplicationLabel(pm.getApplicationInfo(cfg.carplayPackage, 0)).toString() } catch (e: Exception) { cfg.carplayPackage } }
                Text(if (cfg.carplayPackage.isBlank()) "لم يتم اختيار تطبيق: الزر يرسل وجهة 1 إلى جوالك" else "الزر يفتح: $appName", color = p.textDim, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("اختيار التطبيق", Icons.Rounded.Apps, p.accent, onClick = { pick = true })
                    if (cfg.carplayPackage.isNotBlank()) Chip("إلغاء الاختيار", Icons.Rounded.Close, p.textDim, onClick = { vm.update { it.copy(carplayPackage = "") } })
                }
                if (pick) AppPickerDialog({ pkg -> vm.update { it.copy(carplayPackage = pkg) }; pick = false }) { pick = false }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("الواجهة")
                SwitchRow("الواجهة الجديدة V2", "شريط جانبي وشاشات الصلاة والقرآن وسيارتي. أطفئه لترجع للواجهة القديمة", cfg.uiV2) { v -> vm.update { it.copy(uiV2 = v) } }
                SwitchRow("خلفية الرئيسية حسب الوقت والجو", "صباح وظهر وغروب وليل، ومطر وضباب وغبار وعواصف", cfg.dynBg) { v -> vm.update { it.copy(dynBg = v) } }
                SectionTitle("لوحة السيارة")
                SwitchRow("إظهار اللوحة في الرئيسية", "تظهر تحت اسم السيارة", cfg.plateOn) { v -> vm.update { it.copy(plateOn = v) } }
                ChoiceRow("شكل اللوحة", PLATE_SHAPES.mapIndexed { i, n -> n to i.toString() }, cfg.plateShape.toString()) { v -> vm.update { it.copy(plateShape = v.toInt()) } }
                TextRow("الحروف (3 حروف عربية، والإنجليزي يتحول تلقائياً)", cfg.plateLetters, "مثال: حلى") { v -> vm.update { it.copy(plateLetters = plateCleanLetters(v)) } }
                TextRow("الأرقام (حتى 4)", cfg.plateDigits, "مثال: 3754") { v -> vm.update { it.copy(plateDigits = plateCleanDigits(v)) } }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PlateView(cfg.plateShape, cfg.plateLetters, cfg.plateDigits, 110.dp) }
                Text("الحروف المسموحة في اللوحات السعودية: ا ب ح د ر س ص ط ع ق ك ل م ن ه و ى", color = p.textDim, fontSize = 12.sp)
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("شعار السيارة والمساعد")
                var brandPick by remember { mutableStateOf(false) }
                var tryIt by remember { mutableStateOf(false) }
                val bName = com.sakina.car.data.Brands.find(cfg.brand)?.ar ?: if (cfg.brand == "custom") "صورتي الخاصة" else "لم يتم الاختيار"
                SwitchRow("شاشة الشعار عند التشغيل", "الشعار الحالي: $bName", cfg.splashOn) { v -> vm.update { it.copy(splashOn = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("اختيار الشركة", Icons.Rounded.DirectionsCar, p.accent, onClick = { brandPick = true })
                    if (cfg.brand.isNotBlank()) Chip("جرّب الشاشة", Icons.Rounded.PlayArrow, p.accent, onClick = { tryIt = true })
                }
                SwitchRow("المساعد الصوتي التلقائي", "قل «سكينة» أو «مرحبا سكينة» ثم سؤالك، بدون ضغط. يعمل والتطبيق مفتوح", cfg.voiceAlways) { v -> vm.update { it.copy(voiceAlways = v) } }
                if (brandPick) BrandPickerDialog(cfg.brand, { b -> vm.update { it.copy(brand = b) } }, { brandPick = false; tryIt = true }) { brandPick = false }
                if (tryIt) androidx.compose.ui.window.Dialog(
                    onDismissRequest = { tryIt = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) { BrandSplash(cfg.brand) { tryIt = false } }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("ساهر")
                SwitchRow("تنبيه الاقتراب من الكاميرا", "تنبيه وصوت قبل الكاميرا بالمسافة المحددة", cfg.saherOn) { v -> vm.update { it.copy(saherOn = v) } }
                SwitchRow("صوت تحذير ساهر", "يشغّل الصوت مع التنبيه (يقدر يُقفل من شاشة ساهر)", cfg.saherSound) { v -> vm.update { it.copy(saherSound = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("تجربة الصوت", Icons.Rounded.NotificationsActive, p.accent, onClick = { com.sakina.car.Sounds.saher(ctx) })
                }
                ChoiceRow("مسافة التنبيه", listOf("300 م" to "300", "500 م" to "500", "800 م" to "800", "1000 م" to "1000"), cfg.saherDist.toString()) { v -> vm.update { it.copy(saherDist = v.toInt()) } }
                TextRow("رابط مصدر بيانات موثوق (اختياري)", cfg.saherUrl, "ملف JSON أو CSV فيه خط العرض والطول") { v -> vm.update { it.copy(saherUrl = v.trim()) } }
                SwitchRow("تنبيه الطقس", "أمطار، ضباب أو غبار، رياح قوية في موقعك أو عند وجهتك", cfg.weatherOn) { v -> vm.update { it.copy(weatherOn = v) } }
                Text("البيانات الافتراضية من OpenStreetMap. إذا عندك مصدر موثوق ضع رابطه هنا ويُدمج معها عند التحديث.", color = p.textDim, fontSize = 12.sp)
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("مواقيت الصلاة")
                var open by remember { mutableStateOf(false) }
                Chip("المدينة: ${Cities.byId(cfg.cityId).nameAr} — ${Cities.byId(cfg.cityId).country}", Icons.Rounded.Mosque, p.accent, onClick = { open = !open })
                if (open) {
                    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Cities.all.chunked(5).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { c ->
                                    val sel = c.id == cfg.cityId
                                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) p.accent else p.panelAlt).clickable { vm.update { it.copy(cityId = c.id) }; open = false }.padding(10.dp)) {
                                        Text(c.nameAr, color = if (sel) Color.White else p.text, fontSize = 13.sp)
                                    }
                                }
                                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ 360 camera

/**
 * 360° camera button. The picture itself comes from the car's camera system, which an Android tablet can't see directly:
 * set the viewer app (USB/AVM camera app) in Settings, pick a view here, and the app is launched with that view as an extra.
 */
@Composable
fun CameraScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    var view by remember { mutableStateOf("front") }
    val views = listOf("front" to "أمامية", "rear" to "خلفية", "side" to "جانبية", "all" to "الكل 360°")

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("كاميرا 360", back)
        Panel(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Videocam, null, tint = p.accent, modifier = Modifier.size(72.dp))
                Text("العرض: ${views.first { it.first == view }.second}", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(if (cfg.cameraPackage.isBlank()) "حدد تطبيق الكاميرا من الإعدادات" else "التطبيق: ${cfg.cameraPackage}", color = p.textDim, fontSize = 14.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            views.forEach { (k, n) ->
                val sel = k == view
                Box(Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(20.dp)).background(if (sel) p.accent else p.panel).border(1.dp, if (sel) p.accent else p.border, RoundedCornerShape(20.dp))
                    .clickable { view = k }, contentAlignment = Alignment.Center) {
                    Text(n, color = if (sel) Color.White else p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(20.dp)).background(p.good).clickable {
            val ok = cfg.cameraPackage.isNotBlank() && ctx.packageManager.getLaunchIntentForPackage(cfg.cameraPackage)?.let { i ->
                i.putExtra("camera_view", view); i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); true
            } == true
            if (!ok) Toast.makeText(ctx, "حدد تطبيق الكاميرا من الإعدادات", Toast.LENGTH_SHORT).show()
        }, contentAlignment = Alignment.Center) {
            Text("تشغيل الكاميرا", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ------------------------------------------------------------ more: prayer times + reminders

@Composable
fun MoreScreen(vm: SakinaViewModel, back: () -> Unit, go: (Screen) -> Unit = {}) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    val now by vm.now.collectAsState()
    val city = Cities.byId(cfg.cityId)
    val times = remember(cfg.cityId, now.toLocalDate()) { PrayerCalc.times(now.toLocalDate(), city, PrayerCalc.isRamadan(now.toLocalDate())) }
    val next = remember(now.minute, cfg.cityId) { vm.nextPrayer(cfg.cityId) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Reminder?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("المزيد", back)

        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Videocam, null, tint = p.accent)
                Text("كاميرا 360", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip("فتح", Icons.Rounded.OpenInNew, p.accent, onClick = { go(Screen.CAMERA) })
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.NightsStay, null, tint = p.accent)
                Column(Modifier.weight(1f)) {
                    Text("السفر الطويل", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("12 خلفية هادئة لسفر الليل، ومعلومات مهمة بس", color = p.textDim, fontSize = 13.sp)
                }
                Chip("فتح", Icons.Rounded.OpenInNew, p.accent, onClick = { go(Screen.LONGTRIP) })
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Radio, null, tint = p.accent)
                Text("الراديو", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip("فتح", Icons.Rounded.OpenInNew, p.accent, onClick = { go(Screen.RADIO) })
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mosque, null, tint = p.accent)
                    Spacer(Modifier.width(10.dp))
                    Text("مواقيت الصلاة — ${city.nameAr}", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(PrayerCalc.hijri(now.toLocalDate()), color = p.textDim, fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Prayer.values().forEach { pr ->
                        val t = times.getValue(pr)
                        val isNext = pr == next.prayer
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (isNext) p.accent.copy(alpha = 0.18f) else p.panelAlt)
                            .border(1.dp, if (isNext) p.accent else p.border, RoundedCornerShape(18.dp)).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(pr.ar, color = if (isNext) p.accent else p.textDim, fontSize = 14.sp)
                            Text(PrayerCalc.formatTime(t), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Text(PrayerCalc.amPm(t), color = p.textDim, fontSize = 12.sp)
                        }
                    }
                }
                Text("الحساب بدون إنترنت — الطريقة: ${city.method.name.replace('_', ' ')}", color = p.textDim, fontSize = 12.sp)
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تذكيرات السيارة", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Chip("إضافة تذكير", Icons.Rounded.Add, p.accent, onClick = { adding = true })
                }
                Text("أضف أي تذكير (تغيير جنوط، صيانة، تأمين...) وعدّل اسمه وتاريخه أو احذفه في أي وقت. تنبيه قبل الموعد بـ 7 أيام.", color = p.textDim, fontSize = 13.sp)
                val today = LocalDate.now().toEpochDay()
                cfg.reminders.sortedBy { it.epochDay }.forEach { r ->
                    val left = r.epochDay - today
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panelAlt).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title, color = p.text, fontSize = 17.sp)
                            Text(LocalDate.ofEpochDay(r.epochDay).toString(), color = p.textDim, fontSize = 12.sp)
                        }
                        Text(if (left < 0) "منتهي" else "باقي $left يوم", color = if (left <= 7) p.bad else p.good, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(14.dp))
                        Icon(Icons.Rounded.Edit, "تعديل", tint = p.textDim, modifier = Modifier.clickable { editing = r })
                        Spacer(Modifier.width(14.dp))
                        Icon(Icons.Rounded.Delete, "حذف", tint = p.textDim, modifier = Modifier.clickable { vm.deleteReminder(r) })
                    }
                }
            }
        }
    }

    if (adding) ReminderDialog("", LocalDate.now().toEpochDay() + 30, { t, d -> vm.addReminder(t, d); adding = false }) { adding = false }
    editing?.let { r -> ReminderDialog(r.title, r.epochDay, { t, d -> vm.editReminder(r, t, d); editing = null }) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDialog(initTitle: String, initDay: Long, onSave: (String, Long) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    var title by remember { mutableStateOf(initTitle) }
    var day by remember { mutableStateOf(initDay) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text(if (initTitle.isEmpty()) "تذكير جديد" else "تعديل التذكير", color = p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextRow("اسم التذكير", title, "مثال: تغيير جنوط") { title = it }
                Chip(LocalDate.ofEpochDay(day).toString(), Icons.Rounded.Event, p.accent, bold = "التاريخ", onClick = { picking = true })
            }
        },
        confirmButton = { TextButton({ if (title.isNotBlank()) onSave(title.trim(), day) }) { Text("حفظ", color = p.accent) } },
        dismissButton = { TextButton(onDismiss) { Text("إلغاء", color = p.textDim) } }
    )
    if (picking) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton({ st.selectedDateMillis?.let { day = it / 86_400_000L }; picking = false }) { Text("تم") } },
            dismissButton = { TextButton({ picking = false }) { Text("إلغاء") } }
        ) { DatePicker(st) }
    }
}
