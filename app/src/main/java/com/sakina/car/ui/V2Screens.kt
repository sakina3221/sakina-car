package com.sakina.car.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.Cities
import com.sakina.car.data.Prayer
import com.sakina.car.data.PrayerCalc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.*

// ------------------------------------------------------------ geo helpers

private const val KAABA_LAT = 21.4225
private const val KAABA_LNG = 39.8262

internal fun bearingTo(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val f1 = Math.toRadians(lat1); val f2 = Math.toRadians(lat2); val dl = Math.toRadians(lng2 - lng1)
    val y = sin(dl) * cos(f2); val x = cos(f1) * sin(f2) - sin(f1) * cos(f2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360) % 360
}

internal fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371000.0; val f1 = Math.toRadians(lat1); val f2 = Math.toRadians(lat2)
    val a = sin((f2 - f1) / 2).pow(2) + cos(f1) * cos(f2) * sin(Math.toRadians(lng2 - lng1) / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}

private fun dirWord(deg: Double): String {
    val names = listOf("شمال", "شمال شرق", "شرق", "جنوب شرق", "جنوب", "جنوب غرب", "غرب", "شمال غرب")
    return names[((deg + 22.5) / 45).toInt() % 8]
}

/** Compass heading in degrees: GPS course while moving, otherwise the phone's rotation sensor. */
@Composable
private fun rememberHeading(vm: SakinaViewModel): Float {
    val ctx = LocalContext.current
    var sensor by remember { mutableStateOf(0f) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); val o = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(r, e.values)
                SensorManager.getOrientation(r, o)
                sensor = ((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (rv != null) sm.registerListener(l, rv, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    val loc by vm.saher.loc.collectAsState()
    val b = loc?.bearing
    return if (loc != null && b != null && (loc?.speedMs ?: 0f) > 2.5f) b else sensor
}

@Composable
private fun CompassArrow(rotation: Float, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(p.border, radius = size.minDimension / 2 - 6f, style = Stroke(10f))
        }
        Text("ش", color = Color(0xFFE5484D), fontSize = 22.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).rotate(0f))
        Icon(Icons.Rounded.Navigation, null, tint = color, modifier = Modifier.fillMaxSize(0.45f).rotate(rotation))
    }
}

// ------------------------------------------------------------ prayer + qibla

@Composable
fun PrayerScreenV2(vm: SakinaViewModel) {
    val p = LocalPalette.current
    val cfg by vm.settings.flow.collectAsState()
    val now by vm.now.collectAsState()
    val loc by vm.saher.loc.collectAsState()
    val city = Cities.byId(cfg.cityId)
    val times = remember(cfg.cityId, now.toLocalDate()) { PrayerCalc.times(now.toLocalDate(), city, PrayerCalc.isRamadan(now.toLocalDate())) }
    val next = remember(now.minute, cfg.cityId) { vm.nextPrayer(cfg.cityId) }
    val heading = rememberHeading(vm)
    val lat = loc?.lat ?: city.lat; val lng = loc?.lon ?: city.lng
    val qibla = bearingTo(lat, lng, KAABA_LAT, KAABA_LNG)
    val rel = ((qibla - heading + 360) % 360).toFloat()

    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(Modifier.weight(1.3f).fillMaxHeight()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("مواقيت اليوم · ${PrayerCalc.hijri(now.toLocalDate())} · ${city.nameAr}", color = p.textDim, fontSize = 14.sp)
                Prayer.values().forEach { pr ->
                    val t = times.getValue(pr); val isNext = pr == next.prayer
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (isNext) p.accent.copy(alpha = 0.16f) else p.panelAlt)
                            .border(1.dp, if (isNext) p.accent else Color.Transparent, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pr.ar, color = if (isNext) p.accent else p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (isNext) Text("بعد ${next.minutesLeft / 60} س ${next.minutesLeft % 60} د", color = p.textDim, fontSize = 13.sp, modifier = Modifier.padding(end = 14.dp))
                        Text("${PrayerCalc.formatTime(t)} ${PrayerCalc.amPm(t)}", color = if (isNext) p.accent else p.text, fontSize = 22.sp)
                    }
                }
                Text("الحساب بدون إنترنت حسب موقعك", color = p.textDim, fontSize = 12.sp)
            }
        }
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("اتجاه القبلة", color = p.textDim, fontSize = 14.sp, modifier = Modifier.align(Alignment.Start))
                CompassArrow(rel, p.accent, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
                Text("${qibla.roundToInt()}° ${dirWord(qibla)}", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("السهم يدلّك على القبلة حسب اتجاه التابلت", color = p.textDim, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

// ------------------------------------------------------------ my car: parking + maintenance

@Composable
fun MyCarScreen(vm: SakinaViewModel, go: (Screen) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by vm.settings.flow.collectAsState()
    val loc by vm.saher.loc.collectAsState()
    val heading = rememberHeading(vm)
    val spot = remember(cfg.parkSpot) { cfg.parkSpot.split(",").takeIf { it.size >= 3 }?.let { Triple(it[0].toDoubleOrNull(), it[1].toDoubleOrNull(), it[2].toLongOrNull()) } }
    val hasSpot = spot?.first != null && spot.second != null

    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(Modifier.weight(1.2f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("مكان الموقف", color = p.textDim, fontSize = 14.sp)
                if (hasSpot) {
                    val la = spot!!.first!!; val ln = spot.second!!
                    val cur = loc
                    if (cur != null) {
                        val d = distanceM(cur.lat, cur.lon, la, ln); val b = bearingTo(cur.lat, cur.lon, la, ln)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            CompassArrow(((b - heading + 360) % 360).toFloat(), p.accent, Modifier.size(130.dp))
                            Column {
                                Text(if (d >= 1000) "%.1f كم".format(d / 1000) else "${d.roundToInt()} متر", color = p.text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                                Text("السيارة باتجاه ${dirWord(b)}", color = p.textDim, fontSize = 14.sp)
                            }
                        }
                    } else Text("بانتظار إشارة GPS…", color = p.textDim, fontSize = 16.sp)
                    spot.third?.let { Text("حُفظ: " + java.text.SimpleDateFormat("EEEE h:mm a", java.util.Locale("ar")).format(java.util.Date(it)), color = p.textDim, fontSize = 13.sp) }
                } else Text("ما حفظت مكان موقف. اضغط «احفظ مكاني» وانت واقف عند السيارة.", color = p.text, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("احفظ مكاني", Icons.Rounded.LocalParking, p.accent, onClick = {
                        val c = loc
                        if (c == null) Toast.makeText(ctx, "ما وصلتني إشارة GPS بعد", Toast.LENGTH_SHORT).show()
                        else vm.update { it.copy(parkSpot = "${c.lat},${c.lon},${System.currentTimeMillis()}") }
                    })
                    if (hasSpot) {
                        Chip("افتح في الخرائط", Icons.Rounded.Map, p.accent, onClick = {
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${spot!!.first},${spot.second}?q=${spot.first},${spot.second}(موقف السيارة)")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            catch (_: Throwable) { Toast.makeText(ctx, "ما لقيت تطبيق خرائط", Toast.LENGTH_SHORT).show() }
                        })
                        Chip("امسح", Icons.Rounded.Close, p.textDim, onClick = { vm.update { it.copy(parkSpot = "") } })
                    }
                }
            }
        }
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("مواعيد الصيانة", color = p.textDim, fontSize = 14.sp)
                Text("الزيت والتأمين والاستمارة: بالتاريخ أو بالكيلوات، والتطبيق يذكّرك.", color = p.text, fontSize = 16.sp)
                Chip("فتح المواعيد", Icons.Rounded.Build, p.accent, onClick = { go(Screen.REMINDERS) })
                Spacer(Modifier.weight(1f))
                Text("لوحتي وتفاصيل السيارة من الإعدادات.", color = p.textDim, fontSize = 12.sp)
            }
        }
    }
}

// ------------------------------------------------------------ Quran

private val SURAHS = ("الفاتحة,البقرة,آل عمران,النساء,المائدة,الأنعام,الأعراف,الأنفال,التوبة,يونس,هود,يوسف,الرعد,إبراهيم,الحجر,النحل,الإسراء,الكهف,مريم,طه," +
    "الأنبياء,الحج,المؤمنون,النور,الفرقان,الشعراء,النمل,القصص,العنكبوت,الروم,لقمان,السجدة,الأحزاب,سبأ,فاطر,يس,الصافات,ص,الزمر,غافر," +
    "فصلت,الشورى,الزخرف,الدخان,الجاثية,الأحقاف,محمد,الفتح,الحجرات,ق,الذاريات,الطور,النجم,القمر,الرحمن,الواقعة,الحديد,المجادلة,الحشر,الممتحنة," +
    "الصف,الجمعة,المنافقون,التغابن,الطلاق,التحريم,الملك,القلم,الحاقة,المعارج,نوح,الجن,المزمل,المدثر,القيامة,الإنسان,المرسلات,النبأ,النازعات,عبس," +
    "التكوير,الانفطار,المطففين,الانشقاق,البروج,الطارق,الأعلى,الغاشية,الفجر,البلد,الشمس,الليل,الضحى,الشرح,التين,العلق,القدر,البينة,الزلزلة,العاديات," +
    "القارعة,التكاثر,العصر,الهمزة,الفيل,قريش,الماعون,الكوثر,الكافرون,النصر,المسد,الإخلاص,الفلق,الناس").split(",")

private class Reciter(val name: String, val server: String, val surahs: List<Int>, val riwaya: String)

private object QuranPlayer {
    var mp: MediaPlayer? = null
    var current by mutableStateOf("")
    var playing by mutableStateOf(false)
    var reciter: Reciter? = null
    var surah by mutableStateOf(0)
    var onEnd: (() -> Unit)? = null

    fun play(r: Reciter, surahNo: Int, ctx: Context) {
        reciter = r; surah = surahNo
        current = "${r.name} · سورة ${SURAHS.getOrElse(surahNo - 1) { "" }}"
        stop(false)
        try {
            val m = MediaPlayer()
            m.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
            m.setDataSource(r.server.trimEnd('/') + "/" + "%03d".format(surahNo) + ".mp3")
            m.setOnPreparedListener { it.start(); playing = true }
            m.setOnCompletionListener { playing = false; next(ctx) }
            m.setOnErrorListener { _, _, _ -> playing = false; Toast.makeText(ctx, "تعذر تشغيل السورة، تأكد من الإنترنت", Toast.LENGTH_SHORT).show(); true }
            m.prepareAsync(); mp = m
        } catch (_: Throwable) { playing = false }
    }
    fun toggle() { val m = mp ?: return; try { if (m.isPlaying) { m.pause(); playing = false } else { m.start(); playing = true } } catch (_: Throwable) {} }
    fun next(ctx: Context) { val r = reciter ?: return; val i = r.surahs.indexOf(surah); if (i >= 0 && i + 1 < r.surahs.size) play(r, r.surahs[i + 1], ctx) }
    fun prev(ctx: Context) { val r = reciter ?: return; val i = r.surahs.indexOf(surah); if (i > 0) play(r, r.surahs[i - 1], ctx) }
    fun stop(clear: Boolean = true) { try { mp?.release() } catch (_: Throwable) {}; mp = null; if (clear) { playing = false } }
}

private fun loadReciters(ctx: Context): List<Reciter> {
    val f = File(ctx.filesDir, "quran_reciters.json")
    var txt: String? = null
    try {
        val c = URL("https://www.mp3quran.net/api/v3/reciters?language=ar").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000
        if (c.responseCode == 200) { txt = c.inputStream.bufferedReader().readText(); f.writeText(txt) }
    } catch (_: Throwable) {}
    if (txt == null && f.exists()) txt = f.readText()
    val out = ArrayList<Reciter>()
    try {
        val arr = JSONObject(txt ?: return out).getJSONArray("reciters")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i); val ms = o.optJSONArray("moshaf") ?: continue
            for (j in 0 until ms.length()) {
                val m = ms.getJSONObject(j)
                val list = m.optString("surah_list").split(",").mapNotNull { it.trim().toIntOrNull() }
                val server = m.optString("server")
                if (server.isBlank() || list.isEmpty()) continue
                out.add(Reciter(o.optString("name"), server, list, m.optString("name")))
            }
        }
    } catch (_: Throwable) {}
    return out
}

@Composable
fun QuranScreen(vm: SakinaViewModel) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Reciter>?>(null) }
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<Reciter?>(QuranPlayer.reciter) }
    LaunchedEffect(Unit) { list = withContext(Dispatchers.IO) { loadReciters(ctx) } }

    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // right: player + surahs
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (QuranPlayer.current.isBlank()) "القرآن الكريم · اختر القارئ والسورة" else QuranPlayer.current, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ctl(Icons.Rounded.SkipNext) { QuranPlayer.next(ctx) }
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(32.dp)).background(p.accent).clickable { QuranPlayer.toggle() }, contentAlignment = Alignment.Center) {
                        Icon(if (QuranPlayer.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    Ctl(Icons.Rounded.SkipPrevious) { QuranPlayer.prev(ctx) }
                }
                val r = sel
                if (r == null) Text("اختر قارئ من القائمة", color = p.textDim, fontSize = 15.sp)
                else {
                    Text("${r.name} · ${r.riwaya}", color = p.textDim, fontSize = 13.sp)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(r.surahs) { n ->
                            val on = QuranPlayer.reciter === r && QuranPlayer.surah == n
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) p.accent.copy(alpha = 0.16f) else p.panelAlt)
                                    .clickable { QuranPlayer.play(r, n, ctx) }.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$n", color = p.textDim, fontSize = 13.sp, modifier = Modifier.width(36.dp))
                                Text("سورة " + SURAHS.getOrElse(n - 1) { "" }, color = if (on) p.accent else p.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
                                if (on && QuranPlayer.playing) Icon(Icons.Rounded.GraphicEq, null, tint = p.accent)
                            }
                        }
                    }
                }
            }
        }
        // left: reciters
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panelAlt).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    BasicTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent),
                        decorationBox = { inner -> if (q.isEmpty()) Text("ابحث عن قارئ…", color = p.textDim, fontSize = 16.sp); inner() })
                }
                val l = list
                if (l == null) Text("جاري تحميل القرّاء…", color = p.textDim)
                else if (l.isEmpty()) Text("ما قدرت أحمّل قائمة القرّاء. تحتاج إنترنت أول مرة.", color = p.textDim)
                else {
                    val nq = norm(q)
                    val shown = remember(l, q) { if (nq.isBlank()) l else l.filter { norm(it.name).contains(nq) } }
                    Text("${shown.size} قارئ", color = p.textDim, fontSize = 12.sp)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(shown) { r ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (sel === r) p.accent.copy(alpha = 0.16f) else p.panelAlt)
                                    .clickable { sel = r }.padding(horizontal = 14.dp, vertical = 11.dp)
                            ) {
                                Text(r.name, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                Text(r.riwaya, color = p.textDim, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ctl(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(p.panelAlt).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = p.text)
    }
}
