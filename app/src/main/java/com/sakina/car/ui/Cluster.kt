package com.sakina.car.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.*
import kotlin.math.cos
import kotlin.math.sin

private val SPEED_MARKS = listOf(0, 20, 40, 60, 80, 100, 120, 140, 170, 200, 230, 260)
private val RPM_MARKS = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8)

/** Position (0..1) of [x] along an unevenly spaced scale: marks are evenly spaced on the dial, like the real cluster. */
private fun fracOf(marks: List<Int>, x: Float): Float {
    val n = marks.lastIndex
    if (x <= marks[0]) return 0f
    if (x >= marks[n]) return 1f
    var i = 0
    while (marks[i + 1] < x) i++
    return (i + (x - marks[i]) / (marks[i + 1] - marks[i])) / n
}

private fun DrawScope.text(t: String, x: Float, y: Float, sizePx: Float, color: Color, bold: Boolean = false, align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER) {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true; textSize = sizePx; this.color = color.toArgb(); textAlign = align
        typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
    }
    drawContext.canvas.nativeCanvas.drawText(t, x, y, paint)
}

private fun DrawScope.pt(c: Offset, deg: Float, r: Float) =
    Offset(c.x + r * cos(Math.toRadians(deg.toDouble())).toFloat(), c.y + r * sin(Math.toRadians(deg.toDouble())).toFloat())

/**
 * One round dial in the style of a modern digital cluster: silver rim, glowing progress ring, evenly spaced numbers,
 * a thick glowing needle, and a curved band at the bottom (E/F fuel or C/H coolant).
 */
@Composable
fun ClusterDial(
    size: Dp, marks: List<Int>, frac: Float, unit: String, valueText: String,
    bandIsFuel: Boolean, bandFrac: Float, bandText: String, bandColor: Color, ringColor: Color
) {
    val p = LocalPalette.current
    Canvas(Modifier.size(size)) {
        val k = this.size.minDimension / 560f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        // dial face + rim
        drawCircle(Brush.radialGradient(listOf(p.bgGlow.copy(alpha = 0.55f), Color(0xFF03050A)), center = c, radius = 276f * k), 276f * k, c)
        drawCircle(Color(0x99DCEBF8), 276f * k, c, style = Stroke(3f * k))
        drawCircle(p.accent.copy(alpha = 0.35f), 270f * k, c, style = Stroke(1.5f * k))
        // glowing progress ring (full 270° track + filled part)
        val ringTL = Offset(c.x - 262f * k, c.y - 262f * k); val ringSize = Size(524f * k, 524f * k)
        drawArc(Color.White.copy(alpha = 0.06f), 135f, 270f, false, ringTL, ringSize, style = Stroke(9f * k, cap = StrokeCap.Round))
        if (frac > 0.002f) {
            drawArc(ringColor.copy(alpha = 0.30f), 135f, 270f * frac, false, ringTL, ringSize, style = Stroke(20f * k, cap = StrokeCap.Round))
            drawArc(ringColor, 135f, 270f * frac, false, ringTL, ringSize, style = Stroke(9f * k, cap = StrokeCap.Round))
        }
        // inner dark circle
        drawCircle(Color(0xFF03060B), 168f * k, c)
        drawCircle(Color.White.copy(alpha = 0.16f), 168f * k, c, style = Stroke(2f * k))
        // ticks and numbers
        val n = marks.lastIndex
        for (i in 0..n) {
            val a = 135f + 270f * i / n
            drawLine(Color.White.copy(alpha = 0.95f), pt(c, a, 166f * k), pt(c, a, 144f * k), 3.4f * k)
            val lp = pt(c, a, 216f * k)
            text(marks[i].toString(), lp.x, lp.y + 12f * k, 35f * k, p.text)
            if (i < n) for (j in 1..3) {
                val b = a + (270f / n) * j / 4
                drawLine(Color.White.copy(alpha = 0.65f), pt(c, b, 166f * k), pt(c, b, 154f * k), 1.7f * k)
            }
        }
        // needle: glow + body
        rotate(135f + 270f * frac, c) {
            val body = Path().apply {
                moveTo(c.x - 30f * k, c.y - 5f * k); lineTo(c.x + 238f * k, c.y - 1.8f * k)
                lineTo(c.x + 238f * k, c.y + 1.8f * k); lineTo(c.x - 30f * k, c.y + 5f * k); close()
            }
            drawLine(ringColor.copy(alpha = 0.35f), Offset(c.x - 30f * k, c.y), Offset(c.x + 238f * k, c.y), 14f * k, StrokeCap.Round)
            drawPath(body, ringColor)
        }
        drawCircle(Color(0xFF03060B), 28f * k, c)
        drawCircle(ringColor, 28f * k, c, style = Stroke(2.5f * k))
        text(unit, c.x, c.y + 66f * k, 22f * k, p.text)
        text(valueText, c.x, c.y + 112f * k, 46f * k, p.text, bold = true)
        // bottom band (fuel E/F or coolant C/H)
        val bandTL = Offset(c.x - 186f * k, c.y - 186f * k); val bandSize = Size(372f * k, 372f * k)
        drawArc(Color.White.copy(alpha = 0.14f), 113f, -46f, false, bandTL, bandSize, style = Stroke(6f * k, cap = StrokeCap.Round))
        drawArc(bandColor, 113f, -46f * bandFrac.coerceIn(0.01f, 1f), false, bandTL, bandSize, style = Stroke(6f * k, cap = StrokeCap.Round))
        val e = pt(c, 119f, 204f * k); val f = pt(c, 61f, 204f * k)
        text(if (bandIsFuel) "E" else "C", e.x, e.y + 9f * k, 25f * k, p.text)
        text(if (bandIsFuel) "F" else "H", f.x, f.y + 9f * k, 25f * k, p.text)
        text(bandText, c.x + 30f * k, c.y + 188f * k, 27f * k, p.text, bold = false)
    }
}

@Composable
fun GaugesScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val s by vm.state.collectAsState()
    val cfg by vm.settings.flow.collectAsState()
    val trips by vm.trips.collectAsState()
    val beltPhase by vm.beltPhase.collectAsState()
    val modeEvent by vm.modeEvent.collectAsState()

    // needles sweep to the end and back when the drive mode changes
    val sweep = remember { Animatable(0f) }
    var sweeping by remember { mutableStateOf(false) }
    LaunchedEffect(modeEvent) {
        if (modeEvent > 0) {
            sweeping = true
            sweep.snapTo(0f); sweep.animateTo(1f, tween(800, easing = FastOutSlowInEasing)); sweep.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
            sweeping = false
        }
    }
    val speedF by animateFloatAsState(fracOf(SPEED_MARKS, s.speedKmh.toFloat()), tween(250, easing = LinearEasing), label = "spd")
    val rpmF by animateFloatAsState(fracOf(RPM_MARKS, s.rpm / 1000f), tween(250, easing = LinearEasing), label = "rpm")
    val overLimit = cfg.speedLimit > 0 && s.speedKmh > cfg.speedLimit
    val fuel = s.fuelPct
    val cool = s.coolantC

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { ScreenHeader("العداد", back) }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF04070C)).border(1.dp, p.border, RoundedCornerShape(30.dp))) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val dial = minOf(maxHeight - 24.dp, maxWidth * 0.34f)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        ClusterDial(
                            size = dial, marks = SPEED_MARKS, frac = if (sweeping) sweep.value else speedF, unit = "km/h",
                            valueText = s.speedKmh.toString(), bandIsFuel = true,
                            bandFrac = (fuel ?: 0) / 100f, bandText = fuel?.let { "${it * 545 / 100} km" } ?: "--- km",
                            bandColor = if ((fuel ?: 100) < cfg.lowFuelPct) p.warn else p.accent2,
                            ringColor = if (overLimit) p.bad else p.accent2
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            ClusterCenter(vm, s, cfg, trips.a, beltPhase, Modifier.width(dial * 0.78f).height(dial))
                        }
                        ClusterDial(
                            size = dial, marks = RPM_MARKS, frac = if (sweeping) sweep.value else rpmF, unit = "x1000rpm",
                            valueText = s.rpm.toString(), bandIsFuel = false,
                            bandFrac = ((cool ?: 50) - 50) / 70f, bandText = cool?.let { "$it°" } ?: "--",
                            bandColor = if ((cool ?: 0) >= cfg.maxCoolantC) p.bad else p.accent2,
                            ringColor = if (s.rpm > 6500) p.bad else p.accent2
                        )
                    }
                    if (s.gear == null || s.gear == Gear.P) {
                        Box(Modifier.align(Alignment.BottomStart).padding(16.dp).size(46.dp).border(3.dp, p.bad, CircleShape), contentAlignment = Alignment.Center) {
                            Text("P", color = p.bad, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

/** Middle panel: warning lights on top, a message area, and the ambient temperature | gear | Trip A strip. */
@Composable
private fun ClusterCenter(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, tripA: Double, beltPhase: Int, modifier: Modifier) {
    val p = LocalPalette.current
    val oilLeft = vm.oilLeftKm(); val gearLeft = vm.gearOilLeftKm()
    val hot = (s.coolantC ?: 0) >= cfg.maxCoolantC
    val lowFuel = (s.fuelPct ?: 100) <= cfg.lowFuelPct

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        // top: lights
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
            Icon(Icons.Rounded.Highlight, null, tint = p.good, modifier = Modifier.size(30.dp))
            s.cruise?.takeIf { it.active }?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, null, tint = p.good, modifier = Modifier.size(28.dp))
                    Text("${it.setSpeed ?: ""}", color = p.text, fontSize = 14.sp)
                }
            }
            s.lane?.let { Icon(Icons.AutoMirrored.Rounded.AltRoute, null, tint = if (it.warning) p.bad else if (it.enabled) p.good else p.textDim, modifier = Modifier.size(28.dp)) }
            if (beltPhase > 0) Blinking(beltPhase) { Icon(Icons.Rounded.EventSeat, null, tint = p.bad, modifier = Modifier.size(30.dp)) }
            TelltaleRow(s.dtcs, 30.dp)
        }
        // message area
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)
                .border(1.dp, p.accent.copy(alpha = 0.4f), RoundedCornerShape(2.dp)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            val fault = faultSystems(s.dtcs).firstOrNull()
            val (title, sub, col) = when {
                beltPhase > 0 -> Triple("اربط حزام الأمان", "يوجد راكب بدون حزام", p.bad)
                hot -> Triple("حرارة المحرك مرتفعة جدًا", "توقّف في مكان آمن وأطفئ المحرك", p.bad)
                fault != null -> Triple("عطل في ${fault.ar}", s.dtcs.first { it.system == fault }.titleAr, faultColor(fault))
                oilLeft <= 0 -> Triple("حان موعد غيار زيت المحرك", null, p.warn)
                gearLeft <= 0 -> Triple("حان موعد غيار زيت القير", null, p.warn)
                lowFuel -> Triple("مستوى الوقود منخفض", "قم بالتزود بالوقود", p.warn)
                s.cruise?.active == true -> Triple("مثبّت السرعة", "${s.cruise?.setSpeed ?: "--"} km/h", p.good)
                else -> Triple("مستوى الوقود", s.fuelPct?.let { "الوقود $it٪ · المدى ${it * 545 / 100} كم" }, p.accent2)
            }
            Icon(Icons.Rounded.LocalGasStation.takeIf { fault == null && !hot && beltPhase == 0 } ?: Icons.Rounded.Warning, null, tint = col, modifier = Modifier.size(44.dp))
            Text(title, color = col, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, color = p.text.copy(alpha = 0.9f), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        // bottom strip
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text("${s.ambientC ?: "--"}°C", color = p.text, fontSize = 20.sp)
                Text(s.gearText() ?: "P", color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("${tripA.toInt()} km", color = p.text, fontSize = 20.sp)
            }
        }
    }
}
