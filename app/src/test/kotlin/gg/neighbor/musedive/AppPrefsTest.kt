package gg.neighbor.musedive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppPrefsTest {
    @Test fun setupCanResumeAndFinish() {
        val app = RuntimeEnvironment.getApplication()
        AppPrefs(app).setupStep = "PAIRING"
        assertEquals("PAIRING", AppPrefs(app).setupStep)
        AppPrefs(app).setupStep = null
        assertEquals(null, AppPrefs(app).setupStep)
    }

    @Test fun providerSettingsSurviveReopeningPreferences() {
        val app = RuntimeEnvironment.getApplication()
        val settings = ProviderSettings(
            mode = ProviderMode.OPENAI,
            baseUrl = "http://127.0.0.1:11434/v1",
            apiKey = "sk-local",
            model = "llama3.2",
            sttModel = "",
            vision = true,
            systemPrompt = "Be brief.",
        )
        AppPrefs(app).setProvider(settings)
        assertEquals(settings, AppPrefs(app).provider.value)
        assertEquals(settings.openAiConfig(), AppPrefs(app).openAiConfig())
        assertFalse(app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).contains("openai_api_key"))
    }

    @Test fun voiceChatSurvivesReopeningPreferences() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = AppPrefs(app)
        val chat = checkNotNull(prefs.voiceChat())
        assertEquals(4, chat.version())
        assertEquals(chat, prefs.voiceChat())
        assertEquals(chat, AppPrefs(app).voiceChat())
    }
}
