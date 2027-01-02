package com.example.data

import java.util.UUID

/** The three official Ai Api Hub models. */
enum class HubModel(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val placeholder: String
) {
    CHAT(
        id = "ai-api-hub",
        label = "Anaya AI",
        shortLabel = "Anaya AI",
        description = "Smart Google Assistant-style chat & hands-free phone control",
        placeholder = "Ask Anaya AI or say a phone command..."
    ),
    IMAGE(
        id = "ai-api-hub-image",
        label = "Image Studio",
        shortLabel = "Image",
        description = "Watermark-free AI images in any aspect ratio",
        placeholder = "Describe a watermark-free image..."
    ),
    VOICE(
        id = "ai-api-hub-voice",
        label = "ai-api-hub-voice",
        shortLabel = "Voice",
        description = "Natural Hindi & English neural text-to-speech",
        placeholder = "Type text to convert to speech..."
    )
}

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
    val quotaCost: Int? = null,
    val modelId: String = HubModel.CHAT.id,
    val imageLocalPath: String? = null,
    val imageMime: String? = null,
    val imageAspectRatio: String? = null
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
    val serverEpochMs: Long? = null,
    val offerActive: Boolean = false,
    val offerLabel: String = "Free Unlimited until Feb 27",
    val offerEndsAt: String = "2027-02-27T23:59:59.000Z",
    val telegramGroupUrl: String = "https://t.me/+nD1tEjd_cio1NTI1",
    val telegramChannelUrl: String = "https://t.me/AIAPIHUB_Official",
    val telegramGroupBonus: Int = 150,
    val telegramChannelBonus: Int = 150,
    val inviteBonusTokens: Int = 500
)

data class RewardsSummary(
    val offerActive: Boolean = false,
    val offerLabel: String = "Free Unlimited until Feb 27",
    val offerEndsAt: String = "2027-02-27T23:59:59.000Z",
    val dailyLimit: Int = 500,
    val usedToday: Int = 0,
    val tokenBalance: Int = 0,
    val remainingToday: Int = 500,
    val inviteCode: String = "",
    val referredByCode: String = "",
    val referralCount: Int = 0,
    val inviteBonusTokens: Int = 500,
    val telegramGroupUrl: String = "https://t.me/+nD1tEjd_cio1NTI1",
    val telegramChannelUrl: String = "https://t.me/AIAPIHUB_Official",
    val telegramGroupBonus: Int = 150,
    val telegramChannelBonus: Int = 150,
    val claimedTelegramGroup: Boolean = false,
    val claimedTelegramChannel: Boolean = false,
    val redeemedCount: Int = 0
)

data class ImageGenResult(
    val localFilePath: String,
    val mime: String,
    val aspectRatio: String,
    val width: Int,
    val height: Int,
    val warningMessage: String = ""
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
    val serverEpochMs: Long? = null,
    val unlimited: Boolean = false,
    val tokenBalance: Int = 0,
    val offerActive: Boolean = false,
    val offerLabel: String = "",
    val offerEndsAt: String = ""
)

enum class AiChatMode(
    val id: String,
    val label: String,
    val placeholder: String,
    val instruction: String
) {
    GENERAL(
        id = "general",
        label = "Anaya AI",
        placeholder = "Ask Anaya AI anything...",
        instruction = "Respond naturally like a sharp, polite, respectful assistant using clean Markdown. Keep answers clear, direct, and complete."
    ),
    CODER(
        id = "coder",
        label = "Coder",
        placeholder = "Ask Anaya AI to write or debug code...",
        instruction = "Provide complete, clean, runnable code in properly fenced ```language blocks with brief clear explanations."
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
