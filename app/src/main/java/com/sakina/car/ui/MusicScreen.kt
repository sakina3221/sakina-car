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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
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
    val flat = big || tab == 0
    Column(Modifier.fillMaxSize().then(if (flat) Modifier else Modifier.padding(horizontal = 24.dp, vertical = 16.dp)), verticalArrangement = Arrangement.spacedBy(if (flat) 0.dp else 12.dp)) {
        if (!flat) ScreenHeader("الموسيقى", back) {
            TabChip("المشغّل", Icons.Rounded.MusicNote, tab == 0) { tab = 0 }
            TabChip("يوتيوب", Icons.Rounded.PlayCircle, tab == 1) { tab = 1 }
        }
        if (tab == 0) PlayerFull(track, bt, back) { tab = 1 } else Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

private val NAVY = Color(0xFF031230)
private val SKY = Color(0xFF9CC4FF)
private val SKY_DIM = Color(0xFF8FB0E0)

private fun Modifier.centerAt(fx: Float, fy: Float): Modifier = this.layout { m, c ->
    val pl = m.measure(androidx.compose.ui.unit.Constraints())
    layout(c.maxWidth, c.maxHeight) { pl.place((c.maxWidth * fx - pl.width / 2f).toInt(), (c.maxHeight * fy - pl.height / 2f).toInt()) }
}
private fun Modifier.leftAt(fx: Float, fy: Float): Modifier = this.layout { m, c ->
    val pl = m.measure(androidx.compose.ui.unit.Constraints())
    layout(c.maxWidth, c.maxHeight) { pl.place((c.maxWidth * fx).toInt(), (c.maxHeight * fy - pl.height / 2f).toInt()) }
}

/** Full-screen player, laid out exactly like the reference picture (positions are fractions of the screen). */
@Composable
private fun ColumnScope.PlayerFull(track: MediaControl.Track?, bt: String?, back: () -> Unit, onYoutube: () -> Unit) {
    val ctx = LocalContext.current
    val dn = androidx.compose.ui.platform.LocalDensity.current
    val hasAccess = remember(track) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { tick = SystemClock.elapsedRealtime(); delay(250) } }
    val pos = track?.let { if (it.playing) it.posMs + (tick - it.stamp).coerceAtLeast(0) else it.posMs } ?: 0L
    val dur = track?.durMs ?: 0L
    // a cover is ALWAYS shown: real art if we have it, otherwise a generated one
    val art = remember(track?.art, track?.title, track?.artist, track?.app) {
        track?.art ?: MediaControl.placeholder((track?.title ?: "").ifBlank { track?.app ?: "" }, track?.artist ?: "")
    }
    val playing = track?.playing == true
    var fav by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
    val maxVol = remember { am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableStateOf(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / maxVol.toFloat()) }
    fun setVol(f: Float) { vol = f.coerceIn(0f, 1f); try { am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(vol * maxVol), 0) } catch (_: Throwable) {} }

    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF020817), Color(0xFF04204A), Color(0xFF062B63))))) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        fun dpOf(px: Float) = with(dn) { px.toDp() }
        fun spOf(px: Float) = with(dn) { px.toSp() }
        val colW = dpOf(W * 0.44f)

        // soft blue bokeh like the reference
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val spots = listOf(floatArrayOf(0.62f, 0.10f, 0.20f), floatArrayOf(0.90f, 0.06f, 0.16f), floatArrayOf(0.97f, 0.55f, 0.22f), floatArrayOf(0.70f, 0.95f, 0.25f), floatArrayOf(0.58f, 0.62f, 0.14f))
            for (sp in spots) drawCircle(Brush.radialGradient(listOf(Color(0x552F7BFF), Color.Transparent), center = Offset(size.width * sp[0], size.height * sp[1]), radius = size.height * sp[2]),
                size.height * sp[2], Offset(size.width * sp[0], size.height * sp[1]))
        }
        // the song's cover, blurred over the whole player
        if (art != null) {
            Image(art.asImageBitmap(), null, Modifier.fillMaxSize().blur(80.dp), contentScale = ContentScale.Crop, alpha = 0.45f)
            Box(Modifier.fillMaxSize().background(NAVY.copy(alpha = 0.55f)))
        }
        // cover on the left, fading into the dark blue
        Box(Modifier.fillMaxHeight().width(dpOf(W * 0.60f)).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(colorStops = arrayOf(0f to Color.Black, 0.52f to Color.Black, 1f to Color.Transparent)), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }) {
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1D4ED8).copy(alpha = 0.55f), Color(0xFF7C3AED).copy(alpha = 0.4f)))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(dpOf(H * 0.30f)))
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(colorStops = arrayOf(0.70f to Color.Transparent, 1f to NAVY.copy(alpha = 0.5f)))))
        }

        // title + artist
        val title = track?.title?.takeIf { it.isNotBlank() }
        Text(title ?: "لا توجد أغنية الآن", color = Color.White, fontSize = spOf(H * 0.070f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.leftAt(0.52f, 0.225f).width(dpOf(W * 0.33f)))
        Text(if (title != null) (track?.artist ?: "") else if (hasAccess) "شغّل أغنية من جوالك" else "فعّل إذن قراءة الإشعارات", color = SKY, fontSize = spOf(H * 0.056f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.leftAt(0.52f, 0.305f).width(dpOf(W * 0.38f)))
        // star + more
        Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, tint = Color.White, modifier = Modifier.centerAt(0.872f, 0.255f).size(dpOf(H * 0.09f)).clip(CircleShape).clickable { fav = !fav }.padding(dpOf(H * 0.008f)))
        Box(Modifier.centerAt(0.945f, 0.255f)) {
            Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White, modifier = Modifier.size(dpOf(H * 0.09f)).clip(CircleShape).clickable { menu = true }.padding(dpOf(H * 0.008f)))
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("بحث عن جوال / اقتران") }, onClick = { menu = false; Launcher.openBluetoothSettings(ctx) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("يوتيوب") }, onClick = { menu = false; onYoutube() })
                if (!hasAccess) androidx.compose.material3.DropdownMenuItem(text = { Text("تفعيل قراءة الأغنية") }, onClick = { menu = false; Launcher.openNotificationAccess(ctx) })
            }
        }
        // progress + times
        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.leftAt(0.52f, 0.41f).width(colW).height(dpOf(H * 0.022f)).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFC4DBFF), Color(0xFF8DB8FF)))))
        }
        Row(Modifier.leftAt(0.52f, 0.457f).width(colW), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(pos), color = SKY_DIM, fontSize = spOf(H * 0.037f))
            Text(if (dur > 0) "\u2212" + fmt(dur - pos) else "", color = SKY_DIM, fontSize = spOf(H * 0.037f))
        }
        // controls
        Icon(Icons.Rounded.FastRewind, null, tint = Color.White, modifier = Modifier.centerAt(0.60f, 0.585f).size(dpOf(H * 0.17f)).clip(CircleShape).clickable { MediaControl.previous(ctx) }.padding(dpOf(H * 0.01f)))
        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.centerAt(0.744f, 0.585f).size(dpOf(H * 0.21f)).clip(CircleShape).clickable { MediaControl.playPause(ctx) }.padding(dpOf(H * 0.005f)))
        Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.centerAt(0.883f, 0.585f).size(dpOf(H * 0.17f)).clip(CircleShape).clickable { MediaControl.next(ctx) }.padding(dpOf(H * 0.01f)))
        // volume
        Icon(Icons.Rounded.VolumeMute, null, tint = SKY_DIM, modifier = Modifier.centerAt(0.54f, 0.737f).size(dpOf(H * 0.062f)))
        Box(Modifier.leftAt(0.567f, 0.737f).width(dpOf(W * 0.351f)).height(dpOf(H * 0.06f))
            .pointerInput(Unit) { detectTapGestures { o -> setVol(o.x / size.width) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> setVol(ch.position.x / size.width) } }, contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(dpOf(H * 0.017f)).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.fillMaxWidth(vol).height(dpOf(H * 0.017f)).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFC4DBFF), Color(0xFF8DB8FF)))))
        }
        Icon(Icons.Rounded.VolumeUp, null, tint = SKY_DIM, modifier = Modifier.centerAt(0.95f, 0.737f).size(dpOf(H * 0.068f)))
        // bottom row
        PlayerAction(Icons.Rounded.ChatBubbleOutline, "يوتيوب", Modifier.centerAt(0.606f, 0.865f), H, dn) { onYoutube() }
        PlayerAction(Icons.Rounded.Airplay, if (bt != null) bt else "اقتران جوال", Modifier.centerAt(0.75f, 0.865f), H, dn) { Launcher.openBluetoothSettings(ctx) }
        PlayerAction(Icons.Rounded.FormatListBulleted, "القائمة", Modifier.centerAt(0.89f, 0.865f), H, dn) { menu = true }

        // back
        Icon(Icons.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(18.dp).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable { back() }.padding(11.dp))
        if (bt != null) Row(Modifier.align(Alignment.TopStart).padding(start = 80.dp, top = 24.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.BluetoothConnected, null, tint = Color(0xFF60A5FA), modifier = Modifier.size(18.dp))
            Text(bt, color = Color.White, fontSize = 14.sp, maxLines = 1)
        }
    }
    }
}

@Composable
private fun PlayerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, place: Modifier, H: Float, dn: androidx.compose.ui.unit.Density, onClick: () -> Unit) {
    Column(place.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = SKY, modifier = Modifier.size(with(dn) { (H * 0.095f).toDp() }))
        Text(label, color = SKY.copy(alpha = 0.85f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
    }
}
