package com.sakina.car.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.*
import com.sakina.car.data.*
import java.time.LocalDateTime

enum class Screen { HOME, GAUGES, STATUS, SETTINGS, MORE, CAMERA, REMINDERS, MUSIC, SAHER, RADIO, MAP, PRAYER, QURAN, MYCAR, LONGTRIP }

val HOME_STYLES = listOf(
    "الأساسي" to "السيارة على اليمين والوجهات والموسيقى على اليسار",
    "واسع" to "السيارة كبيرة وعمود صغير",
    "معكوس" to "نفس الأساسي لكن الجوانب مقلوبة",
    "ثلاثي" to "الوجهات | السيارة | الصيانة والموسيقى",
    "مركّز" to "السيارة في الأعلى والبطاقات تحتها",
    "بسيط" to "السيارة والموسيقى فقط",
    "خريطتي" to "خريطة حقيقية في الخلفية مع أسماء المحلات وسرعة الشارع"
)

@Composable
fun HomeScreen(vm: SakinaViewModel, go: (Screen) -> Unit) {
    val p = LocalPalette.current
    val s by vm.state.collectAsState()
    val cfg by vm.settings.flow.collectAsState()
    val now by vm.now.collectAsState()
    val trips by vm.trips.collectAsState()
    var picker by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf(false) }
    val style = cfg.homeStyle.coerceIn(0, HOME_STYLES.lastIndex)

    if (style == 6) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TopBar(vm, s, cfg, now, { picker = true }, { voice = true }) { go(Screen.SETTINGS) }
            MapHome(vm, s, cfg, now, Modifier.weight(1f).fillMaxWidth())
            Dock(vm, go)
        }
    } else Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TopBar(vm, s, cfg, now, { picker = true }, { voice = true }) { go(Screen.SETTINGS) }
        when (style) {
            1 -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CarCard(vm, s, cfg, trips.a, Modifier.weight(2f).fillMaxHeight(), go)
                Column(Modifier.weight(0.8f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DestinationsCard(cfg, Modifier.weight(1f))
                    MusicBar(vm)
                }
            }
            2 -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DestinationsCard(cfg, Modifier.weight(1f))
                    MaintenanceCard(vm, trips)
                    MusicBar(vm)
                }
                CarCard(vm, s, cfg, trips.a, Modifier.weight(1.25f).fillMaxHeight(), go)
            }
            3 -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DestinationsCard(cfg, Modifier.weight(1f).fillMaxHeight())
                CarCard(vm, s, cfg, trips.a, Modifier.weight(1.5f).fillMaxHeight(), go)
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MaintenanceCard(vm, trips)
                    Spacer(Modifier.weight(1f))
                    MusicBar(vm)
                }
            }
            4 -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CarCard(vm, s, cfg, trips.a, Modifier.weight(1f).fillMaxWidth(), go)
                Row(Modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DestinationsCard(cfg, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        MaintenanceCard(vm, trips)
                        MusicBar(vm)
                    }
                }
            }
            5 -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CarCard(vm, s, cfg, trips.a, Modifier.weight(1f).fillMaxWidth(), go)
                MusicBar(vm)
            }
            else -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // right side (RTL start): the car
                CarCard(vm, s, cfg, trips.a, Modifier.weight(1.25f).fillMaxHeight(), go)
                // left side: destinations + music
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DestinationsCard(cfg, Modifier.weight(1f))
                    MaintenanceCard(vm, trips)
                    MusicBar(vm)
                }
            }
        }
        Dock(vm, go)
    }

    if (voice) VoiceDialog(vm, go) { voice = false }
    if (picker) HomeStylePicker(style, { i -> vm.update { c -> c.copy(homeStyle = i) }; picker = false }) { picker = false }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeStylePicker(selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("أنماط القائمة الرئيسية", color = p.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HOME_STYLES.forEachIndexed { i, (name, desc) ->
                    val sel = i == selected
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (sel) p.accent.copy(alpha = 0.18f) else p.panelAlt)
                        .border(1.dp, if (sel) p.accent else p.border, RoundedCornerShape(16.dp)).clickable { onPick(i) }.padding(14.dp)) {
                        Text("${i + 1}. $name", color = if (sel) p.accent else p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(desc, color = p.textDim, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onDismiss) { Text("إغلاق", color = p.accent) } }
    )
}

// ------------------------------------------------------------ top bar

@Composable
fun TopBar(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, now: LocalDateTime, onStyles: () -> Unit, onVoice: () -> Unit, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val next = remember(now.minute, cfg.cityId) { vm.nextPrayer(cfg.cityId) }
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip("أنماط", Icons.Rounded.Palette, p.accent, onClick = onStyles)
        // clock + dates (right side)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(horizontalAlignment = Alignment.End) {
                val date = "${PrayerCalc.weekdays[now.dayOfWeek]}، ${now.dayOfMonth} ${PrayerCalc.gregMonths[now.monthValue - 1]}"
                Text(date, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(PrayerCalc.hijri(now.toLocalDate()), color = p.textDim, fontSize = 12.sp)
            }
            val h12 = if (now.hour % 12 == 0) 12 else now.hour % 12
            Text("$h12:${"%02d".format(now.minute)}", color = p.text, fontSize = 50.sp, fontWeight = FontWeight.Light)
            Text(if (now.hour < 12) "ص" else "م", color = p.textDim, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Spacer(Modifier.width(8.dp))
        Chip(
            if (s.connected) "متصل بالسيارة" else "غير متصل",
            Icons.Rounded.Circle, if (s.connected) p.good else p.bad,
            onClick = {}
        )
        val left = next.minutesLeft
        Chip(
            "بعد ${left / 60}:${"%02d".format(left % 60)} س",
            Icons.Rounded.WbSunny, p.warn,
            bold = "${next.prayer.ar} ${PrayerCalc.formatTime(next.timeHours)}"
        )
        s.ambientC?.let { Chip("خارج السيارة", Icons.Rounded.Thermostat, p.warn, bold = "$it°") }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(50))
                .clickable { onVoice() }, contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Mic, null, tint = p.accent) }
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(50))
                .clickable { onSettings() }, contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Settings, null, tint = p.textDim) }
    }
}

// ------------------------------------------------------------ car card

@Composable
fun CarCard(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, trip: Double, modifier: Modifier, go: (Screen) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val beltPhase by vm.beltPhase.collectAsState()

    Panel(modifier, shape = RoundedCornerShape(28.dp)) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        // short, wide screens (12.3" cluster-style panels): drop the tiles so the car photo keeps its room
        val compact = maxHeight < 430.dp
        val tiny = maxHeight < 300.dp
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(p.bgGlow.copy(alpha = 0.55f), Color.Transparent))))
        Column(Modifier.fillMaxSize().padding(if (compact) 14.dp else 22.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
            // header: name + faults status
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cfg.carName, color = p.text, fontSize = if (compact) 24.sp else 32.sp, fontWeight = FontWeight.Bold)
                    if (cfg.plateOn && !tiny && (cfg.plateLetters.isNotBlank() || cfg.plateDigits.isNotBlank()))
                        PlateView(cfg.plateShape, cfg.plateLetters, cfg.plateDigits, if (compact) 34.dp else 46.dp, Modifier.padding(vertical = 4.dp))
                    Text(if (s.connected) "البيانات مباشرة من السيارة" else "بانتظار الاتصال بقطعة OBD", color = p.textDim, fontSize = 13.sp)
                }
                val bad = s.milOn || s.dtcs.isNotEmpty()
                // warning lights: engine -> engine logo, ABS -> ABS logo, airbag -> SRS ...
                if (s.dtcs.isNotEmpty()) { TelltaleRow(s.dtcs, 44.dp); Spacer(Modifier.width(12.dp)) }
                else if (s.milOn) { Telltale(FaultSystem.ENGINE, 44.dp); Spacer(Modifier.width(12.dp)) }
                Chip(
                    if (bad) "${s.dtcs.size} أعطال مسجّلة" else "لا توجد أعطال مسجّلة",
                    if (bad) Icons.Rounded.Warning else Icons.Rounded.CheckCircle, if (bad) p.warn else p.good,
                    onClick = { go(Screen.STATUS) }
                )
            }

            // car-system indicators (gear, cruise, lane, drive mode, hybrid)
            if (!tiny) Indicators(vm, s, cfg)

            // photo / seatbelts
            Box(Modifier.weight(1f).fillMaxWidth().heightIn(min = 90.dp), contentAlignment = Alignment.Center) {
                if (cfg.dynBg) {
                    val (hr, sk) = rememberSceneState(vm)
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) { DynamicScene(hr, sk, Modifier.fillMaxSize(), car = true) }
                    Text(skyName(hr, sk), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                } else Icon(Icons.Rounded.DirectionsCar, null, tint = p.accent, modifier = Modifier.size(72.dp))
                SpeedSign(s.speedKmh, if (cfg.speedLimit > 0) cfg.speedLimit else 120, Modifier.align(Alignment.TopEnd).padding(10.dp), if (compact) 76.dp else 100.dp)
                s.seats?.let { SeatRow(it, beltPhase, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) }
                s.hybrid?.let { HybridCard(it, Modifier.align(Alignment.TopStart).padding(10.dp)) }
            }

            // live tiles
            if (!compact) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("السرعة", "${s.speedKmh}", "كم/س", Icons.Rounded.Speed, s.speedKmh / 240f, p.accent, Modifier.weight(1f))
                StatTile("حرارة المحرك", s.coolantC?.toString() ?: "--", "°م", Icons.Rounded.Thermostat,
                    s.coolantC?.let { (it - 60) / 60f }, if ((s.coolantC ?: 0) >= cfg.maxCoolantC) p.bad else p.good, Modifier.weight(1f))
                StatTile("بطارية 12 فولت", s.batteryV?.let { "%.1f".format(it) } ?: "--", "v", Icons.Rounded.Bolt,
                    s.batteryV?.let { ((it - 11f) / 4f).toFloat() }, p.good, Modifier.weight(1f))
                StatTile("Trip A", "%.1f".format(trip), "كم", Icons.Rounded.Timeline, null, p.accent, Modifier.weight(1f))
            }
        }
      }
    }
}

@Composable
fun Indicators(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData) {
    val p = LocalPalette.current
    val mode by vm.mode.collectAsState()
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // cruise: badge + set speed + current speed
        s.cruise?.takeIf { it.active }?.let { c ->
            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(p.good.copy(alpha = 0.15f)).border(1.dp, p.good, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Speed, null, tint = p.good, modifier = Modifier.size(26.dp))
                Column {
                    Text(if (c.adaptive) "مثبّت سرعة ذكي" else "مثبّت السرعة", color = p.good, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        Text("${c.setSpeed ?: "--"}", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("مثبّتة · الآن ${s.speedKmh}", color = p.textDim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
        }
        // lane keeping
        s.lane?.let { l ->
            val col = if (l.warning) p.bad else if (l.enabled) p.good else p.textDim
            Chip(if (l.warning) "خروج عن المسار!" else if (l.enabled) "نظام المسار يعمل" else "نظام المسار متوقف",
                Icons.AutoMirrored.Rounded.AltRoute, col)
        }
        ModeSwitcher(mode) { vm.setMode(it) }
        s.hybrid?.let { Chip(if (it.evMode) "كهرباء فقط" else "هايبرد", Icons.Rounded.Eco, p.good) }
    }
}

@Composable
fun CarPhoto(uri: String, onPicked: (String) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onPicked(u.toString())
        }
    }
    val bmp by produceState<android.graphics.Bitmap?>(null, uri) {
        value = if (uri.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadCarBitmap(ctx, uri) }
    }
    val shape = RoundedCornerShape(20.dp)
    val shown = bmp
    if (shown != null) {
        Image(shown.asImageBitmap(), null, Modifier.fillMaxSize().clip(shape).clickable { picker.launch(arrayOf("image/*")) }, contentScale = ContentScale.Fit)
    } else {
        Box(Modifier.fillMaxSize().clip(shape).border(1.5.dp, p.border, shape).clickable { picker.launch(arrayOf("image/*")) }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.DirectionsCar, null, tint = p.accent, modifier = Modifier.size(52.dp))
                Text("ارفع صورة سيارتك", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("من الاستوديو، وتبقى في جهازك بس", color = p.textDim, fontSize = 13.sp)
            }
        }
    }
}


/** Decodes the picked photo at a screen-friendly size (max 1800 px side) and applies its EXIF rotation. Never throws. */
fun loadCarBitmap(ctx: android.content.Context, uri: String): android.graphics.Bitmap? = try {
    val u = Uri.parse(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    var bm = ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }
    val orient = try {
        ctx.contentResolver.openInputStream(u)?.use {
            android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
        } ?: android.media.ExifInterface.ORIENTATION_NORMAL
    } catch (_: Throwable) { android.media.ExifInterface.ORIENTATION_NORMAL }
    val deg = when (orient) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (bm != null && deg != 0f) {
        val m = android.graphics.Matrix().apply { postRotate(deg) }
        bm = android.graphics.Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, m, true)
    }
    bm
} catch (_: Throwable) { null }

/** One icon per seat. Unbuckled + moving => the icon blinks slowly, then fast. */
@Composable
fun SeatRow(seats: Map<Seat, SeatInfo>, phase: Int, modifier: Modifier) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(50)).background(p.panel.copy(alpha = 0.9f)).border(1.dp, p.border, RoundedCornerShape(50))
        .padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Seat.values().forEach { seat ->
            val info = seats[seat] ?: return@forEach
            if (!info.occupied) {
                Icon(Icons.Rounded.AirlineSeatReclineNormal, null, tint = p.border, modifier = Modifier.size(24.dp))
            } else {
                val warn = !info.belted
                Blinking(if (warn) phase else 0) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.AirlineSeatReclineNormal, null, tint = if (warn) p.bad else p.good, modifier = Modifier.size(24.dp))
                        Text(if (warn) "بلا حزام" else "الحزام", color = if (warn) p.bad else p.good, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun HybridCard(h: HybridInfo, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.panel.copy(alpha = 0.92f)).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("الهايبرد", color = p.good, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("بطارية الهايبرد ${h.socPct}٪", color = p.text, fontSize = 13.sp)
        Text(if (h.powerKw < 0) "شحن عكسي ${"%.0f".format(-h.powerKw)} كيلوواط" else "قدرة ${"%.0f".format(h.powerKw)} كيلوواط", color = p.textDim, fontSize = 12.sp)
        Text(if (h.engineRunning) "المحرك البنزين يعمل" else "المحرك البنزين متوقف", color = p.textDim, fontSize = 12.sp)
        h.hvVoltage?.let { Text("الجهد العالي ${"%.0f".format(it)} فولت", color = p.textDim, fontSize = 12.sp) }
        h.hvTempC?.let { Text("حرارة البطارية $it°م", color = p.textDim, fontSize = 12.sp) }
    }
}

// ------------------------------------------------------------ destinations

@Composable
fun DestinationsCard(cfg: SettingsData, modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    Panel(modifier, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("إلى أين؟", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("كل الوجهات", color = p.accent, fontSize = 13.sp, modifier = Modifier.clickable { Launcher.openMaps(ctx) })
            }
            // search box
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.panelAlt).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(p.accent).clickable { Launcher.searchMaps(ctx, q) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Search, null, tint = Color.White)
                }
                BasicTextField(
                    q, { q = it }, Modifier.weight(1f), singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 16.sp, textAlign = TextAlign.Start),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { Launcher.searchMaps(ctx, q) }),
                    decorationBox = { inner ->
                        if (q.isEmpty()) Text("ابحث في خرائط Google", color = p.textDim, fontSize = 16.sp)
                        inner()
                    }
                )
            }
            DestRow(cfg.homeLabel, cfg.homeAddr.ifBlank { "اضغط لإضافة العنوان من الإعدادات" }, Icons.Rounded.Home) { Launcher.navigate(ctx, cfg.homeAddr, cfg.navApp) }
            DestRow(cfg.workLabel, cfg.workAddr.ifBlank { "اضغط لإضافة العنوان من الإعدادات" }, Icons.Rounded.Business) { Launcher.navigate(ctx, cfg.workAddr, cfg.navApp) }
        }
    }
}

@Composable
fun DestRow(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(p.accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = p.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = p.textDim, fontSize = 12.sp, maxLines = 1)
        }
        Icon(Icons.Rounded.Navigation, null, tint = p.accent)
    }
}

// ------------------------------------------------------------ music

@Composable
fun MusicBar(vm: SakinaViewModel) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val track by vm.track.collectAsState()
    Panel(Modifier.fillMaxWidth().height(94.dp), shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFFE0245E)))).clickable { Launcher.music(ctx) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
            Column(Modifier.weight(1f)) {
                Text(track?.title?.ifBlank { null } ?: "الموسيقى", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(track?.artist?.ifBlank { null } ?: "عبر سماعات السيارة", color = p.textDim, fontSize = 12.sp, maxLines = 1)
            }
            // big, easy buttons for driving
            Icon(Icons.Rounded.SkipPrevious, null, tint = p.text, modifier = Modifier.size(34.dp).clickable { MediaControl.previous(ctx) })
            Box(Modifier.size(62.dp).clip(RoundedCornerShape(50)).background(Color.White).clickable { MediaControl.playPause(ctx) }, contentAlignment = Alignment.Center) {
                Icon(if (track?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(34.dp))
            }
            Icon(Icons.Rounded.SkipNext, null, tint = p.text, modifier = Modifier.size(34.dp).clickable { MediaControl.next(ctx) })
        }
    }
}

// ------------------------------------------------------------ dock

@Composable
fun Dock(vm: SakinaViewModel, go: (Screen) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    Panel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            DockItem("متوقفة؟", Icons.Rounded.LocalParking, Color(0xFFF5B83D), Color(0xFFE08A00)) {
                if (vm.tryUnlockSettings()) go(Screen.SETTINGS)
                else android.widget.Toast.makeText(ctx, "الإعدادات مقفلة أثناء القيادة", android.widget.Toast.LENGTH_SHORT).show()
            }
            DockItem("الخرائط", Icons.Rounded.Map, Color(0xFF4C8DFF), Color(0xFF2B63D9)) { Launcher.openMaps(ctx) }
            DockItem("Waze", Icons.Rounded.Navigation, Color(0xFF38C6F4), Color(0xFF1E9BD7)) { Launcher.openWaze(ctx) }
            DockItem("الموسيقى", Icons.Rounded.MusicNote, Color(0xFFFF4D6D), Color(0xFFE0245E)) { Launcher.music(ctx) }
            DockItem("الاتصال", Icons.Rounded.Call, Color(0xFF34C759), Color(0xFF1FA040)) { Launcher.dialer(ctx) }
            DockItem("المساعد", Icons.Rounded.AutoAwesome, Color(0xFF8B5CF6), Color(0xFF6D3BE0)) { Launcher.assistant(ctx) }
            DockItem("العداد", Icons.Rounded.Speed, Color(0xFFFF8A3D), Color(0xFFE5601A)) { go(Screen.GAUGES) }
            DockItem("ساهر", Icons.Rounded.CameraAlt, Color(0xFFFF8A3D), Color(0xFFE5601A)) { go(Screen.SAHER) }
            DockItem("حالة السيارة", Icons.Rounded.MonitorHeart, Color(0xFF2DD4A7), Color(0xFF1A9E7C)) { go(Screen.STATUS) }
            DockItem("كار بلاي", Icons.Rounded.PhoneAndroid, Color(0xFF4B5563), Color(0xFF2B3340)) {
                if (cfg.carplayPackage.isNotBlank()) {
                    if (!Launcher.openPackage(ctx, cfg.carplayPackage)) android.widget.Toast.makeText(ctx, "التطبيق المحدد غير مثبت", android.widget.Toast.LENGTH_SHORT).show()
                } else Launcher.shareDestination(ctx, cfg.homeLabel, cfg.homeAddr)
            }
            DockItem("المزيد", Icons.Rounded.Apps, Color(0xFF5B6475), Color(0xFF3A4152)) { go(Screen.MORE) }
        }
    }
}

// ------------------------------------------------------------ Eco / Normal / Sport

@Composable
fun ModeSwitcher(mode: DriveMode, onPick: (DriveMode) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.clip(RoundedCornerShape(50)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(50)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(DriveMode.ECO to Icons.Rounded.Eco, DriveMode.NORMAL to Icons.Rounded.Speed, DriveMode.SPORT to Icons.Rounded.Bolt).forEach { (m, icon) ->
            val sel = m == mode
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.accent else Color.Transparent).clickable { onPick(m) }.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, null, tint = if (sel) Color.White else p.textDim, modifier = Modifier.size(18.dp))
                Text(m.label.lowercase().replaceFirstChar { it.uppercase() }, color = if (sel) Color.White else p.textDim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ------------------------------------------------------------ Trip A/B + oil change

@Composable
fun MaintenanceCard(vm: SakinaViewModel, trips: SakinaViewModel.Trips) {
    val p = LocalPalette.current
    val cfg by vm.settings.flow.collectAsState()
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf('A' to trips.a, 'B' to trips.b).forEach { (k, v) ->
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(p.panelAlt).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Trip $k", color = p.textDim, fontSize = 12.sp)
                        Text("%.1f".format(v), color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("كم", color = p.textDim, fontSize = 11.sp)
                        Chip("صفّر", null, p.accent, onClick = { vm.resetTrip(k) })
                    }
                }
            }
            MaintRow("زيت المحرك", Icons.Rounded.Opacity, vm.oilLeftKm(), cfg.oilInterval, { vm.oilChanged() }) { n -> vm.update { it.copy(oilInterval = n) } }
            MaintRow("زيت القير", Icons.Rounded.Settings, vm.gearOilLeftKm(), cfg.gearOilInterval, { vm.gearOilChanged() }) { n -> vm.update { it.copy(gearOilInterval = n) } }
        }
    }
}

@Composable
private fun MaintRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, leftKm: Double, interval: Int, onDone: () -> Unit, onInterval: (Int) -> Unit) {
    val p = LocalPalette.current
    var editing by remember { mutableStateOf(false) }
    var text by remember(interval) { mutableStateOf(interval.toString()) }
    val frac = (leftKm / interval).toFloat().coerceIn(0f, 1f)
    val col = if (leftKm <= 0) p.bad else if (leftKm <= minOf(500.0, interval * 0.1)) p.warn else p.good
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = p.accent, modifier = Modifier.size(18.dp))
            Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(if (leftKm <= 0) "حان موعد الغيار!" else "باقي %,d كم من %,d".format(leftKm.toInt(), interval), color = if (leftKm <= 0) p.bad else p.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Chip("تم التغيير", null, p.good, onClick = onDone)
            Chip("تعديل", null, p.textDim, onClick = { editing = !editing })
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(p.border)) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(CircleShape).background(col))
        }
        if (editing) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("التغيير كل", color = p.textDim, fontSize = 12.sp)
            BasicTextField(
                text, { text = it.filter(Char::isDigit).take(6) }, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
                cursorBrush = SolidColor(p.accent),
                modifier = Modifier.width(100.dp).clip(RoundedCornerShape(10.dp)).background(p.panelAlt).padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Text("كم", color = p.textDim, fontSize = 12.sp)
            Chip("حفظ", null, p.accent, onClick = { text.toIntOrNull()?.takeIf { it >= 100 }?.let { onInterval(it); editing = false } })
        }
    }
}
