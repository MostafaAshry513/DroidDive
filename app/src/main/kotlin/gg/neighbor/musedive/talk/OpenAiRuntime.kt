// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import android.content.Context
import gg.neighbor.musedive.core.command.PhoneDispatcher
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.openai.OpenAiAgent
import gg.neighbor.musedive.core.openai.OpenAiException
import gg.neighbor.musedive.core.openai.OpenAiSpeech
import gg.neighbor.musedive.link.OkHttpMuseHttp
import gg.neighbor.musedive.link.OkHttpMuseStream
import gg.neighbor.musedive.link.OpenAiClient
import gg.neighbor.musedive.droidDive

/**
 * The OpenAI-compatible mind while the service runs: one agent with bounded conversation history, the phone's
 * command dispatcher as its tools, and an optional speech-to-text step for voice turns.
 */
class OpenAiRuntime(
    context: Context,
    private val dispatcher: PhoneDispatcher,
    private val http: MuseHttp = OkHttpMuseHttp(OpenAiClient.okHttp),
) {
    private val prefs = context.droidDive.prefs
    private val stream = OkHttpMuseStream(OpenAiClient.okHttp)
    private val agent = OpenAiAgent(
        config = { prefs.openAiConfig() ?: throw OpenAiException("OpenAI-compatible provider is not configured") },
        http = http,
        onTool = dispatcher::handle,
        stream = stream,
    )

    suspend fun runText(text: String, onText: (String) -> Unit = {}): String = agent.run(text, onText)

    suspend fun runVoice(
        pcm: ShortArray,
        onHeard: (String) -> Unit,
        onReply: (String) -> Unit,
        onDelta: (String) -> Unit = {},
    ): Boolean {
        val config = prefs.openAiConfig() ?: return false
        val transcript = OpenAiSpeech.transcribe(http, config, pcm)
        onHeard(transcript)
        val reply = agent.run(transcript, onDelta)
        onReply(reply)
        return true
    }

    fun reset() = agent.reset()
}
