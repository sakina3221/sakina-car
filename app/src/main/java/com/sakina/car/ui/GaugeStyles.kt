package com.sakina.car.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** Names shown in the style picker. Index = SettingsData.gaugeStyle. 0..2 live in Cluster.kt, 3..12 are drawn here. */
val GAUGE_STYLE_NAMES = listOf(
    "كلاسيك", "نيون", "رياضي",
    "حلقات", "رقمي", "نصف دائرة", "HUD", "إشعاع", "متداخل", "تناظري", "سباق", "توهج", "ثلاثي"
)

/** Everything a gauge style needs. [sp] / [rp] are smoothed 0..1 values (speed 0..260 km/h, rpm 0..8000), read inside draw blocks. */
class GaugeData(
    val sp: () -> Float, val rp: () -> Float,
    val speed: Int, val rpm: Int, val fuel: Int?, val cool: Int?,
    val over: Boolean, val fuelColor: Color, val coolColor: Color, val ring: Color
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
