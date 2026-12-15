package no.ried.riedtv.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address

data class NetworkStatus(val connected: Boolean, val kind: String, val name: String?, val ip: String?, val signal: Int?)

/** Current connection for the Settings "Network" tile. SSID needs location permission (install.ps1 grants it). */
fun readNetworkStatus(context: Context): NetworkStatus {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val net = cm.activeNetwork ?: return NetworkStatus(false, "Offline", null, null, null)
    val caps = cm.getNetworkCapabilities(net)
    val ip = cm.getLinkProperties(net)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
    return when {
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> NetworkStatus(true, "Ethernet", null, ip, null)
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> {
            @Suppress("DEPRECATION")
            val info = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo }.getOrNull()
            val ssid = info?.ssid?.trim('"')?.takeUnless { it.isBlank() || it == "<unknown ssid>" }
            val level = info?.rssi?.let { WifiManager.calculateSignalLevel(it, 5) }
            NetworkStatus(true, "Wi-Fi", ssid, ip, level)
        }
        else -> NetworkStatus(true, "Connected", null, ip, null)
    }
}

fun NetworkStatus.summary(): String = if (!connected) "Not connected — select to fix" else
    listOfNotNull(kind, name, signal?.let { "▂▄▆█".take(it.coerceIn(1, 4)) }, ip).joinToString("  ·  ")
