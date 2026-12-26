package com.mmetem55.vardimi.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow

/** Wi-Fi vs mobile data. */
object Net {
    /** 0 = auto, 1 = always save data, 2 = never */
    val mode = MutableStateFlow(0)
    val metered = MutableStateFlow(false)
    val saver = MutableStateFlow(false)
    private var cm: ConnectivityManager? = null

    fun init(ctx: Context) {
        val c = ctx.applicationContext.getSystemService(ConnectivityManager::class.java); cm = c
        update()
        runCatching { c.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = update()
            override fun onLost(network: Network) = update()
        }) }.let {}
    }
    fun setMode(m: Int) { mode.value = m; update() }
    private fun update() {
        val m = runCatching { cm?.isActiveNetworkMetered }.getOrNull() ?: false
        metered.value = m
        saver.value = when (mode.value) { 1 -> true; 2 -> false; else -> m }
    }
    val isSaver get() = saver.value
    /** Cache lifetime: three times longer while saving data. */
    fun ttl(baseMs: Long) = if (saver.value) baseMs * 3 else baseMs
}
