package com.example.data

import java.util.UUID

data class ChatConversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New chat",
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class ChatMessage(
    val id: Long,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val quotaCost: Int? = null
)

enum class LivePhase {
    IDLE,
    THINKING,
    WRITING
}

data class LiveChatProgress(
    val phase: LivePhase = LivePhase.IDLE,
    val statusText: String = "",
    val thinkingPreview: String = ""
)

data class RemoteChatConfig(
    val dailyLimit: Int,
    val maxPromptChars: Int,
    val maintenanceMode: Boolean = false,
    val announcementText: String = "",
    val enforceOneAccountPerDevice: Boolean = true,
    val latestNotificationId: String = "",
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
    val serverEpochMs: Long? = null
)

enum class AiChatMode(
    val id: String,
    val label: String,
    val placeholder: String,
    val instruction: String
) {
    GENERAL(
        id = "general",
        label = "Normal",
        placeholder = "Message Nova AI...",
        instruction = "Respond naturally like a sharp, friendly ChatGPT-style assistant using clean Markdown. Keep answers clear, direct, and complete."
    ),
    CODER(
        id = "coder",
        label = "Coder",
        placeholder = "Ask Nova to write, explain, or debug code...",
        instruction = "CODER MODE: Provide complete, clean, runnable code in properly fenced ```language blocks with brief clear explanations. Never use '// ... rest' placeholders."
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
        hint = "Quick & concise"
    ),
    MEDIUM(
        id = "medium",
        label = "Deep",
        hint = "Detailed & thorough"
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
        val wasTruncated: Boolean = false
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
