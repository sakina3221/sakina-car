package com.sakina.car.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Place search by name ("مكتبة جرير الرياض"): MapTiler geocoding first (uses the MapTiler key), OpenStreetMap Nominatim as a backup. */
object Geocode {
    data class Place(val name: String, val addr: String, val lat: Double, val lng: Double)

    private fun get(u: String): String? = try {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000; c.setRequestProperty("User-Agent", "SakinaCar/1.0")
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (_: Throwable) { null }

    fun search(q: String, key: String, nearLat: Double?, nearLng: Double?): List<Place> {
        val out = ArrayList<Place>()
        if (key.isNotBlank()) {
            val prox = if (nearLat != null && nearLng != null) "&proximity=$nearLng,$nearLat" else ""
            val body = get("https://api.maptiler.com/geocoding/${Uri.encode(q)}.json?key=$key&language=ar&limit=6$prox")
            if (body != null) try {
                val fs = JSONObject(body).getJSONArray("features")
                for (i in 0 until fs.length()) {
                    val f = fs.getJSONObject(i)
                    val c = f.optJSONArray("center") ?: f.getJSONObject("geometry").getJSONArray("coordinates")
                    val full = f.optString("place_name")
                    val name = f.optString("text").ifBlank { full.substringBefore(",") }
                    out.add(Place(name, full, c.getDouble(1), c.getDouble(0)))
                }
            } catch (_: Throwable) {}
        }
        if (out.isEmpty()) {
            val body = get("https://nominatim.openstreetmap.org/search?q=${Uri.encode(q)}&format=json&limit=6&accept-language=ar")
            if (body != null) try {
                val a = JSONArray(body)
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    val full = o.optString("display_name")
                    out.add(Place(o.optString("name").ifBlank { full.substringBefore(",") }, full, o.getDouble("lat"), o.getDouble("lon")))
                }
            } catch (_: Throwable) {}
        }
        return out
    }
}
