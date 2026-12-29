// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import android.content.Context
import gg.neighbor.musedive.core.link.GadgetSession
import gg.neighbor.musedive.core.link.VoiceTurn
import gg.neighbor.musedive.droidDive

/** The existing Muse voice path: subscribe, send the WAV note, collect replies from the gadget session. */
class MuseTalkBackend(
    private val context: Context,
    private val session: () -> GadgetSession?,
    private val nodeId: () -> String?,
) : TalkBackend {
    override fun ready(): Boolean = session()?.isRegistered == true

    override suspend fun run(
        pcm: ShortArray,
        onHeard: (String) -> Unit,
        onReply: (String) -> Unit,
        onDelta: (String) -> Unit,
    ): Boolean {
        val live = session() ?: return false
        val node = nodeId() ?: return false
        val chat = context.droidDive.prefs.voiceChat() ?: return false
        val outcome = VoiceTurn(live, onHeard, onReply).run(chat, node, pcm)
        return outcome !is VoiceTurn.Outcome.Failed
    }
}
