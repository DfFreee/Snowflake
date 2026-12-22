package com.rcmiku.music.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight ConnectivityManager observer exposing live online/offline status.
 * Fails safely to online=true if permission/service is unavailable.
 */
object NetworkConnectivityMonitor {

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var registered = false

    private fun hasInternet(cm: ConnectivityManager, network: Network?): Boolean {
        if (network == null) return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Synchronous real-time connectivity probe safe to call from background IO threads.
     * Returns false when activeNetwork is null or lacks NET_CAPABILITY_INTERNET;
     * falls back to true only if ConnectivityManager itself is unavailable.
     */
    fun checkOnlineNow(context: Context): Boolean {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            hasInternet(cm, active)
        }.getOrDefault(false)
    }

    fun init(context: Context) {
        if (registered) return
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return

        fun queryOnline(): Boolean = runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            hasInternet(cm, active)
        }.getOrDefault(false)

        _isOnline.value = queryOnline()

        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnline.value = hasInternet(cm, network) || queryOnline()
                }

                override fun onLost(network: Network) {
                    val active = runCatching { cm.activeNetwork }.getOrNull()
                    _isOnline.value = active != null &&
                        active != network &&
                        runCatching { hasInternet(cm, active) }.getOrDefault(false)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    _isOnline.value =
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            })
            registered = true
        }
    }
}
