// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpReply
import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class OpenAiSpeechTest {
    @Test
    fun wavHasA16kMonoPcmHeader() {
        val wav = OpenAiSpeech.wav(shortArrayOf(1, -1))
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals(48, wav.size)
        assertEquals(1, wav[20].toInt() and 0xFF, "PCM format")
        assertEquals(1, wav[22].toInt() and 0xFF, "mono")
        assertEquals(16000, (wav[24].toInt() and 0xFF) or ((wav[25].toInt() and 0xFF) shl 8) or
            ((wav[26].toInt() and 0xFF) shl 16) or ((wav[27].toInt() and 0xFF) shl 24), "sample rate")
    }

    @Test
    fun transcriptionSendsMultipartAudioAndReadsText() = runTest {
        var request: HttpRequest? = null
        val http = MuseHttp { req ->
            request = req
            HttpReply(200, """{"text":"Open Settings"}""".encodeToByteArray())
        }
        val text = OpenAiSpeech.transcribe(http, OpenAiConfig(
            baseUrl = "https://example.test/v1", apiKey = "sk-test", model = "m", sttModel = "whisper-1",
        ), shortArrayOf(0, 1, 2))
        assertEquals("Open Settings", text)
        val sent = request!!
        assertEquals("https://example.test/v1/audio/transcriptions", sent.url)
        assertEquals("Bearer sk-test", sent.header("Authorization"))
        assertTrue(sent.header("Content-Type")!!.startsWith("multipart/form-data; boundary="))
        val body = sent.body!!.decodeToString()
        assertTrue(body.contains("name=\"model\"\r\n\r\nwhisper-1"))
        assertTrue(body.contains("filename=\"voice.wav\""))
        assertTrue(body.contains("Content-Type: audio/wav"))
    }
}
