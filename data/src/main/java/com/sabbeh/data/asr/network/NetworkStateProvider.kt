package com.sabbeh.data.asr.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class NetworkSnapshot(val connected: Boolean, val unmetered: Boolean)

fun interface NetworkStateProvider {
    fun snapshot(): NetworkSnapshot
}

@Singleton
class AndroidNetworkStateProvider
@Inject
constructor(
    @param:ApplicationContext private val context: Context
) : NetworkStateProvider {
    override fun snapshot(): NetworkSnapshot {
        val capabilities = activeCapabilities() ?: return DISCONNECTED
        return NetworkSnapshot(
            connected = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            unmetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        )
    }

    private fun activeCapabilities(): NetworkCapabilities? {
        val manager = context.getSystemService<ConnectivityManager>() ?: return null
        return manager.activeNetwork?.let(manager::getNetworkCapabilities)
    }

    private companion object {
        val DISCONNECTED = NetworkSnapshot(connected = false, unmetered = false)
    }
}
