package com.example.vpn

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.VpnService
import android.os.SystemClock
import android.util.Log
import com.example.data.ApiResult
import com.tim.basevpn.vpn.api.CommandResult
import com.tim.basevpn.vpn.api.DisconnectReason
import com.tim.basevpn.vpn.api.VpnConfig
import com.tim.basevpn.vpn.api.VpnLogger
import com.tim.basevpn.vpn.api.VpnStateHolder
import com.tim.basevpn.vpn.api.VpnStateHolders
import com.tim.basevpn.vpn.api.VpnUiState
import com.tim.openvpn.OpenVpnProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private val WHITESPACE_REGEX = Regex("\\s+")

class RojKitVpnController(
    private val application: Application
) {
    val repository = VpnServerRepository(application)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val holderMutex = Mutex()

    private val _uiState = MutableStateFlow(VpnUiModel())
    val uiState: StateFlow<VpnUiModel> = _uiState.asStateFlow()

    private val _telemetryState = MutableStateFlow(VpnTelemetrySnapshot())
    val telemetryState: StateFlow<VpnTelemetrySnapshot> = _telemetryState.asStateFlow()

    @Volatile
    private var stateHolder: VpnStateHolder? = null
    private var stateObserverJob: Job? = null
    private var telemetryJob: Job? = null
    private var ipVerifyJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var reconnectJob: Job? = null

    private var userRequestedDisconnect = false
    private var userWantsConnected = false
    private var activeConnectServer: VpnServer? = null
    private var pendingSwitchServer: VpnServer? = null
    private var baselineRxBytes: Long = -1L
    private var baselineTxBytes: Long = -1L
    private var lastSampleRxBytes: Long = -1L
    private var lastSampleTxBytes: Long = -1L
    private var lastSampleMs: Long = 0L
    private var initialized = false

    private val connectivityManager: ConnectivityManager? by lazy {
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val st = _uiState.value
            if (userWantsConnected && st.autoReconnectEnabled &&
                (st.status == VpnConnectionStatus.RECONNECTING || st.status == VpnConnectionStatus.ERROR)
            ) {
                val target = activeConnectServer ?: st.selectedServer ?: return
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(1000L)
                    if (userWantsConnected) {
                        internalConnect(target, isReconnect = true)
                    }
                }
            }
        }
    }

    fun ensureInitialized() {
        if (initialized) return
        initialized = true
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }

        // Load cache & bind state holder asynchronously off the UI frame
        scope.launch {
            val cached = repository.loadCachedServers()
            if (cached.isNotEmpty()) {
                _uiState.update { cur ->
                    if (cur.servers.isEmpty()) {
                        cur.copy(
                            servers = cached,
                            selectedServer = cur.selectedServer ?: cached.firstOrNull(),
                            isUsingCachedServers = true
                        )
                    } else cur
                }
            }
            ensureStateHolder()
        }
        refreshPublicIp()
        refreshServers(measureLatencyAfter = true)
    }

    fun needsVpnConsent(): android.content.Intent? = VpnService.prepare(application)

    fun refreshPublicIp() {
        scope.launch {
            _uiState.update { it.copy(isCheckingIp = true) }
            when (val res = repository.fetchPublicIpInfo()) {
                is ApiResult.Success -> {
                    _uiState.update { cur ->
                        val isConnected = cur.status == VpnConnectionStatus.CONNECTED
                        cur.copy(
                            originalIp = if (!isConnected && cur.originalIp == null) res.data
                            else if (!isConnected) res.data else cur.originalIp,
                            currentIp = res.data,
                            isCheckingIp = false
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isCheckingIp = false) }
                }
            }
        }
    }

    fun refreshServers(measureLatencyAfter: Boolean = true) {
        scope.launch {
            _uiState.update { it.copy(isLoadingServers = true, serverError = null) }
            when (val res = repository.fetchLiveServers(allowCacheFallback = true)) {
                is ApiResult.Success -> {
                    val merged = res.data.servers
                    _uiState.update { cur ->
                        val currentId = cur.selectedServer?.id
                        val nextSelected = merged.firstOrNull { it.id == currentId } ?: merged.firstOrNull()
                        cur.copy(
                            servers = merged,
                            selectedServer = nextSelected,
                            isLoadingServers = false,
                            isUsingCachedServers = res.data.fromCache,
                            serverError = if (res.data.fromCache) {
                                "Showing saved server directory. Tap refresh to update."
                            } else null
                        )
                    }
                    if (measureLatencyAfter && _uiState.value.status == VpnConnectionStatus.DISCONNECTED) {
                        testServerLatencies(maxProbes = 20)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingServers = false,
                            serverError = res.message
                        )
                    }
                }
            }
        }
    }

    fun testServerLatencies(maxProbes: Int = 32) {
        val list = _uiState.value.servers
        if (list.isEmpty() || _uiState.value.isTestingLatencies) return
        scope.launch {
            _uiState.update { it.copy(isTestingLatencies = true) }
            val pings = repository.measureLatencies(list, maxProbes = maxProbes)
            _uiState.update { cur ->
                val updated = cur.servers.map { srv ->
                    val measured = pings[srv.id]
                    if (measured != null) srv.copy(measuredPingMs = measured) else srv
                }
                val updatedSelected = cur.selectedServer?.let { sel ->
                    updated.firstOrNull { it.id == sel.id } ?: sel
                }
                cur.copy(
                    servers = updated,
                    selectedServer = updatedSelected,
                    isTestingLatencies = false
                )
            }
        }
    }

    fun selectServer(server: VpnServer) {
        val cur = _uiState.value
        _uiState.update { it.copy(selectedServer = server, connectionError = null) }
        if (cur.status == VpnConnectionStatus.CONNECTED || cur.status == VpnConnectionStatus.CONNECTING) {
            if (cur.connectedServer?.id != server.id) {
                switchServer(server)
            }
        }
    }

    fun connectSelectedOrFastest() {
        val cur = _uiState.value
        val target = cur.selectedServer ?: pickBestServer(cur.servers) ?: run {
            _uiState.update {
                it.copy(
                    status = VpnConnectionStatus.ERROR,
                    connectionError = "No VPN server available yet. Refresh the server list first."
                )
            }
            return
        }
        connect(target)
    }

    fun connectFastestAvailable() {
        val cur = _uiState.value
        val currentId = activeConnectServer?.id
        val best = cur.servers
            .filter { it.id != currentId && it.isReachable }
            .minByOrNull { it.effectivePingMs }
            ?: cur.servers.firstOrNull { it.id != currentId }
            ?: cur.selectedServer
        if (best != null) {
            _uiState.update { it.copy(selectedServer = best) }
            if (cur.isActiveOrTransitioning) switchServer(best) else connect(best)
        }
    }

    fun connect(server: VpnServer) {
        scope.launch {
            if (_uiState.value.status == VpnConnectionStatus.CONNECTED ||
                _uiState.value.status == VpnConnectionStatus.CONNECTING
            ) {
                switchServer(server)
                return@launch
            }
            internalConnect(server, isReconnect = false)
        }
    }

    fun switchServer(server: VpnServer) {
        scope.launch {
            pendingSwitchServer = server
            userWantsConnected = true
            userRequestedDisconnect = true
            activeConnectServer = server
            _uiState.update {
                it.copy(
                    selectedServer = server,
                    status = VpnConnectionStatus.CONNECTING,
                    connectionError = null
                )
            }
            stopTelemetry()
            ipVerifyJob?.cancel()
            val holder = ensureStateHolder()
            try {
                holder?.disconnect()
            } catch (_: Exception) {
            }
            delay(650L)
            if (pendingSwitchServer?.id == server.id) {
                pendingSwitchServer = null
                internalConnect(server, isReconnect = false)
            }
        }
    }

    fun disconnect() {
        scope.launch {
            userWantsConnected = false
            userRequestedDisconnect = true
            pendingSwitchServer = null
            reconnectJob?.cancel()
            connectTimeoutJob?.cancel()
            ipVerifyJob?.cancel()
            stopTelemetry()
            _uiState.update { it.copy(status = VpnConnectionStatus.DISCONNECTING, connectionError = null) }
            val holder = ensureStateHolder()
            if (holder == null) {
                _uiState.update {
                    it.copy(
                        status = VpnConnectionStatus.DISCONNECTED,
                        connectedServer = null,
                        connectedSinceMs = 0L
                    )
                }
                return@launch
            }
            when (val res = holder.disconnect()) {
                is CommandResult.Rejected -> {
                    Log.w("RojKitVPN", "Disconnect command rejected: ${res.reason}")
                }
                else -> Unit
            }
            delay(350L)
            if (_uiState.value.status == VpnConnectionStatus.DISCONNECTING) {
                _uiState.update {
                    it.copy(
                        status = VpnConnectionStatus.DISCONNECTED,
                        connectedServer = null,
                        connectedSinceMs = 0L
                    )
                }
            }
            delay(800L)
            refreshPublicIp()
        }
    }

    fun toggleDnsLeakProtection(enabled: Boolean) {
        _uiState.update { it.copy(dnsLeakProtectionEnabled = enabled) }
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        _uiState.update { it.copy(autoReconnectEnabled = enabled) }
    }

    fun updateSortMode(mode: VpnSortMode) {
        _uiState.update { it.copy(sortMode = mode) }
    }

    fun updateCountryFilter(countryCode: String) {
        _uiState.update { it.copy(selectedCountryFilter = countryCode) }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                connectionError = null,
                status = if (it.status == VpnConnectionStatus.ERROR) VpnConnectionStatus.DISCONNECTED else it.status
            )
        }
    }

    fun onPermissionDenied() {
        userWantsConnected = false
        _uiState.update {
            it.copy(
                status = VpnConnectionStatus.ERROR,
                connectionError = "VPN permission was denied. Allow Android VPN setup to protect your connection."
            )
        }
    }

    private suspend fun internalConnect(server: VpnServer, isReconnect: Boolean) {
        userRequestedDisconnect = false
        userWantsConnected = true
        activeConnectServer = server
        connectTimeoutJob?.cancel()

        if (_uiState.value.originalIp == null) {
            val ipRes = repository.fetchPublicIpInfo()
            if (ipRes is ApiResult.Success) {
                _uiState.update { it.copy(originalIp = ipRes.data, currentIp = ipRes.data) }
            }
        }

        _uiState.update {
            it.copy(
                selectedServer = server,
                connectedServer = server,
                status = if (isReconnect) VpnConnectionStatus.RECONNECTING else VpnConnectionStatus.CONNECTING,
                connectionError = null
            )
        }

        val holder = ensureStateHolder()
        if (holder == null) {
            userWantsConnected = false
            _uiState.update {
                it.copy(
                    status = VpnConnectionStatus.ERROR,
                    connectionError = "VPN tunnel service could not initialize on this device."
                )
            }
            return
        }

        val hardened = withContext(Dispatchers.Default) {
            VpnConfigHardener.hardenOvpnConfig(
                rawOvpn = server.rawOvpnConfig,
                enforceDnsProtection = _uiState.value.dnsLeakProtectionEnabled
            )
        }

        connectTimeoutJob = scope.launch {
            delay(22_000L)
            val curStatus = _uiState.value.status
            if (curStatus == VpnConnectionStatus.CONNECTING || curStatus == VpnConnectionStatus.RECONNECTING) {
                userWantsConnected = false
                try {
                    holder.disconnect()
                } catch (_: Exception) {
                }
                _uiState.update {
                    it.copy(
                        status = VpnConnectionStatus.ERROR,
                        connectedServer = null,
                        connectionError = "Server ${server.countryLong} timed out. Try another server or tap Try Fastest."
                    )
                }
            }
        }

        when (val result = holder.connect(VpnConfig(hardened))) {
            is CommandResult.Accepted -> Unit
            is CommandResult.Rejected -> {
                connectTimeoutJob?.cancel()
                userWantsConnected = false
                _uiState.update {
                    it.copy(
                        status = VpnConnectionStatus.ERROR,
                        connectedServer = null,
                        connectionError = "Could not start VPN (${result.reason}). Please verify VPN permission."
                    )
                }
            }
        }
    }

    private suspend fun ensureStateHolder(): VpnStateHolder? = holderMutex.withLock {
        stateHolder?.let { return it }
        return try {
            val holder = VpnStateHolders.create(
                context = application,
                descriptor = OpenVpnProtocol.descriptor,
                logger = VpnLogger.androidLogcat("RojKitVPN")
            )
            stateHolder = holder
            observeHolderState(holder)
            holder
        } catch (t: Throwable) {
            Log.e("RojKitVPN", "Failed creating VpnStateHolder", t)
            null
        }
    }

    private fun observeHolderState(holder: VpnStateHolder) {
        stateObserverJob?.cancel()
        stateObserverJob = scope.launch {
            holder.state.collect { vpnUiState ->
                when (vpnUiState) {
                    is VpnUiState.Checking -> Unit

                    is VpnUiState.ServiceUnavailable -> {
                        connectTimeoutJob?.cancel()
                        stopTelemetry()
                        if (userWantsConnected && !userRequestedDisconnect) {
                            userWantsConnected = false
                            _uiState.update {
                                it.copy(
                                    status = VpnConnectionStatus.ERROR,
                                    connectedServer = null,
                                    connectionError = "VPN background service is unavailable. Please try connecting again."
                                )
                            }
                        }
                    }

                    is VpnUiState.Connecting -> {
                        connectTimeoutJob?.cancel()
                        connectTimeoutJob = scope.launch {
                            delay(24_000L)
                            if (_uiState.value.status == VpnConnectionStatus.CONNECTING ||
                                _uiState.value.status == VpnConnectionStatus.RECONNECTING
                            ) {
                                userWantsConnected = false
                                holder.disconnect()
                                _uiState.update {
                                    it.copy(
                                        status = VpnConnectionStatus.ERROR,
                                        connectedServer = null,
                                        connectionError = "Handshake timed out on this location. Try another server."
                                    )
                                }
                            }
                        }
                        _uiState.update {
                            if (it.status == VpnConnectionStatus.RECONNECTING) it
                            else it.copy(status = VpnConnectionStatus.CONNECTING, connectionError = null)
                        }
                    }

                    is VpnUiState.Connected -> {
                        connectTimeoutJob?.cancel()
                        reconnectJob?.cancel()
                        val since = if (vpnUiState.connectedSince > 0L) vpnUiState.connectedSince else System.currentTimeMillis()
                        val server = activeConnectServer ?: _uiState.value.selectedServer
                        _uiState.update {
                            it.copy(
                                status = VpnConnectionStatus.CONNECTED,
                                connectedServer = server,
                                connectedSinceMs = since,
                                connectionError = null
                            )
                        }
                        startTelemetry(since)
                        verifyTunnelIpAfterConnect()
                    }

                    is VpnUiState.Disconnecting -> {
                        stopTelemetry()
                        _uiState.update { it.copy(status = VpnConnectionStatus.DISCONNECTING) }
                    }

                    is VpnUiState.Disconnected -> {
                        connectTimeoutJob?.cancel()
                        stopTelemetry()
                        val pending = pendingSwitchServer
                        if (pending != null) {
                            pendingSwitchServer = null
                            internalConnect(pending, isReconnect = false)
                            return@collect
                        }

                        val reason = vpnUiState.reason
                        val wasIntentional = userRequestedDisconnect ||
                            reason == DisconnectReason.UserRequested ||
                            reason == DisconnectReason.Initial

                        val srv = activeConnectServer
                        if (!wasIntentional && userWantsConnected && _uiState.value.autoReconnectEnabled &&
                            reason != DisconnectReason.Revoked && srv != null
                        ) {
                            _uiState.update {
                                it.copy(
                                    status = VpnConnectionStatus.RECONNECTING,
                                    connectionError = null
                                )
                            }
                            if (hasActiveInternet()) {
                                reconnectJob?.cancel()
                                reconnectJob = scope.launch {
                                    delay(2000L)
                                    if (userWantsConnected) {
                                        internalConnect(srv, isReconnect = true)
                                    }
                                }
                            }
                            return@collect
                        }

                        userWantsConnected = false
                        val errorMsg = when (reason) {
                            DisconnectReason.Revoked -> "VPN permission revoked by system or another VPN app."
                            DisconnectReason.ConnectionFailed -> "Connection failed on ${activeConnectServer?.countryLong ?: "server"}. Select another server."
                            DisconnectReason.ConnectionLost -> "Secure connection dropped."
                            DisconnectReason.SystemShutdown -> "VPN service stopped by Android system."
                            DisconnectReason.Initial, DisconnectReason.UserRequested -> null
                        }
                        val nextStatus = if (!wasIntentional && errorMsg != null) {
                            VpnConnectionStatus.ERROR
                        } else {
                            VpnConnectionStatus.DISCONNECTED
                        }
                        _uiState.update {
                            it.copy(
                                status = nextStatus,
                                connectedServer = null,
                                connectedSinceMs = 0L,
                                connectionError = errorMsg
                            )
                        }
                        if (nextStatus == VpnConnectionStatus.DISCONNECTED) {
                            refreshPublicIpAfterDisconnect()
                        }
                    }
                }
            }
        }
    }

    private fun verifyTunnelIpAfterConnect() {
        ipVerifyJob?.cancel()
        ipVerifyJob = scope.launch {
            _uiState.update { it.copy(isCheckingIp = true) }
            delay(1400L)
            var res = repository.fetchPublicIpInfo()
            if (res is ApiResult.Error) {
                delay(2200L)
                res = repository.fetchPublicIpInfo()
            }
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update { cur ->
                        if (cur.status == VpnConnectionStatus.CONNECTED) {
                            cur.copy(currentIp = res.data, isCheckingIp = false)
                        } else {
                            cur.copy(isCheckingIp = false)
                        }
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isCheckingIp = false) }
                }
            }
        }
    }

    private fun refreshPublicIpAfterDisconnect() {
        ipVerifyJob?.cancel()
        ipVerifyJob = scope.launch {
            delay(900L)
            val res = repository.fetchPublicIpInfo()
            if (res is ApiResult.Success) {
                _uiState.update { cur ->
                    if (cur.status == VpnConnectionStatus.DISCONNECTED) {
                        cur.copy(originalIp = res.data, currentIp = res.data, isCheckingIp = false)
                    } else cur
                }
            }
        }
    }

    private fun startTelemetry(connectedSinceMs: Long) {
        telemetryJob?.cancel()
        telemetryJob = scope.launch(Dispatchers.IO) {
            val initial = readNetworkCountersIo()
            baselineRxBytes = initial.first
            baselineTxBytes = initial.second
            lastSampleRxBytes = initial.first
            lastSampleTxBytes = initial.second
            lastSampleMs = SystemClock.elapsedRealtime()

            while (isActive && _uiState.value.status == VpnConnectionStatus.CONNECTED) {
                delay(1000L)
                val nowElapsed = SystemClock.elapsedRealtime()
                val dtMs = (nowElapsed - lastSampleMs).coerceAtLeast(100L)
                val (rx, tx) = readNetworkCountersIo()

                val dRx = if (rx >= lastSampleRxBytes && lastSampleRxBytes >= 0L) rx - lastSampleRxBytes else 0L
                val dTx = if (tx >= lastSampleTxBytes && lastSampleTxBytes >= 0L) tx - lastSampleTxBytes else 0L
                lastSampleRxBytes = rx
                lastSampleTxBytes = tx
                lastSampleMs = nowElapsed

                val totalRx = if (rx >= baselineRxBytes && baselineRxBytes >= 0L) rx - baselineRxBytes else 0L
                val totalTx = if (tx >= baselineTxBytes && baselineTxBytes >= 0L) tx - baselineTxBytes else 0L
                val elapsedSec = ((System.currentTimeMillis() - connectedSinceMs) / 1000L).coerceAtLeast(0L)

                _telemetryState.value = VpnTelemetrySnapshot(
                    elapsedSeconds = elapsedSec,
                    traffic = VpnTrafficTelemetry(
                        downloadBytesPerSec = (dRx * 1000L) / dtMs,
                        uploadBytesPerSec = (dTx * 1000L) / dtMs,
                        totalDownloadBytes = totalRx,
                        totalUploadBytes = totalTx
                    )
                )
            }
        }
    }

    private fun stopTelemetry() {
        telemetryJob?.cancel()
        telemetryJob = null
        _telemetryState.value = VpnTelemetrySnapshot()
    }

    private fun readNetworkCountersIo(): Pair<Long, Long> {
        try {
            val file = File("/proc/net/dev")
            if (file.canRead()) {
                file.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val trimmed = line.trim()
                        if (trimmed.startsWith("tun")) {
                            val afterColon = trimmed.substringAfter(':').trim()
                            val nums = afterColon.split(WHITESPACE_REGEX)
                            if (nums.size >= 9) {
                                val rx = nums[0].toLongOrNull() ?: 0L
                                val tx = nums[8].toLongOrNull() ?: 0L
                                return rx to tx
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        return rx to tx
    }

    private fun hasActiveInternet(): Boolean {
        val cm = connectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun pickBestServer(servers: List<VpnServer>): VpnServer? {
        return servers.filter { it.isReachable && it.measuredPingMs != null }
            .minByOrNull { it.effectivePingMs }
            ?: servers.firstOrNull()
    }

    fun shutdown() {
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        telemetryJob?.cancel()
        ipVerifyJob?.cancel()
        connectTimeoutJob?.cancel()
        reconnectJob?.cancel()
    }
}
