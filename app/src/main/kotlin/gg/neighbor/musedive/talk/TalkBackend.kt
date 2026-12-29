// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

/**
 * One spoken turn, whichever mind is selected. Muse sends the note over the gadget session; OpenAI mode records
 * the note locally, transcribes it and runs the agent loop. The controller only knows this interface.
 */
interface TalkBackend {
    /** True when a turn can start now (the Muse link is registered, or a provider is configured). */
    fun ready(): Boolean

    /** Runs one note. Returns false when the turn failed before a reply could be produced. */
    suspend fun run(
        pcm: ShortArray,
        onHeard: (String) -> Unit,
        onReply: (String) -> Unit,
        onDelta: (String) -> Unit = {},
    ): Boolean
}
