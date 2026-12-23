package com.sakina.car.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.math.sqrt

/** Driving routes from the public OSRM server (OpenStreetMap roads). For many customers host your own OSRM or use a paid routing service. */
object Routing {
    data class Step(val text: String, val lat: Double, val lng: Double)
    class Route(val pts: List<DoubleArray>, val distM: Double, val durS: Double, val steps: List<Step>) {
        /** cumulative distance (m) at every point */
        val cum: DoubleArray = DoubleArray(pts.size).also { for (i in 1 until pts.size) it[i] = it[i - 1] + meters(pts[i - 1][0], pts[i - 1][1], pts[i][0], pts[i][1]) }
        val stepIdx: IntArray = IntArray(steps.size) { k -> nearest(steps[k].lat, steps[k].lng).first }
        /** index of the closest route point and its distance in meters */
        fun nearest(lat: Double, lng: Double): Pair<Int, Double> {
            var bi = 0; var bd = Double.MAX_VALUE
            for (i in pts.indices) { val d = meters(lat, lng, pts[i][0], pts[i][1]); if (d < bd) { bd = d; bi = i } }
            return bi to bd
        }
    }

    fun meters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val x = Math.toRadians(lng2 - lng1) * cos(Math.toRadians((lat1 + lat2) / 2))
        val y = Math.toRadians(lat2 - lat1)
        return sqrt(x * x + y * y) * 6371000.0
    }

    private fun arabic(type: String, mod: String, name: String): String {
        val dir = when (mod) {
            "left" -> "يسار"; "right" -> "يمين"; "slight left" -> "يسارًا قليلًا"; "slight right" -> "يمينًا قليلًا"
            "sharp left" -> "يسارًا بشدة"; "sharp right" -> "يمينًا بشدة"; "uturn" -> "للخلف"; else -> ""
        }
        val on = if (name.isNotBlank()) " إلى $name" else ""
        return when (type) {
            "depart" -> "انطلق$on"
            "arrive" -> "وصلت إلى وجهتك"
            "roundabout", "rotary", "roundabout turn" -> "ادخل الدوار$on"
            "turn", "end of road" -> if (mod == "uturn") "ادخل في الاتجاه المعاكس" else "انعطف $dir$on"
            "fork" -> "خذ المسار ${if (mod.contains("left")) "الأيسر" else "الأيمن"}$on"
            "merge", "on ramp" -> "اندمج مع الطريق$on"
            "off ramp" -> "اخرج من المخرج$on"
            else -> "استمر$on"
        }
    }

    fun route(fLat: Double, fLng: Double, tLat: Double, tLng: Double): Route? = try {
        val u = "https://router.project-osrm.org/route/v1/driving/$fLng,$fLat;$tLng,$tLat?overview=full&geometries=geojson&steps=true"
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000; c.setRequestProperty("User-Agent", "SakinaCar/1.0")
        if (c.responseCode != 200) null else {
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val r = j.getJSONArray("routes").getJSONObject(0)
            val co = r.getJSONObject("geometry").getJSONArray("coordinates")
            val pts = (0 until co.length()).map { val a = co.getJSONArray(it); doubleArrayOf(a.getDouble(1), a.getDouble(0)) }
            val steps = ArrayList<Step>()
            val legs = r.getJSONArray("legs")
            for (li in 0 until legs.length()) {
                val st = legs.getJSONObject(li).getJSONArray("steps")
                for (si in 0 until st.length()) {
                    val s = st.getJSONObject(si); val m = s.getJSONObject("maneuver"); val loc = m.getJSONArray("location")
                    steps.add(Step(arabic(m.optString("type"), m.optString("modifier"), s.optString("name")), loc.getDouble(1), loc.getDouble(0)))
                }
            }
            if (pts.size < 2) null else Route(pts, r.getDouble("distance"), r.getDouble("duration"), steps)
        }
    } catch (_: Throwable) { null }
}
