package com.sakina.car.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Names shown in the style picker. Index = SettingsData.gaugeStyle. 0..2 live in Cluster.kt, 3..14 are drawn here. */
val GAUGE_STYLE_NAMES = listOf(
    "كلاسيك", "نيون", "رياضي",
    "حلقات", "رقمي", "نصف دائرة", "HUD", "إشعاع", "متداخل", "تناظري", "سباق", "توهج", "ثلاثي", "تويوتا", "كلاستر"
)

/** Everything a gauge style needs. [sp] / [rp] are smoothed 0..1 values (speed 0..260 km/h, rpm 0..8000), read inside draw blocks. */
class GaugeData(
    val sp: () -> Float, val rp: () -> Float,
    val speed: Int, val rpm: Int, val fuel: Int?, val cool: Int?,
    val over: Boolean, val fuelColor: Color, val coolColor: Color, val ring: Color,
    val ambient: Int? = null, val clock: String = "", val tripKm: Double = 0.0, val tripTime: String = "00:00",
    val gear: String = "P", val l100: Double? = null,
    val connected: Boolean = true
) {
    val fuelF: Float get() = ((fuel ?: 0) / 100f).coerceIn(0f, 1f)
    val coolF: Float get() = (((cool ?: 50) - 50) / 70f).coerceIn(0f, 1f)
    val fuelText: String get() = fuel?.let { "$it%" } ?: "--"
    val coolText: String get() = cool?.let { "$it°" } ?: "--"
}

private val LIN_SPEED = (0..260 step 20).toList()
private val LIN_RPM = (0..8).toList()

// ------------------------------------------------------------------ shared pieces

private fun DrawScope.ringArc(c: Offset, r: Float, start: Float, sweep: Float, frac: Float, w: Float, col: Color, glow: Boolean = true) {
    val tl = Offset(c.x - r, c.y - r)
    val sz = Size(r * 2, r * 2)
    drawArc(Color.White.copy(alpha = 0.08f), start, sweep, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
    val f = frac.coerceIn(0f, 1f)
    if (f > 0.003f) {
        if (glow) drawArc(col.copy(alpha = 0.26f), start, sweep * f, false, tl, sz, style = Stroke(w * 1.7f, cap = StrokeCap.Round))
        drawArc(col, start, sweep * f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Composable
private fun BarItem(label: String, value: String, frac: Float, color: Color, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = p.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(value, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun InfoBars(g: GaugeData, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        BarItem("الوقود", g.fuelText, g.fuelF, g.fuelColor, Modifier.weight(1f))
        BarItem("الحرارة", g.coolText, g.coolF, g.coolColor, Modifier.weight(1f))
    }
}

@Composable
private fun LegendRow(label: String, value: String, color: Color) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(color))
        Text(label, color = p.textDim, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ the 120 sign

/** Round traffic-style sign. Shows while [speed] >= [limit]: blinks fast for 6 seconds, then stays on until the speed drops below. */
@Composable
fun SpeedSign(speed: Int, limit: Int, modifier: Modifier = Modifier, signSize: Dp = 104.dp) {
    val over = speed >= limit
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(over) {
        if (over) {
            val end = System.currentTimeMillis() + 6_000L
            while (System.currentTimeMillis() < end) { on = !on; delay(150) }
            on = true
        } else on = true
    }
    if (over) {
        Box(
            modifier.size(signSize).alpha(if (on) 1f else 0.10f).clip(CircleShape).background(Color.White)
                .border(signSize * 0.13f, Color(0xFFE02424), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(limit.toString(), color = Color(0xFF111111), fontSize = (signSize.value * 0.32f).sp, fontWeight = FontWeight.Black)
        }
    }
}

// ------------------------------------------------------------------ dispatcher

@Composable
fun ExtraGauge(style: Int, g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    when (style) {
        3 -> RingsStyle(g, msg)
        4 -> DigitalStyle(g, msg)
        5 -> HalfStyle(g, msg)
        6 -> HudStyle(g, msg)
        7 -> BurstStyle(g, msg)
        8 -> NestedStyle(g, msg)
        9 -> RetroStyle(g, msg)
        10 -> RaceStyle(g, msg)
        11 -> GlowStyle(g, msg)
        13 -> ToyotaStyle(g, msg)
        14 -> PhotoCluster(g)
        else -> TripleStyle(g, msg)
    }
}

// ------------------------------------------------------------------ 3: rings

@Composable
private fun RingDial(dialSize: Dp, frac: () -> Float, valueText: String, unit: String, color: Color, maxVal: Float, step: Float, numSize: Float) {
    val p = LocalPalette.current
    Canvas(Modifier.size(dialSize)) {
        val k = this.size.minDimension / 560f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val f = frac().coerceIn(0f, 1f)
        val n = (maxVal / step).toInt()
        for (i in 0..n) {
            val a = 135f + 270f * i / n
            val lit = i / n.toFloat() <= f
            drawLine(Color.White.copy(alpha = if (lit) 0.9f else 0.22f), pt(c, a, 214f * k), pt(c, a, 192f * k), 3f * k)
        }
        ringArc(c, 250f * k, 135f, 270f, f, 22f * k, color)
        drawCircle(Color.White, 9f * k, pt(c, 135f + 270f * f, 250f * k))
        text(valueText, c.x, c.y + numSize * 0.33f * k, numSize * k, p.text, bold = true)
        text(unit, c.x, c.y + (numSize * 0.33f + 60f) * k, 30f * k, p.textDim)
    }
}

@Composable
private fun RingsStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 28.dp, mw * 0.36f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RingDial(d, g.sp, g.speed.toString(), "km/h", g.ring, 260f, 20f, 140f)
            Column(Modifier.width(d * 0.8f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                msg(Modifier.fillMaxWidth().height(d * 0.5f), false)
                InfoBars(g, Modifier.fillMaxWidth())
            }
            RingDial(d, g.rp, g.rpm.toString(), "rpm", p.accent, 8f, 1f, 110f)
        }
    }
}

// ------------------------------------------------------------------ 4: digital

@Composable
private fun DigitalStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RpmStrip(g.rp, g.rpm, Modifier.fillMaxWidth().height(64.dp))
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(g.speed.toString(), color = if (g.over) p.bad else p.text, fontSize = (mh.value * 0.36f).sp, fontWeight = FontWeight.Black)
                Text("km/h   ·   ${g.rpm} rpm", color = p.textDim, fontSize = 20.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoBars(g, Modifier.weight(1f))
                msg(Modifier.weight(1f).height(74.dp), true)
            }
        }
    }
}

// ------------------------------------------------------------------ 5: half circle

@Composable
private fun HalfStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val rad = minOf(this.size.width * 0.34f, this.size.height * 0.66f)
            val s = rad / 300f
            val c = Offset(this.size.width / 2, this.size.height * 0.74f)
            val f = g.sp().coerceIn(0f, 1f)
            ringArc(c, rad, 180f, 180f, f, 26f * s, g.ring)
            ringArc(c, rad * 0.80f, 180f, 180f, g.rp(), 12f * s, p.accent)
            for (i in 0..13) {
                val a = 180f + 180f * i / 13
                drawLine(Color.White.copy(alpha = 0.7f), pt(c, a, rad * 0.70f), pt(c, a, rad * 0.64f), 2.5f * s)
                if (i % 2 == 0) {
                    val lp = pt(c, a, rad * 0.54f)
                    text((i * 20).toString(), lp.x, lp.y + 8f * s, 24f * s, p.text.copy(alpha = 0.85f))
                }
            }
            val na = 180f + 180f * f
            drawLine(g.ring.copy(alpha = 0.35f), c, pt(c, na, rad * 0.9f), 14f * s, StrokeCap.Round)
            drawLine(Color.White, c, pt(c, na, rad * 0.9f), 6f * s, StrokeCap.Round)
            drawCircle(Color(0xFF05080D), 22f * s, c)
            drawCircle(g.ring, 22f * s, c, style = Stroke(4f * s))
            text(g.speed.toString(), c.x, c.y + 120f * s, 120f * s, if (g.over) p.bad else p.text, bold = true)
            text("km/h   ·   ${g.rpm} rpm", c.x, c.y + 160f * s, 26f * s, p.textDim)
        }
        msg(Modifier.align(Alignment.TopStart).padding(16.dp).width(mw * 0.17f).height(mh * 0.45f), false)
        BarItem("الوقود", g.fuelText, g.fuelF, g.fuelColor, Modifier.align(Alignment.BottomStart).padding(16.dp).width(mw * 0.17f))
        BarItem("الحرارة", g.coolText, g.coolF, g.coolColor, Modifier.align(Alignment.BottomEnd).padding(16.dp).width(mw * 0.17f))
    }
}

// ------------------------------------------------------------------ 6: HUD

private fun DrawScope.tape(
    x: Float, cy: Float, half: Float, value: Float, unitPx: Float, step: Float, labelEvery: Int,
    rightSide: Boolean, col: Color, label: (Float) -> String
) {
    val span = half / unitPx
    val first = floor((value - span) / step).toInt()
    val last = ceil((value + span) / step).toInt()
    val dir = if (rightSide) -1f else 1f
    for (i in first..last) {
        if (i < 0) continue
        val v = i * step
        val y = cy - (v - value) * unitPx
        val a = (1f - abs(y - cy) / half).coerceIn(0f, 1f)
        if (a <= 0f) continue
        val major = i % labelEvery == 0
        val len = if (major) 34f else 18f
        drawLine(col.copy(alpha = a * (if (major) 1f else 0.6f)), Offset(x, y), Offset(x + dir * len, y), if (major) 3f else 2f)
        if (major) text(label(v), x - dir * 12f, y + 9f, 26f, col.copy(alpha = a),
            align = if (rightSide) android.graphics.Paint.Align.LEFT else android.graphics.Paint.Align.RIGHT)
    }
    drawLine(col.copy(alpha = 0.5f), Offset(x, cy - half), Offset(x, cy + half), 2f)
    val tip = Path().apply {
        moveTo(x + dir * 52f, cy); lineTo(x + dir * 76f, cy - 13f); lineTo(x + dir * 76f, cy + 13f); close()
    }
    drawPath(tip, col)
}

@Composable
private fun HudStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val col = if (g.over) p.bad else p.accent2
            val cy = h * 0.47f
            val half = h * 0.33f
            val m = 22f
            val l = 64f
            val fr = col.copy(alpha = 0.55f)
            drawLine(fr, Offset(m, m), Offset(m + l, m), 3f); drawLine(fr, Offset(m, m), Offset(m, m + l), 3f)
            drawLine(fr, Offset(w - m, m), Offset(w - m - l, m), 3f); drawLine(fr, Offset(w - m, m), Offset(w - m, m + l), 3f)
            drawLine(fr, Offset(m, h - m), Offset(m + l, h - m), 3f); drawLine(fr, Offset(m, h - m), Offset(m, h - m - l), 3f)
            drawLine(fr, Offset(w - m, h - m), Offset(w - m - l, h - m), 3f); drawLine(fr, Offset(w - m, h - m), Offset(w - m, h - m - l), 3f)
            tape(w * 0.17f, cy, half, g.sp() * 260f, half * 2f / 60f, 10f, 2, false, col) { it.toInt().toString() }
            tape(w * 0.83f, cy, half, g.rp() * 8000f, half * 2f / 3000f, 250f, 4, true, col) { (it / 1000f).toInt().toString() }
            text(g.speed.toString(), w / 2, cy + h * 0.13f, h * 0.40f, col, bold = true)
            text("km/h", w / 2, cy + h * 0.13f + 40f, 28f, col.copy(alpha = 0.8f))
            text("${g.rpm} rpm", w / 2, cy - h * 0.25f, 30f, col.copy(alpha = 0.8f))
        }
        msg(Modifier.align(Alignment.TopCenter).padding(top = 18.dp).width(mw * 0.30f).height(66.dp), true)
        InfoBars(g, Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp).width(mw * 0.42f))
    }
}

// ------------------------------------------------------------------ 7: burst of spokes

@Composable
private fun BurstStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 20.dp, mw * 0.46f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(d)) {
                val k = this.size.minDimension / 560f
                val c = Offset(this.size.width / 2, this.size.height / 2)
                val f = g.sp().coerceIn(0f, 1f)
                val n = 90
                for (i in 0 until n) {
                    val t = i / (n - 1f)
                    val a = 135f + 270f * t
                    val lit = t <= f
                    val col = if (lit) lerp(p.accent2, p.bad, t * t) else Color.White.copy(alpha = 0.10f)
                    val len = if (lit) 64f else 34f
                    drawLine(col, pt(c, a, 168f * k), pt(c, a, (168f + len) * k), 5.5f * k, StrokeCap.Round)
                }
                ringArc(c, 262f * k, 135f, 270f, g.rp(), 9f * k, p.accent)
                text(g.speed.toString(), c.x, c.y + 40f * k, 130f * k, if (g.over) p.bad else p.text, bold = true)
                text("km/h", c.x, c.y + 92f * k, 28f * k, p.textDim)
                text("${g.rpm} rpm", c.x, c.y - 96f * k, 26f * k, p.textDim)
            }
            Column(Modifier.width(d * 0.7f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                msg(Modifier.fillMaxWidth().height(d * 0.5f), false)
                InfoBars(g, Modifier.fillMaxWidth())
            }
        }
    }
}

// ------------------------------------------------------------------ 8: nested rings

@Composable
private fun NestedStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 20.dp, mw * 0.46f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(d)) {
                val k = this.size.minDimension / 560f
                val c = Offset(this.size.width / 2, this.size.height / 2)
                ringArc(c, 262f * k, 135f, 270f, g.sp(), 24f * k, g.ring)
                ringArc(c, 226f * k, 135f, 270f, g.rp(), 24f * k, p.accent)
                ringArc(c, 190f * k, 135f, 270f, g.fuelF, 24f * k, g.fuelColor)
                ringArc(c, 154f * k, 135f, 270f, g.coolF, 24f * k, g.coolColor)
                text(g.speed.toString(), c.x, c.y + 40f * k, 120f * k, if (g.over) p.bad else p.text, bold = true)
                text("km/h", c.x, c.y + 88f * k, 28f * k, p.textDim)
            }
            Column(Modifier.width(d * 0.8f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendRow("السرعة", "${g.speed} km/h", g.ring)
                LegendRow("الدوران", "${g.rpm} rpm", p.accent)
                LegendRow("الوقود", g.fuelText, g.fuelColor)
                LegendRow("الحرارة", g.coolText, g.coolColor)
                msg(Modifier.fillMaxWidth().height(d * 0.34f), true)
            }
        }
    }
}

// ------------------------------------------------------------------ needle dial (used by 9 and 12)

@Composable
private fun NeedleDial(
    dialSize: Dp, frac: () -> Float, marks: List<Int>, valueText: String, unit: String, needle: Color,
    subFrac: Float?, subColor: Color, subLeft: String, subRight: String, subValue: String
) {
    val p = LocalPalette.current
    Canvas(Modifier.size(dialSize)) {
        val k = this.size.minDimension / 560f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val f = frac().coerceIn(0f, 1f)
        drawCircle(
            Brush.linearGradient(listOf(Color(0xFFE8EEF5), Color(0xFF6B7684), Color(0xFFCBD3DD)), Offset(0f, 0f), Offset(this.size.width, this.size.height)),
            278f * k, c
        )
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1B222D), Color(0xFF05080D)), center = c, radius = 262f * k), 262f * k, c)
        val n = marks.lastIndex
        for (i in 0..n) {
            val a = 135f + 270f * i / n
            drawLine(Color.White, pt(c, a, 252f * k), pt(c, a, 216f * k), 4f * k)
            val lp = pt(c, a, 180f * k)
            text(marks[i].toString(), lp.x, lp.y + 10f * k, 30f * k, Color.White.copy(alpha = 0.92f))
            if (i < n) for (j in 1..4) {
                val b = a + (270f / n) * j / 5
                drawLine(Color.White.copy(alpha = 0.55f), pt(c, b, 252f * k), pt(c, b, 236f * k), 2f * k)
            }
        }
        text(valueText, c.x, c.y + 92f * k, 56f * k, p.text, bold = true)
        text(unit, c.x, c.y + 124f * k, 24f * k, p.textDim)
        if (subFrac != null) {
            val sc = Offset(c.x, c.y + 204f * k)
            val sr = 56f * k
            val sf = subFrac.coerceIn(0f, 1f)
            drawArc(Color.White.copy(alpha = 0.18f), 180f, 180f, false, Offset(sc.x - sr, sc.y - sr), Size(sr * 2, sr * 2), style = Stroke(6f * k, cap = StrokeCap.Round))
            if (sf > 0.01f) drawArc(subColor, 180f, 180f * sf, false, Offset(sc.x - sr, sc.y - sr), Size(sr * 2, sr * 2), style = Stroke(6f * k, cap = StrokeCap.Round))
            drawLine(Color.White, sc, pt(sc, 180f + 180f * sf, sr * 0.9f), 3f * k, StrokeCap.Round)
            drawCircle(Color.White, 5f * k, sc)
            text(subLeft, sc.x - sr, sc.y + 24f * k, 22f * k, p.textDim)
            text(subRight, sc.x + sr, sc.y + 24f * k, 22f * k, p.textDim)
            text(subValue, sc.x, sc.y + 28f * k, 24f * k, p.text)
        }
        rotate(135f + 270f * f, c) {
            val body = Path().apply {
                moveTo(c.x - 46f * k, c.y - 4.5f * k); lineTo(c.x + 236f * k, c.y - 1.6f * k)
                lineTo(c.x + 236f * k, c.y + 1.6f * k); lineTo(c.x - 46f * k, c.y + 4.5f * k); close()
            }
            drawLine(needle.copy(alpha = 0.30f), Offset(c.x - 46f * k, c.y), Offset(c.x + 236f * k, c.y), 12f * k, StrokeCap.Round)
            drawPath(body, needle)
        }
        drawCircle(Color(0xFF0A0D12), 24f * k, c)
        drawCircle(needle, 24f * k, c, style = Stroke(3.5f * k))
    }
}

// ------------------------------------------------------------------ 9: retro analog

@Composable
private fun RetroStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 24.dp, mw * 0.34f)
        val needle = Color(0xFFFF5A36)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            NeedleDial(d, g.sp, LIN_SPEED, g.speed.toString(), "km/h", needle, g.fuelF, g.fuelColor, "E", "F", g.fuelText)
            msg(Modifier.width(d * 0.78f).height(d * 0.8f), false)
            NeedleDial(d, g.rp, LIN_RPM, g.rpm.toString(), "x1000 rpm", needle, g.coolF, g.coolColor, "C", "H", g.coolText)
        }
    }
}

// ------------------------------------------------------------------ 10: race

@Composable
private fun RaceStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        Column(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val n = 15
                val rf = g.rp()
                val gap = this.size.width / n
                val rr = minOf(gap * 0.36f, this.size.height * 0.45f)
                for (i in 0 until n) {
                    val th = 0.40f + 0.58f * i / (n - 1)
                    val col = if (i < 5) p.good else if (i < 10) p.bad else p.accent
                    val lit = rf >= th
                    val ctr = Offset(gap * (i + 0.5f), this.size.height / 2)
                    if (lit) drawCircle(col.copy(alpha = 0.30f), rr * 1.6f, ctr)
                    drawCircle(if (lit) col else Color.White.copy(alpha = 0.08f), rr, ctr)
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(g.speed.toString(), color = if (g.over) p.bad else p.text, fontSize = (mh.value * 0.34f).sp, fontWeight = FontWeight.Black)
                    Text("km/h", color = p.textDim, fontSize = 22.sp)
                }
                Column(Modifier.width(mw * 0.26f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(g.rpm.toString(), color = p.text, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                    Text("rpm", color = p.textDim, fontSize = 18.sp)
                    BarItem("الوقود", g.fuelText, g.fuelF, g.fuelColor, Modifier.fillMaxWidth())
                    BarItem("الحرارة", g.coolText, g.coolF, g.coolColor, Modifier.fillMaxWidth())
                }
            }
            Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                val f = g.sp().coerceIn(0f, 1f)
                val barH = this.size.height * 0.40f
                drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(0f, 0f), Size(this.size.width, barH), CornerRadius(barH / 2))
                drawRoundRect(
                    Brush.horizontalGradient(listOf(p.accent2, p.warn, p.bad), 0f, this.size.width),
                    Offset(0f, 0f), Size(maxOf(barH, this.size.width * f), barH), CornerRadius(barH / 2)
                )
                for (v in 0..260 step 40) {
                    val x = this.size.width * v / 260f
                    val al = when (v) { 0 -> android.graphics.Paint.Align.LEFT; 240 -> android.graphics.Paint.Align.CENTER; else -> android.graphics.Paint.Align.CENTER }
                    text(v.toString(), x, this.size.height * 0.98f, this.size.height * 0.30f, p.textDim, align = al)
                }
            }
            msg(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.6f).height(60.dp), true)
        }
    }
}

// ------------------------------------------------------------------ 11: glow

@Composable
private fun GlowStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 10.dp, mw * 0.46f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            MiniArc(d * 0.42f, g.fuelF, g.fuelText, "الوقود", g.fuelColor)
            Box(Modifier.size(d)) {
                Canvas(Modifier.fillMaxSize()) {
                    val k = this.size.minDimension / 560f
                    val c = Offset(this.size.width / 2, this.size.height / 2)
                    val f = g.sp().coerceIn(0f, 1f)
                    val col = if (g.over) p.bad else lerp(p.accent2, p.bad, f * f)
                    val r = 250f * k
                    val tl = Offset(c.x - r, c.y - r)
                    val sz = Size(r * 2, r * 2)
                    drawArc(Color.White.copy(alpha = 0.07f), 120f, 300f, false, tl, sz, style = Stroke(30f * k, cap = StrokeCap.Round))
                    if (f > 0.003f) {
                        drawArc(col.copy(alpha = 0.10f), 120f, 300f * f, false, tl, sz, style = Stroke(76f * k, cap = StrokeCap.Round))
                        drawArc(col.copy(alpha = 0.20f), 120f, 300f * f, false, tl, sz, style = Stroke(54f * k, cap = StrokeCap.Round))
                        drawArc(col, 120f, 300f * f, false, tl, sz, style = Stroke(30f * k, cap = StrokeCap.Round))
                    }
                    ringArc(c, 196f * k, 120f, 300f, g.rp(), 10f * k, p.accent, glow = false)
                    text(g.speed.toString(), c.x, c.y + 50f * k, 190f * k, p.text, bold = true)
                    text("km/h", c.x, c.y + 104f * k, 30f * k, p.textDim)
                    text("${g.rpm} rpm", c.x, c.y - 130f * k, 28f * k, p.textDim)
                }
                msg(Modifier.align(Alignment.BottomCenter).width(d * 0.38f).height(d * 0.26f), true)
            }
            MiniArc(d * 0.42f, g.coolF, g.coolText, "الحرارة", g.coolColor)
        }
    }
}

// ------------------------------------------------------------------ 12: triple dials

@Composable
private fun TripleStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        val d = minOf(mh - 16.dp, mw * 0.38f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            NeedleDial(d * 0.78f, g.rp, LIN_RPM, g.rpm.toString(), "x1000 rpm", p.accent, null, p.accent, "", "", "")
            NeedleDial(d, g.sp, LIN_SPEED, g.speed.toString(), "km/h", p.accent2, g.fuelF, g.fuelColor, "E", "F", g.fuelText)
            Column(Modifier.width(d * 0.62f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniArc(d * 0.46f, g.coolF, g.coolText, "الحرارة", g.coolColor)
                msg(Modifier.fillMaxWidth().height(d * 0.30f), true)
            }
        }
    }
}


// ------------------------------------------------------------------ 13: Toyota (two big blue dials, speed + gear in the middle)

private val TOY_BLUE = Color(0xFF2E66E8)
private val TOY_BLUE_HI = Color(0xFF9CCBFF)
private val TOY_RED = Color(0xFFE5322D)

private fun DrawScope.toyDial(c: Offset, r: Float, frac: Float, n: Int, labelOf: (Int) -> String, redFrom: Float) {
    val tl = Offset(c.x - r, c.y - r)
    // soft blue glow inside the dial
    drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x331E50C8)), center = c, radius = r), r, c)
    // blue band (dim) + lit part up to the needle
    val bw = r * 0.07f
    val br = r * 0.93f
    val btl = Offset(c.x - br, c.y - br)
    drawArc(Color(0xFF14337F), 135f, 270f, false, btl, Size(br * 2, br * 2), style = Stroke(bw))
    drawArc(TOY_BLUE, 135f, 270f * frac.coerceIn(0f, 1f), false, btl, Size(br * 2, br * 2), style = Stroke(bw))
    drawArc(TOY_BLUE_HI.copy(alpha = 0.9f), 135f, 270f, false, Offset(c.x - r * 0.985f, c.y - r * 0.985f), Size(r * 1.97f, r * 1.97f), style = Stroke(r * 0.012f))
    // red zone
    if (redFrom < 1f) drawArc(TOY_RED, 135f + 270f * redFrom, 270f * (1f - redFrom), false, Offset(c.x - r * 1.04f, c.y - r * 1.04f), Size(r * 2.08f, r * 2.08f), style = Stroke(r * 0.03f))
    // ticks + numbers
    for (i in 0..n) {
        val f = i / n.toFloat()
        val a = 135f + 270f * f
        val red = f >= redFrom - 0.001f && redFrom < 1f
        drawLine(if (red) TOY_RED else Color.White.copy(alpha = 0.9f), pt(c, a, r * 1.03f), pt(c, a, r * 1.09f), r * 0.012f)
        if (i < n) for (k in 1..3) {
            val a2 = 135f + 270f * (i + k / 4f) / n
            drawLine(Color.White.copy(alpha = 0.45f), pt(c, a2, r * 1.03f), pt(c, a2, r * 1.06f), r * 0.007f)
        }
        val lp = pt(c, a, r * 0.80f)
        text(labelOf(i), lp.x, lp.y + r * 0.035f, r * 0.095f, if (red) TOY_RED else Color.White.copy(alpha = 0.92f))
    }
    // needle
    val na = 135f + 270f * frac.coerceIn(0f, 1f)
    drawLine(TOY_BLUE_HI.copy(alpha = 0.25f), pt(c, na, r * 0.58f), pt(c, na, r * 0.97f), r * 0.05f, StrokeCap.Round)
    drawLine(Color.White, pt(c, na, r * 0.58f), pt(c, na, r * 0.97f), r * 0.022f, StrokeCap.Round)
}

private fun DrawScope.toyBox(x: Float, y: Float, w: Float, h: Float, label: String, value: String, r: Float) {
    drawRoundRect(Color(0xFF0A0D14), Offset(x, y), Size(w, h), CornerRadius(r * 0.03f))
    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(x, y), Size(w, h), CornerRadius(r * 0.03f), style = Stroke(r * 0.006f))
    text(label, x + w * 0.05f, y + h * 0.40f, r * 0.072f, Color.White, bold = true, align = android.graphics.Paint.Align.LEFT)
    text(value, x + w * 0.95f, y + h * 0.84f, r * 0.095f, Color.White, bold = true, align = android.graphics.Paint.Align.RIGHT)
}

@Composable
private fun ToyotaStyle(g: GaugeData, msg: @Composable (Modifier, Boolean) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mh = maxHeight; val mw = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val W = this.size.width; val H = this.size.height
            val r = minOf(H * 0.40f, W * 0.205f)
            val cy = H * 0.54f
            val cl = Offset(W * 0.215f, cy)
            val cr = Offset(W * 0.785f, cy)
            val dim = Color.White.copy(alpha = 0.62f)

            // blue haze through the middle
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x663D7BFF), Color.Transparent), W * 0.28f, W * 0.72f), Offset(W * 0.28f, H * 0.455f), Size(W * 0.44f, H * 0.03f))

            // left: tachometer 0..7 (x1000 r/min)
            toyDial(cl, r, (g.rp() * 8f / 7f), 7, { it.toString() }, 6f / 7f)
            text("x1000", cl.x + r * 0.93f, cl.y + r * 0.80f, r * 0.06f, dim)
            text("r/min", cl.x + r * 0.93f, cl.y + r * 0.88f, r * 0.06f, dim)
            // fuel economy
            val l100 = g.l100
            val eco = ((l100 ?: 0.0) / 40.0).toFloat().coerceIn(0f, 1f)
            val bx = cl.x - r * 0.30f; val bw = r * 0.60f; val by = cl.y - r * 0.18f
            drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(bx, by), Size(bw, r * 0.03f), CornerRadius(r * 0.015f))
            drawRoundRect(Color.White, Offset(bx, by), Size(bw * eco, r * 0.03f), CornerRadius(r * 0.015f))
            text("0", bx, by - r * 0.04f, r * 0.055f, dim); text("20", bx + bw / 2, by - r * 0.04f, r * 0.055f, dim); text("40", bx + bw, by - r * 0.04f, r * 0.055f, dim)
            text("Fuel Economy", cl.x, cl.y + r * 0.04f, r * 0.075f, Color.White, bold = true)
            text(l100?.let { "%.1f".format(it) } ?: "--.-", cl.x - r * 0.08f, cl.y + r * 0.20f, r * 0.12f, Color.White, bold = true)
            text("L/100km", cl.x + r * 0.30f, cl.y + r * 0.20f, r * 0.065f, dim)
            // coolant C ... H
            val tx = cl.x - r * 0.34f; val tw = r * 0.62f; val ty = cl.y + r * 0.62f
            text("C", tx - r * 0.09f, ty + r * 0.03f, r * 0.065f, dim); text("H", tx + tw + r * 0.09f, ty + r * 0.03f, r * 0.065f, dim)
            drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(tx, ty), Size(tw, r * 0.035f), CornerRadius(r * 0.017f))
            drawRoundRect(g.coolColor, Offset(tx, ty), Size(tw * g.coolF, r * 0.035f), CornerRadius(r * 0.017f))
            text(g.coolText, cl.x, ty + r * 0.15f, r * 0.07f, Color.White)

            // right: speedometer 0..260
            toyDial(cr, r, g.sp(), 13, { (it * 20).toString() }, 2f)
            text("km/h", cr.x + r * 0.93f, cr.y + r * 0.84f, r * 0.06f, dim)
            text("Drive Info", cr.x, cr.y - r * 0.40f, r * 0.08f, Color.White, bold = true)
            val boxW = r * 0.92f; val boxH = r * 0.22f; val boxX = cr.x - boxW / 2
            toyBox(boxX, cr.y - r * 0.33f, boxW, boxH, "Trip Distance", "%.1f km".format(g.tripKm), r)
            toyBox(boxX, cr.y - r * 0.07f, boxW, boxH, "Trip Time", g.tripTime, r)
            // fuel: icon, text, 5 segments
            val low = (g.fuel ?: 100) < 15
            val fy = cr.y + r * 0.40f
            drawRoundRect(Color(0xFFFF8A1F), Offset(cr.x - r * 0.40f, fy - r * 0.07f), Size(r * 0.075f, r * 0.10f), CornerRadius(r * 0.012f))
            text(if (low) "Refuel" else "Fuel ${g.fuelText}", cr.x + r * 0.08f, fy + r * 0.02f, r * 0.09f, Color.White, bold = true)
            val sx = cr.x - r * 0.34f; val sw = r * 0.68f; val sy = cr.y + r * 0.60f
            text("E", sx - r * 0.08f, sy + r * 0.03f, r * 0.06f, dim); text("F", sx + sw + r * 0.08f, sy + r * 0.03f, r * 0.06f, dim)
            val lit = kotlin.math.ceil(g.fuelF * 5f).toInt()
            for (i in 0 until 5) {
                val segW = sw / 5f - r * 0.012f
                drawRoundRect(if (i < lit) g.fuelColor else Color.White.copy(alpha = 0.22f), Offset(sx + i * sw / 5f, sy), Size(segW, r * 0.035f), CornerRadius(r * 0.01f))
            }

            // middle: ambient + clock on top, big speed, gear
            text(g.ambient?.let { "$it°C" } ?: "--°C", W * 0.375f, H * 0.12f, r * 0.12f, Color.White)
            text(g.clock, W * 0.625f, H * 0.12f, r * 0.12f, Color.White)
            text(g.speed.toString(), W / 2, H * 0.38f, r * 0.56f, if (g.over) p.bad else Color.White)
            text("km/h", W / 2, H * 0.455f, r * 0.075f, dim)
            text(g.gear, W / 2, H * 0.56f, r * 0.20f, Color.White)
        }
        msg(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).width(mw * 0.24f).height(mh * 0.27f), true)
    }
}


// ------------------------------------------------------------------ 14: twin-dial cluster (drawn from the reference photo)

private val CL_BLUE = Color(0xFF1F5BFF)
private val CL_BLUE_HI = Color(0xFF8CC4FF)
private val CL_RED = Color(0xFFFF2A2A)
private val CL_GREEN = Color(0xFF39E05A)
private val CL_ORANGE = Color(0xFFFF8A1F)

private fun DrawScope.clDial(c: Offset, r: Float, frac: Float, n: Int, labelOf: (Int) -> String, redFrom: Float, lsz: Float) {
    val f = frac.coerceIn(0f, 1f)
    // chrome bezel + dark face with a blue glow at the rim
    drawCircle(Brush.linearGradient(listOf(Color(0xFF5B6573), Color(0xFF12161C), Color(0xFF444C58)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r * 1.07f, c)
    drawCircle(Brush.radialGradient(0f to Color(0xFF05070C), 0.6f to Color(0xFF03050A), 0.9f to Color(0xFF0A1A4A), 1f to Color(0xFF1C44C8), center = Offset(c.x, c.y - r * 0.2f), radius = r * 1.1f), r * 1.03f, c)
    // rim band: dim full ring + lit part up to the needle
    val br = r * 0.95f; val bw = r * 0.07f
    val btl = Offset(c.x - br, c.y - br); val bsz = Size(br * 2, br * 2)
    drawArc(Color(0xFF0D2263), 135f, 270f, false, btl, bsz, style = Stroke(bw))
    if (f > 0.002f) {
        drawArc(CL_BLUE.copy(alpha = 0.30f), 135f, 270f * f, false, btl, bsz, style = Stroke(bw * 2.6f))
        drawArc(Color(0xFF3B7BFF), 135f, 270f * f, false, btl, bsz, style = Stroke(bw))
    }
    if (redFrom < 1f) {
        val rr = r * 0.995f
        drawArc(CL_RED, 135f + 270f * redFrom, 270f * (1f - redFrom), false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(bw * 0.5f))
    }
    // ticks and numbers
    for (i in 0..n) {
        val fr = i / n.toFloat()
        val a = 135f + 270f * fr
        val red = redFrom < 1f && fr >= redFrom - 0.001f
        drawLine(if (red) CL_RED else Color.White, pt(c, a, r * 0.84f), pt(c, a, r * 0.915f), r * 0.016f)
        if (i < n) for (k in 1 until 4) {
            val fr2 = (i + k / 4f) / n
            val a2 = 135f + 270f * fr2
            drawLine((if (redFrom < 1f && fr2 >= redFrom) CL_RED else Color.White).copy(alpha = 0.55f), pt(c, a2, r * 0.875f), pt(c, a2, r * 0.915f), r * 0.007f)
        }
        val lp = pt(c, a, r * 0.70f)
        text(labelOf(i), lp.x, lp.y + lsz * 0.35f, lsz, if (red) CL_RED else Color.White.copy(alpha = 0.95f))
    }
    // tapered needle with glow (inner end stays clear of the info boxes)
    val na = Math.toRadians((135f + 270f * f).toDouble())
    val ux = kotlin.math.cos(na).toFloat(); val uy = kotlin.math.sin(na).toFloat(); val nx = -uy; val ny = ux
    val r0 = r * 0.74f; val r1 = r * 0.945f; val w0 = r * 0.024f; val w1 = r * 0.006f
    val glow = Path().apply {
        moveTo(c.x + ux * r0 + nx * w0 * 2.2f, c.y + uy * r0 + ny * w0 * 2.2f); lineTo(c.x + ux * r1 + nx * w1 * 3f, c.y + uy * r1 + ny * w1 * 3f)
        lineTo(c.x + ux * r1 - nx * w1 * 3f, c.y + uy * r1 - ny * w1 * 3f); lineTo(c.x + ux * r0 - nx * w0 * 2.2f, c.y + uy * r0 - ny * w0 * 2.2f); close()
    }
    drawPath(glow, CL_BLUE_HI.copy(alpha = 0.25f))
    val nd = Path().apply {
        moveTo(c.x + ux * r0 + nx * w0, c.y + uy * r0 + ny * w0); lineTo(c.x + ux * r1 + nx * w1, c.y + uy * r1 + ny * w1)
        lineTo(c.x + ux * r1 - nx * w1, c.y + uy * r1 - ny * w1); lineTo(c.x + ux * r0 - nx * w0, c.y + uy * r0 - ny * w0); close()
    }
    drawPath(nd, Color.White)
    // glass gloss
    drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), startY = c.y - r * 0.96f, endY = c.y - r * 0.04f),
        Offset(c.x - r * 0.78f, c.y - r * 0.96f), Size(r * 1.56f, r * 0.92f))
}

@Composable
private fun PhotoCluster(g: GaugeData) {
    // start-up sweep (needles run to the end and back once)
    val sweep = remember { androidx.compose.animation.core.Animatable(0f) }
    var sweeping by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        sweep.animateTo(1f, androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        sweep.animateTo(0f, androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        sweeping = false
    }
    // demo values (shown automatically when the car is not connected; pause/resume with the button)
    var demoOn by remember { mutableStateOf(!g.connected) }
    val tState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(demoOn) {
        if (demoOn) {
            var last = androidx.compose.runtime.withFrameNanos { it }
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                tState.floatValue += ((now - last) / 1_000_000_000f).coerceAtMost(0.1f); last = now
            }
        }
    }
    val avg = remember(g.tripKm, g.tripTime) {
        val pr = g.tripTime.split(":"); val h = (pr.getOrNull(0)?.toIntOrNull() ?: 0) + (pr.getOrNull(1)?.toIntOrNull() ?: 0) / 60.0
        if (h > 0.01) (g.tripKm / h).toInt() else 0
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            val r = minOf(H * 0.39f, W * 0.185f)
            val cy = H * 0.53f
            val cl = Offset(W * 0.215f, cy); val cr = Offset(W * 0.785f, cy)
            val t = tState.floatValue

            var rpmF = g.rp()
            var spdF = (g.sp() * 260f / 240f).coerceIn(0f, 1f)
            var spdKmh = g.speed
            if (sweeping) { rpmF = sweep.value; spdF = sweep.value; spdKmh = (spdF * 240f).toInt() }
            else if (demoOn) {
                val k = 0.5f + 0.5f * kotlin.math.sin(t * 0.55f)
                spdF = (k * 0.62f).coerceIn(0f, 1f); rpmF = (0.14f + 0.50f * (0.5f + 0.5f * kotlin.math.sin(t * 1.3f)) * (0.4f + k * 0.6f)).coerceIn(0f, 1f)
                spdKmh = (spdF * 240f).toInt()
            }
            val dim = Color.White.copy(alpha = 0.6f)
            val L = android.graphics.Paint.Align.LEFT; val Rt = android.graphics.Paint.Align.RIGHT
            val demoNow = demoOn && !sweeping

            // ---------- left: tachometer 0..8 (x1000), red 7..8
            clDial(cl, r, rpmF, 8, { it.toString() }, 7f / 8f, r * 0.105f)
            text("x1000 r/min", cl.x, cl.y - r * 0.30f + r * 0.02f, r * 0.05f, dim)
            text("ECO", cl.x, cl.y - r * 0.10f + r * 0.04f, r * 0.12f, Color.White, bold = true)
            drawRoundRect(Color.White.copy(alpha = 0.65f), Offset(cl.x - r * 0.24f, cl.y - r * 0.03f), Size(r * 0.48f, r * 0.025f), CornerRadius(r * 0.012f))
            val tx = cl.x - r * 0.34f; val tw = r * 0.60f; val ty = cl.y + r * 0.52f
            text("C", tx - r * 0.05f, ty + r * 0.05f, r * 0.055f, dim, align = Rt)
            drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(tx, ty), Size(tw, r * 0.03f), CornerRadius(r * 0.015f))
            val coolF = if (demoNow) 0.45f else g.coolF
            drawRoundRect(g.coolColor, Offset(tx, ty), Size(tw * coolF, r * 0.03f), CornerRadius(r * 0.015f))
            text("H", tx + tw + r * 0.05f, ty + r * 0.05f, r * 0.055f, dim, align = L)
            val rangeKm = if (demoNow) 349 else g.fuel?.let { it * 545 / 100 }
            text(rangeKm?.let { "$it km" } ?: "-- km", cl.x, ty + r * 0.17f + r * 0.03f, r * 0.095f, Color.White, bold = true)

            // ---------- right: speedometer 0..240
            clDial(cr, r, spdF, 12, { (it * 20).toString() }, 1f, r * 0.095f)
            text("km/h", cr.x, cr.y - r * 0.50f + r * 0.02f, r * 0.05f, dim)
            text("TRIP A", cr.x, cr.y - r * 0.34f + r * 0.03f, r * 0.085f, Color.White, bold = true)
            val bw2 = r * 0.74f; val bx = cr.x - bw2 / 2; val bh = r * 0.215f
            val rows = listOf(Triple("المسافة", "%.1f".format(g.tripKm), "km"), Triple("معدل السرعة", avg.toString(), "km/h"))
            for ((i, row) in rows.withIndex()) {
                val y = cr.y - r * 0.27f + i * (bh + r * 0.045f)
                drawRoundRect(Color(0xFF070B14), Offset(bx, y), Size(bw2, bh), CornerRadius(r * 0.03f))
                drawRoundRect(CL_BLUE_HI.copy(alpha = 0.35f), Offset(bx, y), Size(bw2, bh), CornerRadius(r * 0.03f), style = Stroke(r * 0.005f))
                text(row.first, bx + bw2 - r * 0.04f, y + bh * 0.36f + r * 0.02f, r * 0.058f, Color.White.copy(alpha = 0.85f), align = Rt)
                text(row.third, bx + bw2 - r * 0.04f, y + bh * 0.86f, r * 0.06f, dim, align = Rt)
                text(row.second, bx + bw2 - r * 0.04f - r * 0.012f - row.third.length * r * 0.034f, y + bh * 0.86f, r * 0.10f, Color.White, bold = true, align = Rt)
            }
            val fuelPct = if (demoNow) 18 else g.fuel
            val low = (fuelPct ?: 100) < 15
            val fy = cr.y + r * 0.40f
            val oc = if (low) CL_ORANGE else Color.White.copy(alpha = 0.5f)
            drawRoundRect(oc, Offset(cr.x - r * 0.36f, fy - r * 0.07f), Size(r * 0.065f, r * 0.085f), CornerRadius(r * 0.01f))
            text(if (low) "تزود بوقود" else "الوقود", cr.x + r * 0.08f, fy + r * 0.05f, r * 0.07f, if (low) CL_ORANGE else Color.White.copy(alpha = 0.85f), bold = true)
            if (!low) text("${fuelPct ?: "--"}%", cr.x - r * 0.10f, fy + r * 0.05f, r * 0.07f, Color.White, bold = true, align = Rt)
            val sx = cr.x - r * 0.30f; val sw = r * 0.60f; val sy = cr.y + r * 0.52f
            text("E", sx - r * 0.05f, sy + r * 0.05f, r * 0.055f, dim); text("F", sx + sw + r * 0.05f, sy + r * 0.05f, r * 0.055f, dim)
            val lit = kotlin.math.ceil(((fuelPct ?: 0) / 100f).coerceIn(0f, 1f) * 5f).toInt()
            for (i in 0 until 5) drawRoundRect(if (i < lit) (if (low) CL_ORANGE else CL_BLUE_HI) else Color.White.copy(alpha = 0.2f), Offset(sx + i * sw / 5f, sy), Size(sw / 5f - r * 0.012f, r * 0.032f), CornerRadius(r * 0.008f))

            // ---------- centre screen
            val mx = W / 2
            text(g.ambient?.let { "$it°C" } ?: "23°C", mx - r * 0.52f, H * 0.115f + r * 0.04f, r * 0.11f, Color.White)
            text(g.clock.ifBlank { "--:--" }, mx + r * 0.52f, H * 0.115f + r * 0.04f, r * 0.11f, Color.White)
            drawCircle(CL_GREEN, r * 0.028f, Offset(mx - r * 0.06f, H * 0.10f)); drawCircle(CL_GREEN, r * 0.028f, Offset(mx - r * 0.02f, H * 0.10f))
            drawCircle(Color.White.copy(alpha = 0.5f), r * 0.032f, Offset(mx + r * 0.06f, H * 0.10f))
            text(spdKmh.toString(), mx, H * 0.36f + r * 0.14f, r * 0.42f, if (g.over) CL_RED else Color.White, bold = true)
            text("km/h", mx, H * 0.405f + r * 0.02f, r * 0.07f, dim)
            drawLine(CL_BLUE_HI.copy(alpha = 0.5f), Offset(mx - r * 0.30f, H * 0.43f), Offset(mx + r * 0.30f, H * 0.43f), r * 0.008f)
            text(if (spdKmh < 2) "P" else "D", mx, H * 0.50f + r * 0.055f, r * 0.16f, Color.White, bold = true)
            drawLine(Color.White.copy(alpha = 0.22f), Offset(mx - r * 0.18f, H * 0.62f), Offset(mx - r * 0.07f, H * 0.54f), r * 0.01f)
            drawLine(Color.White.copy(alpha = 0.22f), Offset(mx + r * 0.18f, H * 0.62f), Offset(mx + r * 0.07f, H * 0.54f), r * 0.01f)
        }
        // pause / resume the demo values
        androidx.compose.material3.Text(
            if (demoOn) "⏸ تجربة" else "▶ تجربة",
            color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickable { demoOn = !demoOn }.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

