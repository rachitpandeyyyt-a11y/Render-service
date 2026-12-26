package com.example.vpn

import android.content.Context
import com.example.data.ApiResult
import com.example.data.SharedHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

data class ServerFeedResult(
    val servers: List<VpnServer>,
    val fromCache: Boolean
)

class VpnServerRepository(private val context: Context) {
    private val httpClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 10, readSec = 18)
    }

    private val ipClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 5, readSec = 7)
    }

    private val cacheFile: File by lazy {
        File(context.filesDir, "vpngate_servers_cache.json")
    }

    private val feedEndpoints = listOf(
        "https://www.vpngate.net/api/iphone/",
        "https://vpngate.net/api/iphone/"
    )

    suspend fun fetchLiveServers(allowCacheFallback: Boolean = true): ApiResult<ServerFeedResult> =
        withContext(Dispatchers.IO) {
            var lastError = "Unable to reach live VPN server directory."
            for (url in feedEndpoints) {
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "text/plain,*/*")
                        .header("User-Agent", "Mozilla/5.0 (Android; RojKitVPN)")
                        .build()
                    httpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val body = res.body?.string().orEmpty()
                            val parsed = VpnConfigHardener.parseVpnGateCsv(body)
                            if (parsed.isNotEmpty()) {
                                saveCache(parsed)
                                return@withContext ApiResult.Success(
                                    ServerFeedResult(servers = parsed, fromCache = false)
                                )
                            } else {
                                lastError = "Server directory returned no active nodes right now."
                            }
                        } else {
                            lastError = "Server directory returned HTTP ${res.code}."
                        }
                    }
                } catch (e: Exception) {
                    lastError = e.localizedMessage?.takeIf { it.isNotBlank() } ?: lastError
                }
            }

            if (allowCacheFallback) {
                val cached = loadCache()
                if (cached.isNotEmpty()) {
                    return@withContext ApiResult.Success(
                        ServerFeedResult(servers = cached, fromCache = true)
                    )
                }
            }
            ApiResult.Error(lastError)
        }

    suspend fun loadCachedServers(): List<VpnServer> = withContext(Dispatchers.IO) {
        loadCache()
    }

    suspend fun measureLatencies(
        servers: List<VpnServer>,
        maxProbes: Int = 24
    ): Map<String, Int> = withContext(Dispatchers.IO) {
        val candidates = servers.take(maxProbes)
        val results = HashMap<String, Int>(candidates.size)
        for (chunk in candidates.chunked(12)) {
            coroutineScope {
                chunk.map { server ->
                    async {
                        server.id to probeTcpPing(server.ip, server.port, timeoutMs = 1200)
                    }
                }.awaitAll().forEach { (id, ping) ->
                    results[id] = ping
                }
            }
        }
        results
    }

    private fun probeTcpPing(host: String, port: Int, timeoutMs: Int = 1200): Int {
        val startNs = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
            elapsedMs.coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun fetchPublicIpInfo(): ApiResult<IpInfo> = withContext(Dispatchers.IO) {
        // 1. ipwho.is
        try {
            val req = Request.Builder()
                .url("https://ipwho.is/")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()
            ipClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val ip = json.optString("ip").trim()
                    val success = json.optBoolean("success", ip.isNotBlank())
                    if (success && ip.isNotBlank()) {
                        val conn = json.optJSONObject("connection")
                        return@withContext ApiResult.Success(
                            IpInfo(
                                ip = ip,
                                city = json.optString("city", "").trim(),
                                region = json.optString("region", "").trim(),
                                country = json.optString("country", "").trim(),
                                countryCode = json.optString("country_code", "").trim(),
                                isp = conn?.optString("isp", "")?.trim().orEmpty()
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. ipapi.co
        try {
            val req = Request.Builder()
                .url("https://ipapi.co/json/")
                .header("Accept", "application/json")
                .header("User-Agent", "RojKitVPN/1.5")
                .build()
            ipClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val ip = json.optString("ip").trim()
                    if (ip.isNotBlank() && !json.optBoolean("error", false)) {
                        return@withContext ApiResult.Success(
                            IpInfo(
                                ip = ip,
                                city = json.optString("city", "").trim(),
                                region = json.optString("region", "").trim(),
                                country = json.optString("country_name", "").trim(),
                                countryCode = json.optString("country_code", "").trim(),
                                isp = json.optString("org", "").trim()
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 3. api.ipify.org
        try {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=json")
                .header("Accept", "application/json")
                .build()
            ipClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val ip = json.optString("ip").trim()
                    if (ip.isNotBlank()) {
                        return@withContext ApiResult.Success(IpInfo(ip = ip))
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext ApiResult.Error(e.localizedMessage ?: "Failed to check public IP.")
        }

        ApiResult.Error("Unable to verify public IP address right now.")
    }

    private fun saveCache(servers: List<VpnServer>) {
        try {
            val arr = JSONArray()
            servers.take(64).forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("hostName", s.hostName)
                        put("ip", s.ip)
                        put("port", s.port)
                        put("protocol", s.protocol)
                        put("countryLong", s.countryLong)
                        put("countryShort", s.countryShort)
                        put("flagEmoji", s.flagEmoji)
                        put("score", s.score)
                        put("feedPingMs", s.feedPingMs)
                        put("speedMbps", s.speedMbps)
                        put("numSessions", s.numSessions)
                        put("uptimeLabel", s.uptimeLabel)
                        put("operatorName", s.operatorName)
                        put("rawOvpnConfig", s.rawOvpnConfig)
                    }
                )
            }
            cacheFile.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadCache(): List<VpnServer> {
        return try {
            if (!cacheFile.exists()) return emptyList()
            val arr = JSONArray(cacheFile.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rawOvpn = o.optString("rawOvpnConfig")
                    if (rawOvpn.isBlank()) continue
                    add(
                        VpnServer(
                            id = o.optString("id"),
                            hostName = o.optString("hostName"),
                            ip = o.optString("ip"),
                            port = o.optInt("port", 1194),
                            protocol = o.optString("protocol", "UDP"),
                            countryLong = o.optString("countryLong", "Unknown"),
                            countryShort = o.optString("countryShort", "UN"),
                            flagEmoji = o.optString("flagEmoji", "🌐"),
                            score = o.optLong("score", 0L),
                            feedPingMs = o.optInt("feedPingMs", 999),
                            speedMbps = o.optDouble("speedMbps", 0.0),
                            numSessions = o.optInt("numSessions", 0),
                            uptimeLabel = o.optString("uptimeLabel", "Live"),
                            operatorName = o.optString("operatorName", "Relay"),
                            rawOvpnConfig = rawOvpn
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
