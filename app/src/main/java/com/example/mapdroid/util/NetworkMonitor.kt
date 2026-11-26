package com.example.mapdroid.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Reports whether the device currently has a validated internet connection.
 * Uses the platform ConnectivityManager, so no extra dependency or service is involved.
 */
class NetworkMonitor(context: Context, private val onChanged: (Boolean) -> Unit) {

    private val connectivity =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private var started = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = notifyChange()

        override fun onLost(network: Network) = notifyChange()

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) = notifyChange()
    }

    fun start() {
        if (started) return
        started = true
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
        notifyChange()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    private fun notifyChange() {
        onChanged(!hasInternet())
    }

    private fun hasInternet(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
