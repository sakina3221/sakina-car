package com.sakina.car.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** In-app update from the fixed GitHub release (tag "latest"). */
object Updater {
    private const val API = "https://api.github.com/repos/sakina3221/sakina-car/releases/tags/latest"
    data class Info(val builtMs: Long, val url: String, val sizeMb: Double)

    fun installedMs(ctx: Context): Long = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime } catch (_: Throwable) { 0L }

    /** Latest APK in the release, or null when GitHub can't be reached. */
    fun check(): Info? = try {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000
        c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "SakinaCar")
        if (c.responseCode != 200) null else {
            val assets = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("assets")
            var r: Info? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { r = Info(Instant.parse(a.getString("updated_at")).toEpochMilli(), a.getString("browser_download_url"), a.getLong("size") / 1048576.0); break }
            }
            r
        }
    } catch (_: Throwable) { null }

    fun download(ctx: Context, url: String, onProgress: (Int) -> Unit): File? = try {
        val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
        val out = File(dir, "SakinaCar.apk"); out.delete()
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 30000; c.instanceFollowRedirects = true
        val total = c.contentLengthLong
        c.inputStream.use { i -> out.outputStream().use { o ->
            val buf = ByteArray(65536); var n: Int; var sum = 0L; var last = -1
            while (i.read(buf).also { n = it } > 0) {
                o.write(buf, 0, n); sum += n
                if (total > 0) { val p = (sum * 100 / total).toInt(); if (p != last) { last = p; onProgress(p) } }
            }
        } }
        if (out.length() > 1_000_000) out else null
    } catch (_: Throwable) { null }

    /** Returns false when Android first needs the user to allow installs from this app. */
    fun install(ctx: Context, f: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
