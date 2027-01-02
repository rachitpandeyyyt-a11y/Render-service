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

        val hiAssets = context.assets.list("anaya_tts/hi_priyamvada")?.toList().orEmpty()
        val enAssets = context.assets.list("anaya_tts/en_amy")?.toList().orEmpty()
        val espeakAssets = context.assets.list("anaya_tts/espeak-ng-data")?.toList().orEmpty()
        assertTrue(hiAssets.contains("model.onnx") && hiAssets.contains("tokens.txt"))
        assertTrue(enAssets.contains("model.onnx") && enAssets.contains("tokens.txt"))
        assertTrue(espeakAssets.contains("phondata"))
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
    fun `voice assistant includes bundled offline voices`() {
        val ids = VoiceAssistantManager.ONLINE_VOICES.map { it.id }
        assertTrue(ids.contains("offline_priyamvada"))
        assertTrue(ids.contains("offline_amy"))
    }
}
