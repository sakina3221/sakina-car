package com.sakina.car.data

import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import com.sakina.car.Sounds
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One camera point. src: osm (OpenStreetMap), url (the user's trusted source), user (added by the user from the car). */
data class Cam(val id: String, val lat: Double, val lon: Double, val src: String, val limit: Int? = null, val name: String = "")

object SaherGeo {
    fun dist(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val r = 6371000.0
        val dLa = Math.toRadians(la2 - la1); val dLo = Math.toRadians(lo2 - lo1)
        val a = Math.sin(dLa / 2).let { it * it } + Math.cos(Math.toRadians(la1)) * Math.cos(Math.toRadians(la2)) * Math.sin(dLo / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(a))
    }
    fun bearing(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val p1 = Math.toRadians(la1); val p2 = Math.toRadians(la2); val dl = Math.toRadians(lo2 - lo1)
        val y = Math.sin(dl) * Math.cos(p2); val x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl)
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360
    }
    fun angleDiff(a: Double, b: Double): Double { val d = Math.abs(a - b) % 360; return if (d > 180) 360 - d else d }
    fun distText(m: Double): String = if (m >= 1000) "%.1f كم".format(java.util.Locale.US, m / 1000) else "${(m / 10).toInt() * 10} م"
}

/** Camera data sources. Nothing here is invented: points come only from OpenStreetMap, from a source the user sets, or from the user. */
object SaherData {
    private fun limitOf(v: String?): Int? = if (v == null || v.contains("mph")) null else Regex("\\d+").find(v)?.value?.toIntOrNull()?.takeIf { it in 20..200 }

    /** OpenStreetMap speed cameras (crowd-sourced) in a box around the point. Null = no connection. */
    fun fetchOsm(lat: Double, lon: Double): List<Cam>? {
        val d = 0.35
        val bb = "${lat - d},${lon - d},${lat + d},${lon + d}"
        val q = "[out:json][timeout:25];(node[\"highway\"=\"speed_camera\"]($bb);node[\"enforcement\"=\"maxspeed\"]($bb););out body 800;"
        val txt = Overpass.post(q) ?: return null
        return try {
            val arr = JSONObject(txt).getJSONArray("elements")
            (0 until arr.length()).mapNotNull { i ->
                val e = arr.getJSONObject(i)
                if (!e.has("lat")) return@mapNotNull null
                val t = e.optJSONObject("tags")
                Cam("osm${e.getLong("id")}", e.getDouble("lat"), e.getDouble("lon"), "osm", limitOf(t?.optString("maxspeed")), t?.optString("name") ?: "")
            }.distinctBy { it.id }
        } catch (_: Throwable) { null }
    }

    /** Built-in extra source: driver-reported cameras for Saudi Arabia (MapAtlas, CC BY 4.0). */
    const val ATLAS_SA = "https://mapatlas.eu/data/camera-index/SA.geojson"

    /** The user's own trusted source: GeoJSON, a JSON array [{lat,lon,limit,name}] or CSV lines "lat,lon[,limit[,name]]". */
    fun fetchUrl(url: String): List<Cam>? {
        val txt = try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 15000; c.setRequestProperty("User-Agent", "SakinaCar/1.0")
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Throwable) { null } ?: return null
        return parseExternal(txt)
    }

    fun parseExternal(txt: String): List<Cam>? {
        val t = txt.trim()
        return try {
            val out = ArrayList<Cam>()
            if (t.startsWith("{") || t.startsWith("[")) {
                val feats: JSONArray = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("features") ?: JSONArray()
                for (i in 0 until feats.length()) {
                    val f = feats.getJSONObject(i)
                    val g = f.optJSONObject("geometry")
                    val props = f.optJSONObject("properties") ?: f
                    val lon: Double; val lat: Double
                    if (g != null && g.optString("type") == "Point") { val c = g.getJSONArray("coordinates"); lon = c.getDouble(0); lat = c.getDouble(1) }
                    else if (f.has("lat") && (f.has("lon") || f.has("lng"))) { lat = f.getDouble("lat"); lon = if (f.has("lon")) f.getDouble("lon") else f.getDouble("lng") }
                    else continue
                    out.add(Cam("url$i", lat, lon, "url", limitOf(props.optString("limit", props.optString("maxspeed", ""))), props.optString("name", "")))
                }
            } else {
                t.lines().forEachIndexed { i, ln ->
                    val p = ln.split(",", ";").map { it.trim() }
                    val la = p.getOrNull(0)?.toDoubleOrNull(); val lo = p.getOrNull(1)?.toDoubleOrNull()
                    if (la != null && lo != null) out.add(Cam("url$i", la, lo, "url", limitOf(p.getOrNull(2)), p.drop(3).joinToString(" ")))
                }
            }
            out.filter { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) { null }
    }

    fun toJson(l: List<Cam>): JSONArray = JSONArray().also { a -> l.forEach { c -> a.put(JSONObject().put("id", c.id).put("la", c.lat).put("lo", c.lon).put("s", c.src).put("l", c.limit ?: 0).put("n", c.name)) } }
    fun fromJson(a: JSONArray): List<Cam> = (0 until a.length()).map { i -> a.getJSONObject(i).let { Cam(it.getString("id"), it.getDouble("la"), it.getDouble("lo"), it.getString("s"), it.optInt("l", 0).takeIf { v -> v > 0 }, it.optString("n", "")) } }
}

/** Keeps the camera list (cached on the device, so it works offline), follows GPS and raises the approach alert. */
class SaherEngine(
    private val app: Application, private val scope: CoroutineScope,
    private val cfg: () -> SettingsData, private val speedKmh: () -> Int,
    private val raise: (String, String) -> Unit
) {
    data class Loc(val lat: Double, val lon: Double, val bearing: Float?, val speedMs: Float)

    private val _loc = MutableStateFlow<Loc?>(null); val loc: StateFlow<Loc?> = _loc.asStateFlow()
    private val _cams = MutableStateFlow<List<Cam>>(emptyList()); val cams: StateFlow<List<Cam>> = _cams.asStateFlow()
    private val _status = MutableStateFlow(""); val status: StateFlow<String> = _status.asStateFlow()
    private val _busy = MutableStateFlow(false); val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _updated = MutableStateFlow(0L); val updated: StateFlow<Long> = _updated.asStateFlow()

    private var osm: List<Cam> = emptyList(); private var url: List<Cam> = emptyList(); private var user: List<Cam> = emptyList()
    private var osmAt = 0L; private var osmLat = 0.0; private var osmLon = 0.0; private var urlAt = 0L
    private val alerted = HashSet<String>()
    private var listener: LocationListener? = null
    private fun f(n: String) = File(app.filesDir, n)

    init {
        try {
            f("saher_osm.json").takeIf { it.exists() }?.let { val j = JSONObject(it.readText()); osm = SaherData.fromJson(j.getJSONArray("c")); osmAt = j.getLong("t"); osmLat = j.getDouble("la"); osmLon = j.getDouble("lo") }
            f("saher_url.json").takeIf { it.exists() }?.let { val j = JSONObject(it.readText()); url = SaherData.fromJson(j.getJSONArray("c")); urlAt = j.getLong("t") }
            f("saher_user.json").takeIf { it.exists() }?.let { user = SaherData.fromJson(JSONArray(it.readText())) }
        } catch (_: Throwable) {}
        merge(); if (osmAt > 0) _updated.value = osmAt
        start()
        scope.launch {
            while (true) {
                delay(30_000)
                if (cfg().saherOn) maybeRefresh(false)
            }
        }
    }

    private fun merge() { _cams.value = (osm + url + user).distinctBy { it.id } }

    @SuppressLint("MissingPermission")
    fun start() {
        if (listener != null) return
        if (app.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(l: Location) {
                _loc.value = Loc(l.latitude, l.longitude, if (l.hasBearing() && l.speed > 2f) l.bearing else null, l.speed)
                check()
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("old API levels still call it")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, l, android.os.Looper.getMainLooper()); listener = l } catch (_: Throwable) {}
        try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4000L, 0f, l, android.os.Looper.getMainLooper()); listener = l } catch (_: Throwable) {}
    }

    private fun check() {
        val c = cfg(); val me = _loc.value ?: return
        if (!c.saherOn || me.speedMs < 2f) return
        for (cam in _cams.value) {
            val d = SaherGeo.dist(me.lat, me.lon, cam.lat, cam.lon)
            if (d > c.saherDist + 400) { alerted.remove(cam.id); continue }
            if (d > c.saherDist || cam.id in alerted) continue
            val hd = me.bearing ?: continue
            if (SaherGeo.angleDiff(hd.toDouble(), SaherGeo.bearing(me.lat, me.lon, cam.lat, cam.lon)) > 70) continue
            alerted.add(cam.id)
            val lim = cam.limit
            val extra = when { lim == null -> ""; speedKmh() > lim -> " — السرعة المحددة $lim وسرعتك أعلى، خفف السرعة" else -> " — السرعة المحددة $lim" }
            raise("كاميرا ساهر أمامك", "على بعد ${SaherGeo.distText(d)}$extra")
            if (c.saherSound) Sounds.saher(app)
            break
        }
    }

    private suspend fun maybeRefresh(force: Boolean) {
        val me = _loc.value
        val c = cfg()
        val week = 7L * 24 * 3600 * 1000
        val needOsm = me != null && (force || osmAt == 0L || System.currentTimeMillis() - osmAt > week || SaherGeo.dist(me.lat, me.lon, osmLat, osmLon) > 12000)
        val needUrl = (force || System.currentTimeMillis() - urlAt > 24L * 3600 * 1000)
        if (!needOsm && !needUrl) return
        if (_busy.value) return
        _busy.value = true
        var msg = ""
        withContext(Dispatchers.IO) {
            if (needOsm && me != null) {
                val r = SaherData.fetchOsm(me.lat, me.lon)
                if (r == null) msg += "تعذر التحديث من OpenStreetMap (تحقق من الإنترنت)، المستخدم آخر نسخة محفوظة. "
                else {
                    osm = r; osmAt = System.currentTimeMillis(); osmLat = me.lat; osmLon = me.lon
                    try { f("saher_osm.json").writeText(JSONObject().put("t", osmAt).put("la", osmLat).put("lo", osmLon).put("c", SaherData.toJson(r)).toString()) } catch (_: Throwable) {}
                    msg += "تم تحديث ${r.size} كاميرا من OpenStreetMap. "
                }
            }
            if (needUrl) {
                val a = SaherData.fetchUrl(SaherData.ATLAS_SA)
                val u = if (c.saherUrl.isNotBlank()) SaherData.fetchUrl(c.saherUrl) else null
                if (a == null) msg += "تعذر تحميل بلاغات السائقين (تحقق من الإنترنت). "
                else msg += "تم تحديث ${a.size} نقطة من بلاغات السائقين. "
                if (c.saherUrl.isNotBlank()) msg += if (u == null) "تعذر قراءة المصدر الذي حددته. " else "تم تحديث ${u.size} نقطة من مصدرك. "
                val all = (a ?: emptyList()) + (u ?: emptyList())
                if (all.isNotEmpty()) {
                    url = all.mapIndexed { i, x -> x.copy(id = "url$i") }; urlAt = System.currentTimeMillis()
                    try { f("saher_url.json").writeText(JSONObject().put("t", urlAt).put("c", SaherData.toJson(url)).toString()) } catch (_: Throwable) {}
                }
            }
        }
        merge(); _updated.value = maxOf(osmAt, urlAt); _status.value = msg.trim(); _busy.value = false
    }

    fun refreshNow() { scope.launch { maybeRefresh(true) } }

    fun addHere(): Boolean {
        val me = _loc.value ?: return false
        user = user + Cam("user${System.currentTimeMillis()}", me.lat, me.lon, "user", null, "أضفتها أنا")
        try { f("saher_user.json").writeText(SaherData.toJson(user).toString()) } catch (_: Throwable) {}
        merge(); return true
    }

    fun removeUser(id: String) {
        user = user.filter { it.id != id }
        try { f("saher_user.json").writeText(SaherData.toJson(user).toString()) } catch (_: Throwable) {}
        merge()
    }
}
