package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.model.ToolCatalog
import com.example.model.ToolCategoryId
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.VpnServerPickerSheet
import com.example.ui.screens.VpnToolScreen
import com.example.ui.theme.RojKitTheme
import com.example.vpn.IpInfo
import com.example.vpn.RojKitVpnController
import com.example.vpn.VpnConfigHardener
import com.example.vpn.VpnConnectionStatus
import com.example.vpn.VpnServer
import com.example.vpn.VpnTrafficTelemetry
import com.example.vpn.VpnUiModel
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VpnModuleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleOvpn = """
        client
        dev tun
        proto tcp
        remote 203.0.113.45 1195
        cipher AES-128-CBC
        block-outside-dns
        <ca>
        -----BEGIN CERTIFICATE-----
        TESTCERT
        -----END CERTIFICATE-----
        </ca>
    """.trimIndent()

    @Test
    fun `vpngate csv parser decodes server profiles and country flags`() {
        val encoded = sampleOvpn.encodeUtf8().base64()
        val csv = """
            *vpn_servers
            #HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
            vpn-jp-1,203.0.113.45,1500000,18,52400000,Japan,JP,42,7200000,1000,5000000000,2weeks,Univ Tsukuba,,$encoded
            *end
        """.trimIndent()

        val servers = VpnConfigHardener.parseVpnGateCsv(csv)
        assertEquals(1, servers.size)
        val jp = servers.first()
        assertEquals("203.0.113.45", jp.ip)
        assertEquals(1195, jp.port)
        assertEquals("TCP", jp.protocol)
        assertEquals("Japan", jp.countryLong)
        assertEquals("🇯🇵", jp.flagEmoji)
        assertEquals(18, jp.feedPingMs)
        assertEquals(52.4, jp.speedMbps, 0.01)
    }

    @Test
    fun `hardener injects dns leak protection and strips incompatible directives`() {
        val hardened = VpnConfigHardener.hardenOvpnConfig(sampleOvpn, enforceDnsProtection = true)
        assertFalse(hardened.contains("block-outside-dns"))
        assertTrue(hardened.contains("redirect-gateway def1"))
        assertTrue(hardened.contains("dhcp-option DNS 1.1.1.1"))
        assertTrue(hardened.contains("dhcp-option DNS 1.0.0.1"))
        assertTrue(hardened.contains("data-ciphers"))
        assertTrue(hardened.contains("<ca>"))
    }

    @Test
    fun `ipChangedVerified accurately verifies real public ip change when connected`() {
        val orig = IpInfo(ip = "198.51.100.10", city = "Mumbai", country = "India")
        val same = VpnUiModel(
            status = VpnConnectionStatus.CONNECTED,
            originalIp = orig,
            currentIp = orig
        )
        assertFalse(same.ipChangedVerified)

        val changed = same.copy(
            currentIp = IpInfo(ip = "203.0.113.45", city = "Tokyo", country = "Japan")
        )
        assertTrue(changed.ipChangedVerified)
    }

    @Test
    fun `rojkit catalog and home screen expose vpn tool without removing existing suites`() {
        assertTrue(ToolCategoryId.entries.contains(ToolCategoryId.VPN))
        assertTrue(ToolCatalog.byCategory(ToolCategoryId.VPN).isNotEmpty())
        assertTrue(
            ToolCatalog.byCategory(ToolCategoryId.VPN).none {
                it.title.contains("openvpn", ignoreCase = true) ||
                    it.subtitle.contains("openvpn", ignoreCase = true)
            }
        )

        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                HomeScreen(
                    searchQuery = "",
                    hasUnreadNotifications = false,
                    onSearchChange = {},
                    onOpenNotifications = {},
                    onOpenSettings = {},
                    onOpenPremium = {},
                    onOpenChat = {},
                    onViewAllTools = {},
                    onOpenCategory = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("quick_pick_qp_vpn"))
        composeRule.onNodeWithTag("quick_pick_qp_vpn").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("grid_tool_vpn"))
        composeRule.onNodeWithTag("grid_tool_vpn").assertIsDisplayed()
    }

    @Test
    fun `vpn tool screen renders rojkit style ui without openvpn or import ovpn text`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val controller = RojKitVpnController(app)
        val server = VpnServer(
            id = "203.0.113.45:1195:TCP",
            hostName = "vpn-jp-1",
            ip = "203.0.113.45",
            port = 1195,
            protocol = "TCP",
            countryLong = "Japan",
            countryShort = "JP",
            flagEmoji = "🇯🇵",
            score = 1000L,
            feedPingMs = 24,
            measuredPingMs = 31,
            speedMbps = 55.2,
            numSessions = 14,
            uptimeLabel = "2d 1h",
            operatorName = "Relay",
            rawOvpnConfig = sampleOvpn
        )
        val model = VpnUiModel(
            status = VpnConnectionStatus.CONNECTED,
            selectedServer = server,
            connectedServer = server,
            servers = listOf(server),
            originalIp = IpInfo("198.51.100.10", "Delhi", "", "India", "IN", "ISP"),
            currentIp = IpInfo("203.0.113.45", "Tokyo", "", "Japan", "JP", "Relay"),
            elapsedSeconds = 125L,
            traffic = VpnTrafficTelemetry(
                downloadBytesPerSec = 256_000L,
                uploadBytesPerSec = 42_000L,
                totalDownloadBytes = 12_400_000L,
                totalUploadBytes = 2_100_000L
            )
        )

        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                VpnToolScreen(
                    vpnState = model,
                    controller = controller,
                    isFavorite = false,
                    onBack = {},
                    onToggleFavorite = {},
                    autoInit = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vpn_connect_button").assertIsDisplayed()
        composeRule.onNodeWithTag("vpn_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("vpn_dashboard_list").performScrollToNode(hasTestTag("vpn_ip_card"))
        composeRule.onNodeWithTag("vpn_ip_card").assertIsDisplayed()
        composeRule.onNodeWithTag("vpn_dashboard_list").performScrollToNode(hasTestTag("vpn_server_selector"))
        composeRule.onNodeWithTag("vpn_server_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("vpn_dashboard_list").performScrollToNode(hasTestTag("vpn_telemetry_card"))
        composeRule.onNodeWithTag("vpn_telemetry_card").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("OpenVPN", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText(".ovpn", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `server picker renders cleanly in dark mode without import ovpn`() {
        val server = VpnServer(
            id = "203.0.113.45:1195:TCP",
            hostName = "vpn-jp-1",
            ip = "203.0.113.45",
            port = 1195,
            protocol = "TCP",
            countryLong = "Japan",
            countryShort = "JP",
            flagEmoji = "🇯🇵",
            score = 1000L,
            feedPingMs = 24,
            measuredPingMs = 31,
            speedMbps = 55.2,
            numSessions = 14,
            uptimeLabel = "2d 1h",
            operatorName = "Relay",
            rawOvpnConfig = sampleOvpn
        )
        val model = VpnUiModel(selectedServer = server, servers = listOf(server))

        composeRule.setContent {
            RojKitTheme(darkTheme = true) {
                VpnServerPickerSheet(
                    vpnState = model,
                    onSelectServer = {},
                    onRefreshServers = {},
                    onMeasurePings = {},
                    onSortChange = {},
                    onCountryFilterChange = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vpn_server_item_jp").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("OpenVPN", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText(".ovpn", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }
}
