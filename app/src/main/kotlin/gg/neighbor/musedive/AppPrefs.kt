// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive

import android.content.Context
import java.util.UUID
import gg.neighbor.musedive.core.command.OwnerPolicy
import gg.neighbor.musedive.core.openai.OpenAiConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The owner's choices. Pairing tokens are in [gg.neighbor.musedive.link.PairingStore]; the optional provider API key is in this private file. */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = ApiKeyStore(context)

    var setupStep: String?
        get() = prefs.getString("setup_step", null)
        set(value) = prefs.edit().putString("setup_step", value).apply()

    // Persist before sending the first note so a process restart cannot split the conversation.
    @Synchronized
    fun voiceChat(): UUID? {
        val key = "voice_side_chat"
        val saved = prefs.getString(key, null)
        if (saved != null) return runCatching { UUID.fromString(saved) }.getOrNull()
            ?.takeIf { it.version() == 4 && it.variant() == 2 && it.toString() == saved }
        val id = UUID.randomUUID()
        return id.takeIf { prefs.edit().putString(key, id.toString()).commit() }
    }

    private val resident = MutableStateFlow(prefs.getBoolean("resident", true))
    val showAvatar = resident.asStateFlow()

    fun setAvatar(value: Boolean) {
        prefs.edit().putBoolean("resident", value).apply()
        resident.value = value
    }

    private val _policy = MutableStateFlow(
        OwnerPolicy(prefs.getBoolean(PAUSED, false), prefs.getStringSet(BLOCKED, emptySet()).orEmpty().toSet()),
    )
    val policy: StateFlow<OwnerPolicy> = _policy.asStateFlow()

    private val _agreed = MutableStateFlow(prefs.getBoolean(AGREED, false))
    /** The prominent disclosure was accepted; no accessibility step comes before it. */
    val agreed: StateFlow<Boolean> = _agreed.asStateFlow()

    private val _provider = MutableStateFlow(readProvider())
    /** The selected mind and its OpenAI-compatible settings. */
    val provider: StateFlow<ProviderSettings> = _provider.asStateFlow()

    val useOpenAi: Boolean get() = _provider.value.mode == ProviderMode.OPENAI

    fun setProvider(settings: ProviderSettings) {
        prefs.edit()
            .putString(PROVIDER_MODE, settings.mode.name)
            .putString(OPENAI_BASE_URL, settings.baseUrl)
            .putString(OPENAI_MODEL, settings.model)
            .putString(OPENAI_STT_MODEL, settings.sttModel)
            .putBoolean(OPENAI_VISION, settings.vision)
            .putString(OPENAI_SYSTEM_PROMPT, settings.systemPrompt)
            .apply()
        secrets.save(settings.apiKey)
        _provider.value = settings
    }

    fun openAiConfig(): OpenAiConfig? = _provider.value
        .takeIf { it.mode == ProviderMode.OPENAI && it.openAiConfigured }
        ?.openAiConfig()

    private fun readProvider(): ProviderSettings {
        val mode = runCatching {
            ProviderMode.valueOf(prefs.getString(PROVIDER_MODE, ProviderMode.MUSE.name) ?: ProviderMode.MUSE.name)
        }.getOrDefault(ProviderMode.MUSE)
        return ProviderSettings(
            mode = mode,
            baseUrl = prefs.getString(OPENAI_BASE_URL, OpenAiConfig.DEFAULT_BASE_URL) ?: OpenAiConfig.DEFAULT_BASE_URL,
            apiKey = secrets.load(),
            model = prefs.getString(OPENAI_MODEL, OpenAiConfig.DEFAULT_MODEL) ?: OpenAiConfig.DEFAULT_MODEL,
            sttModel = prefs.getString(OPENAI_STT_MODEL, OpenAiConfig.DEFAULT_STT_MODEL) ?: OpenAiConfig.DEFAULT_STT_MODEL,
            vision = prefs.getBoolean(OPENAI_VISION, false),
            systemPrompt = prefs.getString(OPENAI_SYSTEM_PROMPT, "") ?: "",
        )
    }

    /** The owner pressed Start and has not quit: the link comes back after a reboot. */
    var shouldRun: Boolean
        get() = prefs.getBoolean(SHOULD_RUN, false)
        set(value) = prefs.edit().putBoolean(SHOULD_RUN, value).apply()

    fun setPaused(paused: Boolean) {
        prefs.edit().putBoolean(PAUSED, paused).apply()
        _policy.value = _policy.value.copy(paused = paused)
    }

    fun setBlocked(packages: Set<String>) {
        prefs.edit().putStringSet(BLOCKED, packages).apply()
        _policy.value = _policy.value.copy(blockedPackages = packages)
    }

    fun setAgreed(agreed: Boolean) {
        prefs.edit().putBoolean(AGREED, agreed).apply()
        _agreed.value = agreed
    }

    private companion object {
        const val PAUSED = "paused"
        const val BLOCKED = "blocked_packages"
        const val AGREED = "disclosure_agreed"
        const val SHOULD_RUN = "should_run"
        const val PROVIDER_MODE = "provider_mode"
        const val OPENAI_BASE_URL = "openai_base_url"
        const val OPENAI_MODEL = "openai_model"
        const val OPENAI_STT_MODEL = "openai_stt_model"
        const val OPENAI_VISION = "openai_vision"
        const val OPENAI_SYSTEM_PROMPT = "openai_system_prompt"
    }
}
