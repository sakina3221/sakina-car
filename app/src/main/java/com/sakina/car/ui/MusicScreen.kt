package com.sakina.car.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationManagerCompat
import com.sakina.car.Launcher
import com.sakina.car.MediaControl
import com.sakina.car.SakinaViewModel
import kotlinx.coroutines.delay

private fun Context.activity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

private fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** Music inside the app: now playing (name of the Bluetooth device, song, artist, album, art) + YouTube search and video. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MusicScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val track by vm.track.collectAsState()
    val bt by vm.btName.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var fullYt by remember { mutableStateOf(false) }

    // YouTube lives in a WebView that is created once and kept while this screen is open
    var customView by remember { mutableStateOf<View?>(null) }
    var customCb by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            setBackgroundColor(android.graphics.Color.BLACK)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                    val u = request.url
                    val host = u.host ?: ""
                    if (u.scheme == "http" || u.scheme == "https") return !(host.endsWith("youtube.com") || host.endsWith("google.com") || host.endsWith("youtu.be") || host.endsWith("gstatic.com"))
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    val act = ctx.activity() ?: return
                    (act.window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    customView = view; customCb = callback
                }
                override fun onHideCustomView() {
                    val act = ctx.activity()
                    customView?.let { (act?.window?.decorView as? FrameLayout)?.removeView(it) }
                    customCb?.onCustomViewHidden()
                    customView = null; customCb = null
                }
            }
            loadUrl("https://m.youtube.com")
        }
    }
    DisposableEffect(Unit) { onDispose { try { web.stopLoading(); web.destroy() } catch (_: Throwable) {} } }
    BackHandler(enabled = true) {
        when {
            customView != null -> web.webChromeClient?.onHideCustomView()
            fullYt -> fullYt = false
            tab == 1 && web.canGoBack() -> web.goBack()
            tab == 1 -> tab = 0
            else -> back()
        }
    }
    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        val id = Regex("(?:v=|youtu\\.be/|shorts/|embed/|live/)([A-Za-z0-9_-]{11})").find(q)?.groupValues?.get(1)
        if (id != null) web.loadUrl("https://m.youtube.com/watch?v=$id")
        else web.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(q))
    }

    val big = fullYt && tab == 1
    Column(Modifier.fillMaxSize().then(if (big) Modifier else Modifier.padding(horizontal = 24.dp, vertical = 16.dp)), verticalArrangement = Arrangement.spacedBy(if (big) 0.dp else 12.dp)) {
        if (!big) ScreenHeader("الموسيقى", back) {
            TabChip("المشغّل", Icons.Rounded.MusicNote, tab == 0) { tab = 0 }
            TabChip("يوتيوب", Icons.Rounded.PlayCircle, tab == 1) { tab = 1 }
        }
        if (tab == 0) NowPlaying(track, bt) else Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!big) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("ابحث أو الصق رابط يوتيوب، مثلاً: شيلة سيف", color = p.textDim, fontSize = 18.sp)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = p.text, fontSize = 20.sp),
                        cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFE62117)).clickable { search() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(Modifier.height(56.dp).clip(RoundedCornerShape(18.dp)).background(p.panel).border(1.dp, p.border, RoundedCornerShape(18.dp)).clickable { fullYt = true }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Fullscreen, null, tint = p.text, modifier = Modifier.size(28.dp))
                        Text("تكبير", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(if (big) 0.dp else 24.dp)).background(Color.Black)) {
                AndroidView(factory = { web.apply { (parent as? ViewGroup)?.removeView(this) } }, modifier = Modifier.fillMaxSize())
                if (big) Box(Modifier.align(Alignment.TopStart).padding(14.dp).size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable { fullYt = false }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.FullscreenExit, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
private fun TabChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) p.accent else p.panel).border(1.dp, p.border, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = if (on) Color.White else p.text, modifier = Modifier.size(22.dp))
        Text(text, color = if (on) Color.White else p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ColumnScope.NowPlaying(track: MediaControl.Track?, bt: String?) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val hasAccess = remember(track) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }

    // live progress + equalizer clock
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { tick = SystemClock.elapsedRealtime(); delay(60) } }
    val pos = track?.let { if (it.playing) it.posMs + (tick - it.stamp).coerceAtLeast(0) else it.posMs } ?: 0L
    val dur = track?.durMs ?: 0L
    val art = track?.art
    val glass = Color.White.copy(alpha = 0.10f)
    val glassLine = Color.White.copy(alpha = 0.16f)

    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(Color(0xFF05070C)).border(1.dp, glassLine, RoundedCornerShape(36.dp))) {
        // background: the cover itself, blurred and dimmed (gradient when there is no cover)
        if (art != null) {
            Image(art.asImageBitmap(), null, Modifier.fillMaxSize().blur(60.dp), contentScale = ContentScale.Crop, alpha = 0.55f)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.55f), Color(0xFF3B1D7A).copy(alpha = 0.6f), Color(0xFF05070C)))))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.70f)))))

        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                // cover with a soft glow
                BoxWithConstraints(Modifier.weight(0.85f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight)
                    Box(Modifier.size(side * 1.08f).background(Brush.radialGradient(listOf(p.accent.copy(alpha = if (track?.playing == true) 0.45f else 0.2f), Color.Transparent))))
                    Box(Modifier.size(side * 0.94f).clip(RoundedCornerShape(30.dp)).border(1.dp, glassLine, RoundedCornerShape(30.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFF7C3AED)))), contentAlignment = Alignment.Center) {
                        if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(side * 0.36f))
                    }
                }
                Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Row(Modifier.clip(RoundedCornerShape(50)).background(glass).border(1.dp, glassLine, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (bt != null) Color(0xFF34D399) else Color(0xFF6B7280)))
                        Icon(if (bt != null) Icons.Rounded.BluetoothConnected else Icons.Rounded.BluetoothDisabled, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Text(if (bt != null) bt else "لا يوجد جهاز بلوتوث متصل", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Spacer(Modifier.height(20.dp))
                    if (track == null || track.title.isBlank()) {
                        Text("لا توجد أغنية تعمل الآن", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(8.dp))
                        Text(if (hasAccess) "شغّل أغنية من جوالك وبتظهر هنا مع صورتها" else "فعّل إذن قراءة الإشعارات عشان يطلع اسم الأغنية وصورتها", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
                        if (!hasAccess) {
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(p.accent).clickable { Launcher.openNotificationAccess(ctx) }.padding(horizontal = 24.dp, vertical = 12.dp)) {
                                Text("تفعيل الإذن", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Text(track.title, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 50.sp)
                        if (track.artist.isNotBlank()) Text(track.artist, color = Color.White.copy(alpha = 0.9f), fontSize = 26.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (track.album.isNotBlank()) Text(track.album, color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (track.app.isNotBlank()) Text("من ${track.app}", color = Color.White.copy(alpha = 0.5f), fontSize = 15.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    // animated equalizer
                    val playing = track?.playing == true
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(46.dp)) {
                        val n = 36; val gap = 5f; val w = (size.width - gap * (n - 1)) / n
                        val t = tick / 1000f
                        for (i in 0 until n) {
                            val h = if (playing) (0.22f + 0.78f * Math.abs(Math.sin(t * (2.0 + (i % 5) * 0.7) + i * 0.8)).toFloat()) else 0.12f
                            val bh = size.height * h
                            drawRoundRect(p.accent.copy(alpha = if (playing) 0.9f else 0.35f), androidx.compose.ui.geometry.Offset(i * (w + gap), size.height - bh),
                                androidx.compose.ui.geometry.Size(w, bh), androidx.compose.ui.geometry.CornerRadius(w / 2))
                        }
                    }
                    if (dur > 0) {
                        Spacer(Modifier.height(10.dp))
                        BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.CenterStart) {
                            val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)))
                            Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(p.accent, Color.White))))
                            Box(Modifier.offset(x = maxWidth * f - 7.dp).size(14.dp).clip(CircleShape).background(Color.White))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmt(pos), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp); Text(fmt(dur), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(68.dp).clip(CircleShape).background(glass).border(1.dp, glassLine, CircleShape).clickable { MediaControl.previous(ctx) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                        Box(Modifier.size(96.dp).clip(CircleShape).background(Color.White).clickable { MediaControl.playPause(ctx) }, contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(58.dp))
                        }
                        Box(Modifier.size(68.dp).clip(CircleShape).background(glass).border(1.dp, glassLine, CircleShape).clickable { MediaControl.next(ctx) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                    }
                }
            }
            // pairing row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(18.dp)).background(glass).border(1.dp, glassLine, RoundedCornerShape(18.dp)).clickable { Launcher.openBluetoothSettings(ctx) }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.BluetoothSearching, null, tint = Color(0xFF60A5FA), modifier = Modifier.size(26.dp))
                    Text("بحث عن جوال / اقتران جديد", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Text("يفتح إعدادات البلوتوث في الجهاز", color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp)
            }
        }
    }
}
