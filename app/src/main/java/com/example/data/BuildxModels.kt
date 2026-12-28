package com.example.data

import com.example.util.ApkBinaryPatcher

data class TemplateSummary(
    val id: String,
    val name: String,
    val slug: String,
    val description: String,
    val keywords: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val entryFile: String = "index.html",
    val fileCount: Int = 1,
    val sizeBytes: Long = 0L,
    val updatedAt: String = ""
)

data class TemplateFileEntry(
    val path: String,
    val sizeBytes: Long,
    val isText: Boolean,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TemplateFileEntry) return false
        return path == other.path && sizeBytes == other.sizeBytes && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = path.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

data class TemplateBundle(
    val id: String,
    val name: String,
    val appName: String,
    val packageName: String,
    val permissions: List<String>,
    val files: List<TemplateFileEntry>
) {
    fun toExtraAssetsMap(): Map<String, ByteArray> =
        files.associate { it.path to it.bytes }

    fun indexHtmlText(): String? =
        files.firstOrNull { it.path.equals("index.html", ignoreCase = true) }
            ?.bytes
            ?.toString(Charsets.UTF_8)
}

data class TemplateMatchInfo(
    val matched: Boolean,
    val score: Int = 0,
    val templateId: String = "",
    val templateName: String = "",
    val permissions: List<String> = emptyList(),
    val suggestedAppName: String = "",
    val suggestedPackageName: String = "",
    val keywords: List<String> = emptyList()
)

data class BuiltAppRecord(
    val appName: String,
    val packageName: String,
    val templateId: String = "",
    val templateName: String = "",
    val permissions: List<String> = emptyList(),
    val versionName: String = "1.0.0",
    val themeColorHex: String = "#2563EB",
    val html: String = "",
    val builtAt: String = "",
    val lastBuiltAt: String = "",
    val rebuildCount: Int = 1
)

data class UserAppQuotaStatus(
    val appsBuiltCount: Int,
    val maxAppsPerUser: Int = 1,
    val canBuildNewApp: Boolean,
    val builtApp: BuiltAppRecord? = null,
    val serverEpochMs: Long? = null
)

sealed interface AppClaimResult {
    data class Success(
        val isRebuild: Boolean,
        val status: UserAppQuotaStatus
    ) : AppClaimResult

    data class LimitReached(
        val message: String,
        val existingApp: BuiltAppRecord?
    ) : AppClaimResult

    data class DeviceLocked(
        val message: String,
        val boundEmailMasked: String = ""
    ) : AppClaimResult

    data class Banned(val message: String) : AppClaimResult

    data class Error(val message: String) : AppClaimResult
}

data class ParsedBuildxAppSpec(
    val appName: String,
    val packageName: String,
    val versionName: String = "1.0.0",
    val themeColorHex: String = "#2563EB",
    val matchedTemplateId: String? = null,
    val matchedTemplateName: String? = null,
    val permissions: List<String> = emptyList(),
    val inlineHtml: String? = null
) {
    val isTemplateBacked: Boolean
        get() = !matchedTemplateId.isNullOrBlank()

    val isReadyToBuild: Boolean
        get() = isTemplateBacked || !inlineHtml.isNullOrBlank()

    fun normalizedPackage(): String =
        ApkBinaryPatcher.sanitizePackageName(packageName, appName)
}

data class ChatMessage(
    val id: Long,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val quotaCost: Int? = null,
    val templateMatch: TemplateMatchInfo? = null,
    val appSpec: ParsedBuildxAppSpec? = null
)

enum class LivePhase {
    IDLE,
    CHECKING_TEMPLATES,
    THINKING,
    WRITING
}

data class LiveChatProgress(
    val phase: LivePhase = LivePhase.IDLE,
    val statusText: String = "",
    val templateName: String? = null,
    val thinkingPreview: String = ""
)

data class RemoteChatConfig(
    val dailyLimit: Int,
    val maxPromptChars: Int,
    val maintenanceMode: Boolean = false,
    val announcementText: String = "",
    val enforceOneAccountPerDevice: Boolean = true,
    val latestNotificationId: String = "",
    val templatesCount: Int = 0,
    val maxAppsPerUser: Int = 1,
    val serverEpochMs: Long? = null
)

data class RemoteNotification(
    val id: String,
    val title: String,
    val message: String,
    val type: String,
    val createdAt: String
)

data class RemoteNotificationsPayload(
    val notifications: List<RemoteNotification>,
    val announcementText: String,
    val serverEpochMs: Long? = null
)

sealed interface DeviceBindResult {
    data object Allowed : DeviceBindResult
    data class Locked(val message: String, val boundEmailMasked: String = "") : DeviceBindResult
    data class Banned(val message: String) : DeviceBindResult
    data object Unavailable : DeviceBindResult
}

data class ChatStatusResult(
    val dailyLimit: Int,
    val maxPromptChars: Int,
    val usedToday: Int,
    val remainingToday: Int,
    val dateKey: String,
    val appsBuiltCount: Int = 0,
    val canBuildNewApp: Boolean = true,
    val serverEpochMs: Long? = null
)

enum class AiChatMode(
    val id: String,
    val label: String,
    val placeholder: String,
    val instruction: String
) {
    CODER(
        id = "coder",
        label = "App Builder",
        placeholder = "Describe the app to build (e.g. Create a calculator app)...",
        instruction = "BUILDX APP BUILDER MODE: Help the user create an Android app. Check if a template applies or write ONE complete single-file responsive HTML/CSS/JS app inside a ```html block, plus a ```buildx_app JSON block with {\"appName\", \"packageName\", \"versionName\", \"themeColor\", \"permissions\": [\"android.permission....\"], \"matchedTemplateId\"}. Zero '// ... rest' placeholders or todos."
    ),
    GENERAL(
        id = "general",
        label = "Chat",
        placeholder = "Ask Buildx AI about apps, permissions, or ideas...",
        instruction = "Answer directly, accurately, and concisely using clean Markdown. Complete every sentence and code block cleanly."
    )
}

enum class AiResponseDepth(
    val id: String,
    val label: String,
    val hint: String
) {
    LOW(
        id = "low",
        label = "Fast",
        hint = "Compact & quick"
    ),
    MEDIUM(
        id = "medium",
        label = "Pro",
        hint = "Full polish & features"
    )
}

sealed interface ChatResult {
    data class Success(
        val reply: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null,
        val tokensCharged: Int? = null,
        val wasTruncated: Boolean = false,
        val templateMatch: TemplateMatchInfo? = null
    ) : ChatResult

    data class Error(
        val message: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimitReached: Boolean = false,
        val deviceLocked: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null
    ) : ChatResult
}

data class PreviewWorkspaceState(
    val selectedTab: Int = 0, // 0 = AI Chat, 1 = Live Preview
    val activeSpec: ParsedBuildxAppSpec? = null,
    val htmlCode: String? = null,
    val extraAssets: Map<String, ByteArray> = emptyMap(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreviewWorkspaceState) return false
        if (selectedTab != other.selectedTab) return false
        if (activeSpec != other.activeSpec) return false
        if (htmlCode != other.htmlCode) return false
        if (isLoading != other.isLoading) return false
        if (errorMessage != other.errorMessage) return false
        if (extraAssets.size != other.extraAssets.size) return false
        return extraAssets.all { (k, v) -> other.extraAssets[k]?.contentEquals(v) == true }
    }

    override fun hashCode(): Int {
        var result = selectedTab
        result = 31 * result + (activeSpec?.hashCode() ?: 0)
        result = 31 * result + (htmlCode?.hashCode() ?: 0)
        result = 31 * result + isLoading.hashCode()
        result = 31 * result + (errorMessage?.hashCode() ?: 0)
        result = 31 * result + extraAssets.size
        return result
    }
}

