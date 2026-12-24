package com.sakina.car.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Free OpenStreetMap data (overpass-api.de): shop names near a point, and the posted speed limit of the street you are on. */
object Overpass {
    data class Shop(val name: String, val lat: Double, val lon: Double, val kind: String)

    internal fun post(query: String): String? = try {
        val c = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 8000; c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "SakinaCar/1.0")
        c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (_: Throwable) { null }

    fun shops(lat: Double, lon: Double, radius: Int = 700): List<Shop> {
        val q = "[out:json][timeout:10];(node(around:$radius,$lat,$lon)[name][shop];" +
            "node(around:$radius,$lat,$lon)[name][amenity~\"restaurant|cafe|fast_food|fuel|pharmacy|bank|hospital\"];);out 45;"
        val txt = post(q) ?: return emptyList()
        return try {
            val arr = JSONObject(txt).getJSONArray("elements")
            (0 until arr.length()).mapNotNull { i ->
                val e = arr.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: return@mapNotNull null
                val name = tags.optString("name")
                if (name.isBlank() || !e.has("lat")) null
                else Shop(name, e.getDouble("lat"), e.getDouble("lon"), tags.optString("shop").ifBlank { tags.optString("amenity") })
            }
        } catch (_: Throwable) { emptyList() }
    }

    /** Posted limit in km/h of the closest road around the point, or null if OpenStreetMap has none. */
    fun speedLimit(lat: Double, lon: Double): Int? {
        val q = "[out:json][timeout:8];way(around:25,$lat,$lon)[highway][maxspeed];out tags 3;"
        val txt = post(q) ?: return null
        return try {
            val arr = JSONObject(txt).getJSONArray("elements")
            (0 until arr.length()).firstNotNullOfOrNull { i ->
                val v = arr.getJSONObject(i).optJSONObject("tags")?.optString("maxspeed") ?: ""
                if (v.contains("mph")) null else Regex("\\d+").find(v)?.value?.toIntOrNull()
            }
        } catch (_: Throwable) { null }
    }
}
