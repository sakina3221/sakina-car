package com.sakina.car

import android.app.Notification
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import android.widget.Toast

object MediaControl {
    fun key(ctx: Context, code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    fun playPause(c: Context) = key(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun next(c: Context) = key(c, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous(c: Context) = key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    data class Track(
        val title: String, val artist: String, val playing: Boolean,
        val album: String = "", val app: String = "", val art: android.graphics.Bitmap? = null,
        val posMs: Long = 0, val durMs: Long = 0, val stamp: Long = android.os.SystemClock.elapsedRealtime()
    )

    /** Name of the connected Bluetooth audio device (phone, headset...), or null. */
    fun btName(ctx: Context): String? = try {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val all = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) + am.getDevices(AudioManager.GET_DEVICES_INPUTS)
        all.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            ?.productName?.toString()?.takeIf { it.isNotBlank() }
    } catch (e: Exception) { null }


    // ---- cover fallback: metadata URIs, then iTunes lookup by title+artist (cached, loaded in background) ----
    private val artCache = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    private val artBusy = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val artPool = java.util.concurrent.Executors.newFixedThreadPool(2)

    private fun decode(bytes: ByteArray): android.graphics.Bitmap? = try {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / sample > 1024 || o.outHeight / sample > 1024) sample *= 2
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Throwable) { null }

    private fun httpGet(u: String): ByteArray? = try {
        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.inputStream.use { it.readBytes() }
    } catch (e: Throwable) { null }

    private fun loadUri(ctx: Context, u: String): android.graphics.Bitmap? {
        val bytes = try {
            if (u.startsWith("http://") || u.startsWith("https://")) httpGet(u)
            else ctx.contentResolver.openInputStream(Uri.parse(u))?.use { it.readBytes() }
        } catch (e: Throwable) { null }
        return bytes?.let { decode(it) }
    }

    private fun itunes(title: String, artist: String): android.graphics.Bitmap? = try {
        val q = java.net.URLEncoder.encode("$title $artist".trim(), "UTF-8")
        val js = httpGet("https://itunes.apple.com/search?term=$q&entity=song&limit=1")?.toString(Charsets.UTF_8)
        val res = org.json.JSONObject(js ?: "").getJSONArray("results")
        if (res.length() == 0) null else {
            val u = res.getJSONObject(0).optString("artworkUrl100", "").replace("100x100", "600x600")
            if (u.isBlank()) null else httpGet(u)?.let { decode(it) }
        }
    } catch (e: Throwable) { null }

    private fun coverFor(ctx: Context, md: MediaMetadata, pkg: String): android.graphics.Bitmap? {
        val uri = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            .firstNotNullOfOrNull { md.getString(it)?.takeIf { s -> s.isNotBlank() } }
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        if (title.isBlank()) return null
        val key = if (uri != null) "u:$uri" else "t:$title|$artist"
        artCache[key]?.let { return it }
        notifArt(pkg, title)?.let { return it }
        if (artBusy.add(key)) {
            val app = ctx.applicationContext
            artPool.execute {
                try {
                    val b = (uri?.let { loadUri(app, it) }) ?: itunes(title, artist)
                    if (b != null) artCache[key] = b
                } finally {
                    // allow a retry after a while if nothing was found
                    if (!artCache.containsKey(key)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ artBusy.remove(key) }, 60_000)
                }
            }
        }
        return generated(title, artist)
    }

    /** The media notification of the playing app usually carries the cover as its large icon (works without internet). */
    @Suppress("DEPRECATION")
    private fun notifArt(pkg: String, title: String): android.graphics.Bitmap? = try {
        val l = MediaListener.inst
        if (l == null) null else {
            val n = l.activeNotifications.firstOrNull { it.packageName == pkg && it.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) }
            val nt = n?.notification
            val bmp = nt?.extras?.getParcelable<android.graphics.Bitmap>(Notification.EXTRA_LARGE_ICON)
            if (bmp != null) bmp else {
                val d = nt?.getLargeIcon()?.loadDrawable(l)
                if (d == null) null else {
                    val w = d.intrinsicWidth.coerceAtLeast(2); val h = d.intrinsicHeight.coerceAtLeast(2)
                    val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, w, h); d.draw(android.graphics.Canvas(b)); b
                }
            }
        }
    } catch (e: Throwable) { null }

    private val genCache = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    /** Offline placeholder (colored gradient with the first letter) used only while no real cover is available. */
    fun placeholder(title: String, artist: String = ""): android.graphics.Bitmap = generated(title.ifBlank { "♪" }, artist)

    private fun generated(title: String, artist: String): android.graphics.Bitmap {
        val key = "$title|$artist"
        return genCache.getOrPut(key) {
            val h = (key.hashCode() and 0x7fffffff) % 360
            val b = android.graphics.Bitmap.createBitmap(600, 600, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val pa = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            pa.shader = android.graphics.LinearGradient(0f, 0f, 600f, 600f,
                android.graphics.Color.HSVToColor(floatArrayOf(h.toFloat(), 0.65f, 0.75f)),
                android.graphics.Color.HSVToColor(floatArrayOf(((h + 50) % 360).toFloat(), 0.8f, 0.30f)), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 600f, 600f, pa)
            pa.shader = null; pa.color = 0x66FFFFFF; pa.textSize = 340f; pa.textAlign = android.graphics.Paint.Align.CENTER
            c.drawText(title.trim().take(1).uppercase().ifEmpty { "♪" }, 300f, 410f, pa)
            if (genCache.size > 20) genCache.clear()
            b
        }
    }

    /** Needs the user to enable Sakina Car under "Notification access". Returns null otherwise. */
    fun current(ctx: Context): Track? = try {
        val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val all = msm.getActiveSessions(ComponentName(ctx, MediaListener::class.java))
        val c = all.firstOrNull { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING && it.metadata != null } ?: all.firstOrNull { it.metadata != null } ?: all.firstOrNull()
        val md = c?.metadata
        if (c == null || md == null) null else {
            val st = c.playbackState
            val appName = try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(c.packageName, 0)).toString() } catch (e: Exception) { "" }
            Track(
                md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "",
                md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
                st?.state == android.media.session.PlaybackState.STATE_PLAYING,
                md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "", appName,
                md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    ?: coverFor(ctx, md, c.packageName)
                    ?: generated(
                        (md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "").ifBlank { appName.ifBlank { "♪" } },
                        md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
                    ),
                st?.position ?: 0L, md.getLong(MediaMetadata.METADATA_KEY_DURATION)
            )
        }
    } catch (e: SecurityException) { null } catch (e: Exception) { null }
}

class MediaListener : NotificationListenerService() {
    companion object { @Volatile var inst: MediaListener? = null }
    override fun onListenerConnected() { inst = this }
    override fun onListenerDisconnected() { if (inst === this) inst = null }
}

object Launcher {
    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    private fun start(ctx: Context, i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); true
    } catch (e: Exception) { false }

    fun navigate(ctx: Context, address: String, app: String) {
        if (address.isBlank()) { toast(ctx, "الوجهة غير محفوظة — أضفها من الإعدادات"); return }
        val q = Uri.encode(address)
        val ok = if (app == "waze")
            start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=$q&navigate=yes")))
        else
            start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$q")).setPackage("com.google.android.apps.maps"))
        if (!ok) toast(ctx, "تطبيق الملاحة غير مثبت")
    }

    fun searchMaps(ctx: Context, query: String) {
        if (query.isBlank()) { openMaps(ctx); return }
        if (!start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")).setPackage("com.google.android.apps.maps")))
            toast(ctx, "خرائط قوقل غير مثبتة")
    }

    fun openMaps(ctx: Context) {
        val i = ctx.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
        if (i == null || !start(ctx, i)) toast(ctx, "خرائط قوقل غير مثبتة")
    }

    fun openWaze(ctx: Context) {
        val i = ctx.packageManager.getLaunchIntentForPackage("com.waze")
        if (i == null || !start(ctx, i)) toast(ctx, "Waze غير مثبت")
    }

    fun openPackage(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return start(ctx, i)
    }

    fun dialer(ctx: Context) { if (!start(ctx, Intent(Intent.ACTION_DIAL))) toast(ctx, "تطبيق الاتصال غير متوفر") }

    fun assistant(ctx: Context) {
        if (!start(ctx, Intent(Intent.ACTION_VOICE_COMMAND))) toast(ctx, "المساعد الصوتي غير متوفر")
    }

    fun openBluetoothSettings(ctx: Context) {
        if (!start(ctx, Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))) toast(ctx, "تعذر فتح إعدادات البلوتوث")
    }

    /** Set by MainActivity: opens the built-in music screen instead of another app. */
    var inAppMusic: (() -> Unit)? = null

    fun music(ctx: Context) {
        inAppMusic?.let { it(); return }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
        if (!start(ctx, i)) toast(ctx, "لا يوجد تطبيق موسيقى")
    }

    /** "Car play": send the saved destination to the phone (iPhone or Android) through any share target. */
    fun shareDestination(ctx: Context, label: String, address: String) {
        if (address.isBlank()) { toast(ctx, "لا توجد وجهة محفوظة للإرسال"); return }
        val link = "https://maps.google.com/?q=" + Uri.encode(address)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "$label\n$link")
        start(ctx, Intent.createChooser(send, "أرسل الوجهة إلى جوالك"))
    }

    fun canDrawOverlays(ctx: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    fun requestOverlay(ctx: Context) {
        start(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
    }

    fun openNotificationAccess(ctx: Context) {
        start(ctx, Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
    }

    fun bondedObdDevices(ctx: Context): List<Pair<String, String>> = try {
        val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        @Suppress("MissingPermission")
        mgr.adapter?.bondedDevices?.map { (it.name ?: "جهاز") to it.address } ?: emptyList()
    } catch (e: SecurityException) { emptyList() }
}

/** Opens the app when the tablet boots, when the car's power starts charging it, or when the OBD adapter connects. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val sp = ctx.getSharedPreferences("sakina", Context.MODE_PRIVATE)
        var wanted = sp.getBoolean("autoStart", false)
        // direct connection: the saved OBD part just connected over Bluetooth -> open the app
        if (!wanted && intent.action == "android.bluetooth.device.action.ACL_CONNECTED" && sp.getBoolean("direct", true)) {
            @Suppress("DEPRECATION")
            val dev = intent.getParcelableExtra<android.bluetooth.BluetoothDevice>(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
            val saved = sp.getString("obd", "") ?: ""
            if (dev != null && saved.isNotBlank() && dev.address.equals(saved, ignoreCase = true)) wanted = true
        }
        if (!wanted) return
        val launch = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try { ctx.startActivity(launch) } catch (_: Exception) { /* needs "display over other apps" permission */ }
    }
}
