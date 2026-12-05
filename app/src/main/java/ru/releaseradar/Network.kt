package ru.releaseradar

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Проверка, есть ли у телефона вообще сеть. */
object Network {

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return true
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
