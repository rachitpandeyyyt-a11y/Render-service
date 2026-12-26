package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.CircleIconButton
import com.example.ui.components.RojCard
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatShieldBg
import com.example.ui.theme.CatShieldFg
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.softTint
import com.example.vpn.VpnConnectionStatus
import com.example.vpn.VpnServer
import com.example.vpn.VpnSortMode
import com.example.vpn.VpnUiModel
import java.util.Locale

private val PillShape50 = RoundedCornerShape(50)
private val FlagShape14 = RoundedCornerShape(14.dp)
private val BadgeShape6 = RoundedCornerShape(6.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VpnServerPickerSheet(
    vpnState: VpnUiModel,
    onSelectServer: (VpnServer) -> Unit,
    onRefreshServers: () -> Unit,
    onMeasurePings: () -> Unit,
    onSortChange: (VpnSortMode) -> Unit,
    onCountryFilterChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val isDark = LocalIsDarkTheme.current
    val lipColor = if (isDark) Color(0xFF141028) else Color(0xFFDAD3F2)

    val countryFilters = remember(vpnState.servers) {
        val unique = vpnState.servers
            .map { it.countryShort to "${it.flagEmoji} ${it.countryShort}" }
            .distinctBy { it.first }
            .take(12)
        listOf("All" to "🌍 All") + unique
    }

    val filteredServers = remember(
        vpnState.servers,
        searchQuery,
        vpnState.selectedCountryFilter,
        vpnState.sortMode
    ) {
        val q = searchQuery.trim().lowercase()
        val base = vpnState.servers.filter { srv ->
            val matchesCountry = vpnState.selectedCountryFilter == "All" ||
                srv.countryShort.equals(vpnState.selectedCountryFilter, ignoreCase = true)
            val matchesSearch = q.isEmpty() ||
                srv.countryLong.lowercase().contains(q) ||
                srv.countryShort.lowercase().contains(q) ||
                srv.hostName.lowercase().contains(q) ||
                srv.ip.lowercase().contains(q)
            matchesCountry && matchesSearch
        }
        when (vpnState.sortMode) {
            VpnSortMode.RECOMMENDED -> base
            VpnSortMode.FASTEST_PING -> base.sortedWith(
                compareByDescending<VpnServer> { it.isReachable }
                    .thenBy { it.effectivePingMs }
            )
            VpnSortMode.TOP_SPEED -> base.sortedByDescending { it.speedMbps }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxHeight(0.90f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VPN Locations",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredServers.size} high-speed servers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(lipColor, CircleShape)
                        .padding(bottom = 2.dp)
                        .testTag("vpn_test_latency_button"),
                    propagateMinConstraints = true
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        enabled = !vpnState.isTestingLatencies && vpnState.servers.isNotEmpty(),
                        onClick = onMeasurePings
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (vpnState.isTestingLatencies) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = RojPurple, strokeWidth = 2.dp)
                            } else {
                                Icon(AppIcons.Speed, contentDescription = "Measure Ping", tint = RojPurple, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(lipColor, CircleShape)
                        .padding(bottom = 2.dp)
                        .testTag("vpn_refresh_servers_button"),
                    propagateMinConstraints = true
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        enabled = !vpnState.isLoadingServers,
                        onClick = onRefreshServers
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (vpnState.isLoadingServers) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = CatShieldFg, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Servers", tint = CatShieldFg, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text("Search country or city...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                singleLine = true,
                shape = PillShape50,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RojPurple,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vpn_server_search")
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VpnSortMode.entries.forEach { mode ->
                    val selected = vpnState.sortMode == mode
                    val onModeClick = remember(mode, onSortChange) { { onSortChange(mode) } }
                    FilterChip(
                        selected = selected,
                        onClick = onModeClick,
                        label = { Text(mode.label, fontSize = 11.5.sp) },
                        shape = PillShape50,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = CatShieldFg,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(countryFilters, key = { it.first }, contentType = { "country_chip" }) { (code, label) ->
                    val selected = vpnState.selectedCountryFilter == code
                    val onCountryClick = remember(code, onCountryFilterChange) { { onCountryFilterChange(code) } }
                    FilterChip(
                        selected = selected,
                        onClick = onCountryClick,
                        label = { Text(label, fontSize = 12.sp) },
                        shape = PillShape50,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = RojPurple,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            if (vpnState.serverError != null) {
                Text(
                    text = vpnState.serverError,
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            Spacer(Modifier.height(6.dp))

            if (vpnState.isLoadingServers && filteredServers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = RojPurple)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Finding fastest secure servers...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(
                        items = filteredServers,
                        key = { it.id },
                        contentType = { "vpn_server_row" }
                    ) { server ->
                        val isSelected = vpnState.selectedServer?.id == server.id
                        val isConnectedHere = vpnState.status == VpnConnectionStatus.CONNECTED &&
                            vpnState.connectedServer?.id == server.id
                        val onRowClick = remember(server, onSelectServer) { { onSelectServer(server) } }
                        VpnServerRowCard(
                            server = server,
                            isSelected = isSelected,
                            isConnectedHere = isConnectedHere,
                            onClick = onRowClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VpnServerRowCard(
    server: VpnServer,
    isSelected: Boolean,
    isConnectedHere: Boolean,
    onClick: () -> Unit
) {
    val pingMs = server.measuredPingMs ?: server.feedPingMs
    val pingColor = when {
        server.measuredPingMs != null && server.measuredPingMs < 0 -> ErrorCoral
        pingMs <= 90 -> CatShieldFg
        pingMs <= 190 -> WarningAmber
        else -> ErrorCoral
    }
    val pingLabel = when {
        server.measuredPingMs != null && server.measuredPingMs < 0 -> "Timeout"
        server.measuredPingMs != null -> "${server.measuredPingMs} ms"
        server.feedPingMs in 1..9000 -> "~${server.feedPingMs} ms"
        else -> "-- ms"
    }

    val borderStroke = when {
        isConnectedHere -> BorderStroke(1.5.dp, CatShieldFg)
        isSelected -> BorderStroke(1.5.dp, RojPurple)
        else -> null
    }

    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_server_item_${server.countryShort.lowercase()}"),
        cornerRadius = 18.dp,
        border = borderStroke,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(FlagShape14)
                    .background(softTint(RojPurple, RojPurpleSoft))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, FlagShape14),
                contentAlignment = Alignment.Center
            ) {
                Text(text = server.flagEmoji, fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.countryLong,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = BadgeShape6,
                        color = softTint(CatShieldFg, CatShieldBg)
                    ) {
                        Text(
                            text = if (server.speedMbps >= 40.0) "FAST" else "SECURE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = CatShieldFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                val speedTxt = if (server.speedMbps > 0.1) "${"%.1f".format(Locale.US, server.speedMbps)} Mbps" else "High Speed"
                Text(
                    text = "$speedTxt • ${server.numSessions} connected",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(pingColor)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = pingLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = pingColor
                    )
                }
                if (isConnectedHere) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = CatShieldFg, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Active", color = CatShieldFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
