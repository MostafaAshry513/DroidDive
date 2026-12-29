// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive

import gg.neighbor.musedive.core.openai.OpenAiConfig

/** Which cloud mind is driving the phone. */
enum class ProviderMode { MUSE, OPENAI }

/** The owner's provider choices. The API key is stored in the app's private preferences for now. */
data class ProviderSettings(
    val mode: ProviderMode = ProviderMode.MUSE,
    val baseUrl: String = OpenAiConfig.DEFAULT_BASE_URL,
    val apiKey: String = "",
    val model: String = OpenAiConfig.DEFAULT_MODEL,
    val sttModel: String = OpenAiConfig.DEFAULT_STT_MODEL,
    val vision: Boolean = false,
    val systemPrompt: String = "",
) {
    val openAiConfigured: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank()

    fun openAiConfig(): OpenAiConfig = OpenAiConfig(
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
        sttModel = sttModel.trim(),
        vision = vision,
        systemPrompt = systemPrompt.trim(),
    )
}
