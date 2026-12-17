package com.sakina.car.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    alt: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalPalette.current
    var m = modifier.clip(shape).background(if (alt) p.panelAlt else p.panel).border(1.dp, p.border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m, content = content)
}

@Composable
fun Chip(
    text: String, icon: ImageVector? = null, tint: Color = LocalPalette.current.textDim,
    bold: String? = null, onClick: (() -> Unit)? = null
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(50)
    var m = Modifier.clip(shape).background(p.panel).border(1.dp, p.border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        if (bold != null) Text(bold, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(text, color = p.textDim, fontSize = 13.sp)
    }
}

@Composable
fun StatTile(
    label: String, value: String, unit: String, icon: ImageVector, progress: Float?, barColor: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    Panel(modifier, alt = true, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = barColor, modifier = Modifier.size(16.dp))
                Text(label, color = p.textDim, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                Text(unit, color = p.textDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
            }
            if (progress != null) {
                val a by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "bar")
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(p.border)) {
                    Box(Modifier.fillMaxWidth(a).fillMaxHeight().clip(CircleShape).background(barColor))
                }
            }
        }
    }
}

@Composable
fun DockItem(label: String, icon: ImageVector, c1: Color, c2: Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(c1, c2))),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
        Text(label, color = p.textDim, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** Icon that blinks: speed 0 = steady, 1 = slow, 2 = fast. */
@Composable
fun Blinking(speed: Int, content: @Composable () -> Unit) {
    val t = rememberInfiniteTransition(label = "blink")
    val period = if (speed == 1) 1100 else 300
    val a by t.animateFloat(
        1f, 0.15f,
        infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Reverse), label = "a"
    )
    Box(Modifier.alpha(if (speed == 0) 1f else a)) { content() }
}

/** Smooth analog gauge with ticks and a needle. */
@Composable
fun ArcGauge(
    value: Float, min: Float, max: Float, major: Float, label: String, unit: String,
    accent: Color, modifier: Modifier = Modifier, limit: Float? = null, valueText: String = value.toInt().toString(),
    size: Dp = 320.dp
) {
    val p = LocalPalette.current
    val anim by animateFloatAsState(
        value.coerceIn(min, max),
        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow + 60f), label = "gauge"
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * 0.055f
            val inset = stroke * 1.4f
            val arc = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val start = 135f; val sweep = 270f
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val r = arc.width / 2
            drawArc(p.border, start, sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            val frac = (anim - min) / (max - min)
            drawArc(
                Brush.sweepGradient(listOf(accent.copy(alpha = 0.35f), accent), c),
                start, sweep * frac.coerceAtLeast(0.002f), false, Offset(inset, inset), arc,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            // ticks
            val steps = ((max - min) / major).toInt()
            for (i in 0..steps) {
                val a = Math.toRadians((start + sweep * i / steps).toDouble())
                val r1 = r - stroke * 1.2f; val r2 = r - stroke * 2.2f
                drawLine(p.textDim, c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()),
                    c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()), strokeWidth = 3f)
            }
            // speed-limit marker
            limit?.let {
                val a = Math.toRadians((start + sweep * ((it - min) / (max - min))).toDouble())
                drawLine(p.bad, c + Offset((cos(a) * (r + stroke)).toFloat(), (sin(a) * (r + stroke)).toFloat()),
                    c + Offset((cos(a) * (r - stroke * 2.6f)).toFloat(), (sin(a) * (r - stroke * 2.6f)).toFloat()), strokeWidth = 8f, cap = StrokeCap.Round)
            }
            // needle
            val na = Math.toRadians((start + sweep * frac).toDouble())
            drawLine(accent, c, c + Offset((cos(na) * r * 0.72f).toFloat(), (sin(na) * r * 0.72f).toFloat()), strokeWidth = 7f, cap = StrokeCap.Round)
            drawCircle(p.panel, radius = stroke * 1.5f, center = c)
            drawCircle(accent, radius = stroke * 0.8f, center = c)
        }
        Column(Modifier.padding(top = size * 0.5f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valueText, color = p.text, fontSize = (size.value * 0.16f).sp, fontWeight = FontWeight.Bold)
            Text(unit, color = p.textDim, fontSize = (size.value * 0.05f).sp)
            Text(label, color = accent, fontSize = (size.value * 0.055f).sp, fontWeight = FontWeight.Medium)
        }
    }
}
