package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local JSON persistence for multi-chat Ai Api Hub conversation history
 * (including references to locally saved ai-api-hub-image files).
 */
class ChatHistoryRepository(private val context: Context) {
    private val file: File
        get() = File(context.filesDir, "nova_chats.json")

    suspend fun loadConversations(): List<ChatConversation> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            decodeConversations(raw)
        }.getOrDefault(emptyList())
    }

    suspend fun saveConversations(conversations: List<ChatConversation>) = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = conversations
                .filter { it.messages.isNotEmpty() }
                .sortedByDescending { it.updatedAt }
                .take(MAX_CONVERSATIONS)
            val tmp = File(context.filesDir, "nova_chats.json.tmp")
            tmp.writeText(encodeConversations(trimmed), Charsets.UTF_8)
            if (tmp.exists()) {
                tmp.renameTo(file)
            }
        }
    }

    companion object {
        private const val MAX_CONVERSATIONS = 40
        private const val MAX_MESSAGES_PER_CHAT = 100

        fun buildTitleFromPrompt(prompt: String): String {
            val singleLine = prompt.replace(Regex("""\s+"""), " ").trim()
            if (singleLine.isEmpty()) return "New chat"
            return if (singleLine.length <= 42) singleLine else singleLine.take(40).trimEnd() + "…"
        }

        fun encodeConversations(conversations: List<ChatConversation>): String {
            val arr = JSONArray()
            for (conv in conversations) {
                val obj = JSONObject()
                obj.put("id", conv.id)
                obj.put("title", conv.title)
                obj.put("updatedAt", conv.updatedAt)
                val msgsArr = JSONArray()
                conv.messages.takeLast(MAX_MESSAGES_PER_CHAT).forEach { msg ->
                    if (msg.isStreaming && msg.text.isBlank() && msg.imageLocalPath.isNullOrBlank()) return@forEach
                    val mObj = JSONObject()
                    mObj.put("id", msg.id)
                    mObj.put("text", msg.text)
                    mObj.put("isUser", msg.isUser)
                    mObj.put("timestamp", msg.timestamp)
                    msg.quotaCost?.let { mObj.put("quotaCost", it) }
                    if (msg.modelId.isNotBlank()) mObj.put("modelId", msg.modelId)
                    msg.imageLocalPath?.takeIf { it.isNotBlank() }?.let { mObj.put("imageLocalPath", it) }
                    msg.imageMime?.takeIf { it.isNotBlank() }?.let { mObj.put("imageMime", it) }
                    msg.imageAspectRatio?.takeIf { it.isNotBlank() }?.let { mObj.put("imageAspectRatio", it) }
                    msgsArr.put(mObj)
                }
                obj.put("messages", msgsArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeConversations(json: String): List<ChatConversation> {
            if (json.isBlank()) return emptyList()
            val arr = JSONArray(json)
            val result = mutableListOf<ChatConversation>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                val title = obj.optString("title", "New chat").ifBlank { "New chat" }
                val updatedAt = obj.optLong("updatedAt", 0L)
                val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                val msgs = mutableListOf<ChatMessage>()
                for (j in 0 until msgsArr.length()) {
                    val mObj = msgsArr.optJSONObject(j) ?: continue
                    val text = mObj.optString("text", "")
                    val isUser = mObj.optBoolean("isUser", false)
                    val mId = mObj.optLong("id", j.toLong())
                    val ts = mObj.optLong("timestamp", updatedAt)
                    val cost = if (mObj.has("quotaCost")) mObj.optInt("quotaCost") else null
                    val modelId = mObj.optString("modelId", HubModel.CHAT.id).ifBlank { HubModel.CHAT.id }
                    val imgPath = mObj.optString("imageLocalPath", "").takeIf { it.isNotBlank() && File(it).exists() }
                    val imgMime = mObj.optString("imageMime", "").takeIf { it.isNotBlank() }
                    val imgAspect = mObj.optString("imageAspectRatio", "").takeIf { it.isNotBlank() }
                    msgs.add(
                        ChatMessage(
                            id = mId,
                            text = text,
                            isUser = isUser,
                            timestamp = ts,
                            isStreaming = false,
                            quotaCost = cost,
                            modelId = modelId,
                            imageLocalPath = imgPath,
                            imageMime = imgMime,
                            imageAspectRatio = imgAspect
                        )
                    )
                }
                if (msgs.isNotEmpty()) {
                    result.add(
                        ChatConversation(
                            id = id,
                            title = title,
                            updatedAt = updatedAt,
                            messages = msgs
                        )
                    )
                }
            }
            return result.sortedByDescending { it.updatedAt }
        }
    }
}
