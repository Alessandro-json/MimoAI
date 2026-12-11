
package com.example.mimoai.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

    fun snapshot(): NetworkSnapshot {

        val network = connectivityManager.activeNetwork

        val capabilities = network?.let {
            connectivityManager.getNetworkCapabilities(it)
        }

        val connectionType = when {
            capabilities == null -> "NONE"

            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_VPN
            ) -> "VPN"

            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_WIFI
            ) -> "WIFI"

            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_CELLULAR
            ) -> "CELLULAR"

            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_ETHERNET
            ) -> "ETHERNET"

            else -> "OTHER"
        }

        val hasInternetCapability =
            capabilities?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) == true

        val isInternetValidated =
            capabilities?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
            ) == true

        // Una rete metered può comportare costi di traffico.
        val isMetered = if (capabilities != null) {
            connectivityManager.isActiveNetworkMetered
        } else {
            null
        }

        // Stima della capacità del primo collegamento
        // Android restituisce Kbps; convertiamo in Mbps.
        val uploadMbps =
            capabilities
                ?.linkUpstreamBandwidthKbps
                ?.takeIf { it > 0 }
                ?.div(1000.0)

        val downloadMbps =
            capabilities
                ?.linkDownstreamBandwidthKbps
                ?.takeIf { it > 0 }
                ?.div(1000.0)

        return NetworkSnapshot(
            timestampMs = System.currentTimeMillis(),
            elapsedRealtimeNs =
                SystemClock.elapsedRealtimeNanos(),

            connectionType = connectionType,

            hasInternetCapability =
                hasInternetCapability,

            isInternetValidated =
                isInternetValidated,

            isMetered = isMetered,

            linkUpstreamMbps = uploadMbps,
            linkDownstreamMbps = downloadMbps
        )
    }
}
