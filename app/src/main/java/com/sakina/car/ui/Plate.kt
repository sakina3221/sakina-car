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
import androidx.compose.ui.graphics.Brush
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
val PLATE_SHAPES = listOf("مربعة (الأمامية/الخلفية 335×155)", "طويلة (520×110)", "طويلة · مميزة سوداء")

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

/** The centre band of a Saudi plate (since 2014): emblem, «السعودية», KSA, and the class symbol (white band + circle = private car). */
@Composable
private fun KsaStrip(h: Dp, ink: Color, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight().padding(vertical = h * 0.035f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Emblem(ink, Modifier.size(h * 0.24f))
        Text("السعودية", color = ink, fontSize = (h.value * 0.105f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Text("KSA", color = ink, fontSize = (h.value * 0.115f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, letterSpacing = 1.sp)
        Box(Modifier.size(h * 0.085f).clip(CircleShape).background(ink))
    }
}

/**
 * A Saudi licence plate drawn on screen, laid out like the real 2014+ plate: digits on the left, letters on the right,
 * the emblem / KSA band in the middle, Arabic on the top line and the Latin translation under it.
 * [height] is the plate height.
 */
@Composable
fun PlateView(shape: Int, letters: String, digits: String, height: Dp, modifier: Modifier = Modifier) {
    val L = plateCleanLetters(letters); val D = plateCleanDigits(digits)
    val arL = L.toList().joinToString(" ")
    val laL = L.map { PLATE_LETTERS[it] ?: ' ' }.reversed().joinToString(" ")
    val arD = arDigits(D); val laD = D
    val dark = shape == 2
    val bg = if (dark) Color(0xFF101114) else Color(0xFFFFFFFF)
    val ink = if (dark) Color(0xFFF2F2F2) else Color(0xFF111111)
    val frame = if (dark) Color(0xFFD9D9D9) else Color(0xFF111111)
    val sq = shape == 0
    val w = if (sq) height * 2.16f else height * 4.73f
    val fs = (height.value * if (sq) 0.31f else 0.36f).sp
    val corner = height * 0.085f
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.height(height).width(w).clip(RoundedCornerShape(corner)).background(frame).padding(height * 0.022f)) {
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(corner * 0.75f))
                    .background(Brush.verticalGradient(listOf(bg, if (dark) Color(0xFF17181C) else Color(0xFFF1F1EE)))).border(height * 0.012f, frame, RoundedCornerShape(corner * 0.75f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // digits (left): Arabic on top, Latin below
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = height * 0.03f), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(arD, color = ink, fontSize = fs * 1.12f, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, letterSpacing = if (sq) 2.sp else 5.sp)
                    Text(laD, color = ink, fontSize = fs * 1.12f, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, letterSpacing = if (sq) 2.sp else 5.sp)
                }
                Box(Modifier.fillMaxHeight().width(height * 0.014f).background(frame))
                KsaStrip(height, ink, Modifier.width(height * if (sq) 0.58f else 0.50f))
                Box(Modifier.fillMaxHeight().width(height * 0.014f).background(frame))
                // letters (right): Arabic reads right-to-left, the Latin translation is printed left-to-right
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = height * 0.03f), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(arL, color = ink, fontSize = fs * 1.12f, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                    Text(laL, color = ink, fontSize = fs * 1.12f, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, letterSpacing = 2.sp)
                }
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
