package com.sakina.car.data

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Checks Open-Meteo (free, no key) for rain / thunder / low visibility / strong wind at the car and at the picked destination. */
class WeatherWatch(
    private val scope: CoroutineScope,
    private val cfg: () -> SettingsData,
    private val here: () -> Pair<Double, Double>?,
    private val raise: (String, String) -> Unit
) {
    data class Now(val tempC: Int, val text: String, val warning: String?, val code: Int = 0, val visM: Int = 20000)
    private val _now = MutableStateFlow<Now?>(null); val now: StateFlow<Now?> = _now.asStateFlow()
    /** Set by the map while a destination is chosen, so the weather at the end of the route is checked too. */
    @Volatile var dest: Pair<Double, Double>? = null
    private var lastMsg = ""; private var lastAt = 0L

    init {
        scope.launch {
            delay(20_000)
            while (true) {
                if (cfg().weatherOn) try { withContext(Dispatchers.IO) { check() } } catch (_: Throwable) {}
                delay(20 * 60_000L)
            }
        }
    }

    private fun get(u: String): JSONObject? = try {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000
        if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().use { it.readText() }) else null
    } catch (_: Throwable) { null }

    private fun codeText(c: Int) = when (c) {
        0 -> "صافي"; 1, 2 -> "غائم جزئياً"; 3 -> "غائم"; 45, 48 -> "ضباب"
        in 51..57 -> "رذاذ"; in 61..67 -> "أمطار"; in 71..77 -> "ثلوج"; in 80..82 -> "زخات مطر"; in 95..99 -> "عاصفة رعدية"; else -> "—"
    }

    /** Worst condition in the current hour and the next two, null = nothing to warn about. */
    private fun probe(la: Double, lo: Double): Pair<Now, String?>? {
        val j = get("https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo&current=temperature_2m,weather_code&hourly=weather_code,precipitation_probability,wind_gusts_10m,visibility&forecast_hours=3&timezone=auto&wind_speed_unit=kmh") ?: return null
        val cur = j.getJSONObject("current"); val h = j.getJSONObject("hourly")
        val codes = h.getJSONArray("weather_code"); val pr = h.getJSONArray("precipitation_probability"); val wg = h.getJSONArray("wind_gusts_10m"); val vis = h.getJSONArray("visibility")
        var w: String? = null
        for (i in 0 until codes.length()) {
            val c = codes.optInt(i); val p = pr.optInt(i, 0); val g = wg.optDouble(i, 0.0); val v = vis.optDouble(i, 99999.0)
            val x = when {
                c >= 95 -> "عاصفة رعدية"
                c in intArrayOf(65, 67, 82) -> "أمطار غزيرة"
                (c in 61..66 || c in 80..81 || c in 51..57) && p >= 60 -> "أمطار"
                c == 45 || c == 48 || v < 1500 -> "ضباب أو غبار وانخفاض في الرؤية"
                g >= 55 -> "رياح قوية (${g.toInt()} كم/س)"
                else -> null
            }
            if (x != null) { w = x; break }
        }
        val now = Now(cur.optDouble("temperature_2m", 0.0).toInt(), codeText(cur.optInt("weather_code")), w, cur.optInt("weather_code"), vis.optDouble(0, 20000.0).toInt())
        return now to w
    }

    private fun check() {
        val a = here() ?: return
        val r = probe(a.first, a.second)
        if (r != null) _now.value = r.first
        val msgs = ArrayList<String>()
        r?.second?.let { msgs.add("$it في موقعك الآن أو خلال ساعتين") }
        dest?.let { d -> probe(d.first, d.second)?.second?.let { msgs.add("$it عند وجهتك") } }
        if (msgs.isEmpty()) return
        val m = msgs.joinToString(" • ")
        if (m == lastMsg && System.currentTimeMillis() - lastAt < 3 * 3600_000L) return
        lastMsg = m; lastAt = System.currentTimeMillis()
        raise("تنبيه طقس", m)
    }
}
