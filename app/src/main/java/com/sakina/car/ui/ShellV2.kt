package com.sakina.car.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.Launcher
import com.sakina.car.R
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.PrayerCalc
import java.time.LocalDateTime

private class RailItem(val label: String, val icon: ImageVector, val target: Screen)

private val RAIL = listOf(
    RailItem("الرئيسية", Icons.Rounded.Home, Screen.HOME),
    RailItem("الخريطة", Icons.Rounded.Map, Screen.MAP),
    RailItem("الصلاة", Icons.Rounded.Mosque, Screen.PRAYER),
    RailItem("القرآن", Icons.Rounded.MenuBook, Screen.QURAN),
    RailItem("سيارتي", Icons.Rounded.DirectionsCar, Screen.MYCAR),
    RailItem("الفحص", Icons.Rounded.MonitorHeart, Screen.STATUS),
    RailItem("السواقة", Icons.Rounded.Speed, Screen.GAUGES),
    RailItem("ساهر", Icons.Rounded.CameraAlt, Screen.SAHER),
    RailItem("الموسيقى", Icons.Rounded.MusicNote, Screen.MUSIC),
    RailItem("الراديو", Icons.Rounded.Radio, Screen.RADIO),
    RailItem("السفر", Icons.Rounded.NightsStay, Screen.LONGTRIP),
    RailItem("الكاميرا", Icons.Rounded.Videocam, Screen.CAMERA),
    RailItem("المزيد", Icons.Rounded.Apps, Screen.MORE)
)

/** Version 2 frame: icon rail on the right, slim status bar on top, the current screen in the middle. */
@Composable
fun ShellV2(vm: SakinaViewModel, screen: Screen, go: (Screen) -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s by vm.state.collectAsState()
    val cfg by vm.settings.flow.collectAsState()
    val now by vm.now.collectAsState()
    val loc by vm.saher.loc.collectAsState()
    var voice by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize()) {
        // ---- rail (right side in RTL)
        Column(
            Modifier.fillMaxHeight().width(96.dp).padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).clickable { go(Screen.HOME) })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RAIL.forEach { it0 ->
                    val sel = screen == it0.target || (it0.target == Screen.MORE && screen == Screen.REMINDERS)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (sel) p.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { go(it0.target) }.padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(it0.icon, null, tint = if (sel) p.accent else p.textDim, modifier = Modifier.size(28.dp))
                        Text(it0.label, color = if (sel) p.accent else p.textDim, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxHeight()) {
            // ---- top bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (now.hour < 12) "صباح الخير" else "مساء الخير", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(cfg.carName, color = p.textDim, fontSize = 13.sp)
                }
                val h12 = if (now.hour % 12 == 0) 12 else now.hour % 12
                Pill("$h12:${"%02d".format(now.minute)}", null)
                Pill(if (s.connected) "متصل" else "غير متصل", if (s.connected) p.good else p.bad)
                s.coolantC?.let { Pill("$it°", p.good) }
                Pill("GPS", if (loc != null) p.good else p.textDim)
                Box(Modifier.size(40.dp).clip(CircleShape).background(p.panel).border(1.dp, p.border, CircleShape).clickable { voice = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, null, tint = p.accent, modifier = Modifier.size(22.dp))
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(p.panel).border(1.dp, p.border, CircleShape).clickable {
                    if (vm.tryUnlockSettings()) go(Screen.SETTINGS) else Toast.makeText(ctx, "الإعدادات مقفلة أثناء القيادة", Toast.LENGTH_SHORT).show()
                }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Settings, null, tint = p.textDim, modifier = Modifier.size(22.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
    if (voice) VoiceDialog(vm, go) { voice = false }
}

@Composable
private fun Pill(text: String, dot: Color?) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
    }
}

// ------------------------------------------------------------------ home

@Composable
fun HomeV2(vm: SakinaViewModel, go: (Screen) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s by vm.state.collectAsState()
    val cfg by vm.settings.flow.collectAsState()
    val now by vm.now.collectAsState()
    val trips by vm.trips.collectAsState()

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // speed
            Panel(Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("السرعة", color = p.textDim, fontSize = 14.sp, modifier = Modifier.align(Alignment.Start))
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val frac = (s.speedKmh / 240f).coerceIn(0f, 1f)
                        val accent = p.accent; val dim = p.border
                        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                            val d = minOf(size.width, size.height); val st = d * 0.05f
                            val tl = Offset((size.width - d) / 2 + st, (size.height - d) / 2 + st); val sz = Size(d - 2 * st, d - 2 * st)
                            drawArc(dim, 135f, 270f, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
                            drawArc(accent, 135f, 270f * frac, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.speedKmh}", color = p.text, fontSize = 72.sp, fontWeight = FontWeight.Light)
                            Text("كم/س", color = p.textDim, fontSize = 15.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStat("في المشوار", "%.1f كم".format(trips.a), Modifier.weight(1f))
                        MiniStat("الحرارة", s.coolantC?.let { "$it°" } ?: "—", Modifier.weight(1f))
                        MiniStat("الوقود", s.fuelPct?.let { "$it%" } ?: "—", Modifier.weight(1f))
                    }
                }
            }
            // car
            CarCard(vm, s, cfg, trips.a, Modifier.weight(1.25f).fillMaxHeight(), go)
            // side cards
            Column(Modifier.weight(0.9f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val next = remember(now.minute, cfg.cityId) { vm.nextPrayer(cfg.cityId) }
                Panel(Modifier.weight(1f).fillMaxWidth(), onClick = { go(Screen.PRAYER) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text("الصلاة الجاية", color = p.textDim, fontSize = 13.sp)
                        Text(next.prayer.ar, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("${PrayerCalc.formatTime(next.timeHours)} ${PrayerCalc.amPm(next.timeHours)}", color = p.accent, fontSize = 16.sp)
                        Text("بعد ${next.minutesLeft / 60} س ${next.minutesLeft % 60} د", color = p.textDim, fontSize = 13.sp)
                    }
                }
                Panel(Modifier.weight(1f).fillMaxWidth(), onClick = { go(Screen.QURAN) }) {
                    Row(Modifier.padding(14.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(p.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MenuBook, null, tint = p.accent, modifier = Modifier.size(30.dp))
                        }
                        Column { Text("القرآن الكريم", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text("اختر القارئ والسورة", color = p.textDim, fontSize = 13.sp) }
                    }
                }
                Panel(Modifier.weight(1f).fillMaxWidth(), onClick = { go(Screen.MYCAR) }) {
                    Row(Modifier.padding(14.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(p.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.LocalParking, null, tint = p.accent, modifier = Modifier.size(30.dp))
                        }
                        Column {
                            Text("موقف السيارة", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(if (cfg.parkSpot.isBlank()) "ما حفظت موقف بعد" else "محفوظ، اضغط للاتجاه", color = p.textDim, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        // app strip
        Panel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                AppTile("الخرائط", Icons.Rounded.Map, Color(0xFF4C8DFF)) { go(Screen.MAP) }
                AppTile("Waze", Icons.Rounded.Navigation, Color(0xFF38C6F4)) { Launcher.openWaze(ctx) }
                AppTile("واتساب", Icons.Rounded.Chat, Color(0xFF34C759)) { if (!Launcher.openPackage(ctx, "com.whatsapp")) Toast.makeText(ctx, "واتساب غير مثبت", Toast.LENGTH_SHORT).show() }
                AppTile("الهاتف", Icons.Rounded.Call, Color(0xFF2DD4A7)) { Launcher.dialer(ctx) }
                AppTile("يوتيوب", Icons.Rounded.PlayCircle, Color(0xFFFF4D6D)) { go(Screen.MUSIC) }
                AppTile("كروم", Icons.Rounded.Public, Color(0xFFF5B83D)) { if (!Launcher.openPackage(ctx, "com.android.chrome")) Toast.makeText(ctx, "كروم غير مثبت", Toast.LENGTH_SHORT).show() }
                AppTile("كار بلاي", Icons.Rounded.PhoneAndroid, Color(0xFF8B5CF6)) {
                    if (cfg.carplayPackage.isNotBlank()) { if (!Launcher.openPackage(ctx, cfg.carplayPackage)) Toast.makeText(ctx, "التطبيق المحدد غير مثبت", Toast.LENGTH_SHORT).show() }
                    else Launcher.shareDestination(ctx, cfg.homeLabel, cfg.homeAddr)
                }
                AppTile("الكل", Icons.Rounded.Apps, Color(0xFF5B6475)) { go(Screen.MORE) }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.panelAlt).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(label, color = p.textDim, fontSize = 11.sp)
    }
}

@Composable
private fun AppTile(label: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(28.dp))
        }
        Text(label, color = p.textDim, fontSize = 12.sp)
    }
}
