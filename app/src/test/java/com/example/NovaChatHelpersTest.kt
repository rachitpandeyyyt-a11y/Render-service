package com.example

import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiResponseDepth
import com.example.data.ChatConversation
import com.example.data.ChatHistoryRepository
import com.example.data.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NovaChatHelpersTest {

    @Test
    fun stripBuildxAppBlocks_removesMetadataBlockCleanly() {
        val raw = """
            Here is your answer.
            ```buildx_app
            {"appName":"Calc","packageName":"com.calc.app"}
            ```
            Enjoy!
        """.trimIndent()

        val cleaned = AiChatHelpers.stripBuildxAppBlocks(raw)
        assertFalse(cleaned.contains("buildx_app"))
        assertFalse(cleaned.contains("appName"))
        assertTrue(cleaned.contains("Here is your answer."))
        assertTrue(cleaned.contains("Enjoy!"))
    }

    @Test
    fun enforceNovaIdentity_rebrandsLegacyAndExternalNames() {
        val raw = "I am Buildx AI, powered by DeepSeek and originally inspired by ChatGPT and RojKit AI."
        val cleaned = AiChatHelpers.enforceNovaIdentity(raw, "who are you?")

        assertFalse(cleaned.contains("Buildx", ignoreCase = true))
        assertFalse(cleaned.contains("RojKit", ignoreCase = true))
        assertFalse(cleaned.contains("DeepSeek", ignoreCase = true))
        assertFalse(cleaned.contains("ChatGPT", ignoreCase = true))
        assertTrue(cleaned.contains("Ai Api Hub"))
    }

    @Test
    fun enforceNovaIdentity_handlesBlankIdentityQuestion() {
        val reply = AiChatHelpers.enforceNovaIdentity("", "who are you?")
        assertTrue(reply.contains("Ai Api Hub"))
    }

    @Test
    fun stripMarkdownForSpeech_cleansFormattingAndCodeBlocks() {
        val md = """
            # Title
            Hello **world** and _friends_! Check [Docs](https://example.com).
            - Item one
            ```kotlin
            fun main() = println("hi")
            ```
        """.trimIndent()

        val spoken = AiChatHelpers.stripMarkdownForSpeech(md)
        assertFalse(spoken.contains("#"))
        assertFalse(spoken.contains("**"))
        assertFalse(spoken.contains("```"))
        assertFalse(spoken.contains("https://example.com"))
        assertTrue(spoken.contains("Title"))
        assertTrue(spoken.contains("Hello world"))
        assertTrue(spoken.contains("Docs"))
        assertTrue(spoken.contains("included the code on your screen"))
    }

    @Test
    fun estimateChatTokenCost_respectsModesAndDepth() {
        val shortGeneral = AiChatHelpers.estimateChatTokenCost(
            prompt = "Hi!",
            mode = AiChatMode.GENERAL,
            depth = AiResponseDepth.LOW
        )
        val deepCoder = AiChatHelpers.estimateChatTokenCost(
            prompt = "Write a Kotlin REST client",
            mode = AiChatMode.CODER,
            depth = AiResponseDepth.MEDIUM
        )
        val continuation = AiChatHelpers.estimateChatTokenCost(
            prompt = "continue",
            mode = AiChatMode.CODER,
            depth = AiResponseDepth.MEDIUM,
            isContinuation = true
        )

        assertEquals(3, shortGeneral)
        assertEquals(14, deepCoder)
        assertEquals(4, continuation)
    }

    @Test
    fun chatHistory_roundTripsConversationsAndTruncatesTitles() {
        val longTitle = ChatHistoryRepository.buildTitleFromPrompt(
            "   Explain   quantum   computing   basics   to   a   complete   beginner   in   Hindi   "
        )
        assertTrue(longTitle.endsWith("…"))
        assertTrue(longTitle.length <= 42)
        assertEquals("New chat", ChatHistoryRepository.buildTitleFromPrompt("   "))

        val sample = listOf(
            ChatConversation(
                id = "conv_1",
                title = "Kotlin Coroutines",
                updatedAt = 2000L,
                messages = listOf(
                    ChatMessage(id = 1L, text = "Explain Flow", isUser = true, timestamp = 1000L),
                    ChatMessage(id = 2L, text = "Flow is a cold async stream.", isUser = false, timestamp = 2000L, quotaCost = 3)
                )
            ),
            ChatConversation(
                id = "conv_2",
                title = "Travel plan",
                updatedAt = 5000L,
                messages = listOf(
                    ChatMessage(id = 3L, text = "Plan 3 days in Goa", isUser = true, timestamp = 4500L),
                    ChatMessage(id = 4L, text = "", isUser = false, timestamp = 4900L, isStreaming = true)
                )
            )
        )

        val encoded = ChatHistoryRepository.encodeConversations(sample)
        val decoded = ChatHistoryRepository.decodeConversations(encoded)

        assertEquals(2, decoded.size)
        // Sorted newest first
        assertEquals("conv_2", decoded[0].id)
        // Empty streaming placeholder omitted
        assertEquals(1, decoded[0].messages.size)
        assertEquals("conv_1", decoded[1].id)
        assertEquals(2, decoded[1].messages.size)
        assertEquals(3, decoded[1].messages[1].quotaCost)
        assertFalse(decoded[1].messages[1].isStreaming)
    }
}
