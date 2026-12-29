// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

/**
 * One OpenAI-compatible provider. The app keeps the user's values in its own preferences and hands a snapshot to
 * the agent for each turn, so a settings change takes effect without rebuilding the link.
 */
data class OpenAiConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val sttModel: String = "",
    val vision: Boolean = false,
    val systemPrompt: String = "",
    val maxSteps: Int = 20,
    val maxHistoryTurns: Int = 8,
    /** Sent only when non-null; some compatible servers reject the field. */
    val parallelToolCalls: Boolean? = null,
) {
    val configured: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank()

    fun chatUrl(): String = endpoint("chat/completions")

    fun audioUrl(): String = endpoint("audio/transcriptions")

    fun modelsUrl(): String = endpoint("models")

    /**
     * Accepts a provider root (`https://api.openai.com`), a versioned root (`.../v1`, `.../openai`) or a full
     * endpoint. Roots without a version get `/v1`, which is what most compatible servers expect.
     */
    private fun endpoint(path: String): String {
        val root = baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .removeSuffix("/audio/transcriptions")
            .removeSuffix("/models")
        val versioned = root.endsWith("/v1") || root.endsWith("/openai") || root.endsWith("/v1beta/openai")
        return if (versioned) "$root/$path" else "$root/v1/$path"
    }

    companion object {
        /** No provider is baked in: the owner enters a base URL and chooses a model from that API. */
        const val DEFAULT_BASE_URL = ""
        const val DEFAULT_MODEL = ""
        const val DEFAULT_STT_MODEL = ""
    }
}
