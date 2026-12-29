// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.string
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Speech-to-text through an OpenAI-compatible `/audio/transcriptions` endpoint. */
object OpenAiSpeech {
    const val RATE = 16000

    suspend fun transcribe(http: MuseHttp, config: OpenAiConfig, pcm: ShortArray): String {
        if (config.sttModel.isBlank()) throw OpenAiException("no speech-to-text model configured")
        val (contentType, body) = multipart(config.sttModel, wav(pcm))
        val headers = buildList {
            add("Content-Type" to contentType)
            add("Accept" to "application/json")
            add("User-Agent" to "musedive-openai")
            if (config.apiKey.isNotBlank()) add("Authorization" to "Bearer ${config.apiKey.trim()}")
        }
        val reply = http.send(HttpRequest("POST", config.audioUrl(), headers, body))
            ?: throw OpenAiException("network error")
        if (reply.status !in 200..299) {
            val message = MuseJson.parseObject(reply.body)?.string("error") ?: reply.body.decodeToString().trim().take(300)
            throw OpenAiException("HTTP ${reply.status}: $message", reply.status)
        }
        val root = MuseJson.parseObject(reply.body) ?: throw OpenAiException("transcription returned invalid JSON")
        val text = root.string("text")?.trim().orEmpty()
        if (text.isEmpty()) throw OpenAiException("transcription was empty")
        return text
    }

    /** 16 kHz, mono, 16-bit PCM in a RIFF/WAVE container. */
    fun wav(pcm: ShortArray, rate: Int = RATE): ByteArray {
        val dataBytes = pcm.size * 2
        val out = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".encodeToByteArray()).putInt(36 + dataBytes)
        out.put("WAVEfmt ".encodeToByteArray()).putInt(16).putShort(1).putShort(1)
        out.putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        out.put("data".encodeToByteArray()).putInt(dataBytes)
        pcm.forEach { out.putShort(it) }
        return out.array()
    }

    private fun multipart(model: String, wav: ByteArray): Pair<String, ByteArray> {
        val boundary = "musedive-" + UUID.randomUUID().toString().replace("-", "")
        val out = ByteArrayOutputStream(wav.size + 512)
        fun text(value: String) = out.write(value.encodeToByteArray())
        text("--$boundary\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n$model\r\n")
        text("--$boundary\r\nContent-Disposition: form-data; name=\"response_format\"\r\n\r\njson\r\n")
        text("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"voice.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
        out.write(wav)
        text("\r\n--$boundary--\r\n")
        return "multipart/form-data; boundary=$boundary" to out.toByteArray()
    }
}
