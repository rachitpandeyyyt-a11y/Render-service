package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CircleIconButton
import com.example.ui.components.IconBadge3D
import com.example.ui.components.RojCard
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatShieldBg
import com.example.ui.theme.CatShieldFg
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg
import com.example.ui.theme.CatTealFg
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojGold
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.softTint
import com.example.vpn.RojKitVpnController
import com.example.vpn.VpnConnectionStatus
import com.example.vpn.VpnServer
import com.example.vpn.VpnTrafficTelemetry
import com.example.vpn.VpnUiModel
import java.util.Locale

private val PillShape = RoundedCornerShape(50)
private val TileShape14 = RoundedCornerShape(14.dp)

@Composable
fun VpnToolScreen(
    initialTab: Int = 0,
    vpnState: VpnUiModel,
    controller: RojKitVpnController,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    autoInit: Boolean = true
) {
    val context = LocalContext.current
    var showServerPicker by remember { mutableStateOf(initialTab == 1) }

    LaunchedEffect(autoInit) {
        if (autoInit) {
            controller.ensureInitialized()
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            controller.connectSelectedOrFastest()
        } else {
            controller.onPermissionDenied()
        }
    }

    val startConnectFlow: () -> Unit = remember(controller, vpnPermissionLauncher) {
        {
            val consentIntent = controller.needsVpnConsent()
            if (consentIntent != null) {
                vpnPermissionLauncher.launch(consentIntent)
            } else {
                controller.connectSelectedOrFastest()
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        startConnectFlow()
    }

    val onPrimaryConnectClick: () -> Unit = remember(vpnState.status, controller, context) {
        {
            if (vpnState.status == VpnConnectionStatus.CONNECTED ||
                vpnState.status == VpnConnectionStatus.CONNECTING ||
                vpnState.status == VpnConnectionStatus.RECONNECTING
            ) {
                controller.disconnect()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startConnectFlow()
                }
            }
        }
    }

    val accentColor by animateColorAsState(
        targetValue = when (vpnState.status) {
            VpnConnectionStatus.CONNECTED -> CatShieldFg
            VpnConnectionStatus.CONNECTING, VpnConnectionStatus.RECONNECTING, VpnConnectionStatus.DISCONNECTING -> WarningAmber
            VpnConnectionStatus.ERROR -> ErrorCoral
            VpnConnectionStatus.DISCONNECTED -> RojPurple
        },
        animationSpec = tween(260),
        label = "vpn_accent"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VpnRojTopBar(
                isFavorite = isFavorite,
                isTestingPing = vpnState.isTestingLatencies,
                onBack = onBack,
                onTestPing = controller::testServerLatencies,
                onToggleFavorite = onToggleFavorite
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .testTag("vpn_dashboard_list"),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (vpnState.connectionError != null) {
                    item(key = "vpn_error_banner", contentType = "error") {
                        VpnErrorCard(
                            message = vpnState.connectionError,
                            onTryFastest = controller::connectFastestAvailable,
                            onDismiss = controller::dismissError
                        )
                    }
                }

                item(key = "vpn_power_core", contentType = "hero") {
                    VpnConnectionHeroCard(
                        status = vpnState.status,
                        accentColor = accentColor,
                        fallbackElapsedSeconds = vpnState.elapsedSeconds,
                        controller = controller,
                        activeServer = vpnState.connectedServer ?: vpnState.selectedServer,
                        onClickPower = onPrimaryConnectClick
                    )
                }

                item(key = "vpn_ip_card", contentType = "ip") {
                    VpnIpComparisonCard(
                        vpnState = vpnState,
                        accentColor = accentColor,
                        onRefreshIp = controller::refreshPublicIp
                    )
                }

                item(key = "vpn_server_card", contentType = "server") {
                    VpnSelectedServerCard(
                        server = vpnState.selectedServer,
                        isLoadingServers = vpnState.isLoadingServers,
                        isConnected = vpnState.status == VpnConnectionStatus.CONNECTED,
                        onOpenPicker = { showServerPicker = true }
                    )
                }

                item(key = "vpn_telemetry_card", contentType = "telemetry") {
                    VpnLiveTelemetrySection(
                        controller = controller,
                        fallbackTraffic = vpnState.traffic,
                        accentColor = accentColor
                    )
                }

                item(key = "vpn_protection_card", contentType = "controls") {
                    VpnProtectionControlsCard(
                        dnsLeakEnabled = vpnState.dnsLeakProtectionEnabled,
                        autoReconnectEnabled = vpnState.autoReconnectEnabled,
                        isTunnelActive = vpnState.isActiveOrTransitioning,
                        onToggleDns = controller::toggleDnsLeakProtection,
                        onToggleAutoReconnect = controller::toggleAutoReconnect
                    )
                }

                item(key = "vpn_footer_spacer", contentType = "spacer") {
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        if (showServerPicker) {
            VpnServerPickerSheet(
                vpnState = vpnState,
                onSelectServer = { server ->
                    controller.selectServer(server)
                    if (vpnState.status == VpnConnectionStatus.DISCONNECTED ||
                        vpnState.status == VpnConnectionStatus.ERROR
                    ) {
                        val consentIntent = controller.needsVpnConsent()
                        if (consentIntent != null) {
                            vpnPermissionLauncher.launch(consentIntent)
                        } else {
                            controller.connect(server)
                        }
                    }
                    showServerPicker = false
                },
                onRefreshServers = { controller.refreshServers(measureLatencyAfter = true) },
                onMeasurePings = { controller.testServerLatencies() },
                onSortChange = controller::updateSortMode,
                onCountryFilterChange = controller::updateCountryFilter,
                onDismiss = { showServerPicker = false }
            )
        }
    }
}

@Composable
private fun VpnRojTopBar(
    isFavorite: Boolean,
    isTestingPing: Boolean,
    onBack: () -> Unit,
    onTestPing: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val lipColor = if (isDark) Color(0xFF141028) else Color(0xFFDAD3F2)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircleIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
            testTag = "vpn_back_button"
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "RojKit VPN",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = PillShape,
                    color = softTint(CatShieldFg, CatShieldBg)
                ) {
                    Text(
                        text = "SHIELD",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        ),
                        color = CatShieldFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Fast Private Shield • DNS Protected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(lipColor, CircleShape)
                .padding(bottom = 2.dp)
                .testTag("vpn_ping_button"),
            propagateMinConstraints = true
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                enabled = !isTestingPing,
                onClick = onTestPing
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isTestingPing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = RojPurple,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.Speed,
                            contentDescription = "Test server latencies",
                            tint = RojPurple,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(lipColor, CircleShape)
                .padding(bottom = 2.dp)
                .testTag("vpn_favorite_button"),
            propagateMinConstraints = true
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = onToggleFavorite
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                        tint = if (isFavorite) RojGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnErrorCard(
    message: String,
    onTryFastest: () -> Unit,
    onDismiss: () -> Unit
) {
    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_error_banner"),
        cornerRadius = 18.dp,
        containerColor = softTint(ErrorCoral, Color(0xFFFFF0F0), darkAlpha = 0.16f),
        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Connection Error",
                    tint = ErrorCoral,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss error",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onTryFastest,
                    modifier = Modifier.testTag("vpn_try_fastest_button")
                ) {
                    Text(
                        text = "Try Fastest Server",
                        color = CatShieldFg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnConnectionHeroCard(
    status: VpnConnectionStatus,
    accentColor: Color,
    fallbackElapsedSeconds: Long,
    controller: RojKitVpnController,
    activeServer: VpnServer?,
    onClickPower: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val isTransitioning = status == VpnConnectionStatus.CONNECTING ||
        status == VpnConnectionStatus.RECONNECTING
    val isConnected = status == VpnConnectionStatus.CONNECTED

    val statusLabel = when (status) {
        VpnConnectionStatus.DISCONNECTED -> "DISCONNECTED"
        VpnConnectionStatus.CONNECTING -> "CONNECTING..."
        VpnConnectionStatus.CONNECTED -> "CONNECTED • PROTECTED"
        VpnConnectionStatus.RECONNECTING -> "RECONNECTING..."
        VpnConnectionStatus.DISCONNECTING -> "DISCONNECTING..."
        VpnConnectionStatus.ERROR -> "CONNECTION ERROR"
    }

    val buttonActionLabel = when (status) {
        VpnConnectionStatus.CONNECTED -> "DISCONNECT"
        VpnConnectionStatus.CONNECTING, VpnConnectionStatus.RECONNECTING -> "CANCEL"
        VpnConnectionStatus.DISCONNECTING -> "STOPPING"
        VpnConnectionStatus.DISCONNECTED, VpnConnectionStatus.ERROR -> "CONNECT"
    }

    val orbBrush = remember(status) {
        when (status) {
            VpnConnectionStatus.CONNECTED -> Brush.linearGradient(listOf(CatShieldFg, CatTealFg))
            VpnConnectionStatus.CONNECTING, VpnConnectionStatus.RECONNECTING, VpnConnectionStatus.DISCONNECTING ->
                Brush.linearGradient(listOf(WarningAmber, Color(0xFFD97706)))
            VpnConnectionStatus.ERROR -> Brush.linearGradient(listOf(ErrorCoral, Color(0xFFDC2626)))
            VpnConnectionStatus.DISCONNECTED -> Brush.linearGradient(listOf(RojPurple, RojIndigo))
        }
    }
    val orbLip = when (status) {
        VpnConnectionStatus.CONNECTED -> Color(0xFF0B7A54)
        VpnConnectionStatus.CONNECTING, VpnConnectionStatus.RECONNECTING, VpnConnectionStatus.DISCONNECTING ->
            Color(0xFF9A5B06)
        VpnConnectionStatus.ERROR -> Color(0xFF9E2121)
        VpnConnectionStatus.DISCONNECTED -> Color(0xFF332699)
    }

    RojCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = PillShape,
                color = softTint(accentColor, accentColor.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f)),
                modifier = Modifier.testTag("vpn_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = accentColor
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier.size(176.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isTransitioning) {
                    ConnectingPulseHalo(accentColor = accentColor)
                } else {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = if (isConnected) 0.14f else 0.08f))
                            .border(
                                width = 1.5.dp,
                                color = accentColor.copy(alpha = if (isConnected) 0.42f else 0.22f),
                                shape = CircleShape
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .size(138.dp)
                        .background(orbLip, CircleShape)
                        .padding(bottom = 4.dp),
                    propagateMinConstraints = true
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("vpn_connect_button"),
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.45f)
                        ),
                        onClick = onClickPower
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(orbBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (isTransitioning || status == VpnConnectionStatus.DISCONNECTING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(38.dp),
                                        color = Color.White,
                                        strokeWidth = 3.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = AppIcons.Power,
                                        contentDescription = if (isConnected) "Disconnect VPN" else "Connect VPN",
                                        tint = Color.White,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = buttonActionLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            VpnDurationText(
                controller = controller,
                fallbackElapsedSeconds = fallbackElapsedSeconds,
                isConnected = isConnected
            )

            Spacer(Modifier.height(4.dp))
            val subtitle = when {
                isConnected && activeServer != null ->
                    "Protected via ${activeServer.flagEmoji} ${activeServer.countryLong} • Encrypted Route"
                activeServer != null ->
                    "Selected: ${activeServer.flagEmoji} ${activeServer.countryLong} • Ready"
                else -> "Loading global servers..."
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ConnectingPulseHalo(accentColor: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "vpn_connecting_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Box(
        modifier = Modifier
            .size(156.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
    )
}

@Composable
private fun VpnDurationText(
    controller: RojKitVpnController,
    fallbackElapsedSeconds: Long,
    isConnected: Boolean
) {
    val telemetry by controller.telemetryState.collectAsStateWithLifecycle()
    val effectiveSeconds = if (isConnected && telemetry.elapsedSeconds > 0L) {
        telemetry.elapsedSeconds
    } else {
        fallbackElapsedSeconds
    }
    Text(
        text = formatDuration(effectiveSeconds),
        style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum"
        ),
        color = if (isConnected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("vpn_duration_text")
    )
}

@Composable
private fun VpnIpComparisonCard(
    vpnState: VpnUiModel,
    accentColor: Color,
    onRefreshIp: () -> Unit
) {
    val origIp = vpnState.originalIp?.ip ?: "Checking..."
    val activeIp = vpnState.currentIp?.ip ?: if (vpnState.isCheckingIp) "Verifying..." else origIp
    val activeLoc = vpnState.currentIp?.locationSummary ?: vpnState.originalIp?.locationSummary ?: "Detecting route..."

    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_ip_card"),
        cornerRadius = 20.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBadge3D(
                    icon = AppIcons.Public,
                    fgColor = CatSkyFg,
                    bgColor = CatSkyBg,
                    size = 38.dp,
                    cornerRadius = 12.dp,
                    iconSize = 19.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Public IP Address",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                AnimatedVisibility(visible = vpnState.ipChangedVerified) {
                    Surface(
                        shape = PillShape,
                        color = softTint(CatShieldFg, CatShieldBg)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = CatShieldFg,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "IP MASKED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = CatShieldFg
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onRefreshIp,
                    enabled = !vpnState.isCheckingIp,
                    modifier = Modifier.testTag("vpn_refresh_ip_button")
                ) {
                    if (vpnState.isCheckingIp) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = RojPurple,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh public IP",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IpMiniTile(
                    label = "ORIGINAL IP",
                    value = origIp,
                    sub = vpnState.originalIp?.country?.ifBlank { "Direct ISP" } ?: "Direct ISP",
                    highlightColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IpMiniTile(
                    label = if (vpnState.status == VpnConnectionStatus.CONNECTED) "PROTECTED IP" else "CURRENT IP",
                    value = activeIp,
                    sub = activeLoc,
                    highlightColor = if (vpnState.ipChangedVerified) CatShieldFg else accentColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun IpMiniTile(
    label: String,
    value: String,
    sub: String,
    highlightColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = TileShape14,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = highlightColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VpnSelectedServerCard(
    server: VpnServer?,
    isLoadingServers: Boolean,
    isConnected: Boolean,
    onOpenPicker: () -> Unit
) {
    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_server_selector"),
        cornerRadius = 20.dp,
        onClick = onOpenPicker
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(TileShape14)
                    .background(softTint(RojPurple, RojPurpleSoft))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, TileShape14),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = server?.flagEmoji ?: "🌐",
                    fontSize = 24.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        server != null -> server.countryLong
                        isLoadingServers -> "Finding fastest servers..."
                        else -> "Select Location"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val detail = if (server != null) {
                    val pingLabel = when {
                        server.measuredPingMs != null && server.measuredPingMs > 0 -> "${server.measuredPingMs} ms"
                        server.feedPingMs in 1..9000 -> "~${server.feedPingMs} ms"
                        else -> "Auto"
                    }
                    val speedLabel = if (server.speedMbps > 0.1) " • ${"%.1f".format(Locale.US, server.speedMbps)} Mbps" else ""
                    "Smart Route • $pingLabel$speedLabel"
                } else {
                    "Tap to browse multi-country locations"
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = PillShape,
                color = softTint(RojPurple, RojPurpleSoft)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isConnected) "Switch" else "Change",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = RojPurple
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = RojPurple,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnLiveTelemetrySection(
    controller: RojKitVpnController,
    fallbackTraffic: VpnTrafficTelemetry,
    accentColor: Color
) {
    val telemetry by controller.telemetryState.collectAsStateWithLifecycle()
    val traffic = if (telemetry.elapsedSeconds > 0L ||
        telemetry.traffic.totalDownloadBytes > 0L ||
        telemetry.traffic.totalUploadBytes > 0L
    ) {
        telemetry.traffic
    } else {
        fallbackTraffic
    }

    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_telemetry_card"),
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryStatTile(
                icon = AppIcons.ArrowDownward,
                label = "DOWNLOAD",
                speed = formatRate(traffic.downloadBytesPerSec),
                total = "Total ${formatBytes(traffic.totalDownloadBytes)}",
                tint = CatShieldFg,
                bgTint = CatShieldBg,
                modifier = Modifier.weight(1f)
            )
            TelemetryStatTile(
                icon = AppIcons.ArrowUpward,
                label = "UPLOAD",
                speed = formatRate(traffic.uploadBytesPerSec),
                total = "Total ${formatBytes(traffic.totalUploadBytes)}",
                tint = accentColor,
                bgTint = RojPurpleSoft,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryStatTile(
    icon: ImageVector,
    label: String,
    speed: String,
    total: String,
    tint: Color,
    bgTint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = TileShape14,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(softTint(tint, bgTint)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = speed,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = total,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VpnProtectionControlsCard(
    dnsLeakEnabled: Boolean,
    autoReconnectEnabled: Boolean,
    isTunnelActive: Boolean,
    onToggleDns: (Boolean) -> Unit,
    onToggleAutoReconnect: (Boolean) -> Unit
) {
    RojCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBadge3D(
                    icon = AppIcons.VerifiedUser,
                    fgColor = CatShieldFg,
                    bgColor = CatShieldBg,
                    size = 38.dp,
                    cornerRadius = 12.dp,
                    iconSize = 19.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DNS Leak Shield",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isTunnelActive) "Applies on next connect (1.1.1.1)" else "Encrypts DNS queries via 1.1.1.1",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = dnsLeakEnabled,
                    onCheckedChange = onToggleDns,
                    modifier = Modifier.testTag("vpn_dns_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CatShieldFg
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBadge3D(
                    icon = Icons.Rounded.Lock,
                    fgColor = RojPurple,
                    bgColor = RojPurpleSoft,
                    size = 38.dp,
                    cornerRadius = 12.dp,
                    iconSize = 19.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Reconnect Shield",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Restore shield automatically on network switch",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoReconnectEnabled,
                    onCheckedChange = onToggleAutoReconnect,
                    modifier = Modifier.testTag("vpn_reconnect_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = RojPurple
                    )
                )
            }
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return "%02d:%02d:%02d".format(Locale.US, hrs, mins, secs)
}

private fun formatRate(bytesPerSec: Long): String {
    val safe = bytesPerSec.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B/s"
        safe < 1024L * 1024L -> "${"%.1f".format(Locale.US, safe / 1024.0)} KB/s"
        else -> "${"%.2f".format(Locale.US, safe / (1024.0 * 1024.0))} MB/s"
    }
}

private fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> "${"%.1f".format(Locale.US, safe / 1024.0)} KB"
        safe < 1024L * 1024L * 1024L -> "${"%.1f".format(Locale.US, safe / (1024.0 * 1024.0))} MB"
        else -> "${"%.2f".format(Locale.US, safe / (1024.0 * 1024.0 * 1024.0))} GB"
    }
}
