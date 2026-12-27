package com.sakina.car.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.Brand
import com.sakina.car.data.Brands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 0 = draw white (logos made of shapes with transparent gaps), 1 = original on a white card, 2 = original colours on black. */
private fun logoStyle(b: Bitmap): Int = try {
    val s = Bitmap.createScaledBitmap(b, 48, 48, true)
    var op = 0; var whiteN = 0; var darkSum = 0f; var darkN = 0
    for (y in 0 until 48) for (x in 0 until 48) {
        val c = s.getPixel(x, y)
        if (android.graphics.Color.alpha(c) < 128) continue
        op++
        val l = (0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)) / 255f
        if (l > 0.85f) whiteN++ else { darkSum += l; darkN++ }
    }
    if (op < 40) 1
    else if (whiteN.toFloat() / op <= 0.06f) 0
    else if (darkN > 0 && darkSum / darkN < 0.2f) 1
    else 2
} catch (_: Throwable) { 1 }

/** Start-up screen: the brand logo, white on black, slowly fading/zooming in with a light sweep, then the app. Tap to skip. */
@Composable
fun BrandSplash(brandKey: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val brand = remember(brandKey) { Brands.find(brandKey) }
    var logo by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.86f) }
    val shine = remember { Animatable(-0.4f) }
    val name = remember { Animatable(0f) }

    LaunchedEffect(brandKey) {
        val b = withContext(Dispatchers.IO) { Brands.logo(ctx, brandKey) }
        logo = b; failed = b == null
    }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { alpha.animateTo(1f, tween(1800, easing = LinearEasing)) }
            launch { scale.animateTo(1f, tween(4200, easing = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f))) }
            launch { delay(1500); shine.animateTo(1.4f, tween(1800, easing = LinearEasing)) }
            launch { delay(1900); name.animateTo(1f, tween(1400)) }
        }
        delay(900)
        onDone()
    }

    val b = logo
    val style = remember(b) { if (b == null) 2 else logoStyle(b) }
    val white = style == 0
    Box(Modifier.fillMaxSize().background(Color.Black).clickable { onDone() }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
            if (b != null) {
                val img = remember(b) { b.asImageBitmap() }
                Box(
                    Modifier.graphicsLayer { this.alpha = alpha.value; scaleX = scale.value; scaleY = scale.value }
                        .then(if (style != 1) Modifier else Modifier.clip(RoundedCornerShape(28.dp)).background(Color.White).padding(26.dp))
                ) {
                    Image(
                        img, brand?.en, contentScale = ContentScale.Fit,
                        colorFilter = if (white) ColorFilter.tint(Color.White) else null,
                        modifier = Modifier.height(210.dp).widthIn(max = 420.dp)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val w = size.width; val x = shine.value * w
                                drawRect(
                                    Brush.linearGradient(
                                        listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
                                        start = Offset(x - w * 0.25f, 0f), end = Offset(x + w * 0.1f, size.height * 0.5f)
                                    ),
                                    blendMode = BlendMode.SrcAtop
                                )
                            }
                    )
                }
            } else if (failed || brand != null) {
                // no logo available (offline the first time, or the logo set has none): large name instead
                Text(
                    brand?.en?.uppercase() ?: "SAKINA", color = Color.White, fontSize = 74.sp, fontWeight = FontWeight.Light, letterSpacing = 10.sp,
                    modifier = Modifier.graphicsLayer { this.alpha = alpha.value; scaleX = scale.value; scaleY = scale.value }
                )
            }
            if (brand != null) Text(
                brand.ar, color = Color.White.copy(alpha = 0.75f), fontSize = 28.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { this.alpha = name.value }
            )
        }
    }
}

/** Brand list with a search box (Arabic or English). */
@Composable
fun BrandPickerDialog(current: String, onPick: (String) -> Unit, onTry: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val list = remember(q) { Brands.search(q) }
    val scope = rememberCoroutineScope()
    val pickImg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { i -> Brands.customFile(ctx).outputStream().use { o -> i.copyTo(o) } }
                    true
                } catch (_: Throwable) { false }
            }
            if (ok) onPick("custom")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.panel,
        title = { Text("شعار السيارة عند التشغيل", color = p.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    placeholder = { Text("اكتب اسم الشركة بالعربي أو الانجليزي", color = p.textDim) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pickImg.launch("image/*") }) { Text("صورتي الخاصة", color = p.accent) }
                    TextButton(onClick = { onPick("") }) { Text("بدون شعار", color = p.textDim) }
                    if (current.isNotBlank()) TextButton(onClick = onTry) { Text("جرّب الشاشة", color = p.accent) }
                }
                LazyColumn(Modifier.heightIn(max = 330.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (list.isEmpty()) item { Text("ما لقيت شركة بهذا الاسم", color = p.textDim) }
                    items(list) { b: Brand ->
                        val sel = b.en == current
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (sel) p.accent.copy(alpha = 0.22f) else p.panelAlt)
                                .clickable { onPick(b.en) }.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.ar, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Text("${b.en} · ${b.country}", color = p.textDim, fontSize = 12.sp)
                        }
                    }
                }
                Text("الشعار يُحمّل مرة وحدة من الإنترنت ثم يبقى محفوظ بالجهاز.", color = p.textDim, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم", color = p.accent) } }
    )
}
