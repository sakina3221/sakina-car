package com.sakina.car.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.sakina.car.R
import com.sakina.car.SakinaViewModel
import com.sakina.car.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val NIGHT_STYLE = """[{"elementType":"geometry","stylers":[{"color":"#1d2c4d"}]},{"elementType":"labels.text.fill","stylers":[{"color":"#8ec3b9"}]},{"elementType":"labels.text.stroke","stylers":[{"color":"#1a3646"}]},{"featureType":"road","elementType":"geometry","stylers":[{"color":"#304a7d"}]},{"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#98a5be"}]},{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#2c6675"}]},{"featureType":"water","elementType":"geometry","stylers":[{"color":"#0e1626"}]},{"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#a0b4d6"}]},{"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#023e58"}]}]"""

/** MapTiler raster tiles (needs the key in res/values/maps_key.xml); falls back to the plain OSM server when the key is empty. */
private fun tileSource(key: String, night: Boolean, satellite: Boolean): org.osmdroid.tileprovider.tilesource.ITileSource {
    if (key.isBlank()) return TileSourceFactory.MAPNIK
    val style = if (satellite) "hybrid" else if (night) "streets-v2-dark" else "streets-v2"
    val ext = if (satellite) ".jpg" else ".png"
    return object : org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase("MapTiler-$style", 0, 20, 256, ext, arrayOf("https://api.maptiler.com/maps/$style/256/")) {
        override fun getTileURLString(pMapTileIndex: Long): String =
            baseUrl + org.osmdroid.util.MapTileIndex.getZoom(pMapTileIndex) + "/" + org.osmdroid.util.MapTileIndex.getX(pMapTileIndex) + "/" +
                org.osmdroid.util.MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding + "?key=" + key
    }
}

private data class LL(val lat: Double, val lng: Double)

/**
 * "خريطتي": a real map as the home background inside the app. Uses Google Maps when a key is set in res/values/maps_key.xml
 * (shop names, live traffic), otherwise the free OpenStreetMap map. The street speed limit comes from OpenStreetMap data.
 */
@Composable
fun MapHome(vm: SakinaViewModel, s: VehicleState, cfg: SettingsData, now: LocalDateTime, go: (Screen) -> Unit, onStyles: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val useGoogle = remember { ctx.getString(R.string.google_maps_key).let { it.isNotBlank() && it != "YOUR_KEY_HERE" } }
    val city = remember(cfg.cityId) { Cities.byId(cfg.cityId) }

    var showShops by remember { mutableStateOf(true) }
    var showSpeed by remember { mutableStateOf(true) }
    var showTraffic by remember { mutableStateOf(true) }
    var night by remember { mutableStateOf(true) }
    var satellite by remember { mutableStateOf(true) }
    var follow by remember { mutableStateOf(true) }
    var limit by remember { mutableStateOf<Int?>(null) }
    var shops by remember { mutableStateOf<List<Overpass.Shop>>(emptyList()) }
    var here by remember { mutableStateOf<LL?>(null) }
    var dest by remember { mutableStateOf<LL?>(null) }
    var bearing by remember { mutableStateOf(0f) }
    var tilt by remember { mutableStateOf(0f) }
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Geocode.Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var route by remember { mutableStateOf<Routing.Route?>(null) }
    var routing by remember { mutableStateOf(false) }
    var navigating by remember { mutableStateOf(false) }
    var offCount by remember { mutableStateOf(0) }
    var rerouteTick by remember { mutableStateOf(0) }
    val zoomCh = remember { Channel<Int>(Channel.UNLIMITED) }
    val centerCh = remember { Channel<Unit>(Channel.UNLIMITED) }

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPerm.launch(Manifest.permission.ACCESS_FINE_LOCATION) }

    // GPS position
    DisposableEffect(granted) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) { here = LL(loc.latitude, loc.longitude); if (loc.hasBearing() && loc.speed > 1f) bearing = loc.bearing }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("old API levels still call it")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (granted) {
            try { @SuppressLint("MissingPermission") val a = lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, l) } catch (_: Throwable) {}
            try { @SuppressLint("MissingPermission") val b = lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 0f, l) } catch (_: Throwable) {}
        }
        onDispose { try { lm.removeUpdates(l) } catch (_: Throwable) {} }
    }

    // street speed limit, refreshed every few seconds
    LaunchedEffect(showSpeed) {
        while (true) {
            val h = here
            if (showSpeed && h != null) limit = withContext(Dispatchers.IO) { Overpass.speedLimit(h.lat, h.lng) }
            delay(6000)
        }
    }
    // shop names near us (pinned on the OpenStreetMap map; Google Maps already draws shop names itself)
    LaunchedEffect(showShops, useGoogle) {
        var last: LL? = null
        while (true) {
            val h = here ?: LL(city.lat, city.lng)
            if (showShops && !useGoogle) {
                val l = last
                if (l == null || Math.abs(l.lat - h.lat) + Math.abs(l.lng - h.lng) > 0.003) {
                    last = h
                    shops = withContext(Dispatchers.IO) { Overpass.shops(h.lat, h.lng) }
                }
            } else shops = emptyList()
            delay(8000)
        }
    }

    LaunchedEffect(Unit) { Toast.makeText(ctx, "اضغط على أي مكان في الخريطة لرسم الطريق", Toast.LENGTH_LONG).show() }

    // draw the route whenever a destination is picked (or we left the road and need a new one)
    LaunchedEffect(dest, rerouteTick) {
        val d = dest
        if (d == null) { route = null; return@LaunchedEffect }
        val f = here ?: LL(city.lat, city.lng)
        routing = true
        val r = withContext(Dispatchers.IO) { Routing.route(f.lat, f.lng, d.lat, d.lng) }
        routing = false
        if (r == null) {
            Toast.makeText(ctx, "تعذر رسم الطريق، تأكد من الإنترنت", Toast.LENGTH_LONG).show()
            if (!navigating) dest = null
        } else { route = r; offCount = 0 }
    }

    // progress along the route
    val rt = route
    val near = remember(rt, here) { val h = here; if (rt != null && h != null) rt.nearest(h.lat, h.lng) else null }
    val remM = if (rt != null && near != null) (rt.cum.last() - rt.cum[near.first]).coerceAtLeast(0.0) else rt?.distM ?: 0.0
    val remS = if (rt != null && rt.cum.last() > 0) rt.durS * remM / rt.cum.last() else 0.0
    val etaText = now.plusSeconds(remS.toLong()).format(DateTimeFormatter.ofPattern("h:mm a"))
    var nextText: String? = null
    var nextDist = 0.0
    if (rt != null && near != null) {
        for (k in rt.steps.indices) {
            if (k > 0 && rt.stepIdx[k] > near.first) { nextText = rt.steps[k].text; nextDist = rt.cum[rt.stepIdx[k]] - rt.cum[near.first]; break }
        }
    }
    val nt: String? = nextText
    val nd = nextDist
    LaunchedEffect(here) {
        if (!navigating || rt == null || near == null) return@LaunchedEffect
        if (remM < 30) {
            Toast.makeText(ctx, "وصلت إلى وجهتك", Toast.LENGTH_LONG).show()
            navigating = false; dest = null; route = null
        } else if (near.second > 70) {
            offCount++
            if (offCount >= 4) { offCount = 0; rerouteTick++ }
        } else offCount = 0
    }
    // picking a destination tips the map into a 3D view from behind; two fingers (drag up/down) change the angle
    LaunchedEffect(dest) { tilt = if (dest != null) 45f else 0f }
    LaunchedEffect(navigating) { if (navigating) tilt = 60f }
    // before "start" the map shows the whole route, after it the map follows the car
    LaunchedEffect(navigating) { if (navigating) follow = true }

    Box(Modifier.fillMaxSize()) {
        if (useGoogle) GoogleBackground(here, follow, night, showTraffic, granted, LL(city.lat, city.lng), zoomCh, centerCh)
        else OsmBackground(ctx.getString(R.string.maptiler_key), here, follow && (dest == null || navigating), night, satellite, shops, LL(city.lat, city.lng), zoomCh, centerCh,
            route, dest, navigating, bearing, tilt, { tilt = it }) { if (!navigating) { dest = it; results = emptyList() } }

        // top bar on a soft panel so it stays readable over the map
        Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 22.dp, vertical = 12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)).background(p.panel.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 4.dp)) {
            TopBar(vm, s, cfg, now, onStyles) { go(Screen.SETTINGS) }
        }

        if (navigating && nt != null) {
            Row(Modifier.align(Alignment.TopCenter).padding(top = 92.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0F7A3E)).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Navigation, null, tint = Color.White, modifier = Modifier.size(34.dp))
                Column {
                    Text(nt, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(distText(nd), color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
                }
            }
        }

        // place search (type a name like "مكتبة جرير الرياض")
        if (!navigating) Column(Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 98.dp).width(480.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fun doSearch() {
                val t = q.trim(); if (t.isEmpty()) return
                focus.clearFocus(); searching = true
                scope.launch {
                    val key = ctx.getString(R.string.maptiler_key)
                    val r = withContext(Dispatchers.IO) { Geocode.search(t, key, here?.lat ?: city.lat, here?.lng ?: city.lng) }
                    searching = false; results = r
                    if (r.isEmpty()) Toast.makeText(ctx, "ما لقيت نتائج، جرّب تكتب اسم المدينة مع المكان", Toast.LENGTH_LONG).show()
                }
            }
            val pill = RoundedCornerShape(32.dp)
            Row(Modifier.fillMaxWidth().height(64.dp).shadow(14.dp, pill).clip(pill).background(p.panel.copy(alpha = 0.96f)).border(1.dp, p.border, pill).padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Place, null, tint = p.accent, modifier = Modifier.size(28.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (q.isEmpty()) Text("إلى أين تريد الذهاب؟ مثال: مكتبة جرير الرياض", color = p.textDim, fontSize = 16.sp, maxLines = 1)
                    BasicTextField(value = q, onValueChange = { q = it }, singleLine = true, textStyle = TextStyle(color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }), modifier = Modifier.fillMaxWidth())
                }
                if (q.isNotEmpty()) Box(Modifier.size(36.dp).clip(CircleShape).background(p.text.copy(alpha = 0.10f)).clickable { q = ""; results = emptyList() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, null, tint = p.text, modifier = Modifier.size(20.dp))
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent2))).clickable { doSearch() }, contentAlignment = Alignment.Center) {
                    if (searching) Text("…", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) else Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
            if (results.isNotEmpty()) {
                val card = RoundedCornerShape(26.dp)
                Column(Modifier.fillMaxWidth().shadow(14.dp, card).clip(card).background(p.panel.copy(alpha = 0.97f)).border(1.dp, p.border, card)) {
                    results.forEachIndexed { i, r ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(p.border))
                        Row(Modifier.fillMaxWidth().clickable { dest = LL(r.lat, r.lng); results = emptyList(); follow = false }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Place, null, tint = p.accent, modifier = Modifier.size(24.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(r.addr, color = p.textDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.Directions, null, tint = p.accent, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }

        // map controls, in three glass groups
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MapGroup {
                MapBtn(Icons.Rounded.Add, false) { zoomCh.trySend(1) }
                MapBtn(Icons.Rounded.Remove, false) { zoomCh.trySend(-1) }
            }
            MapGroup {
                MapBtn(Icons.Rounded.MyLocation, follow) { follow = !follow; if (follow) centerCh.trySend(Unit) }
                MapBtn(Icons.Rounded.ThreeDRotation, tilt > 1f && !useGoogle) {
                    if (useGoogle) Toast.makeText(ctx, "العرض ثلاثي الأبعاد على خريطة OSM", Toast.LENGTH_SHORT).show() else tilt = if (tilt > 1f) 0f else 55f
                }
                MapBtn(Icons.Rounded.Layers, satellite) { satellite = !satellite }
                MapBtn(Icons.Rounded.DarkMode, night && !satellite) { night = !night }
            }
            MapGroup {
                MapBtn(Icons.Rounded.Storefront, showShops && !useGoogle) {
                    if (useGoogle) Toast.makeText(ctx, "أسماء المحلات ظاهرة على خريطة قوقل نفسها", Toast.LENGTH_SHORT).show() else showShops = !showShops
                }
                MapBtn(Icons.Rounded.Speed, showSpeed) { showSpeed = !showSpeed }
                MapBtn(Icons.Rounded.Traffic, showTraffic && useGoogle) {
                    if (useGoogle) showTraffic = !showTraffic
                    else Toast.makeText(ctx, "الزحمة تحتاج خريطة قوقل (ضع مفتاح قوقل في maps_key.xml)", Toast.LENGTH_LONG).show()
                }
            }
        }

        // speed + street limit
        Row(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 128.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(p.panel.copy(alpha = 0.92f)).padding(horizontal = 22.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val over = limit?.let { s.speedKmh > it } == true
                Text(s.speedKmh.toString(), color = if (over) p.bad else p.text, fontSize = 64.sp, fontWeight = FontWeight.Black)
                Text("كم/س", color = p.textDim, fontSize = 13.sp)
            }
            if (showSpeed) limit?.let { l ->
                Box(Modifier.size(84.dp).clip(CircleShape).background(Color.White).border(10.dp, Color(0xFFE02424), CircleShape), contentAlignment = Alignment.Center) {
                    Text(l.toString(), color = Color(0xFF111111), fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // music + dock
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dest != null) RouteCard(routing && route == null, if (route != null) remM else null, remS, etaText, navigating,
                onStart = { if (route != null) navigating = true },
                onCancel = { navigating = false; dest = null; route = null })
            else MusicBar(vm)
            Dock(vm, go)
        }
    }
}

// ------------------------------------------------------------ Google Maps

@Composable
private fun GoogleBackground(here: LL?, follow: Boolean, night: Boolean, traffic: Boolean, granted: Boolean, start: LL, zoomCh: Channel<Int>, centerCh: Channel<Unit>) {
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(LatLng(start.lat, start.lng), 16f) }
    LaunchedEffect(here, follow) {
        val h = here
        if (follow && h != null) camera.animate(CameraUpdateFactory.newLatLng(LatLng(h.lat, h.lng)), 600)
    }
    LaunchedEffect(route, mv) {
        val m = mv ?: return@LaunchedEffect
        m.overlays.remove(line)
        if (route != null) {
            line.setPoints(route.pts.map { GeoPoint(it[0], it[1]) })
            m.overlays.add(1, line)
            if (!navigating) m.zoomToBoundingBox(BoundingBox.fromGeoPoints(line.actualPoints).increaseByScale(1.25f), true, 140)
        }
        m.invalidate()
    }
    LaunchedEffect(dest, mv) {
        val m = mv ?: return@LaunchedEffect
        flag.value?.let { m.overlays.remove(it) }; flag.value = null
        if (dest != null) {
            val mk = org.osmdroid.views.overlay.Marker(m)
            mk.position = GeoPoint(dest.lat, dest.lng); mk.title = "الوجهة"
            mk.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM)
            m.overlays.add(mk); flag.value = mk
        }
        m.invalidate()
    }
    LaunchedEffect(navigating, mv) { if (navigating) mv?.let { it.controller.setZoom(17.5); here?.let { h -> it.controller.animateTo(GeoPoint(h.lat, h.lng)) } } }
    LaunchedEffect(Unit) { for (d in zoomCh) camera.animate(if (d > 0) CameraUpdateFactory.zoomIn() else CameraUpdateFactory.zoomOut()) }
    LaunchedEffect(Unit) {
        for (u in centerCh) { here?.let { camera.animate(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lng), 16f)) } }
    }
    val style = remember(night) { if (night) MapStyleOptions(NIGHT_STYLE) else null }
    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = camera,
        properties = MapProperties(isTrafficEnabled = traffic, isMyLocationEnabled = granted, mapStyleOptions = style),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false, compassEnabled = false, mapToolbarEnabled = false)
    )
}

// ------------------------------------------------------------ OpenStreetMap (free, no key)

@Composable
private fun OsmBackground(key: String, here: LL?, follow: Boolean, night: Boolean, satellite: Boolean, shops: List<Overpass.Shop>, start: LL, zoomCh: Channel<Int>, centerCh: Channel<Unit>,
                          route: Routing.Route?, dest: LL?, navigating: Boolean, bearing: Float, tilt: Float, onTilt: (Float) -> Unit, onTap: (LL) -> Unit) {
    var mv by remember { mutableStateOf<MapView?>(null) }
    val tiltNow = rememberUpdatedState(tilt)
    val tiltCb = rememberUpdatedState(onTilt)
    val tapCb = rememberUpdatedState(onTap)
    val line = remember { Polyline().apply { outlinePaint.color = 0xFF2F7BFF.toInt(); outlinePaint.strokeWidth = 16f; outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND } }
    val flag = remember { mutableStateOf<org.osmdroid.views.overlay.Marker?>(null) }
    val me = remember { mutableStateOf<org.osmdroid.views.overlay.Marker?>(null) }
    val pins = remember { mutableListOf<org.osmdroid.views.overlay.Marker>() }

    val ctx = LocalContext.current
    LaunchedEffect(here, follow, mv, bearing, navigating) {
        val m = mv ?: return@LaunchedEffect
        val h = here ?: return@LaunchedEffect
        val pt = GeoPoint(h.lat, h.lng)
        val marker = me.value ?: org.osmdroid.views.overlay.Marker(m).also {
            it.icon = meIcon(ctx); it.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER)
            it.setOnMarkerClickListener { _, _ -> true }; m.overlays.add(it); me.value = it
        }
        marker.position = pt
        marker.rotation = if (navigating) 0f else bearing   // while navigating the map turns with the car, so the arrow stays pointing up
        if (follow) m.controller.animateTo(pt)
        m.invalidate()
    }
    LaunchedEffect(Unit) { for (d in zoomCh) { if (d > 0) mv?.controller?.zoomIn() else mv?.controller?.zoomOut() } }
    LaunchedEffect(Unit) { for (u in centerCh) { here?.let { mv?.controller?.animateTo(GeoPoint(it.lat, it.lng)) } } }
    LaunchedEffect(shops, mv) {
        val m = mv ?: return@LaunchedEffect
        pins.forEach { m.overlays.remove(it) }
        pins.clear()
        shops.forEach { sh ->
            val pin = org.osmdroid.views.overlay.Marker(m)
            pin.position = GeoPoint(sh.lat, sh.lon)
            pin.title = sh.name
            pin.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM)
            pin.setOnMarkerClickListener { mk, _ -> mk.showInfoWindow(); tapCb.value(LL(mk.position.latitude, mk.position.longitude)); true }
            pins.add(pin); m.overlays.add(pin)
        }
        m.invalidate()
    }
    DisposableEffect(Unit) { onDispose { mv?.onDetach() } }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val sw = maxWidth; val sh = maxHeight
    AndroidView(
        modifier = Modifier.offset(y = sh * 0.10f).requiredSize(sw * 1.8f, sh * 2.2f),
        factory = { c ->
            Configuration.getInstance().apply {
                userAgentValue = c.packageName
                osmdroidBasePath = File(c.cacheDir, "osm")
                osmdroidTileCache = File(c.cacheDir, "osm/tiles")
            }
            MapView(c).apply {
                setTileSource(tileSource(key, night, satellite)); tag = "$night$satellite"
                setMultiTouchControls(true)
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                controller.setZoom(16.0)
                controller.setCenter(GeoPoint(start.lat, start.lng))
                overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { tapCb.value(LL(p.latitude, p.longitude)); return true }
                    override fun longPressHelper(p: GeoPoint): Boolean { tapCb.value(LL(p.latitude, p.longitude)); return true }
                }))
                setOnTouchListener(object : android.view.View.OnTouchListener {
                    var startY = 0f; var startD = 0f; var lastY = 0f; var tiltMode = false
                    override fun onTouch(v: android.view.View, ev: android.view.MotionEvent): Boolean {
                        if (ev.pointerCount != 2) { tiltMode = false; return false }
                        val y = (ev.getY(0) + ev.getY(1)) / 2f
                        val d = Math.hypot((ev.getX(0) - ev.getX(1)).toDouble(), (ev.getY(0) - ev.getY(1)).toDouble()).toFloat()
                        when (ev.actionMasked) {
                            android.view.MotionEvent.ACTION_POINTER_DOWN -> { startY = y; startD = d; lastY = y; tiltMode = false }
                            android.view.MotionEvent.ACTION_MOVE -> {
                                if (!tiltMode && Math.abs(y - startY) > 26f && Math.abs(d - startD) < 22f) { tiltMode = true; lastY = y }
                                if (tiltMode) {
                                    tiltCb.value((tiltNow.value - (y - lastY) * 0.12f).coerceIn(0f, 70f))
                                    lastY = y
                                    return true
                                }
                            }
                        }
                        return tiltMode
                    }
                })
                mv = this
            }
        },
        update = { v ->
            val sig = "$night$satellite"
            if (v.tag != sig) { v.setTileSource(tileSource(key, night, satellite)); v.tag = sig }
            applyTilt(v, tilt)
            v.mapOrientation = if (navigating) -bearing else 0f
            v.invalidate()
        }
    )
    }
}

/** Perspective tilt (0 = from above, up to ~70 = looking forward like a navigation view). The direction is checked on the real matrix so it always leans the right way. */
private fun applyTilt(v: android.view.View, t: Float) {
    if (v.width == 0 || v.height == 0) return
    v.pivotX = v.width / 2f; v.pivotY = v.height / 2f
    v.cameraDistance = v.height * 2.5f
    v.rotationX = t
    if (t > 1f) {
        val pts = floatArrayOf(0f, 0f, v.width.toFloat(), 0f, 0f, v.height.toFloat(), v.width.toFloat(), v.height.toFloat())
        v.matrix.mapPoints(pts)
        if (pts[2] - pts[0] > pts[6] - pts[4]) v.rotationX = -t   // top must be the narrow (far) edge
    }
}

@Composable
private fun MapGroup(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val sh = RoundedCornerShape(30.dp)
    Column(Modifier.shadow(12.dp, sh).clip(sh).background(p.panel.copy(alpha = 0.94f)).border(1.dp, p.border, sh).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
private fun MapBtn(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) p.accent else Color.Transparent).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) Color.White else p.text, modifier = Modifier.size(27.dp))
    }
}

private fun distText(m: Double): String = if (m >= 1000) "%.1f كم".format(m / 1000) else "${(m / 10).toInt() * 10} م"
private fun timeText(sec: Double): String { val m = Math.max(1, Math.round(sec / 60.0).toInt()); return if (m >= 60) "${m / 60} س ${m % 60} د" else "$m د" }

@Composable
private fun RouteCard(loading: Boolean, remM: Double?, remS: Double, eta: String, navigating: Boolean, onStart: () -> Unit, onCancel: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.panel.copy(alpha = 0.95f)).border(1.dp, p.border, RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (loading || remM == null) {
            Text("جاري رسم الطريق...", color = p.text, fontSize = 20.sp, modifier = Modifier.weight(1f))
        } else {
            Column(Modifier.weight(1f)) {
                Text(timeText(remS) + "  •  " + distText(remM), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("الوصول الساعة $eta", color = p.textDim, fontSize = 16.sp)
            }
        }
        if (!navigating && remM != null) Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF16A34A)).clickable(onClick = onStart).padding(horizontal = 28.dp, vertical = 12.dp)) {
            Text("ابدأ", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFDC2626)).clickable(onClick = onCancel).padding(horizontal = 22.dp, vertical = 12.dp)) {
            Text(if (navigating) "إنهاء" else "إلغاء", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}


/** Blue circle with a white arrow (like Google Maps), rotated by the driving direction. */
private fun meIcon(ctx: Context): android.graphics.drawable.Drawable {
    val d = ctx.resources.displayMetrics.density
    val sz = (60 * d).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val pa = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val cx = sz / 2f; val cy = sz / 2f; val r = sz * 0.34f
    pa.color = 0x332F7BFF; c.drawCircle(cx, cy, sz / 2f, pa)
    pa.color = android.graphics.Color.WHITE; c.drawCircle(cx, cy, r + 3 * d, pa)
    pa.color = 0xFF1A73E8.toInt(); c.drawCircle(cx, cy, r, pa)
    val path = android.graphics.Path()
    path.moveTo(cx, cy - r * 0.62f); path.lineTo(cx + r * 0.46f, cy + r * 0.50f); path.lineTo(cx, cy + r * 0.20f); path.lineTo(cx - r * 0.46f, cy + r * 0.50f); path.close()
    pa.color = android.graphics.Color.WHITE; c.drawPath(path, pa)
    return android.graphics.drawable.BitmapDrawable(ctx.resources, bmp)
}
