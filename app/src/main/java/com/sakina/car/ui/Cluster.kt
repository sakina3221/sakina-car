package com.sakina.car.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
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

private val sharedPaint = android.graphics.Paint().apply { isAntiAlias = true }

internal fun DrawScope.text(t: String, x: Float, y: Float, sizePx: Float, color: Color, bold: Boolean = false, align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER) {
    val paint = sharedPaint
    paint.textSize = sizePx; paint.color = color.toArgb(); paint.textAlign = align
    paint.typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
    drawContext.canvas.nativeCanvas.drawText(t, x, y, paint)
}

internal fun DrawScope.pt(c: Offset, deg: Float, r: Float) =
    Offset(c.x + r * cos(Math.toRadians(deg.toDouble())).toFloat(), c.y + r * sin(Math.toRadians(deg.toDouble())).toFloat())

/**
 * Moves toward [target] a little on every screen frame (exponential smoothing), so needles glide instead of jumping
 * between readings, and still catch up fast when you press the pedal. Read the returned state inside a draw block
 * so only the canvas redraws.
 */
@Composable
fun rememberSmooth(target: Float, tau: Float = 0.085f): State<Float> {
    val cur = remember { mutableFloatStateOf(target) }
    val goal = rememberUpdatedState(target)
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.1f); last = now
            val d = goal.value - cur.floatValue
            if (kotlin.math.abs(d) > 0.0002f) cur.floatValue += d * (1f - kotlin.math.exp(-dt / tau))
            else if (d != 0f) cur.floatValue = goal.value
        }
    }
    return remember { object : State<Float> { override val value: Float get() = cur.floatValue } }
}

private fun DrawScope.band(c: Offset, k: Float, p: Palette, isFuel: Boolean, bandFrac: Float, bandText: String, bandColor: Color) {
    // sits low in the open gap at the bottom of the dial, close to the rim, with E/F (C/H) under the two ends
    val r = 232f * k
    val tl = Offset(c.x - r, c.y - r); val sz = Size(r * 2, r * 2)
    drawArc(Color.White.copy(alpha = 0.16f), 120f, -60f, false, tl, sz, style = Stroke(7f * k, cap = StrokeCap.Round))
    drawArc(bandColor, 120f, -60f * bandFrac.coerceIn(0.01f, 1f), false, tl, sz, style = Stroke(7f * k, cap = StrokeCap.Round))
    val e = pt(c, 120f, r); val f = pt(c, 60f, r)
    text(if (isFuel) "E" else "C", e.x - 4f * k, e.y + 32f * k, 24f * k, p.text)
    text(if (isFuel) "F" else "H", f.x + 4f * k, f.y + 32f * k, 24f * k, p.text)
    text(bandText, c.x, c.y + 207f * k, 27f * k, p.text)
}

/** Style 1 (classic): silver rim, glowing ring, thick needle. */
@Composable
fun ClusterDial(
    size: Dp, marks: List<Int>, frac: () -> Float, unit: String, valueText: String,
    bandIsFuel: Boolean, bandFrac: Float, bandText: String, bandColor: Color, ringColor: Color
) {
    val p = LocalPalette.current
    Canvas(Modifier.size(size)) {
        val f = frac().coerceIn(0f, 1f)
        val k = this.size.minDimension / 560f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        drawCircle(Brush.radialGradient(listOf(p.bgGlow.copy(alpha = 0.55f), Color(0xFF03050A)), center = c, radius = 276f * k), 276f * k, c)
        drawCircle(Color(0x99DCEBF8), 276f * k, c, style = Stroke(3f * k))
        drawCircle(p.accent.copy(alpha = 0.35f), 270f * k, c, style = Stroke(1.5f * k))
        val ringTL = Offset(c.x - 262f * k, c.y - 262f * k); val ringSize = Size(524f * k, 524f * k)
        drawArc(Color.White.copy(alpha = 0.06f), 135f, 270f, false, ringTL, ringSize, style = Stroke(9f * k, cap = StrokeCap.Round))
        if (f > 0.002f) {
            drawArc(ringColor.copy(alpha = 0.30f), 135f, 270f * f, false, ringTL, ringSize, style = Stroke(20f * k, cap = StrokeCap.Round))
            drawArc(ringColor, 135f, 270f * f, false, ringTL, ringSize, style = Stroke(9f * k, cap = StrokeCap.Round))
        }
        drawCircle(Color(0xFF03060B), 168f * k, c)
        drawCircle(Color.White.copy(alpha = 0.16f), 168f * k, c, style = Stroke(2f * k))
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
        rotate(135f + 270f * f, c) {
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
        band(c, k, p, bandIsFuel, bandFrac, bandText, bandColor)
    }
}

/** Style 2 (neon): a ring of glowing segments that light up with the value, big number in the middle, no needle. */
@Composable
fun NeonDial(
    size: Dp, marks: List<Int>, frac: () -> Float, unit: String, valueText: String, redFrom: Float,
    bandIsFuel: Boolean, bandFrac: Float, bandText: String, bandColor: Color, ringColor: Color
) {
    val p = LocalPalette.current
    Canvas(Modifier.size(size)) {
        val f = frac().coerceIn(0f, 1f)
        val k = this.size.minDimension / 560f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        drawCircle(Brush.radialGradient(listOf(p.bgGlow.copy(alpha = 0.30f), Color(0xFF020409)), center = c, radius = 276f * k), 276f * k, c)
        val tl = Offset(c.x - 246f * k, c.y - 246f * k); val rs = Size(492f * k, 492f * k)
        val n = 60
        val seg = 270f / n * 0.64f
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val a0 = 135f + 270f * i / n
            val lit = t <= f
            val col = when { t >= redFrom -> p.bad; t >= redFrom - 0.12f -> p.warn; else -> ringColor }
            if (lit) {
                drawArc(col.copy(alpha = 0.22f), a0, seg, false, tl, rs, style = Stroke(44f * k))
                drawArc(col, a0, seg, false, tl, rs, style = Stroke(26f * k))
            } else {
                drawArc(Color.White.copy(alpha = 0.07f), a0, seg, false, tl, rs, style = Stroke(18f * k))
            }
        }
        val nm = marks.lastIndex
        for (i in 0..nm) {
            val a = 135f + 270f * i / nm
            val lp = pt(c, a, 196f * k)
            text(marks[i].toString(), lp.x, lp.y + 10f * k, 28f * k, p.text.copy(alpha = 0.8f))
        }
        drawCircle(Color.White, 8f * k, pt(c, 135f + 270f * f, 246f * k))
        text(valueText, c.x, c.y + 38f * k, 130f * k, p.text, bold = true)
        text(unit, c.x, c.y + 92f * k, 26f * k, p.textDim)
        band(c, k, p, bandIsFuel, bandFrac, bandText, bandColor)
    }
}

/** Style 3 (sport): a wide strip of shift-light segments for the RPM. */
@Composable
fun RpmStrip(frac: () -> Float, rpm: Int, modifier: Modifier) {
    val p = LocalPalette.current
    Canvas(modifier) {
        val f = frac().coerceIn(0f, 1f)
        val n = 48
        val gap = 5f
        val w = (size.width - gap * (n - 1)) / n
        val h = size.height * 0.52f
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val x = i * (w + gap)
            val col = when { t >= 0.82f -> p.bad; t >= 0.70f -> p.warn; else -> p.accent2 }
            val lit = t <= f
            if (lit) drawRoundRect(col.copy(alpha = 0.25f), Offset(x - 2f, -2f), Size(w + 4f, h + 4f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawRoundRect(if (lit) col else Color.White.copy(alpha = 0.07f), Offset(x, 0f), Size(w, h), androidx.compose.ui.geometry.CornerRadius(5f))
        }
        for (i in 0..8) {
            val x = (size.width - 0f) * i / 8f
            val ax = when (i) { 0 -> android.graphics.Paint.Align.LEFT; 8 -> android.graphics.Paint.Align.RIGHT; else -> android.graphics.Paint.Align.CENTER }
            text(i.toString(), x, size.height * 0.95f, size.height * 0.26f, p.text.copy(alpha = 0.85f), align = ax)
        }
    }
}

/** Small round gauge for fuel / coolant in the sport layout. */
@Composable
fun MiniArc(size: Dp, frac: Float, valueText: String, label: String, color: Color) {
    val p = LocalPalette.current
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(500), label = "mini")
    Canvas(Modifier.size(size)) {
        val k = this.size.minDimension / 300f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val tl = Offset(c.x - 128f * k, c.y - 128f * k); val sz = Size(256f * k, 256f * k)
        drawArc(Color.White.copy(alpha = 0.08f), 135f, 270f, false, tl, sz, style = Stroke(20f * k, cap = StrokeCap.Round))
        if (f > 0.003f) {
            drawArc(color.copy(alpha = 0.28f), 135f, 270f * f, false, tl, sz, style = Stroke(34f * k, cap = StrokeCap.Round))
            drawArc(color, 135f, 270f * f, false, tl, sz, style = Stroke(20f * k, cap = StrokeCap.Round))
        }
        text(valueText, c.x, c.y + 22f * k, 70f * k, p.text, bold = true)
        text(label, c.x, c.y + 82f * k, 30f * k, p.textDim)
    }
}

@Composable
private fun StyleChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(if (selected) p.accent else p.panel).border(1.dp, if (selected) p.accent else p.border, shape)
        .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(text, color = if (selected) Color.Black else p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
    val count = GAUGE_STYLE_NAMES.size
    val style = cfg.gaugeStyle.coerceIn(0, count - 1)
    var picker by remember { mutableStateOf(false) }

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
    // smooth + quick: the needle chases the newest reading on every screen frame
    val speedS = rememberSmooth(fracOf(SPEED_MARKS, s.speedKmh.toFloat()), 0.09f)
    val rpmS = rememberSmooth(fracOf(RPM_MARKS, s.rpm / 1000f), 0.06f)
    val speedL = rememberSmooth(s.speedKmh / 260f, 0.09f)
    val rpmL = rememberSmooth(s.rpm / 8000f, 0.06f)
    val speedF: () -> Float = { if (sweeping) sweep.value else speedS.value }
    val rpmF: () -> Float = { if (sweeping) sweep.value else rpmS.value }
    val speedLF: () -> Float = { if (sweeping) sweep.value else speedL.value }
    val rpmLF: () -> Float = { if (sweeping) sweep.value else rpmL.value }
    val overLimit = cfg.speedLimit > 0 && s.speedKmh > cfg.speedLimit
    val signLimit = if (cfg.speedLimit > 0) cfg.speedLimit else 120
    val fuel = s.fuelPct
    val cool = s.coolantC
    val fuelColor = if ((fuel ?: 100) < cfg.lowFuelPct) p.warn else p.accent2
    val coolColor = if ((cool ?: 0) >= cfg.maxCoolantC) p.bad else p.accent2

    val msgSlot: @Composable (Modifier, Boolean) -> Unit = { m, compact ->
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ClusterMessageBox(vm, s, cfg, beltPhase, m, compact)
        }
    }
    val clockText by produceState("") { while (true) { value = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")); delay(10_000) } }
    val openedAt = remember { System.currentTimeMillis() }
    val tripMin by produceState(0) { while (true) { value = ((System.currentTimeMillis() - openedAt) / 60000).toInt(); delay(15_000) } }
    val tm = s.runtimeMin ?: tripMin
    val tripTimeText = "%02d:%02d".format(tm / 60, tm % 60)
    val gd = GaugeData(
        sp = speedLF, rp = rpmLF, speed = s.speedKmh, rpm = s.rpm, fuel = fuel, cool = cool,
        over = overLimit, fuelColor = fuelColor, coolColor = coolColor, ring = if (overLimit) p.bad else p.accent2,
        ambient = s.ambientC, clock = clockText, tripKm = trips.a, tripTime = tripTimeText,
        gear = if (s.speedKmh < 2) "P" else "D", connected = s.connected,
        l100 = s.mafGs?.let { if (s.speedKmh >= 5) it * 0.3309 / s.speedKmh * 100.0 else null }
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ScreenHeader("العداد", back) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(p.panel).border(1.dp, p.border, CircleShape)
                        .clickable { vm.update { c -> c.copy(gaugeStyle = (style + 1) % count) } }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ChevronLeft, null, tint = p.text)
                    }
                    Chip(GAUGE_STYLE_NAMES[style], Icons.Rounded.Palette, p.accent, bold = "${style + 1}/$count", onClick = { picker = !picker })
                    Box(Modifier.size(44.dp).clip(CircleShape).background(p.panel).border(1.dp, p.border, CircleShape)
                        .clickable { vm.update { c -> c.copy(gaugeStyle = (style - 1 + count) % count) } }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ChevronRight, null, tint = p.text)
                    }
                }
            }
            if (picker) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GAUGE_STYLE_NAMES.forEachIndexed { i, n ->
                        StyleChip("${i + 1}. $n", i == style) { vm.update { c -> c.copy(gaugeStyle = i) } }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF04070C)).border(1.dp, p.border, RoundedCornerShape(30.dp))) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val mh = maxHeight; val mw = maxWidth
                    if (style >= 3) {
                        ExtraGauge(style, gd, msgSlot)
                    } else if (style == 2) {
                        // ---- sport layout: shift-light strip on top, fuel | huge speed | coolant below
                        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            RpmStrip(rpmF, s.rpm, Modifier.fillMaxWidth().height(74.dp))
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                val mini = minOf(mh * 0.42f, mw * 0.2f)
                                MiniArc(mini, (fuel ?: 0) / 100f, fuel?.let { "$it%" } ?: "--", "الوقود", fuelColor)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text(s.speedKmh.toString(), color = if (overLimit) p.bad else p.text, fontSize = (mh.value * 0.30f).sp, fontWeight = FontWeight.Black)
                                    Text("km/h   ·   ${s.rpm} rpm", color = p.textDim, fontSize = 20.sp)
                                    msgSlot(Modifier.fillMaxWidth(0.8f).height(mh * 0.28f), false)
                                }
                                MiniArc(mini, ((cool ?: 50) - 50) / 70f, cool?.let { "$it°" } ?: "--", "الحرارة", coolColor)
                            }
                        }
                    } else {
                        val dial = minOf(mh - 24.dp, mw * 0.34f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            val spdBand = fuel?.let { "${it * 545 / 100} km" } ?: "--- km"
                            val rpmBand = cool?.let { "$it°" } ?: "--"
                            if (style == 0) ClusterDial(
                                size = dial, marks = SPEED_MARKS, frac = speedF, unit = "km/h", valueText = s.speedKmh.toString(), bandIsFuel = true,
                                bandFrac = (fuel ?: 0) / 100f, bandText = spdBand, bandColor = fuelColor, ringColor = if (overLimit) p.bad else p.accent2
                            ) else NeonDial(
                                size = dial, marks = SPEED_MARKS, frac = speedF, unit = "km/h", valueText = s.speedKmh.toString(), redFrom = 2f, bandIsFuel = true,
                                bandFrac = (fuel ?: 0) / 100f, bandText = spdBand, bandColor = fuelColor, ringColor = if (overLimit) p.bad else p.accent2
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                ClusterCenter(vm, s, cfg, trips.a, beltPhase, Modifier.width(dial * 0.78f).height(dial))
                            }
                            if (style == 0) ClusterDial(
                                size = dial, marks = RPM_MARKS, frac = rpmF, unit = "x1000rpm", valueText = s.rpm.toString(), bandIsFuel = false,
                                bandFrac = ((cool ?: 50) - 50) / 70f, bandText = rpmBand, bandColor = coolColor, ringColor = if (s.rpm > 6500) p.bad else p.accent2
                            ) else NeonDial(
                                size = dial, marks = RPM_MARKS, frac = rpmF, unit = "x1000rpm", valueText = s.rpm.toString(), redFrom = 0.82f, bandIsFuel = false,
                                bandFrac = ((cool ?: 50) - 50) / 70f, bandText = rpmBand, bandColor = coolColor, ringColor = p.accent2
                            )
                        }
                    }
                }
                // round sign: blinks fast for 6 seconds at the limit, then stays until the speed drops below it
                SpeedSign(s.speedKmh, signLimit, Modifier.align(Alignment.TopEnd).padding(16.dp))
            }
        }
    }
}


/** The framed message area (belt / overheating / fault / service due / fuel / cruise). [compact] = one slim row. */
@Composable
fun ClusterMessageBox(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, beltPhase: Int, modifier: Modifier, compact: Boolean = false) {
    val p = LocalPalette.current
    val oilLeft = vm.oilLeftKm(); val gearLeft = vm.gearOilLeftKm()
    val hot = (s.coolantC ?: 0) >= cfg.maxCoolantC
    val lowFuel = (s.fuelPct ?: 100) <= cfg.lowFuelPct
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
    val icon = if (fault == null && !hot && beltPhase == 0) Icons.Rounded.LocalGasStation else Icons.Rounded.Warning
    val frame = RoundedCornerShape(4.dp)
    if (compact) {
        Row(
            modifier.border(1.dp, p.accent.copy(alpha = 0.4f), frame).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
        ) {
            Icon(icon, null, tint = col, modifier = Modifier.size(30.dp))
            Column(verticalArrangement = Arrangement.Center) {
                Text(title, color = col, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (sub != null) Text(sub, color = p.text.copy(alpha = 0.9f), fontSize = 11.sp, maxLines = 1)
            }
        }
    } else {
        Column(
            modifier.padding(vertical = 8.dp).border(1.dp, p.accent.copy(alpha = 0.4f), frame).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = col, modifier = Modifier.size(44.dp))
            Text(title, color = col, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, color = p.text.copy(alpha = 0.9f), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Middle panel: warning lights on top, a message area, and the ambient temperature | gear | Trip A strip. */
@Composable
private fun ClusterCenter(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, tripA: Double, beltPhase: Int, modifier: Modifier) {
    val p = LocalPalette.current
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
        ClusterMessageBox(vm, s, cfg, beltPhase, Modifier.fillMaxWidth().weight(1f))
        // bottom strip
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text("${s.ambientC ?: "--"}°C", color = p.text, fontSize = 20.sp)
                Text("${tripA.toInt()} km", color = p.text, fontSize = 20.sp)
            }
        }
    }
}
