// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.talk

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import gg.neighbor.musedive.R
import gg.neighbor.musedive.core.cue.TalkPhase
import gg.neighbor.musedive.core.cue.TalkPress
import gg.neighbor.musedive.cue.Tones
import gg.neighbor.musedive.droidDive
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A spoken turn with the selected mind, started by any talk trigger: listen, send the note through [TalkBackend],
 * speak the replies (DESIGN.md 8.3). A press while an answer is playing starts a new turn; work on the phone goes on.
 */
class TalkController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val backend: TalkBackend,
    private val onReply: (String) -> Unit,
) {
    private val status = context.droidDive.status
    private val recorder = VoiceRecorder(context)
    private val speaker = ReplySpeaker(context)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val listenFocus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build())
        .build()
    private val turns = AtomicInteger(0)
    private var turn: Job? = null
    private val speechLock = Any()
    private var spokenText = ""

    fun press() {
        when (TalkPress.action(status.talk.value)) {
            TalkPress.Action.SEND_NOW -> recorder.finishNow()
            TalkPress.Action.START_LISTENING, TalkPress.Action.NEW_TURN -> startTurn()
        }
    }

    fun cancelTurn() {
        turn?.cancel()
    }

    fun shutdown() {
        turn?.cancel()
        speaker.shutdown()
    }

    private fun startTurn() {
        speaker.stop()
        turn?.cancel()
        val id = turns.incrementAndGet()
        turn = scope.launch {
            try {
                runTurn(id)
            } finally {
                audio.abandonAudioFocusRequest(listenFocus)
                if (turns.get() == id) status.talk.value = TalkPhase.IDLE
            }
        }
    }

    private suspend fun runTurn(id: Int) {
        status.talk.value = TalkPhase.PREPARING
        if (!recorder.permitted()) return tell(R.string.talk_no_mic)
        val live = withTimeoutOrNull(CONNECT_WAIT_MS) {
            while (!backend.ready()) delay(POLL_MS)
            true
        }
        if (live != true) return tell(
            if (context.droidDive.prefs.useOpenAi) R.string.talk_not_connected_ai else R.string.talk_not_connected,
        )
        audio.requestAudioFocus(listenFocus)
        Tones.listen()
        status.talk.value = TalkPhase.LISTENING
        val note = recorder.record() ?: return tell(R.string.talk_no_mic)
        audio.abandonAudioFocusRequest(listenFocus)
        if (!note.heardSpeech) return tell(R.string.talk_nothing_heard)
        status.talk.value = TalkPhase.SENDING
        status.heard.value = ""
        synchronized(speechLock) { spokenText = "" }
        val ok = try {
            backend.run(
                pcm = note.pcm,
                onHeard = { heard ->
                    status.heard.value = heard
                    if (turns.get() == id && status.talk.value == TalkPhase.SENDING) status.talk.value = TalkPhase.THINKING
                },
                onReply = { text ->
                    status.reply.value = text
                    onReply(text)
                    if (turns.get() == id) status.talk.value = TalkPhase.ANSWERING
                    speakRemainder(text)
                },
                onDelta = { text ->
                    if (turns.get() == id) {
                        status.reply.value = text
                        speakStreaming(text)
                    }
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!ok) tell(
            if (context.droidDive.prefs.useOpenAi) R.string.talk_failed_ai else R.string.talk_failed,
        )
        // Let the last reply be heard to the end before the turn is over.
        delay(SPEECH_START_MS)
        speaker.speaking.first { !it }
    }

    /** Speaks complete sentences from an accumulated streamed reply, without repeating earlier chunks. */
    private fun speakStreaming(accumulated: String) {
        if (accumulated.isEmpty()) return
        val chunk = synchronized(speechLock) {
            if (!accumulated.startsWith(spokenText)) spokenText = ""
            val fresh = accumulated.substring(spokenText.length)
            val end = SENTENCE_END.findAll(fresh).lastOrNull()?.range?.last?.plus(1) ?: return
            val part = fresh.substring(0, end)
            spokenText += part
            part
        }
        if (chunk.isNotBlank()) scope.launch { speaker.speak(chunk) }
    }

    /** Speaks the part of the final reply that streaming did not already speak. */
    private fun speakRemainder(final: String) {
        val remainder = synchronized(speechLock) {
            val rest = if (final.startsWith(spokenText)) final.substring(spokenText.length) else final
            spokenText = final
            rest
        }
        if (remainder.isNotBlank()) scope.launch { speaker.speak(remainder) }
    }

    private fun tell(message: Int) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        /** Punctuation that ends a sentence worth speaking while the rest is still streaming. */
        val SENTENCE_END = Regex("[.!?。！？](?=\\s|$)|\\n")

        /** A press right after Start may come before the link is up. */
        const val CONNECT_WAIT_MS = 10_000L
        const val POLL_MS = 200L
        /** Text-to-speech takes a moment to report that it started speaking. */
        const val SPEECH_START_MS = 500L
    }
}
