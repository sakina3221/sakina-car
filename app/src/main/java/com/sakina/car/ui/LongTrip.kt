package com.sakina.car.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.PrayerCalc
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private val TRIP_NAMES = listOf(
    "ليل الصحراء", "نجوم هادئة", "المجرّة", "فجر بنفسجي", "غروب دافئ", "بحر الليل",
    "جبال ضبابية", "غابة ليلية", "شفق قطبي", "مطر خفيف", "رمال ذهبية", "أضواء المدينة"
)

private fun c(v: Long) = Color(v)

private fun DrawScope.sky(a: Long, b: Long) = drawRect(Brush.verticalGradient(listOf(c(a), c(b))))

private fun DrawScope.starField(seed: Int, n: Int, t: Float, maxY: Float = 0.7f, drift: Float = 0f) {
    val r = Random(seed)
    repeat(n) { i ->
        val x = ((r.nextFloat() + t * drift) % 1f) * size.width
        val y = r.nextFloat() * maxY * size.height
        val rad = 0.7f + r.nextFloat() * 1.7f
        val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(2 * PI.toFloat() * (t * 2 + i * 0.17f)))
        drawCircle(Color.White.copy(alpha = a), rad, Offset(x, y))
    }
}

private fun DrawScope.hills(base: Float, amp: Float, freq: Float, phase: Float, color: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(0f, h)
        var x = 0f
        while (x <= w + 8f) { lineTo(x, h * base - amp * h * sin(freq * x / w * 2 * PI.toFloat() + phase)); x += 8f }
        lineTo(w, h); close()
    }
    drawPath(p, color)
}

private fun DrawScope.moon(x: Float, y: Float, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.25f), Color.Transparent), Offset(x, y), r * 4f), r * 4f, Offset(x, y))
    drawCircle(Color(0xFFEFF3FF), r, Offset(x, y))
}

/** Calm, slow scenes for night driving. t loops 0..1 every 60 s. */
private fun DrawScope.tripScene(i: Int, t: Float) {
    val w = size.width; val h = size.height
    when (i) {
        0 -> { sky(0xFF050914, 0xFF14203F); starField(1, 110, t); moon(w * 0.78f, h * 0.2f, h * 0.045f)
            hills(0.80f, 0.05f, 1.3f, 0.5f, c(0xFF0A0F1E)); hills(0.88f, 0.04f, 2.1f, 2f, c(0xFF05070F)) }
        1 -> { sky(0xFF03050B, 0xFF0C1330); starField(2, 220, t, 0.95f, 0.5f) }
        2 -> { sky(0xFF0A0614, 0xFF1C1440); val r = Random(3)
            repeat(260) { k -> val u = r.nextFloat(); val x = u * w; val y = h * (0.75f - 0.55f * u) + (r.nextFloat() - 0.5f) * h * 0.25f
                val a = (0.15f + 0.6f * r.nextFloat()) * (0.7f + 0.3f * sin(2 * PI.toFloat() * (t * 2 + k * 0.05f)))
                drawCircle(lerpColor(c(0xFF8E7BFF), c(0xFFFF9AD5), r.nextFloat()).copy(alpha = a.coerceIn(0f, 1f)), 1f + r.nextFloat() * 2f, Offset(x, y)) }
            starField(4, 60, t) }
        3 -> { sky(0xFF14122E, 0xFFF0A07C); drawRect(Brush.verticalGradient(listOf(Color.Transparent, c(0xFFFFC890).copy(alpha = 0.55f)), h * 0.5f, h * 0.85f))
            starField(5, 40, t, 0.35f); hills(0.86f, 0.03f, 1.6f, 1f, c(0xFF2A1A3E)) }
        4 -> { sky(0xFF2A1B4D, 0xFFFF7A3C); val cy = h * (0.62f + 0.02f * sin(2 * PI.toFloat() * t))
            drawCircle(Brush.radialGradient(listOf(c(0xFFFFD08A).copy(alpha = 0.6f), Color.Transparent), Offset(w * 0.5f, cy), h * 0.5f), h * 0.5f, Offset(w * 0.5f, cy))
            drawCircle(c(0xFFFFE2A6), h * 0.09f, Offset(w * 0.5f, cy)); hills(0.78f, 0.04f, 1.2f, 0.2f, c(0xFF2A1220)); hills(0.88f, 0.05f, 1.8f, 2.4f, c(0xFF150A12)) }
        5 -> { sky(0xFF04101C, 0xFF0A2A3A); starField(6, 70, t, 0.45f); moon(w * 0.5f, h * 0.18f, h * 0.04f)
            drawRect(c(0xFF061827), Offset(0f, h * 0.55f), Size(w, h * 0.45f))
            repeat(14) { k -> val y = h * (0.58f + k * 0.028f); val ww = w * (0.04f + k * 0.012f) * (0.8f + 0.2f * sin(2 * PI.toFloat() * (t * 3 + k * 0.4f)))
                drawLine(Color(0xFFDDE6FF).copy(alpha = 0.35f - k * 0.02f), Offset(w * 0.5f - ww, y), Offset(w * 0.5f + ww, y), 3f, StrokeCap.Round) } }
        6 -> { sky(0xFF1B2B45, 0xFF8AA2BC)
            val cols = listOf(0xFF3E546E, 0xFF2D4059, 0xFF1D2D45, 0xFF101C2E)
            cols.forEachIndexed { k, col -> hills(0.45f + k * 0.14f, 0.09f - k * 0.015f, 1.1f + k * 0.5f, k * 1.7f + t * 2 * PI.toFloat() * 0.05f, c(col))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent), h * (0.5f + k * 0.12f), h * (0.7f + k * 0.12f)), Offset(0f, h * (0.5f + k * 0.12f)), Size(w, h * 0.2f)) } }
        7 -> { sky(0xFF020A08, 0xFF0A2A22); starField(8, 50, t, 0.4f)
            val r = Random(9)
            for (layer in 0..1) repeat(18) { k -> val x = (k / 17f) * w + r.nextFloat() * w * 0.04f; val th = h * (0.28f + 0.1f * r.nextFloat()) * (1f - layer * 0.2f); val bw = th * 0.42f; val by = h * (0.95f - layer * 0.05f)
                val p = Path().apply { moveTo(x - bw, by); lineTo(x, by - th); lineTo(x + bw, by); close() }
                drawPath(p, c(if (layer == 0) 0xFF04100D else 0xFF071C16)) }
            val rr = Random(10); repeat(22) { k -> val fx = ((rr.nextFloat() + t * 0.15f * (1 + k % 3)) % 1f) * w; val fy = h * (0.55f + 0.35f * rr.nextFloat() + 0.02f * sin(2 * PI.toFloat() * (t * 4 + k)))
                drawCircle(c(0xFFD7FF8A).copy(alpha = 0.4f + 0.4f * sin(2 * PI.toFloat() * (t * 5 + k * 0.3f)).let { it * it }), 2.2f, Offset(fx, fy)) } }
        8 -> { sky(0xFF020812, 0xFF06182B); starField(11, 90, t, 0.6f)
            for (k in 0..3) { val p = Path().apply { moveTo(0f, h * 0.7f); var x = 0f
                while (x <= w) { lineTo(x, h * (0.32f + 0.09f * k) + h * 0.07f * sin(x / w * 5f + k + t * 2 * PI.toFloat())); x += 10f }
                lineTo(w, h * 0.9f); lineTo(0f, h * 0.9f); close() }
                drawPath(p, Brush.verticalGradient(listOf(c(0xFF3CFFB0).copy(alpha = 0.0f), c(if (k % 2 == 0) 0xFF3CFFB0 else 0xFF5C8CFF).copy(alpha = 0.22f), Color.Transparent), h * 0.2f, h * 0.9f)) }
            hills(0.92f, 0.03f, 1.5f, 0.3f, c(0xFF02060C)) }
        9 -> { sky(0xFF0B1118, 0xFF1D2733)
            repeat(55) { k -> val sp = 3 + k % 3; val y = ((k * 0.0937f + t * sp) % 1f) * h; val x = ((k * 0.0613f) % 1f) * w + y * 0.05f
                drawLine(Color.White.copy(alpha = 0.22f), Offset(x, y), Offset(x - 2f, y + 18f), 1.6f, StrokeCap.Round) }
            hills(0.9f, 0.02f, 2f, 1f, c(0xFF06090D)) }
        10 -> { sky(0xFF2B1B1E, 0xFFE8A862); drawCircle(Brush.radialGradient(listOf(c(0xFFFFE0A0).copy(alpha = 0.5f), Color.Transparent), Offset(w * 0.3f, h * 0.45f), h * 0.5f), h * 0.5f, Offset(w * 0.3f, h * 0.45f))
            hills(0.62f, 0.05f, 0.9f, 0.4f + t * 0.3f, c(0xFFB87A45)); hills(0.74f, 0.06f, 1.3f, 2.2f, c(0xFF8C5733)); hills(0.88f, 0.05f, 1.8f, 4f, c(0xFF5A3522)) }
        else -> { sky(0xFF070A14, 0xFF161C33)
            val r = Random(12); repeat(26) { k -> val bx = r.nextFloat() * w; val bw = w * (0.03f + 0.04f * r.nextFloat()); val bh = h * (0.12f + 0.3f * r.nextFloat())
                drawRect(c(0xFF080B16), Offset(bx, h * 0.9f - bh), Size(bw, bh))
                repeat(6) { q -> if (r.nextFloat() > 0.45f) drawRect(c(0xFFFFD98A).copy(alpha = 0.55f), Offset(bx + bw * 0.2f + (q % 2) * bw * 0.4f, h * 0.9f - bh + (q / 2) * bh * 0.28f + 6f), Size(bw * 0.2f, bh * 0.1f)) } }
            drawRect(c(0xFF05070D), Offset(0f, h * 0.9f), Size(w, h * 0.1f))
            val rr = Random(13); repeat(24) { k -> val x = ((rr.nextFloat() + t * 0.04f * (1 + k % 3)) % 1f) * w
                drawCircle(lerpColor(c(0xFFFFB86B), c(0xFF7CB8FF), rr.nextFloat()).copy(alpha = 0.18f), h * (0.015f + 0.025f * rr.nextFloat()), Offset(x, h * (0.45f + 0.4f * rr.nextFloat()))) } }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)

@Composable
private fun TripCanvas(i: Int, modifier: Modifier, animate: Boolean = true) {
    val tr = rememberInfiniteTransition(label = "trip")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(60000, easing = LinearEasing), RepeatMode.Restart), label = "tt")
    Canvas(modifier) { tripScene(i, if (animate) t else 0.3f) }
}

/** Long-trip mode: calm backgrounds, only the information that matters. */
@Composable
fun LongTripScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val cfg by vm.settings.flow.collectAsState()
    val s by vm.state.collectAsState()
    val now by vm.now.collectAsState()
    var gallery by remember { mutableStateOf(true) }
    val start = remember { System.currentTimeMillis() }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick = System.currentTimeMillis() } }
    val idx = cfg.tripBg.coerceIn(0, TRIP_NAMES.lastIndex)

    if (gallery) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenHeader("السفر الطويل", back)
            Text("اختر خلفية هادئة. الشاشة تعرض لك المهم بس: الوقت والسرعة والوقود والحرارة والصلاة.", color = p.textDim, fontSize = 14.sp)
            LazyVerticalGrid(GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(TRIP_NAMES) { n, name ->
                    Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(18.dp)).clickable { vm.update { it.copy(tripBg = n) }; gallery = false }) {
                        TripCanvas(n, Modifier.fillMaxSize(), animate = false)
                        Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(topEnd = 12.dp)).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }
        return
    }

    val dim = listOf(0f, 0.3f, 0.55f)[cfg.tripDim.coerceIn(0, 2)]
    val mins = ((System.currentTimeMillis() - start) / 60000L).toInt().let { if (tick >= 0) it else it }
    val city = com.sakina.car.data.Cities.byId(cfg.cityId)
    val next = remember(now.minute, cfg.cityId) { vm.nextPrayer(cfg.cityId) }
    val h12 = if (now.hour % 12 == 0) 12 else now.hour % 12

    Box(Modifier.fillMaxSize().clickable { }) {
        TripCanvas(idx, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        // controls (top)
        Row(Modifier.align(Alignment.TopCenter).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ctrl(Icons.Rounded.GridView) { gallery = true }
            Ctrl(Icons.Rounded.ChevronRight) { vm.update { it.copy(tripBg = (idx + 1) % TRIP_NAMES.size) } }
            Text(TRIP_NAMES[idx], color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            Ctrl(Icons.Rounded.ChevronLeft) { vm.update { it.copy(tripBg = (idx + TRIP_NAMES.size - 1) % TRIP_NAMES.size) } }
            Ctrl(Icons.Rounded.BrightnessMedium) { vm.update { it.copy(tripDim = (it.tripDim + 1) % 3) } }
            Ctrl(Icons.Rounded.Close, back)
        }
        // info (bottom center), kept calm and small
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$h12:${"%02d".format(now.minute)}", color = Color.White.copy(alpha = 0.92f), fontSize = 96.sp, fontWeight = FontWeight.Thin)
            Text("${s.speedKmh} كم/س", color = Color.White.copy(alpha = 0.8f), fontSize = 30.sp, fontWeight = FontWeight.Light)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Info("الوقود", s.fuelPct?.let { "$it%" } ?: "—")
            Info("الحرارة", s.coolantC?.let { "$it°" } ?: "—")
            Info("الصلاة", "${next.prayer.ar} ${PrayerCalc.formatTime(next.timeHours)}")
            Info("مدة الجلسة", if (mins >= 60) "${mins / 60} س ${mins % 60} د" else "$mins د")
            if (mins >= 120) Text("مضى عليك ساعتين، خذ استراحة قصيرة", color = Color(0xFFFFC857), fontSize = 14.sp)
        }
    }
}

@Composable
private fun Ctrl(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(23.dp)).background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun Info(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White.copy(alpha = 0.88f), fontSize = 20.sp, fontWeight = FontWeight.Light)
        Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
    }
}
