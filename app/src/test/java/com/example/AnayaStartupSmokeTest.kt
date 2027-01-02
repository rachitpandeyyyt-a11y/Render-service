package com.example

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiProviderType
import com.example.data.ExternalAiProvidersStore
import com.example.ui.voice.VoiceAssistantManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnayaStartupSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches and renders without crash`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertExists()
    }

    @Test
    fun `app branding drawables and bundled tts assets are valid`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Anaya AI", context.getString(R.string.app_name))

        val avatarBmp = BitmapFactory.decodeResource(context.resources, R.drawable.img_anaya_ai_avatar_1798863566261)
        assertNotNull("Anaya AI avatar drawable must decode", avatarBmp)
        assertTrue(avatarBmp.width > 100 && avatarBmp.height > 100)

        val iconBmp = BitmapFactory.decodeResource(context.resources, R.drawable.ic_anaya_ai_launcher_1798863566590)
        assertNotNull("Anaya AI launcher drawable must decode", iconBmp)

        val notifDrawable = context.getDrawable(R.drawable.ic_anaya_notif)
        assertNotNull("Notification smallIcon vector must load", notifDrawable)
    }

    @Test
    fun `external ai providers default to ai api hub and include gemini with studio url`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ExternalAiProvidersStore(context)
        val initial = store.load()
        assertEquals(AiProviderType.AI_API_HUB, initial.activeProvider.type)
        assertTrue(initial.activeProvider.isReady)

        val gemini = initial.providers.firstOrNull { it.type == AiProviderType.GEMINI }
        assertNotNull(gemini)
        assertEquals("https://aistudio.google.com/apikey", gemini?.freeKeyUrl)
    }

    @Test
    fun `voice assistant includes online hd voices`() {
        val ids = VoiceAssistantManager.ONLINE_VOICES.map { it.id }
        assertTrue(ids.contains("aditi"))
        assertTrue(ids.contains("raveena"))
    }

    @Test
    fun `phone assistant executes youtube and app search commands cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ytRes1 = com.example.assistant.PhoneAssistantController.tryExecuteDirectCommand(
            context,
            "YouTube kholo aur Arijit Singh search karo"
        )
        assertTrue(ytRes1 is com.example.assistant.AssistantActionResult.Handled)
        assertTrue((ytRes1 as com.example.assistant.AssistantActionResult.Handled).reply.contains("Arijit Singh"))

        val ytRes2 = com.example.assistant.PhoneAssistantController.tryExecuteDirectCommand(
            context,
            "play Kesariya song on YouTube"
        )
        assertTrue(ytRes2 is com.example.assistant.AssistantActionResult.Handled)
        assertTrue((ytRes2 as com.example.assistant.AssistantActionResult.Handled).reply.contains("Kesariya"))

        val mapsRes = com.example.assistant.PhoneAssistantController.tryExecuteDirectCommand(
            context,
            "Maps pe India Gate search karo"
        )
        assertTrue(mapsRes is com.example.assistant.AssistantActionResult.Handled)
        assertTrue((mapsRes as com.example.assistant.AssistantActionResult.Handled).reply.contains("India Gate"))

        val (stripped, _) = com.example.assistant.PhoneAssistantController.executeInlineTags(
            context,
            "Searching YouTube now!\n[[SEARCH_YOUTUBE:Arijit Singh]]"
        )
        assertEquals("Searching YouTube now!", stripped)
    }
}
