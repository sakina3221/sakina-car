package com.sakina.car.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Station(val name: String, val url: String, val tags: String = "")

/** Internet radio: station lists come from the community directory radio-browser.info (cached on the device). */
object Radio {
    private val servers = listOf("https://de1.api.radio-browser.info", "https://nl1.api.radio-browser.info", "https://at1.api.radio-browser.info")

    private fun get(path: String): String? {
        for (s in servers) {
            try {
                val c = URL(s + path).openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 12000; c.setRequestProperty("User-Agent", "SakinaCar/1.0")
                if (c.responseCode == 200) return c.inputStream.bufferedReader().use { it.readText() }
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun parse(txt: String): List<Station> = try {
        val a = JSONArray(txt)
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val u = o.optString("url_resolved").ifBlank { o.optString("url") }
            val n = o.optString("name").trim()
            if (u.isBlank() || n.isBlank()) null else Station(n, u, o.optString("tags"))
        }.distinctBy { it.name.lowercase() }
    } catch (_: Throwable) { emptyList() }

    /** kind: "sa" = Saudi stations, "quran" = Quran stations. Falls back to the saved list when offline. */
    fun load(ctx: Context, kind: String): Pair<List<Station>, Boolean> {
        val f = File(ctx.filesDir, "radio_$kind.json")
        val path = if (kind == "quran") "/json/stations/search?tag=quran&language=arabic&hidebroken=true&order=clickcount&reverse=true&limit=80"
        else "/json/stations/search?countrycode=SA&hidebroken=true&order=clickcount&reverse=true&limit=120"
        val txt = get(path)
        if (txt != null) {
            val l = parse(txt)
            if (l.isNotEmpty()) { try { f.writeText(txt) } catch (_: Throwable) {}; return l to true }
        }
        val saved = try { if (f.exists()) parse(f.readText()) else emptyList() } catch (_: Throwable) { emptyList() }
        return saved to false
    }

    // ---- player (lives in the app process, keeps playing while other screens are open)
    private var mp: MediaPlayer? = null
    private val _current = MutableStateFlow<Station?>(null); val current: StateFlow<Station?> = _current.asStateFlow()
    private val _state = MutableStateFlow("idle"); val state: StateFlow<String> = _state.asStateFlow()   // idle | loading | playing | error

    fun play(st: Station) {
        stop()
        _current.value = st; _state.value = "loading"
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
            p.setDataSource(st.url)
            p.setOnPreparedListener { it.start(); _state.value = "playing" }
            p.setOnErrorListener { _, _, _ -> _state.value = "error"; true }
            p.prepareAsync()
            mp = p
        } catch (_: Throwable) { _state.value = "error" }
    }

    fun stop() {
        try { mp?.stop() } catch (_: Throwable) {}
        try { mp?.release() } catch (_: Throwable) {}
        mp = null
        if (_state.value != "error") _state.value = "idle"
    }
}
