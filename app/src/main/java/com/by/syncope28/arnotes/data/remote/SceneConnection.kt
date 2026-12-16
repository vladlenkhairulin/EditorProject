package com.by.syncope28.arnotes.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

internal fun hasInternetConnection(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    return manager.getNetworkCapabilities(network)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}
