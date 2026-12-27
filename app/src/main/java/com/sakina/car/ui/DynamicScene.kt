package com.sakina.car.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Sky { CLEAR, CLOUDY, RAIN, STORM, FOG, DUST }

fun skyOf(code: Int, visM: Int): Sky = when {
    code >= 95 -> Sky.STORM
    code in 51..67 || code in 80..82 -> Sky.RAIN
    code == 45 || code == 48 || visM < 1500 -> Sky.FOG
    visM < 5000 && code <= 3 -> Sky.DUST
    code == 3 || code == 2 -> Sky.CLOUDY
    else -> Sky.CLEAR
}

fun skyName(hour: Float, sky: Sky): String {
    val t = when { hour < 4.5f || hour >= 23f -> "منتصف الليل"; hour < 6.3f -> "الفجر"; hour < 11f -> "الصباح"; hour < 15.5f -> "الظهر"; hour < 17.5f -> "العصر"; hour < 19f -> "الغروب"; else -> "الليل" }
    val w = when (sky) { Sky.CLEAR -> ""; Sky.CLOUDY -> " · غائم"; Sky.RAIN -> " · مطر"; Sky.STORM -> " · عاصفة رعدية"; Sky.FOG -> " · ضباب"; Sky.DUST -> " · غبار" }
    return t + w
}

private val KEYS: List<Triple<Float, Long, Long>> = listOf(
    Triple(0f, 0xFF05070F, 0xFF0B1226), Triple(4.5f, 0xFF0B1530, 0xFF1B2650), Triple(5.5f, 0xFF2B2F5E, 0xFFE8845C),
    Triple(6.5f, 0xFF4F8FD6, 0xFFF6C98B), Triple(9f, 0xFF3E86D9, 0xFF9CCBF2), Triple(12f, 0xFF2E7BD6, 0xFF8EC5F4),
    Triple(15f, 0xFF3A82D2, 0xFFA9D2F0), Triple(17f, 0xFF5B7FC0, 0xFFF4B26B), Triple(18f, 0xFF3C3A78, 0xFFF0763F),
    Triple(19f, 0xFF1D2250, 0xFF6B3E6B), Triple(20f, 0xFF0D1430, 0xFF1A2349), Triple(24f, 0xFF05070F, 0xFF0B1226)
)

private fun skyColors(h: Float): Pair<Color, Color> {
    var i = 0
    while (i < KEYS.size - 2 && h >= KEYS[i + 1].first) i++
    val a = KEYS[i]; val b = KEYS[i + 1]
    val f = ((h - a.first) / (b.first - a.first)).coerceIn(0f, 1f)
    return lerp(Color(a.second), Color(b.second), f) to lerp(Color(a.third), Color(b.third), f)
}

private fun grey(c: Color, k: Float): Color {
    val l = 0.3f * c.red + 0.59f * c.green + 0.11f * c.blue
    return lerp(c, Color(l * 0.9f, l * 0.92f, l * 0.97f), k)
}

private fun nightFactor(h: Float): Float = when {
    h >= 20f || h < 4.5f -> 1f
    h >= 19f -> h - 19f
    h < 5.5f -> 1f - (h - 4.5f)
    else -> 0f
}

/** Sky that follows the time of day and the weather. [car] adds a car silhouette at the bottom. */
@Composable
fun DynamicScene(hour: Float, sky: Sky, modifier: Modifier = Modifier.fillMaxSize(), car: Boolean = false) {
    val tr = rememberInfiniteTransition(label = "scene")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(30000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val stars = remember { val r = Random(7); List(90) { Triple(r.nextFloat(), r.nextFloat() * 0.62f, 0.8f + r.nextFloat() * 1.8f) } }

    Canvas(modifier) {
        val w = size.width; val h = size.height
        var (top, bot) = skyColors(hour)
        when (sky) {
            Sky.CLOUDY -> { top = grey(top, 0.35f); bot = grey(bot, 0.35f) }
            Sky.RAIN -> { top = grey(top, 0.6f); bot = grey(bot, 0.6f) }
            Sky.STORM -> { top = grey(top, 0.75f) ; bot = grey(bot, 0.75f); top = lerp(top, Color.Black, 0.25f) }
            Sky.FOG -> { top = grey(top, 0.65f); bot = grey(bot, 0.55f) }
            Sky.DUST -> { top = lerp(top, Color(0xFFB58A4F), 0.45f); bot = lerp(bot, Color(0xFFD9B27A), 0.5f) }
            Sky.CLEAR -> {}
        }
        drawRect(Brush.verticalGradient(listOf(top, bot)))
        val night = nightFactor(hour)
        val cloudy = when (sky) { Sky.CLEAR -> 0f; Sky.CLOUDY -> 0.5f; Sky.DUST -> 0.5f; else -> 0.9f }

        // stars
        if (night > 0f && cloudy < 0.9f) stars.forEachIndexed { i, s ->
            val a = night * (1f - cloudy) * (0.45f + 0.55f * (0.5f + 0.5f * sin(2 * PI.toFloat() * (t * 3 + i * 0.13f))))
            drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), s.third, Offset(s.first * w, s.second * h))
        }
        // sun / moon
        val vis = 1f - cloudy * 0.85f
        if (hour in 5.5f..18.5f) {
            val pr = (hour - 5.5f) / 13f
            val c = Offset(w * (0.1f + 0.8f * pr), h * (0.6f - 0.46f * sin(PI.toFloat() * pr)))
            val warm = lerp(Color(0xFFFFE9A8), Color(0xFFFF9A4D), (1f - sin(PI.toFloat() * pr)).coerceIn(0f, 1f))
            drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.55f * vis), Color.Transparent), c, h * 0.35f), h * 0.35f, c)
            drawCircle(warm.copy(alpha = vis), h * 0.07f, c)
        } else {
            val pn = ((hour - 18.5f + 24f) % 24f) / 11f
            val c = Offset(w * (0.1f + 0.8f * pn), h * (0.55f - 0.4f * sin(PI.toFloat() * pn.coerceIn(0f, 1f))))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE6FF).copy(alpha = 0.28f * vis), Color.Transparent), c, h * 0.28f), h * 0.28f, c)
            drawCircle(Color(0xFFEFF3FF).copy(alpha = vis), h * 0.055f, c)
        }
        // clouds
        if (sky != Sky.CLEAR && sky != Sky.FOG) {
            val dark = if (sky == Sky.STORM || sky == Sky.RAIN) 0.35f else 0.8f
            val cc = lerp(Color(0xFF2A2F3A), Color.White, dark * (1f - night * 0.65f))
            repeat(7) { i ->
                val x = (((i * 0.19f + t * (1 + i % 2)) % 1.4f) - 0.2f) * w
                val y = h * (0.08f + 0.06f * i)
                val a = if (sky == Sky.CLOUDY || sky == Sky.DUST) 0.35f else 0.6f
                for (k in 0..2) drawOval(cc.copy(alpha = a), Offset(x + k * w * 0.05f, y - (k % 2) * h * 0.02f), androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.075f))
            }
        }
        // fog / dust haze
        if (sky == Sky.FOG || sky == Sky.DUST) {
            val hc = if (sky == Sky.FOG) Color(0xFFE6EAF0) else Color(0xFFE2C28E)
            repeat(5) { i ->
                val off = (((t * (1 + i % 2)) + i * 0.2f) % 1f) * w * 0.4f
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, hc.copy(alpha = if (sky == Sky.FOG) 0.28f else 0.2f), Color.Transparent)),
                    Offset(-w * 0.2f + off, h * (0.25f + 0.13f * i)), androidx.compose.ui.geometry.Size(w * 1.4f, h * 0.2f))
            }
            drawRect(hc.copy(alpha = if (sky == Sky.FOG) 0.18f else 0.14f))
        }
        // rain
        if (sky == Sky.RAIN || sky == Sky.STORM) {
            val n = if (sky == Sky.STORM) 120 else 80
            repeat(n) { i ->
                val sp = 6 + (i % 5)
                val y = (((i * 0.0713f) + t * sp) % 1f) * h
                val x = ((i * 0.0137f * 7f) % 1f) * w + y * 0.12f
                drawLine(Color.White.copy(alpha = 0.4f), Offset(x, y), Offset(x - 7f, y + 24f), 2f, StrokeCap.Round)
            }
        }
        if (sky == Sky.STORM) {
            val f = (t * 60f) % 11f
            if (f < 0.3f) drawRect(Color.White.copy(alpha = 0.32f * (1f - f / 0.3f)))
        }
        // ground
        val g = Path().apply {
            moveTo(0f, h); lineTo(0f, h * 0.9f)
            quadraticBezierTo(w * 0.25f, h * 0.84f, w * 0.5f, h * 0.9f)
            quadraticBezierTo(w * 0.75f, h * 0.96f, w, h * 0.88f); lineTo(w, h); close()
        }
        drawPath(g, lerp(bot, Color.Black, 0.78f).copy(alpha = 0.95f))
        if (car) drawCar(w, h, night > 0.3f || sky == Sky.FOG || sky == Sky.RAIN || sky == Sky.STORM, bot)
    }
}

private fun DrawScope.drawCar(w: Float, h: Float, lights: Boolean, glow: Color) {
    val cw = min(w * 0.72f, h * 1.5f); val x0 = (w - cw) / 2f; val y0 = h * 0.93f - cw * 0.3f
    fun px(x: Float) = x0 + x * cw
    fun py(y: Float) = y0 + y * cw
    val body = Path().apply {
        moveTo(px(0.03f), py(0.26f)); lineTo(px(0.04f), py(0.20f)); quadraticBezierTo(px(0.05f), py(0.17f), px(0.12f), py(0.155f))
        lineTo(px(0.30f), py(0.125f)); quadraticBezierTo(px(0.36f), py(0.11f), px(0.42f), py(0.06f)); quadraticBezierTo(px(0.46f), py(0.02f), px(0.52f), py(0.015f))
        lineTo(px(0.66f), py(0.015f)); quadraticBezierTo(px(0.76f), py(0.03f), px(0.83f), py(0.11f)); lineTo(px(0.94f), py(0.14f))
        quadraticBezierTo(px(0.98f), py(0.16f), px(0.98f), py(0.21f)); lineTo(px(0.98f), py(0.26f)); close()
    }
    if (lights) {
        val beam = Path().apply { moveTo(px(0.035f), py(0.19f)); lineTo(px(-0.45f), py(0.1f)); lineTo(px(-0.45f), py(0.42f)); lineTo(px(0.035f), py(0.23f)); close() }
        drawPath(beam, Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFF1B8).copy(alpha = 0.32f)), px(-0.45f), px(0.035f)))
    }
    drawPath(body, Color(0xFF0B0E15))
    drawPath(body, lerp(glow, Color.White, 0.3f).copy(alpha = 0.35f), style = Stroke(cw * 0.004f))
    val win = Path().apply {
        moveTo(px(0.38f), py(0.115f)); lineTo(px(0.45f), py(0.045f)); lineTo(px(0.52f), py(0.035f)); lineTo(px(0.52f), py(0.115f)); close()
        moveTo(px(0.55f), py(0.115f)); lineTo(px(0.55f), py(0.035f)); lineTo(px(0.65f), py(0.035f)); lineTo(px(0.74f), py(0.115f)); close()
    }
    drawPath(win, lerp(glow, Color(0xFF2A3350), 0.5f).copy(alpha = 0.55f))
    for (cx in listOf(0.22f, 0.77f)) {
        drawCircle(Color(0xFF05070B), cw * 0.064f, Offset(px(cx), py(0.265f)))
        drawCircle(Color(0xFF2B303B), cw * 0.036f, Offset(px(cx), py(0.265f)))
    }
    if (lights) drawCircle(Color(0xFFFFF1B8), cw * 0.011f, Offset(px(0.045f), py(0.2f)))
    drawCircle(Color(0xFFFF4D5A), cw * 0.008f, Offset(px(0.975f), py(0.19f)))
}

/** Current hour (with fraction) and sky for the home screen. */
@Composable
fun rememberSceneState(vm: com.sakina.car.SakinaViewModel): Pair<Float, Sky> {
    val now by vm.now.collectAsState()
    val w by vm.weather.now.collectAsState()
    val hour = now.hour + now.minute / 60f
    val sky = w?.let { skyOf(it.code, it.visM) } ?: Sky.CLEAR
    return hour to sky
}
