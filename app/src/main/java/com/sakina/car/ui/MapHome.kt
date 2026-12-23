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
import androidx.compose.ui.graphics.Color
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
            override fun onLocationChanged(loc: Location) { here = LL(loc.latitude, loc.longitude) }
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
    // before "start" the map shows the whole route, after it the map follows the car
    LaunchedEffect(navigating) { if (navigating) follow = true }

    Box(Modifier.fillMaxSize()) {
        if (useGoogle) GoogleBackground(here, follow, night, showTraffic, granted, LL(city.lat, city.lng), zoomCh, centerCh)
        else OsmBackground(ctx.getString(R.string.maptiler_key), here, follow && (dest == null || navigating), night, satellite, shops, LL(city.lat, city.lng), zoomCh, centerCh,
            route, dest, navigating) { if (!navigating) dest = it }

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

        // map controls
        Column(Modifier.align(Alignment.CenterEnd).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MapBtn(Icons.Rounded.Add, false) { zoomCh.trySend(1) }
            MapBtn(Icons.Rounded.Remove, false) { zoomCh.trySend(-1) }
            MapBtn(Icons.Rounded.MyLocation, follow) { follow = !follow; if (follow) centerCh.trySend(Unit) }
            MapBtn(Icons.Rounded.Layers, satellite) { satellite = !satellite }
            MapBtn(Icons.Rounded.DarkMode, night && !satellite) { night = !night }
            MapBtn(Icons.Rounded.Traffic, showTraffic && useGoogle) {
                if (useGoogle) showTraffic = !showTraffic
                else Toast.makeText(ctx, "الزحمة تحتاج خريطة قوقل (ضع مفتاح قوقل في maps_key.xml)", Toast.LENGTH_LONG).show()
            }
            MapBtn(Icons.Rounded.Storefront, showShops && !useGoogle) {
                if (useGoogle) Toast.makeText(ctx, "أسماء المحلات ظاهرة على خريطة قوقل نفسها", Toast.LENGTH_SHORT).show() else showShops = !showShops
            }
            MapBtn(Icons.Rounded.Speed, showSpeed) { showSpeed = !showSpeed }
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
                          route: Routing.Route?, dest: LL?, navigating: Boolean, onTap: (LL) -> Unit) {
    var mv by remember { mutableStateOf<MapView?>(null) }
    val tapCb = rememberUpdatedState(onTap)
    val line = remember { Polyline().apply { outlinePaint.color = 0xFF2F7BFF.toInt(); outlinePaint.strokeWidth = 16f; outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND } }
    val flag = remember { mutableStateOf<org.osmdroid.views.overlay.Marker?>(null) }
    val me = remember { mutableStateOf<org.osmdroid.views.overlay.Marker?>(null) }
    val pins = remember { mutableListOf<org.osmdroid.views.overlay.Marker>() }

    LaunchedEffect(here, follow, mv) {
        val m = mv ?: return@LaunchedEffect
        val h = here ?: return@LaunchedEffect
        val pt = GeoPoint(h.lat, h.lng)
        val marker = me.value ?: org.osmdroid.views.overlay.Marker(m).also { it.title = "موقعي"; m.overlays.add(it); me.value = it }
        marker.position = pt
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

    AndroidView(
        modifier = Modifier.fillMaxSize(),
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
                mv = this
            }
        },
        update = { v ->
            val sig = "$night$satellite"
            if (v.tag != sig) { v.setTileSource(tileSource(key, night, satellite)); v.tag = sig }
            v.invalidate()
        }
    )
}

@Composable
private fun MapBtn(icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(54.dp).clip(CircleShape).background(if (on) p.accent else p.panel.copy(alpha = 0.92f)).border(1.dp, p.border, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) Color.White else p.text, modifier = Modifier.size(28.dp))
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
