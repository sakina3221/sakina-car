package com.sakina.car

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sakina.car.data.DriveMode
import com.sakina.car.data.Severity
import com.sakina.car.ui.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: SakinaViewModel by viewModels()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // full screen, stay awake while driving, show over the lock screen when auto-started
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (Build.VERSION.SDK_INT >= 31) permissions.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))

        setContent { SakinaApp(vm) }
    }
}

@Composable
fun SakinaApp(vm: SakinaViewModel) {
    val cfg by vm.settings.flow.collectAsState()
    val mode by vm.mode.collectAsState()
    val modeEvent by vm.modeEvent.collectAsState()
    // Eco -> green theme, Sport -> red theme, Normal -> the theme chosen in settings. Colours glide over 1.5 s.
    val target = when (mode) { DriveMode.ECO -> Themes[1]; DriveMode.SPORT -> Themes[2]; else -> Themes[cfg.themeIndex.coerceIn(0, Themes.lastIndex)] }
    val palette = animatedPalette(target)
    val alert by vm.alert.collectAsState()
    val s by vm.state.collectAsState()
    var screen by remember { mutableStateOf(Screen.HOME) }
    var splash by remember { mutableStateOf(true) }

    // settings are locked while the car is moving
    LaunchedEffect(s.speedKmh) { if (screen == Screen.SETTINGS && s.speedKmh > 5) screen = Screen.HOME }
    SideEffect { Launcher.inAppMusic = { screen = Screen.MUSIC } }
    BackHandler(enabled = screen != Screen.HOME && screen != Screen.MUSIC) { screen = Screen.HOME }

    CompositionLocalProvider(LocalPalette provides palette, LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.bg, palette.bg)))
                .statusBarsPadding()
        ) {
            val body: @Composable (Screen) -> Unit = { sc ->
                val back = { screen = Screen.HOME }
                val goTo: (Screen) -> Unit = { screen = it }
                when (sc) {
                    Screen.HOME -> if (cfg.uiV2) HomeV2(vm, goTo) else HomeScreen(vm, goTo)
                    Screen.GAUGES -> GaugesScreen(vm, back)
                    Screen.STATUS -> StatusScreen(vm, back)
                    Screen.SETTINGS -> SettingsScreen(vm, back)
                    Screen.CAMERA -> CameraScreen(vm, back)
                    Screen.SAHER -> SaherScreen(vm, back)
                    Screen.RADIO -> RadioScreen(back)
                    Screen.MUSIC -> MusicScreen(vm, back)
                    Screen.MORE, Screen.REMINDERS -> MoreScreen(vm, back, goTo)
                    Screen.MAP -> MapHome(vm, s, cfg, vm.now.value, Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp))
                    Screen.PRAYER -> PrayerScreenV2(vm)
                    Screen.QURAN -> QuranScreen(vm)
                    Screen.MYCAR -> MyCarScreen(vm, goTo)
                    Screen.LONGTRIP -> LongTripScreen(vm, back)
                }
            }
            if (cfg.uiV2) ShellV2(vm, screen, { screen = it }) { Crossfade(screen, label = "screen") { sc -> body(sc) } }
            else Crossfade(screen, label = "screen") { sc -> body(sc) }

            ModeTransition(modeEvent, mode, target.accent)

            HandsFreeVoice(vm) { screen = it }

            // alert banner at the top (like the red overheat banner in the design)
            LaunchedEffect(alert) { if (alert != null) { delay(12_000); vm.dismissAlert() } }
            AnimatedVisibility(
                visible = alert != null,
                enter = slideInVertically { -it }, exit = slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                val a = alert
                if (a != null) AlertBanner(a.title, a.message, a.severity) { vm.dismissAlert() }
            }

            if (splash && cfg.splashOn && cfg.brand.isNotBlank()) BrandSplash(cfg.brand) { splash = false }
        }
    }
}

@Composable
fun AlertBanner(title: String, msg: String, sev: Severity, onClose: () -> Unit) {
    val c = when (sev) { Severity.URGENT -> Color(0xFFD42535); Severity.NORMAL -> Color(0xFFC98512); Severity.INFO -> Color(0xFF2B63D9) }
    Row(
        Modifier.padding(top = 12.dp).widthIn(max = 700.dp).fillMaxWidth(0.62f).clip(RoundedCornerShape(26.dp)).background(c).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(msg, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
        }
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.25f)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, null, tint = Color.White)
        }
    }
}

@Composable
private fun animatedPalette(t: Palette): Palette {
    val spec = tween<Color>(1500, easing = FastOutSlowInEasing)
    return Palette(
        t.nameAr,
        animateColorAsState(t.bg, spec, label = "bg").value, animateColorAsState(t.bgGlow, spec, label = "glow").value,
        animateColorAsState(t.panel, spec, label = "panel").value, animateColorAsState(t.panelAlt, spec, label = "panelAlt").value,
        animateColorAsState(t.border, spec, label = "border").value, animateColorAsState(t.text, spec, label = "text").value,
        animateColorAsState(t.textDim, spec, label = "dim").value, animateColorAsState(t.accent, spec, label = "accent").value,
        animateColorAsState(t.accent2, spec, label = "accent2").value
    )
}

/** Slow-motion style transition: an expanding ring and the mode name fade over the screen for ~1.7 s. */
@Composable
private fun ModeTransition(event: Int, mode: DriveMode, color: Color) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(event) {
        if (event > 0) { progress.snapTo(0f); progress.animateTo(1f, tween(1700, easing = LinearOutSlowInEasing)) }
    }
    val v = progress.value
    if (v >= 1f) return
    val alpha = if (v < 0.12f) v / 0.12f else if (v < 0.65f) 1f else (1f - v) / 0.35f
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * (0.1f + 1.1f * v)
            drawCircle(color.copy(alpha = 0.25f * (1f - v)), r, center)
            drawCircle(color.copy(alpha = 0.9f * (1f - v)), r, center, style = Stroke(8f))
        }
        Text(mode.label, color = Color.White.copy(alpha = alpha), fontSize = 110.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 8.sp)
    }
}
