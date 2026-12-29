// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import gg.neighbor.musedive.AppPrefs

/** OpenAI-compatible voice: transcribe the note, run the agent, then let the controller speak the answer. */
class OpenAiTalkBackend(
    private val prefs: AppPrefs,
    private val runtime: OpenAiRuntime,
) : TalkBackend {
    override fun ready(): Boolean = prefs.openAiConfig() != null

    override suspend fun run(
        pcm: ShortArray,
        onHeard: (String) -> Unit,
        onReply: (String) -> Unit,
        onDelta: (String) -> Unit,
    ): Boolean = runtime.runVoice(pcm, onHeard, onReply, onDelta)
}
