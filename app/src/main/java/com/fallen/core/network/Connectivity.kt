package com.fallen.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** True when the device has no network that can reach the internet. */
internal fun Context.offline(): Boolean {
    val network = getSystemService(ConnectivityManager::class.java) ?: return false
    return network.getNetworkCapabilities(network.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
}
