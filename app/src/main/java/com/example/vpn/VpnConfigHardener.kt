package com.example.vpn

import okio.ByteString.Companion.decodeBase64
import java.util.Locale

object VpnConfigHardener {

    private val STRIP_DIRECTIVES = listOf(
        "block-outside-dns",
        "register-dns",
        "script-security",
        "route-method",
        "up ",
        "down ",
        "up-restart",
        "plugin ",
        "management"
    )

    fun countryCodeToFlagEmoji(countryCode: String): String {
        val clean = countryCode.trim().uppercase(Locale.US)
        if (clean.length != 2 || clean.any { it !in 'A'..'Z' }) return "🌐"
        val first = Character.toChars(0x1F1E6 + (clean[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (clean[1] - 'A'))
        return String(first) + String(second)
    }

    fun formatUptime(uptimeMs: Long): String {
        if (uptimeMs <= 0L) return "Live"
        val totalMinutes = uptimeMs / 60_000L
        val days = totalMinutes / (60L * 24L)
        val hours = (totalMinutes % (60L * 24L)) / 60L
        val mins = totalMinutes % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${mins.coerceAtLeast(1L)}m"
        }
    }

    fun extractRemoteAndProto(ovpnText: String): Triple<String, Int, String>? {
        var host = ""
        var port = 0
        var proto = "UDP"
        for (rawLine in ovpnText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
            val parts = line.split(Regex("\\s+"))
            if (parts.isEmpty()) continue
            when (parts[0].lowercase(Locale.US)) {
                "remote" -> if (parts.size >= 3 && host.isEmpty()) {
                    host = parts[1].trim()
                    port = parts[2].trim().toIntOrNull() ?: 0
                    if (parts.size >= 4) {
                        val p = parts[3].trim().uppercase(Locale.US)
                        if (p.startsWith("TCP")) proto = "TCP"
                        else if (p.startsWith("UDP")) proto = "UDP"
                    }
                }
                "proto" -> if (parts.size >= 2) {
                    val p = parts[1].trim().uppercase(Locale.US)
                    proto = if (p.startsWith("TCP")) "TCP" else "UDP"
                }
            }
        }
        return if (host.isNotBlank() && port in 1..65535) Triple(host, port, proto) else null
    }

    fun isValidOvpnConfig(ovpnText: String): Boolean {
        val hasCa = ovpnText.contains("<ca>", ignoreCase = true) || ovpnText.lineSequence().any {
            it.trim().lowercase(Locale.US).startsWith("ca ")
        }
        return hasCa && extractRemoteAndProto(ovpnText) != null
    }

    /**
     * Produces an OpenVPN3-compatible `.ovpn` profile with full-tunnel routing
     * and DNS leak protection (`dhcp-option DNS 1.1.1.1` / `1.0.0.1`).
     */
    fun hardenOvpnConfig(rawOvpn: String, enforceDnsProtection: Boolean = true): String {
        val out = ArrayList<String>()
        var hasClient = false
        var hasRedirectGateway = false
        var hasDns = false
        var hasDataCiphers = false
        var cipherValue: String? = null
        var insideBlock = false

        val normalized = rawOvpn.replace("\r\n", "\n").replace('\r', '\n')
        for (rawLine in normalized.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("<") && !trimmed.startsWith("</")) {
                insideBlock = true
                out.add(rawLine)
                continue
            }
            if (trimmed.startsWith("</")) {
                insideBlock = false
                out.add(rawLine)
                continue
            }
            if (insideBlock) {
                out.add(rawLine)
                continue
            }
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) continue
            val lower = trimmed.lowercase(Locale.US)
            if (STRIP_DIRECTIVES.any { lower == it.trim() || lower.startsWith(it) }) continue
            if (lower.startsWith("route ") && lower.contains("net_gateway")) continue

            when {
                lower == "client" -> hasClient = true
                lower.startsWith("redirect-gateway") -> hasRedirectGateway = true
                lower.startsWith("dhcp-option dns") -> {
                    hasDns = true
                    if (enforceDnsProtection) {
                        // Replace any server/ISP DNS push preference cleanly below
                        continue
                    }
                }
                lower.startsWith("data-ciphers") -> hasDataCiphers = true
                lower.startsWith("cipher ") -> cipherValue = trimmed.substringAfter(' ').trim()
            }
            out.add(trimmed)
        }

        val header = ArrayList<String>()
        if (!hasClient) header.add("client")
        header.addAll(out)

        if (!hasRedirectGateway) {
            header.add("redirect-gateway def1 bypass-dhcp")
        }
        if (enforceDnsProtection) {
            header.add("dhcp-option DNS 1.1.1.1")
            header.add("dhcp-option DNS 1.0.0.1")
        } else if (!hasDns) {
            header.add("dhcp-option DNS 9.9.9.9")
        }
        if (!hasDataCiphers) {
            val fallback = cipherValue?.takeIf { it.isNotBlank() } ?: "AES-128-CBC"
            val ciphers = listOf("AES-256-GCM", "AES-128-GCM", "CHACHA20-POLY1305", fallback)
                .distinct()
                .joinToString(":")
            header.add("data-ciphers $ciphers")
            header.add("data-ciphers-fallback $fallback")
        }
        return header.joinToString("\n")
    }

    fun parseVpnGateCsv(csv: String): List<VpnServer> {
        val lines = csv.lineSequence().iterator()
        var headerIndex: Map<String, Int>? = null
        val parsed = ArrayList<VpnServer>()
        val seenEndpoints = HashSet<String>()

        while (lines.hasNext()) {
            val raw = lines.next().trim()
            if (raw.isEmpty() || raw == "*vpn_servers" || raw == "*end") continue
            if (raw.startsWith("#")) {
                val cols = raw.removePrefix("#").split(",")
                if (cols.contains("HostName") && cols.contains("OpenVPN_ConfigData_Base64")) {
                    headerIndex = cols.withIndex().associate { it.value.trim() to it.index }
                }
                continue
            }
            val map = headerIndex ?: continue
            val parts = splitCsvRow(raw)
            val b64Idx = map["OpenVPN_ConfigData_Base64"] ?: continue
            if (parts.size <= b64Idx) continue

            val b64 = parts[b64Idx].trim()
            if (b64.isEmpty()) continue
            val decodedOvpn = b64.decodeBase64()?.utf8() ?: continue
            if (!isValidOvpnConfig(decodedOvpn)) continue

            val remote = extractRemoteAndProto(decodedOvpn) ?: continue
            val hostName = parts.getOrNull(map["HostName"] ?: -1)?.trim().orEmpty()
                .ifBlank { "vpn-${remote.first}" }
            val feedIp = parts.getOrNull(map["IP"] ?: -1)?.trim().orEmpty()
                .ifBlank { remote.first }
            val endpointKey = "${remote.first}:${remote.second}:${remote.third}"
            if (!seenEndpoints.add(endpointKey)) continue

            val score = parts.getOrNull(map["Score"] ?: -1)?.trim()?.toLongOrNull() ?: 0L
            val ping = parts.getOrNull(map["Ping"] ?: -1)?.trim()?.toIntOrNull() ?: 999
            val speedBps = parts.getOrNull(map["Speed"] ?: -1)?.trim()?.toDoubleOrNull() ?: 0.0
            val speedMbps = (speedBps / 1_000_000.0).coerceAtLeast(0.0)
            val countryLong = parts.getOrNull(map["CountryLong"] ?: -1)?.trim().orEmpty()
                .ifBlank { "Unknown" }
            val countryShort = parts.getOrNull(map["CountryShort"] ?: -1)?.trim().orEmpty()
                .uppercase(Locale.US)
                .ifBlank { "UN" }
            val sessions = parts.getOrNull(map["NumVpnSessions"] ?: -1)?.trim()?.toIntOrNull() ?: 0
            val uptimeMs = parts.getOrNull(map["Uptime"] ?: -1)?.trim()?.toLongOrNull() ?: 0L
            val operatorName = parts.getOrNull(map["Operator"] ?: -1)?.trim().orEmpty()
                .ifBlank { "Community Relay" }

            parsed.add(
                VpnServer(
                    id = endpointKey,
                    hostName = hostName,
                    ip = remote.first.ifBlank { feedIp },
                    port = remote.second,
                    protocol = remote.third,
                    countryLong = countryLong,
                    countryShort = countryShort,
                    flagEmoji = countryCodeToFlagEmoji(countryShort),
                    score = score,
                    feedPingMs = ping.coerceIn(1, 9999),
                    speedMbps = speedMbps,
                    numSessions = sessions.coerceAtLeast(0),
                    uptimeLabel = formatUptime(uptimeMs),
                    operatorName = operatorName,
                    rawOvpnConfig = decodedOvpn
                )
            )
        }

        // Balance country diversity while favoring fast/reliable nodes
        val byCountry = parsed.groupBy { it.countryShort }
        val balanced = ArrayList<VpnServer>(64)
        var tier = 0
        while (balanced.size < 64) {
            var addedAny = false
            for ((_, list) in byCountry.entries.sortedByDescending { it.value.firstOrNull()?.score ?: 0L }) {
                val sorted = list.sortedWith(compareByDescending<VpnServer> { it.score }.thenBy { it.feedPingMs })
                if (tier < sorted.size) {
                    balanced.add(sorted[tier])
                    addedAny = true
                    if (balanced.size >= 64) break
                }
            }
            if (!addedAny) break
            tier++
        }
        return balanced
    }

    private fun splitCsvRow(line: String): List<String> {
        val result = ArrayList<String>(16)
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }
}
