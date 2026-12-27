package com.sakina.car.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.sakina.car.R
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.Cam
import com.sakina.car.data.Cities
import com.sakina.car.data.Overpass
import com.sakina.car.data.SaherGeo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SaherOrange = Color(0xFFFF7A1A)

/** Orange round pin with a white camera, drawn in code (no image files). */
private fun camIcon(ctx: Context, big: Boolean): android.graphics.drawable.Drawable {
    val d = ctx.resources.displayMetrics.density
    val sz = ((if (big) 54 else 40) * d).toInt()
    val b = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val pa = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val cx = sz / 2f; val r = sz * 0.44f
    pa.color = android.graphics.Color.WHITE; c.drawCircle(cx, cx, r + 2 * d, pa)
    pa.color = if (big) 0xFFE02424.toInt() else 0xFFFF7A1A.toInt(); c.drawCircle(cx, cx, r, pa)
    pa.color = android.graphics.Color.WHITE
    c.drawRoundRect(cx - r * 0.55f, cx - r * 0.30f, cx + r * 0.55f, cx + r * 0.42f, r * 0.12f, r * 0.12f, pa)
    c.drawRect(cx - r * 0.22f, cx - r * 0.46f, cx + r * 0.22f, cx - r * 0.28f, pa)
    pa.color = if (big) 0xFFE02424.toInt() else 0xFFFF7A1A.toInt(); c.drawCircle(cx, cx + r * 0.06f, r * 0.20f, pa)
    pa.color = android.graphics.Color.WHITE; c.drawCircle(cx, cx + r * 0.06f, r * 0.10f, pa)
    return android.graphics.drawable.BitmapDrawable(ctx.resources, b)
}

/**
 * ساهر: map + GPS + known speed-camera points (OpenStreetMap, the user's own trusted source, and points the user adds),
 * distance to the nearest one, approach alert and the road speed limit when OpenStreetMap has it.
 */
@Composable
fun SaherScreen(vm: SakinaViewModel, back: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val eng = vm.saher
    val cfg by vm.settings.flow.collectAsState()
    val s by vm.state.collectAsState()
    val loc by eng.loc.collectAsState()
    val cams by eng.cams.collectAsState()
    val status by eng.status.collectAsState()
    val busy by eng.busy.collectAsState()
    val updated by eng.updated.collectAsState()
    val city = remember(cfg.cityId) { Cities.byId(cfg.cityId) }

    var granted by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; if (it) eng.start() }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) else eng.start() }

    // road speed limit (only when OpenStreetMap has a maxspeed for this street)
    var roadLimit by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            val l = eng.loc.value
            if (l != null) roadLimit = withContext(Dispatchers.IO) { Overpass.speedLimit(l.lat, l.lon) }
            delay(8000)
        }
    }

    val sorted = remember(loc, cams) {
        val l = loc
        if (l == null) emptyList() else cams.map { it to SaherGeo.dist(l.lat, l.lon, it.lat, it.lon) }.sortedBy { it.second }.take(60)
    }
    val nearest = sorted.firstOrNull()
    var follow by remember { mutableStateOf(true) }
    var mv by remember { mutableStateOf<MapView?>(null) }
    val pins = remember { mutableListOf<Marker>() }
    val meM = remember { mutableStateOf<Marker?>(null) }

    // camera pins: the 60 closest to the car, the closest one highlighted in red
    LaunchedEffect(mv, sorted) {
        val m = mv ?: return@LaunchedEffect
        pins.forEach { m.overlays.remove(it) }; pins.clear()
        sorted.forEachIndexed { i, (c, d) ->
            val mk = Marker(m)
            mk.position = GeoPoint(c.lat, c.lon); mk.icon = camIcon(ctx, i == 0)
            mk.title = "ساهر • " + SaherGeo.distText(d) + (c.limit?.let { " • $it كم/س" } ?: "")
            mk.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            m.overlays.add(0, mk); pins.add(mk)
        }
        m.invalidate()
    }
    LaunchedEffect(mv, loc, follow) {
        val m = mv ?: return@LaunchedEffect
        val l = loc ?: return@LaunchedEffect
        val mk = meM.value ?: Marker(m).also {
            it.icon = meIcon(ctx); it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            it.setOnMarkerClickListener { _, _ -> true }; m.overlays.add(it); meM.value = it
        }
        mk.position = GeoPoint(l.lat, l.lon); mk.rotation = l.bearing ?: 0f
        if (follow) m.controller.animateTo(GeoPoint(l.lat, l.lon))
        m.invalidate()
    }
    DisposableEffect(Unit) { onDispose { mv?.onDetach() } }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("ساهر", back) {
            Chip(if (granted) (if (loc != null) "GPS شغال" else "ننتظر إشارة GPS") else "الموقع غير مسموح", Icons.Rounded.GpsFixed, if (loc != null) p.good else p.warn)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // ---- map
            val frame = RoundedCornerShape(26.dp)
            Box(Modifier.weight(1.6f).fillMaxHeight().clip(frame).border(1.dp, p.border, frame)) {
                AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                    Configuration.getInstance().apply {
                        userAgentValue = c.packageName
                        osmdroidBasePath = File(c.cacheDir, "osm"); osmdroidTileCache = File(c.cacheDir, "osm/tiles")
                    }
                    MapView(c).apply {
                        setTileSource(tileSource(c.getString(R.string.maptiler_key), true, false))
                        setMultiTouchControls(true)
                        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                        controller.setZoom(15.5)
                        val l0 = eng.loc.value
                        controller.setCenter(if (l0 != null) GeoPoint(l0.lat, l0.lon) else GeoPoint(city.lat, city.lng))
                        mv = this
                    }
                })
                Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SaherBtn(Icons.Rounded.Add, false) { mv?.controller?.zoomIn() }
                    SaherBtn(Icons.Rounded.Remove, false) { mv?.controller?.zoomOut() }
                    SaherBtn(Icons.Rounded.MyLocation, follow) { follow = !follow; if (follow) loc?.let { mv?.controller?.animateTo(GeoPoint(it.lat, it.lon)) } }
                }
            }

            // ---- info
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // nearest camera
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CameraAlt, null, tint = SaherOrange, modifier = Modifier.size(22.dp))
                            Text("أقرب كاميرا", color = p.textDim, fontSize = 14.sp)
                        }
                        when {
                            !granted -> Text("اسمح للتطبيق بالموقع ليحسب المسافة", color = p.warn, fontSize = 16.sp)
                            loc == null -> Text("ننتظر إشارة GPS…", color = p.textDim, fontSize = 18.sp)
                            nearest == null -> Text(
                                if (cams.isEmpty()) "لا توجد مواقع كاميرات محفوظة. اضغط «تحديث الكاميرات» (يحتاج إنترنت مرة واحدة) أو أضف كاميرا تعرفها بزر «أضف كاميرا هنا». لا نعرض مواقع غير مؤكدة."
                                else "لا توجد كاميرات قريبة", color = p.textDim, fontSize = 15.sp)
                            else -> {
                                val (c, d) = nearest
                                val close = d <= cfg.saherDist
                                Text(SaherGeo.distText(d), color = if (close) p.bad else p.text, fontSize = 52.sp, fontWeight = FontWeight.Black)
                                Text(srcLabel(c) + (c.limit?.let { " • السرعة المحددة $it كم/س" } ?: ""), color = p.textDim, fontSize = 14.sp)
                                if (d > 3000 && nearest != null) Text("لا توجد كاميرات ضمن 3 كم", color = p.textDim, fontSize = 13.sp)
                            }
                        }
                    }
                }
                // speed + road limit
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("سرعتك", color = p.textDim, fontSize = 13.sp)
                            val over = roadLimit?.let { s.speedKmh > it } == true
                            Text("${s.speedKmh}", color = if (over) p.bad else p.text, fontSize = 40.sp, fontWeight = FontWeight.Black)
                            Text("كم/س", color = p.textDim, fontSize = 12.sp)
                        }
                        val rl = roadLimit
                        if (rl != null) Box(Modifier.size(78.dp).clip(CircleShape).background(Color.White).border(9.dp, Color(0xFFE02424), CircleShape), contentAlignment = Alignment.Center) {
                            Text("$rl", color = Color(0xFF111111), fontSize = 26.sp, fontWeight = FontWeight.Black)
                        } else Text("سرعة الشارع\nغير متوفرة في البيانات", color = p.textDim, fontSize = 13.sp)
                    }
                }
                // actions
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SaherAction(if (busy) "جاري التحديث…" else "تحديث الكاميرات", Icons.Rounded.Refresh) { if (!busy) { if (loc == null) Toast.makeText(ctx, "ننتظر إشارة GPS أولاً", Toast.LENGTH_SHORT).show() else eng.refreshNow() } }
                        SaherAction("أضف كاميرا هنا (موقعك الحالي)", Icons.Rounded.AddLocationAlt) {
                            Toast.makeText(ctx, if (eng.addHere()) "تمت إضافة الكاميرا في موقعك الحالي" else "ننتظر إشارة GPS", Toast.LENGTH_SHORT).show()
                        }
                        val snd = cfg.saherSound
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (snd) SaherOrange.copy(alpha = 0.18f) else p.panelAlt).clickable {
                            vm.update { it.copy(saherSound = !snd) }
                            if (!snd) com.sakina.car.Sounds.saher(ctx) else com.sakina.car.Sounds.stop(R.raw.saher_500)
                        }.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(if (snd) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, null, tint = if (snd) SaherOrange else p.textDim)
                            Text(if (snd) "صوت التحذير شغال" else "صوت التحذير مقفل", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        val on = cfg.saherOn
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) SaherOrange.copy(alpha = 0.18f) else p.panelAlt).clickable { vm.update { it.copy(saherOn = !on) } }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = if (on) SaherOrange else p.textDim)
                            Text(if (on) "التنبيه شغال (قبل ${cfg.saherDist} م)" else "التنبيه مطفي", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                // data source info
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("مصدر البيانات", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${cams.size} نقطة محفوظة • OpenStreetMap + بلاغات سائقين من MapAtlas (CC BY 4.0) + مصدرك إن حددته + نقاطك. التغطية جزئية: الكاميرات المتنقلة وكثير من الثابتة غير موجودة، فأضف أي كاميرا تعرفها بزر «أضف هنا».", color = p.textDim, fontSize = 12.sp)
                        Text(if (updated > 0) "آخر تحديث: " + SimpleDateFormat("d/M/yyyy h:mm a", Locale("ar")).format(Date(updated)) else "لم يتم التحديث بعد", color = p.textDim, fontSize = 12.sp)
                        if (status.isNotBlank()) Text(status, color = p.textDim, fontSize = 12.sp)
                    }
                }
                // list
                if (sorted.isNotEmpty()) Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الأقرب إليك", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        sorted.take(6).forEach { (c, d) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.CameraAlt, null, tint = SaherOrange, modifier = Modifier.size(20.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(SaherGeo.distText(d), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(srcLabel(c) + (c.limit?.let { " • $it كم/س" } ?: ""), color = p.textDim, fontSize = 11.sp)
                                }
                                if (c.src == "user") Icon(Icons.Rounded.Close, null, tint = p.textDim, modifier = Modifier.size(22.dp).clickable { eng.removeUser(c.id) })
                                else Icon(Icons.Rounded.Navigation, null, tint = p.textDim, modifier = Modifier.size(20.dp).clickable { follow = false; mv?.controller?.animateTo(GeoPoint(c.lat, c.lon)) })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun srcLabel(c: Cam) = when (c.src) { "osm" -> "OpenStreetMap"; "url" -> "بلاغات سائقين / مصدرك"; else -> "أضفتها أنت" } + (if (c.name.isNotBlank() && c.src != "user") " • ${c.name}" else "")

@Composable
private fun SaherBtn(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) p.accent else p.panel.copy(alpha = 0.92f)).border(1.dp, p.border, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) Color.White else p.text, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun SaherAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panelAlt).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = SaherOrange)
        Text(text, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Dialog listing the apps installed on the tablet; returns the package name of the chosen one. */
@Composable
fun AppPickerDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != ctx.packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.panel,
        title = { Text("اختر التطبيق", color = p.text) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (apps.isEmpty()) Text("ما قدرت أقرأ قائمة التطبيقات", color = p.textDim)
                apps.forEach { (pkg, label) ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panelAlt).clickable { onPick(pkg) }.padding(12.dp)) {
                        Text(label, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(pkg, color = p.textDim, fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onDismiss) { Text("إغلاق", color = p.accent) } }
    )
}
