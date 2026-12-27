package com.sakina.car.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Text

/** Saudi plate letters: Arabic letter -> the Latin letter printed under it. */
val PLATE_LETTERS = linkedMapOf(
    'ا' to 'A', 'ب' to 'B', 'ح' to 'J', 'د' to 'D', 'ر' to 'R', 'س' to 'S', 'ص' to 'X', 'ط' to 'T', 'ع' to 'E',
    'ق' to 'G', 'ك' to 'K', 'ل' to 'L', 'م' to 'Z', 'ن' to 'N', 'ه' to 'H', 'و' to 'U', 'ى' to 'V'
)
val PLATE_SHAPES = listOf("عادية (4 خانات)", "طويلة · نخلة وسيفين", "طويلة · أسود", "طويلة · بدون شعار")

fun plateCleanLetters(s: String): String = s.map { c -> when (c) { 'أ', 'إ', 'آ' -> 'ا'; 'ي' -> 'ى'; 'ة' -> 'ه'; else -> PLATE_LETTERS.entries.firstOrNull { it.value == c.uppercaseChar() }?.key ?: c } }
    .filter { it in PLATE_LETTERS }.take(3).joinToString("")
fun plateCleanDigits(s: String): String = s.map { c -> if (c in '٠'..'٩') ('0' + (c - '٠')) else c }.filter { it in '0'..'9' }.take(4).joinToString("")
private fun arDigits(s: String) = s.map { if (it in '0'..'9') ('٠' + (it - '0')) else it }.joinToString("")

@Composable
private fun Emblem(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val sw = w * 0.07f
        // palm: trunk + fronds
        drawLine(color, Offset(w * .5f, h * .62f), Offset(w * .5f, h * .22f), sw, StrokeCap.Round)
        for ((dx, dy) in listOf(-.30f to .16f, -.20f to .02f, .0f to -.06f, .20f to .02f, .30f to .16f))
            drawLine(color, Offset(w * .5f, h * .26f), Offset(w * (.5f + dx), h * (.26f + dy + .12f)), sw * .9f, StrokeCap.Round)
        // crossed swords
        val p1 = Path().apply { moveTo(w * .12f, h * .98f); quadraticBezierTo(w * .45f, h * .62f, w * .92f, h * .74f) }
        val p2 = Path().apply { moveTo(w * .88f, h * .98f); quadraticBezierTo(w * .55f, h * .62f, w * .08f, h * .74f) }
        drawPath(p1, color, style = Stroke(sw, cap = StrokeCap.Round)); drawPath(p2, color, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
private fun KsaStrip(h: Dp, fs: TextUnit) {
    Column(
        Modifier.fillMaxHeight().width(h * 0.30f).padding(vertical = h * 0.04f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Emblem(Color.Black, Modifier.size(h * 0.20f))
        Text("السعودية", color = Color.Black, fontSize = fs * 0.42f, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("K\nS\nA", color = Color.Black, fontSize = fs * 0.5f, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = fs * 0.55f)
        Box(Modifier.size(h * 0.08f).clip(CircleShape).background(Color.Black))
    }
}

/** A Saudi licence plate drawn on screen. [height] is the plate height. */
@Composable
fun PlateView(shape: Int, letters: String, digits: String, height: Dp, modifier: Modifier = Modifier) {
    val L = plateCleanLetters(letters); val D = plateCleanDigits(digits)
    val arL = L.toList().joinToString(" ")
    val laL = L.map { PLATE_LETTERS[it] ?: ' ' }.reversed().joinToString(" ")
    val arD = arDigits(D); val laD = D
    val fs = (height.value * if (shape == 0) 0.30f else 0.30f).sp
    val black = Color(0xFF111111)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (shape == 0) {
            Row(
                modifier.height(height).width(height * 1.95f).clip(RoundedCornerShape(height * 0.07f)).background(Color.White)
                    .border(height * 0.03f, black, RoundedCornerShape(height * 0.07f)).padding(height * 0.035f)
            ) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Cell(arD, fs * 1.25f, Modifier.weight(1f), rtl = false); PlateLine(height, true)
                        Cell(arL, fs * 1.25f, Modifier.weight(1f), rtl = true)
                    }
                    PlateLine(height, false)
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Cell(laD, fs * 1.25f, Modifier.weight(1f), rtl = false); PlateLine(height, true)
                        Cell(laL, fs * 1.25f, Modifier.weight(1f), rtl = false)
                    }
                }
                PlateLine(height, true)
                KsaStrip(height, fs * 1.1f)
            }
        } else {
            val ink = if (shape == 2) black else black
            Row(
                modifier.height(height).width(height * 4.3f).clip(RoundedCornerShape(height * 0.08f)).background(Color.White)
                    .border(height * 0.03f, black, RoundedCornerShape(height * 0.08f)).padding(height * 0.03f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(arD, color = ink, fontSize = fs * 1.15f, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, letterSpacing = 3.sp)
                    Text(laD, color = ink, fontSize = fs * 1.15f, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, letterSpacing = 3.sp)
                }
                if (shape != 3) Emblem(if (shape == 1) Color(0xFF1B7A2B) else black, Modifier.weight(0.7f).fillMaxHeight().padding(vertical = height * 0.06f))
                else Spacer(Modifier.weight(0.3f))
                Column(Modifier.weight(0.95f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(arL, color = ink, fontSize = fs * 1.15f, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(laL, color = ink, fontSize = fs * 1.15f, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, letterSpacing = 2.sp)
                }
                Box(Modifier.fillMaxHeight().width(height * 0.03f).background(black))
                KsaStrip(height, fs)
            }
        }
    }
}

@Composable
private fun PlateLine(h: Dp, vertical: Boolean) {
    Box((if (vertical) Modifier.fillMaxHeight().width(h * 0.02f) else Modifier.fillMaxWidth().height(h * 0.02f)).background(Color(0xFF111111)))
}

@Composable
private fun Cell(text: String, fs: TextUnit, modifier: Modifier, rtl: Boolean) {
    Box(modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Text(text, color = Color(0xFF111111), fontSize = fs, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}
