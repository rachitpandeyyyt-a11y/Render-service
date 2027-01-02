package com.example.assistant

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import java.net.URLEncoder
import java.util.Locale

sealed class AssistantActionResult {
    data object NotAnAction : AssistantActionResult()
    data class Handled(
        val reply: String,
        val needsAccessibilitySetup: Boolean = false
    ) : AssistantActionResult()
}

/**
 * Parses Hindi, Hinglish, and English voice/text commands for hands-free Android control
 * plus inline [[TAG:value]] directives emitted by Anaya.
 */
object PhoneAssistantController {

    private val actionTagRegex = Regex("""\[\[\s*([A-Z_]+)\s*(?::\s*([^\]]*))?\s*]]""")

    fun stripActionTags(text: String): String {
        return text.replace(actionTagRegex, "").trim()
    }

    /**
     * Checks if the user's raw prompt is a direct device/screen command so it executes immediately
     * with a warm Anaya reply — zero waiting for the server.
     */
    fun tryExecuteDirectCommand(context: Context, rawPrompt: String): AssistantActionResult {
        val cleaned = rawPrompt.trim()
        if (cleaned.isEmpty()) return AssistantActionResult.NotAnAction
        val lower = cleaned.lowercase(Locale.ROOT)

        // Avoid intercepting long conversational or coding requests
        if (cleaned.length > 90 && !lower.startsWith("open ") && !lower.startsWith("kholo")) {
            return AssistantActionResult.NotAnAction
        }

        // --- Screen control via optional AccessibilityService ---
        if (matchesAny(lower, "screenshot", "screen shot", "ss lo", "capture screen")) {
            return runAccessibilityAction(context, "screenshot") { it.performScreenshot() }
        }
        if (matchesAny(lower, "lock screen", "screen lock", "phone lock", "lock phone", "screen band")) {
            return runAccessibilityAction(context, "lock") { it.performLockScreen() }
        }
        if (matchesAny(lower, "scroll down", "niche scroll", "neeche scroll", "page down", "niche karo", "neeche karo")) {
            return runAccessibilityAction(context, "scroll_down") { it.performScroll(down = true) }
        }
        if (matchesAny(lower, "scroll up", "upar scroll", "page up", "upar karo", "oopar karo")) {
            return runAccessibilityAction(context, "scroll_up") { it.performScroll(down = false) }
        }
        if (matchesAny(lower, "notification", "notifications", "panel kholo", "shade kholo")) {
            return runAccessibilityAction(context, "notifications") { it.performNotifications() }
        }
        if (matchesAny(lower, "quick settings", "control center", "control centre")) {
            return runAccessibilityAction(context, "quick_settings") { it.performQuickSettings() }
        }
        if (matchesAny(lower, "recent apps", "recents", "background apps")) {
            return runAccessibilityAction(context, "recents") { it.performRecents() }
        }
        if (lower in setOf("go home", "home", "home screen", "home jao", "ghar jao")) {
            return runAccessibilityAction(context, "home") { it.performHome() }
        }
        if (lower in setOf("go back", "back", "back jao", "peeche jao", "piche jao")) {
            return runAccessibilityAction(context, "back") { it.performBack() }
        }

        if (matchesAny(lower, "swipe left", "left swipe", "baaye swipe", "bayein swipe")) {
            return runAccessibilityAction(context, "swipe_left") { it.performSwipe(left = true) }
        }
        if (matchesAny(lower, "swipe right", "right swipe", "daaye swipe", "dayein swipe")) {
            return runAccessibilityAction(context, "swipe_right") { it.performSwipe(left = false) }
        }

        val typeMatch = Regex("""^(?:type|write|likho)\s+(.+)$""", RegexOption.IGNORE_CASE).find(cleaned)
        if (typeMatch != null) {
            val textToType = typeMatch.groupValues[1].trim()
            if (textToType.isNotEmpty()) {
                return runAccessibilityAction(context, "type:$textToType") {
                    it.typeText(textToType, submitSearch = false, autoOpenSearchIcon = false)
                }
            }
        }

        val inScreenSearchMatch = Regex(
            """^(?:yahan|screen\s+(?:pe|par|me|mein)|in\s*app|current\s*app\s+(?:me|mein))\s+(.+?)(?:\s+search(?:\s+karo|\s+krdo|\s+kardo)?)?$""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)
        if (inScreenSearchMatch != null) {
            val q = cleanSearchQuery(inScreenSearchMatch.groupValues[1])
            if (q.isNotEmpty()) {
                return runAccessibilityAction(context, "type:$q") {
                    it.typeText(q, submitSearch = true, autoOpenSearchIcon = true)
                }
            }
        }

        val tapMatch = Regex("""^(?:tap|click|press|dabao)\s+(?:on\s+)?(.+)$""").find(lower)
            ?: Regex("""^(.+?)\s+(?:pe|par)\s+(?:tap|click|dabao)\s*(?:karo|krdo|kardo)?$""").find(lower)
        if (tapMatch != null) {
            val target = tapMatch.groupValues[1].trim()
            if (target.isNotEmpty() && target.length <= 40) {
                return runAccessibilityAction(context, "tap:$target") { it.tapByText(target) }
            }
        }

        // --- Flashlight / Torch ---
        if (matchesAny(lower, "torch on", "flashlight on", "flash on", "light on", "torch jala", "torch chalu", "light jala", "turn on flashlight", "turn on torch")) {
            return toggleFlashlight(context, true)
        }
        if (matchesAny(lower, "torch off", "flashlight off", "flash off", "light off", "torch band", "light band", "turn off flashlight", "turn off torch")) {
            return toggleFlashlight(context, false)
        }

        // --- Volume ---
        if (matchesAny(lower, "volume up", "awaz badhao", "awaaz badhao", "sound badhao", "increase volume", "loud karo")) {
            return adjustVolume(context, AudioManager.ADJUST_RAISE, "Volume badha diya hai.")
        }
        if (matchesAny(lower, "volume down", "awaz kam", "awaaz kam", "sound kam", "decrease volume", "dheema karo")) {
            return adjustVolume(context, AudioManager.ADJUST_LOWER, "Volume kam kar diya hai!")
        }
        if (lower in setOf("mute", "mute phone", "silent karo", "mute karo", "volume mute")) {
            return adjustVolume(context, AudioManager.ADJUST_MUTE, "Phone mute kar diya hai!")
        }
        if (lower in setOf("unmute", "unmute phone", "unmute karo")) {
            return adjustVolume(context, AudioManager.ADJUST_UNMUTE, "Volume wapas ON kar diya hai!")
        }

        // --- Media playback ---
        if (matchesAny(lower, "pause music", "pause song", "gaana roko", "gana roko", "music pause")) {
            return sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE, "Music pause kar diya hai!")
        }
        if (matchesAny(lower, "play music", "resume music", "gaana chalao", "gana chalao", "music play")) {
            return sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY, "Music play kar diya hai!")
        }
        if (matchesAny(lower, "next song", "next track", "agla gaana", "agla gana")) {
            return sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT, "Next song laga diya hai!")
        }
        if (matchesAny(lower, "previous song", "prev song", "pichla gaana", "pichla gana")) {
            return sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous song laga diya hai!")
        }

        // --- Timer ---
        val timerMatch = Regex("""(\d+)\s*(?:min|minute|minutes|m)\s*(?:ka\s*)?timer""").find(lower)
            ?: Regex("""timer\s*(?:for|of|lagao)?\s*(\d+)\s*(?:min|minute|minutes|m)""").find(lower)
        if (timerMatch != null) {
            val mins = timerMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 1440) ?: 5
            return setTimer(context, mins * 60, "$mins minute ka timer set kar diya hai!")
        }
        val secTimerMatch = Regex("""(\d+)\s*(?:sec|second|seconds|s)\s*(?:ka\s*)?timer""").find(lower)
        if (secTimerMatch != null) {
            val secs = secTimerMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 3600) ?: 30
            return setTimer(context, secs, "$secs second ka timer set kar diya hai!")
        }

        // --- Alarm ---
        val alarmMatch = Regex("""(?:alarm|subah)\s*(?:for|at|lagao|set)?\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""").find(lower)
        if (alarmMatch != null && lower.contains("alarm")) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val min = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = alarmMatch.groupValues[3]
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            if (hour in 0..23 && min in 0..59) {
                return setAlarm(context, hour, min)
            }
        }

        // --- Dialer (ACTION_DIAL — safe & Play-policy compliant) ---
        val callMatch = Regex("""^(?:call|dial|phone karo)\s+([+\d\s-]{5,})$""").find(lower)
        if (callMatch != null) {
            val num = callMatch.groupValues[1].replace(Regex("""[^\d+]"""), "")
            if (num.length >= 5) {
                return openDialer(context, num)
            }
        }

        // --- System Settings shortcuts ---
        if (matchesAny(lower, "wifi settings", "wifi kholo", "wi-fi settings", "open wifi")) {
            return openSettings(context, Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings khol di hain!")
        }
        if (matchesAny(lower, "bluetooth settings", "bluetooth kholo", "open bluetooth")) {
            return openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings khol di hain!")
        }
        if (matchesAny(lower, "hotspot settings", "hotspot kholo", "open hotspot")) {
            return openSettings(context, Settings.ACTION_WIRELESS_SETTINGS, "Network & hotspot settings khol di hain!")
        }
        if (matchesAny(lower, "open settings", "settings kholo", "phone settings")) {
            return openSettings(context, Settings.ACTION_SETTINGS, "Settings khol di hain!")
        }
        if (matchesAny(lower, "display settings", "brightness settings", "brightness kholo")) {
            return openSettings(context, Settings.ACTION_DISPLAY_SETTINGS, "Display & brightness settings khol di hain!")
        }
        if (matchesAny(lower, "accessibility settings", "screen control settings")) {
            return openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS, "Accessibility settings khol di hain — 'Anaya Screen Assistant' enable kar do!")
        }

        // --- App + Search / Play (YouTube, Google, Play Store, Maps, Spotify, or any app) ---
        parseOpenAndSearchCommand(cleaned)?.let { (appTarget, query, wantsPlay) ->
            return executeAppSearch(context, appTarget, query, wantsPlay)
        }

        // --- YouTube / Google search ---
        val ytMatch = Regex(
            """^(?:youtube|yt)\s*(?:pe|par|me|mein)?\s*(?:search|play|chalao|lagao|dikhao|dhundo)\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)
            ?: Regex(
                """^(?:play|search)\s+(?:on\s+)?(?:youtube|yt)(?:\s+for)?\s+(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)
            ?: Regex(
                """^(?:search|play|chalao|lagao)\s+(.+?)\s+(?:on|in|pe|par)\s+(?:youtube|yt)$""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)
        if (ytMatch != null) {
            val q = cleanSearchQuery(ytMatch.groupValues[1])
            val wantsPlay = Regex("""\b(play|chalao|lagao|baja|sunao)\b""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)
            if (q.isNotEmpty()) return searchYouTube(context, q, autoPlay = wantsPlay)
        }

        val googleMatch = Regex(
            """^(?:google|chrome)\s*(?:pe|par|me|mein)?\s*(?:search|karo|dhundo)\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)
            ?: Regex(
                """^search\s+(?:google\s+)?(?:for\s+)?(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)
            ?: Regex(
                """^(.+?)\s+google\s+(?:pe|par|me|mein)?\s*search\s*(?:karo|krdo|kardo)?$""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)
        if (googleMatch != null) {
            val q = cleanSearchQuery(googleMatch.groupValues[1])
            if (q.isNotEmpty()) return searchGoogle(context, q)
        }

        // --- Open App ---
        val openMatch = Regex("""^(?:open|launch|start|kholo)\s+(.+)$""").find(lower)
            ?: Regex("""^(.+?)\s+(?:kholo|khol\s*do|open\s*karo|open\s*krdo|open\s*kardo|chalu\s*karo)$""").find(lower)
        if (openMatch != null) {
            val appName = openMatch.groupValues[1]
                .replace(Regex("""\b(app|please|plz|bhai|jaan|baby|abhi)\b"""), "")
                .trim()
            if (appName.isNotEmpty() && appName.length <= 32) {
                val res = openAppByName(context, appName)
                if (res is AssistantActionResult.Handled) return res
            }
        }

        return AssistantActionResult.NotAnAction
    }

    /**
     * Executes any hidden [[TAG:value]] directive embedded in an LLM reply and returns
     * the clean text plus whether Accessibility setup needs to be prompted.
     */
    fun executeInlineTags(context: Context, rawReply: String): Pair<String, Boolean> {
        var needsAccessibility = false
        val matches = actionTagRegex.findAll(rawReply).toList()
        for (m in matches) {
            val tag = m.groupValues[1].uppercase(Locale.ROOT)
            val value = m.groupValues[2].trim()
            val result = when (tag) {
                "OPEN_APP" -> if (value.isNotEmpty()) openAppByName(context, value) else AssistantActionResult.NotAnAction
                "SEARCH_YOUTUBE" -> if (value.isNotEmpty()) searchYouTube(context, value, autoPlay = false) else AssistantActionResult.NotAnAction
                "PLAY_YOUTUBE" -> if (value.isNotEmpty()) searchYouTube(context, value, autoPlay = true) else AssistantActionResult.NotAnAction
                "SEARCH_GOOGLE" -> if (value.isNotEmpty()) searchGoogle(context, value) else AssistantActionResult.NotAnAction
                "SEARCH_APP" -> {
                    val sep = value.indexOf('|')
                    if (sep > 0) {
                        val app = value.substring(0, sep).trim()
                        val q = value.substring(sep + 1).trim()
                        if (app.isNotEmpty() && q.isNotEmpty()) executeAppSearch(context, app, q, wantsPlay = false) else AssistantActionResult.NotAnAction
                    } else {
                        AssistantActionResult.NotAnAction
                    }
                }
                "TYPE" -> if (value.isNotEmpty()) {
                    runAccessibilityAction(context, "type:$value") {
                        it.typeText(value, submitSearch = true, autoOpenSearchIcon = true)
                    }
                } else AssistantActionResult.NotAnAction
                "TAP" -> if (value.isNotEmpty()) {
                    runAccessibilityAction(context, "tap:$value") { it.tapByText(value) }
                } else AssistantActionResult.NotAnAction
                "SWIPE" -> runAccessibilityAction(context, "swipe") {
                    it.performSwipe(!value.equals("right", ignoreCase = true))
                }
                "TORCH" -> toggleFlashlight(context, value.equals("on", ignoreCase = true))
                "ACTION" -> {
                    val low = value.lowercase(Locale.ROOT)
                    when {
                        low == "home" -> runAccessibilityAction(context, "home") { it.performHome() }
                        low == "back" -> runAccessibilityAction(context, "back") { it.performBack() }
                        low == "recents" -> runAccessibilityAction(context, "recents") { it.performRecents() }
                        low == "notifications" -> runAccessibilityAction(context, "notifications") { it.performNotifications() }
                        low == "quick_settings" -> runAccessibilityAction(context, "quick_settings") { it.performQuickSettings() }
                        low == "screenshot" -> runAccessibilityAction(context, "screenshot") { it.performScreenshot() }
                        low == "lock" -> runAccessibilityAction(context, "lock") { it.performLockScreen() }
                        low == "scroll_down" -> runAccessibilityAction(context, "scroll_down") { it.performScroll(true) }
                        low == "scroll_up" -> runAccessibilityAction(context, "scroll_up") { it.performScroll(false) }
                        low == "swipe_left" -> runAccessibilityAction(context, "swipe_left") { it.performSwipe(true) }
                        low == "swipe_right" -> runAccessibilityAction(context, "swipe_right") { it.performSwipe(false) }
                        low == "flashlight_on" -> toggleFlashlight(context, true)
                        low == "flashlight_off" -> toggleFlashlight(context, false)
                        low == "volume_up" -> adjustVolume(context, AudioManager.ADJUST_RAISE, "Volume badha diya hai.")
                        low == "volume_down" -> adjustVolume(context, AudioManager.ADJUST_LOWER, "Volume kam kar diya hai.")
                        low.startsWith("open_app:") -> {
                            val app = value.substringAfter(':').trim()
                            if (app.isNotEmpty()) openAppByName(context, app) else AssistantActionResult.NotAnAction
                        }
                        low.startsWith("tap:") -> {
                            val target = value.substringAfter(':').trim()
                            if (target.isNotEmpty()) runAccessibilityAction(context, "tap:$target") { it.tapByText(target) } else AssistantActionResult.NotAnAction
                        }
                        else -> AssistantActionResult.NotAnAction
                    }
                }
                else -> AssistantActionResult.NotAnAction
            }
            if (result is AssistantActionResult.Handled && result.needsAccessibilitySetup) {
                needsAccessibility = true
            }
        }
        return stripActionTags(rawReply) to needsAccessibility
    }

    private data class ParsedAppSearch(
        val appTarget: String,
        val query: String,
        val wantsPlay: Boolean
    )

    private fun parseOpenAndSearchCommand(raw: String): ParsedAppSearch? {
        val wantsPlay = Regex("""\b(play|chalao|lagao|baja|sunao)\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)
        val patterns = listOf(
            // "youtube kholo aur arijit singh search karo" / "open youtube and search funny cats"
            Regex(
                """^(?:open|launch|start|kholo)?\s*(youtube|yt|google|chrome|play\s*store|maps|google\s*maps|spotify|instagram|insta|whatsapp|telegram|amazon|flipkart|settings)\s*(?:app\s+)?(?:open(?:\s*karo|\s*krdo|\s*kardo)?|kholo|khol\s*ke|kholke|launch)?\s*(?:aur|and|phir|fir|usme|me|mein|pe|par)?\s+(.+?)\s+(?:search|dhundo|find|likho|type|play|chalao|lagao|dikhao|baja|sunao)(?:\s+(?:karo|krdo|kardo|karde|do|dena))?$""",
                RegexOption.IGNORE_CASE
            ),
            // "youtube pe/par/me arijit singh search karo" / "instagram par virat kohli search"
            Regex(
                """^(youtube|yt|google|chrome|play\s*store|maps|google\s*maps|spotify|instagram|insta|whatsapp|telegram|amazon|flipkart)\s+(?:pe|par|me|mein)\s+(.+?)(?:\s+(?:search|dhundo|find|likho|play|chalao|lagao|dikhao|baja|sunao)(?:\s+(?:karo|krdo|kardo|karde|do|dena))?)?$""",
                RegexOption.IGNORE_CASE
            ),
            // "search arijit singh on youtube" / "search bgmi in play store"
            Regex(
                """^(?:search|find|play|open|dhundo|chalao)\s+(.+?)\s+(?:on|in|pe|par)\s+(youtube|yt|google|chrome|play\s*store|maps|google\s*maps|spotify|instagram|insta|whatsapp|telegram|amazon|flipkart)$""",
                RegexOption.IGNORE_CASE
            )
        )

        patterns.forEachIndexed { idx, rx ->
            val m = rx.find(raw) ?: return@forEachIndexed
            val (rawApp, rawQuery) = if (idx == 2) {
                m.groupValues[2] to m.groupValues[1]
            } else {
                m.groupValues[1] to m.groupValues[2]
            }
            val q = cleanSearchQuery(rawQuery)
            if (q.isNotEmpty()) {
                return ParsedAppSearch(rawApp.trim(), q, wantsPlay)
            }
        }
        return null
    }

    private fun cleanSearchQuery(raw: String): String {
        return raw
            .replace(Regex("""^(?:for|to|about|jo|ki)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:search|karo|krdo|kardo|karde|please|plz|bhai|abhi|zara)\b\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .trim('"', '\'', '.', '!')
    }

    private fun executeAppSearch(
        context: Context,
        appTarget: String,
        query: String,
        wantsPlay: Boolean
    ): AssistantActionResult.Handled {
        val needle = appTarget.trim().lowercase(Locale.ROOT)
        return when {
            needle == "youtube" || needle == "yt" -> searchYouTube(context, query, autoPlay = wantsPlay)
            needle == "google" || needle == "chrome" -> searchGoogle(context, query)
            needle.contains("play store") || needle == "playstore" -> searchPlayStore(context, query)
            needle.contains("maps") -> searchMaps(context, query)
            needle == "spotify" -> searchSpotify(context, query)
            else -> {
                val opened = openAppByName(context, appTarget)
                if (opened !is AssistantActionResult.Handled) {
                    return AssistantActionResult.Handled("$appTarget app is device par nahi mili.")
                }
                val svc = HubAccessibilityService.instance
                if (svc != null) {
                    svc.openAppAndSearch(query)
                    AssistantActionResult.Handled("$appTarget khol kar '$query' search kar rahi hoon!")
                } else {
                    AssistantActionResult.Handled(
                        reply = "$appTarget khol diya hai. Kisi bhi app ke andar auto-type aur search karne ke liye **Anaya AI Screen Assistant** ko Accessibility Settings me ON kar dein.",
                        needsAccessibilitySetup = true
                    )
                }
            }
        }
    }

    private fun matchesAny(lower: String, vararg phrases: String): Boolean {
        return phrases.any { lower.contains(it) }
    }

    private fun runAccessibilityAction(
        context: Context,
        label: String,
        block: (HubAccessibilityService) -> Boolean
    ): AssistantActionResult.Handled {
        val svc = HubAccessibilityService.instance
        if (svc == null) {
            return AssistantActionResult.Handled(
                reply = "Screen control use karne ke liye **Anaya AI Screen Assistant** ko Accessibility Settings me ON kar dein. Upar **Screen** pill ya dialog se 1 tap me khul jayega.",
                needsAccessibilitySetup = true
            )
        }
        val ok = runCatching { block(svc) }.getOrDefault(false)
        if (!ok) {
            if (label == "screenshot" || label == "lock") {
                return AssistantActionResult.Handled("Ye action Android 9+ me hi supported hai!")
            }
            if (label.startsWith("tap:")) {
                val target = label.removePrefix("tap:")
                return AssistantActionResult.Handled("Screen par '$target' button nahi mila — thoda scroll karke try karo!")
            }
            return AssistantActionResult.Handled("Action abhi execute nahi ho paya — screen unlocked hai na? Dobara bolo!")
        }
        val msg = when {
            label == "home" -> "Home screen par le aayi hoon!"
            label == "back" -> "Back kar diya hai!"
            label == "recents" -> "Recent apps khol diye hain!"
            label == "notifications" -> "Notification panel khol diya hai!"
            label == "quick_settings" -> "Quick Settings khol diya hai!"
            label == "screenshot" -> "Screenshot le liya hai!"
            label == "lock" -> "Phone lock kar diya hai."
            label == "scroll_down" -> "Neeche scroll kar diya hai."
            label == "scroll_up" -> "Upar scroll kar diya hai."
            label == "swipe_left" -> "Left swipe kar diya hai."
            label == "swipe_right" -> "Right swipe kar diya hai."
            label.startsWith("type:") -> "'${label.removePrefix("type:")}' type aur search kar diya hai."
            label.startsWith("tap:") -> "'${label.removePrefix("tap:")}' par tap kar diya hai."
            else -> "Done!"
        }
        return AssistantActionResult.Handled(msg)
    }

    private fun toggleFlashlight(context: Context, enable: Boolean): AssistantActionResult.Handled {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return AssistantActionResult.Handled("Is phone me flashlight available nahi mili.")
            cm.setTorchMode(cameraId, enable)
            AssistantActionResult.Handled(if (enable) "Torch ON kar diya hai." else "Torch OFF kar diya hai.")
        }.getOrElse {
            AssistantActionResult.Handled("Torch toggle nahi ho paya — camera dusri app me use ho raha hoga.")
        }
    }

    private fun adjustVolume(context: Context, direction: Int, okMsg: String): AssistantActionResult.Handled {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            AssistantActionResult.Handled(okMsg)
        }.getOrElse {
            AssistantActionResult.Handled("Volume adjust nahi ho paya.")
        }
    }

    private fun sendMediaKey(context: Context, keyCode: Int, okMsg: String): AssistantActionResult.Handled {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            AssistantActionResult.Handled(okMsg)
        }.getOrElse {
            AssistantActionResult.Handled("Media player se connect nahi ho paya.")
        }
    }

    private fun setTimer(context: Context, seconds: Int, okMsg: String): AssistantActionResult.Handled {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AssistantActionResult.Handled(okMsg)
        }.getOrElse {
            AssistantActionResult.Handled("Timer app nahi mili is device par.")
        }
    }

    private fun setAlarm(context: Context, hour: Int, minute: Int): AssistantActionResult.Handled {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Anaya Alarm")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val label = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
            AssistantActionResult.Handled("$label ka alarm set kar diya hai.")
        }.getOrElse {
            AssistantActionResult.Handled("Clock app open nahi ho payi.")
        }
    }

    private fun openDialer(context: Context, number: String): AssistantActionResult.Handled {
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AssistantActionResult.Handled("Dialer me $number daal diya hai — call button tap kar do!")
        }.getOrElse {
            AssistantActionResult.Handled("Dialer open nahi ho paya.")
        }
    }

    private fun openSettings(context: Context, action: String, okMsg: String): AssistantActionResult.Handled {
        return runCatching {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            AssistantActionResult.Handled(okMsg)
        }.getOrElse {
            AssistantActionResult.Handled("Settings page open nahi ho paya.")
        }
    }

    private fun searchYouTube(
        context: Context,
        query: String,
        autoPlay: Boolean = false
    ): AssistantActionResult.Handled {
        val enc = URLEncoder.encode(query, "UTF-8")
        val ytAppSearch = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ytAppView = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$enc")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val browserFallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$enc")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val launched = runCatching { context.startActivity(ytAppView); true }
            .recoverCatching { context.startActivity(ytAppSearch); true }
            .recoverCatching { context.startActivity(browserFallback); true }
            .getOrDefault(false)

        if (!launched) {
            return AssistantActionResult.Handled("YouTube open nahi ho paya.")
        }

        val svc = HubAccessibilityService.instance
        if (autoPlay && svc != null) {
            svc.tapFirstYouTubeVideoDelayed(query)
            return AssistantActionResult.Handled("YouTube par '$query' search karke play kar rahi hoon!")
        }
        return AssistantActionResult.Handled("YouTube par '$query' search kar diya hai!")
    }

    private fun searchPlayStore(context: Context, query: String): AssistantActionResult.Handled {
        val enc = URLEncoder.encode(query, "UTF-8")
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$enc&c=apps")).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$enc&c=apps")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { context.startActivity(market); true }
            .recoverCatching { context.startActivity(web); true }
            .getOrDefault(false)
        return AssistantActionResult.Handled(
            if (ok) "Play Store par '$query' search kar diya hai!" else "Play Store open nahi ho paya."
        )
    }

    private fun searchMaps(context: Context, query: String): AssistantActionResult.Handled {
        val enc = URLEncoder.encode(query, "UTF-8")
        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$enc")).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$enc")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { context.startActivity(mapsIntent); true }
            .recoverCatching { context.startActivity(web); true }
            .getOrDefault(false)
        return AssistantActionResult.Handled(
            if (ok) "Maps par '$query' search kar diya hai!" else "Google Maps open nahi ho paya."
        )
    }

    private fun searchSpotify(context: Context, query: String): AssistantActionResult.Handled {
        val mediaSearch = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage("com.spotify.music")
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val uriSearch = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(query)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { context.startActivity(mediaSearch); true }
            .recoverCatching { context.startActivity(uriSearch); true }
            .getOrDefault(false)
        return if (ok) {
            AssistantActionResult.Handled("Spotify par '$query' search kar diya hai!")
        } else {
            searchYouTube(context, query, autoPlay = true)
        }
    }

    private fun searchGoogle(context: Context, query: String): AssistantActionResult.Handled {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$enc")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AssistantActionResult.Handled("Google par '$query' search kar diya hai!")
        }.getOrElse {
            AssistantActionResult.Handled("Browser open nahi ho paya.")
        }
    }

    private fun openAppByName(context: Context, rawName: String): AssistantActionResult {
        val needle = rawName.trim().lowercase(Locale.ROOT)
        val pm = context.packageManager

        val knownPkg = when {
            needle.contains("youtube") || needle == "yt" -> "com.google.android.youtube"
            needle.contains("whatsapp") || needle == "wa" -> "com.whatsapp"
            needle.contains("instagram") || needle == "insta" || needle == "ig" -> "com.instagram.android"
            needle.contains("chrome") -> "com.android.chrome"
            needle.contains("telegram") || needle == "tg" -> "org.telegram.messenger"
            needle.contains("spotify") -> "com.spotify.music"
            needle.contains("maps") || needle.contains("google map") -> "com.google.android.apps.maps"
            needle.contains("gmail") || needle.contains("mail") -> "com.google.android.gm"
            needle.contains("camera") -> "com.android.camera"
            needle.contains("calculator") || needle == "calc" -> "com.google.android.calculator"
            needle.contains("play store") -> "com.android.vending"
            needle.contains("facebook") || needle == "fb" -> "com.facebook.katana"
            needle.contains("snapchat") || needle == "snap" -> "com.snapchat.android"
            needle.contains("twitter") || needle == "x" -> "com.twitter.android"
            else -> null
        }

        if (knownPkg != null) {
            val direct = pm.getLaunchIntentForPackage(knownPkg)
            if (direct != null) {
                direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return runCatching {
                    context.startActivity(direct)
                    AssistantActionResult.Handled("${rawName.replaceFirstChar { it.uppercase() }} khol diya hai.")
                }.getOrDefault(AssistantActionResult.NotAnAction)
            }
        }

        // Dynamic lookup across launcher apps (covered by <queries> MAIN/LAUNCHER)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())
        val match = apps.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().trim().lowercase(Locale.ROOT)
            label == needle || label.contains(needle) || needle.contains(label)
        } ?: return AssistantActionResult.NotAnAction

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return AssistantActionResult.NotAnAction
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val displayLabel = match.loadLabel(pm).toString().ifBlank { rawName }
        return runCatching {
            context.startActivity(launch)
            AssistantActionResult.Handled("$displayLabel khol diya hai.")
        }.getOrDefault(AssistantActionResult.NotAnAction)
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openAssistantSettings(context: Context) {
        runCatching {
            val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                Settings.ACTION_VOICE_INPUT_SETTINGS
            } else {
                Settings.ACTION_SETTINGS
            }
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        }
    }
}
