package com.example.vpn

import androidx.compose.runtime.Immutable

enum class VpnConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTING,
    ERROR
}

enum class VpnSortMode(val label: String) {
    RECOMMENDED("Recommended"),
    FASTEST_PING("Fastest Ping"),
    TOP_SPEED("Top Speed")
}

@Immutable
data class VpnServer(
    val id: String,
    val hostName: String,
    val ip: String,
    val port: Int,
    val protocol: String,
    val countryLong: String,
    val countryShort: String,
    val flagEmoji: String,
    val score: Long,
    val feedPingMs: Int,
    val measuredPingMs: Int? = null,
    val speedMbps: Double,
    val numSessions: Int,
    val uptimeLabel: String,
    val operatorName: String,
    val rawOvpnConfig: String,
    val isCustom: Boolean = false
) {
    val effectivePingMs: Int
        get() = when {
            measuredPingMs != null && measuredPingMs > 0 -> measuredPingMs
            feedPingMs > 0 -> feedPingMs
            else -> 9999
        }

    val isReachable: Boolean
        get() = measuredPingMs == null || measuredPingMs > 0
}

@Immutable
data class IpInfo(
    val ip: String,
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val countryCode: String = "",
    val isp: String = ""
) {
    val locationSummary: String
        get() = listOf(city, country).filter { it.isNotBlank() }.joinToString(", ")
            .ifBlank { country.ifBlank { "Unknown Location" } }
}

@Immutable
data class VpnTrafficTelemetry(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L
)

@Immutable
data class VpnTelemetrySnapshot(
    val elapsedSeconds: Long = 0L,
    val traffic: VpnTrafficTelemetry = VpnTrafficTelemetry()
)

@Immutable
data class VpnUiModel(
    val status: VpnConnectionStatus = VpnConnectionStatus.DISCONNECTED,
    val selectedServer: VpnServer? = null,
    val connectedServer: VpnServer? = null,
    val servers: List<VpnServer> = emptyList(),
    val isLoadingServers: Boolean = false,
    val isTestingLatencies: Boolean = false,
    val serverError: String? = null,
    val connectionError: String? = null,
    val originalIp: IpInfo? = null,
    val currentIp: IpInfo? = null,
    val isCheckingIp: Boolean = false,
    val connectedSinceMs: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val traffic: VpnTrafficTelemetry = VpnTrafficTelemetry(),
    val dnsLeakProtectionEnabled: Boolean = true,
    val autoReconnectEnabled: Boolean = true,
    val isUsingCachedServers: Boolean = false,
    val sortMode: VpnSortMode = VpnSortMode.RECOMMENDED,
    val selectedCountryFilter: String = "All"
) {
    val isActiveOrTransitioning: Boolean
        get() = status == VpnConnectionStatus.CONNECTED ||
            status == VpnConnectionStatus.CONNECTING ||
            status == VpnConnectionStatus.RECONNECTING ||
            status == VpnConnectionStatus.DISCONNECTING

    val ipChangedVerified: Boolean
        get() {
            val orig = originalIp?.ip?.trim().orEmpty()
            val curr = currentIp?.ip?.trim().orEmpty()
            return status == VpnConnectionStatus.CONNECTED &&
                orig.isNotBlank() &&
                curr.isNotBlank() &&
                orig != curr
        }
}
