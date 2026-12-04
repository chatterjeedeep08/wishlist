package com.wifimapper.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager

data class WifiSnapshot(
    val rssi: Int,
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val ssid: String?,
    val bssid: String?,
)

class WifiReader(context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    /** The WiFi network if it is the phone's active connection, otherwise null (e.g. on mobile data). */
    fun wifiNetwork(): Network? {
        val network = connectivity.activeNetwork ?: return null
        val caps = connectivity.getNetworkCapabilities(network) ?: return null
        return if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) network else null
    }

    /** IP address of the router (the WiFi network's default gateway), or null when not on WiFi. */
    fun gatewayAddress(): String? {
        val network = wifiNetwork() ?: return null
        val routes = connectivity.getLinkProperties(network)?.routes ?: return null
        return routes.firstOrNull { it.isDefaultRoute && it.gateway is java.net.Inet4Address }?.gateway?.hostAddress
            ?: routes.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
    }

    /** Current connection stats, or null when not connected to WiFi. */
    @Suppress("DEPRECATION") // connectionInfo is deprecated but remains the simplest way to poll RSSI.
    fun read(): WifiSnapshot? {
        if (!wifiManager.isWifiEnabled) return null
        val info = wifiManager.connectionInfo ?: return null
        if (info.rssi <= INVALID_RSSI || info.frequency <= 0) return null
        val ssid = info.ssid?.removeSurrounding("\"")?.takeUnless { it == "<unknown ssid>" || it.isBlank() }
        val bssid = info.bssid?.takeUnless { it == "02:00:00:00:00:00" }
        return WifiSnapshot(info.rssi, info.linkSpeed, info.frequency, ssid, bssid)
    }

    companion object {
        private const val INVALID_RSSI = -127
    }
}
