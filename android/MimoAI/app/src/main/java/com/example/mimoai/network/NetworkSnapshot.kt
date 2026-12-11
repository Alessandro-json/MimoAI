
package com.example.mimoai.network

data class NetworkSnapshot(

    val timestampMs: Long,
    val elapsedRealtimeNs: Long,

    // WIFI, CELLULAR, ETHERNET, VPN, OTHER, NONE
    val connectionType: String,

    // Capacità dichiarate dalla rete
    val hasInternetCapability: Boolean,
    val isInternetValidated: Boolean,
    val isMetered: Boolean?,

    // Stime Android del primo collegamento
    val linkUpstreamMbps: Double?,
    val linkDownstreamMbps: Double?
)
