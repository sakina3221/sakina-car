package com.sakina.car.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build

/**
 * Holds the Wi-Fi network of the OBD adapter once Android has joined it (Android 10+ joins it for this app only,
 * so the sockets of [Elm327Source] must be created from this network).
 */
object WifiLink {
    @Volatile var network: Network? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun connect(ctx: Context, ssid: String, password: String?, result: (Boolean, String) -> Unit) {
        if (Build.VERSION.SDK_INT < 29) { result(false, "اتصل بشبكة القطعة من إعدادات الواي فاي ثم اضغط اتصال"); return }
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        disconnect(ctx)
        val b = WifiNetworkSpecifier.Builder().setSsid(ssid)
        if (!password.isNullOrBlank()) b.setWpa2Passphrase(password)
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).setNetworkSpecifier(b.build()).build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) { network = n; result(true, "تم الانضمام إلى $ssid") }
            override fun onUnavailable() { network = null; result(false, "تعذّر الانضمام إلى $ssid (تأكد من كلمة المرور أو أن الجهاز يسمح بذلك)") }
            override fun onLost(n: Network) { network = null }
        }
        callback = cb
        try { cm.requestNetwork(req, cb, 30_000) } catch (e: Exception) { result(false, "رفض النظام الطلب: ${e.message}") }
    }

    fun disconnect(ctx: Context) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null; network = null
    }
}
