// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.link.MuseStream
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.obj
import gg.neighbor.musedive.core.muse.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull

/** A provider or protocol error, with the HTTP status when there was one. */
class OpenAiException(message: String, val status: Int? = null) : Exception(message)

/** One function call returned by the model. */
data class OpenAiToolCall(
    val id: String,
    val name: String,
    val arguments: JsonObject,
    val rawArguments: String,
    val argumentsError: String? = null,
)

/** The assistant message, split into text and calls. */
data class OpenAiReply(
    val content: String,
    val toolCalls: List<OpenAiToolCall>,
    val finishReason: String?,
    val raw: JsonObject,
)

/** Chat Completions request/response handling. No HTTP client lives here; the app supplies [MuseHttp]. */
object OpenAiChat {
    fun request(
        config: OpenAiConfig,
        messages: List<JsonObject>,
        tools: JsonArray = OpenAiTools.schema(),
        stream: Boolean = false,
    ): HttpRequest {
        val body = buildJsonObject {
            put("model", JsonPrimitive(config.model))
            put("messages", JsonArray(messages))
            if (tools.isNotEmpty()) {
                put("tools", tools)
                put("tool_choice", JsonPrimitive("auto"))
            }
            config.parallelToolCalls?.let { put("parallel_tool_calls", JsonPrimitive(it)) }
            put("stream", JsonPrimitive(stream))
        }
        val headers = buildList {
            add("Content-Type" to "application/json")
            add("Accept" to if (stream) "text/event-stream" else "application/json")
            add("User-Agent" to "musedive-openai")
            if (config.apiKey.isNotBlank()) add("Authorization" to "Bearer ${config.apiKey.trim()}")
        }
        return HttpRequest(
            method = "POST",
            url = config.chatUrl(),
            headers = headers,
            body = MuseJson.sorted(body).encodeToByteArray(),
        )
    }

    suspend fun complete(
        http: MuseHttp,
        config: OpenAiConfig,
        messages: List<JsonObject>,
        tools: JsonArray = OpenAiTools.schema(),
    ): OpenAiReply {
        val reply = http.send(request(config, messages, tools)) ?: throw OpenAiException("network error")
        if (reply.status !in 200..299) throw OpenAiException(errorMessage(reply.body, reply.status), reply.status)
        return parseReply(reply.body)
    }

    /**
     * Streams a Chat Completions reply. [onText] receives each content delta as it arrives. If the provider ignores
     * streaming and returns a normal JSON body, that body is parsed instead.
     */
    suspend fun stream(
        http: MuseStream,
        config: OpenAiConfig,
        messages: List<JsonObject>,
        tools: JsonArray = OpenAiTools.schema(),
        onText: (String) -> Unit = {},
    ): OpenAiReply {
        val parser = SseParser(onText)
        val reply = http.send(request(config, messages, tools, stream = true)) { parser.feed(it) }
            ?: throw OpenAiException("network error")
        if (reply.status !in 200..299) throw OpenAiException(errorMessage(reply.body, reply.status), reply.status)
        if (reply.body.isNotEmpty()) return parseReply(reply.body)
        return parser.finish()
    }

    fun parseReply(body: ByteArray): OpenAiReply {
        val root = MuseJson.parseObject(body) ?: throw OpenAiException("provider returned invalid JSON")
        root.obj("error")?.let { error ->
            throw OpenAiException(error.string("message") ?: "provider returned an error")
        }
        (root["error"] as? JsonPrimitive)?.takeIf { it.isString }?.let { throw OpenAiException(it.content) }
        val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: throw OpenAiException("provider returned no choices")
        val message = choice.obj("message") ?: throw OpenAiException("provider returned a choice without a message")
        val content = contentText(message["content"])
        val calls = (message["tool_calls"] as? JsonArray)?.mapIndexedNotNull { index, raw ->
            parseToolCall(raw as? JsonObject ?: return@mapIndexedNotNull null, index)
        }.orEmpty()
        return OpenAiReply(content, calls, choice.string("finish_reason"), root)
    }

    private fun parseToolCall(raw: JsonObject, index: Int): OpenAiToolCall? {
        val function = raw.obj("function") ?: return null
        val name = function.string("name") ?: return null
        val rawArguments = when (val arguments = function["arguments"]) {
            null, is JsonNull -> "{}"
            is JsonPrimitive -> arguments.content
            is JsonObject -> arguments.toString()
            else -> "{}"
        }
        val parsed = if (rawArguments.isBlank()) JsonObject(emptyMap()) else MuseJson.parseObject(rawArguments)
        val error = if (parsed == null) "arguments are not a JSON object" else null
        return OpenAiToolCall(
            id = raw.string("id")?.takeIf { it.isNotBlank() } ?: "call_$index",
            name = name,
            arguments = parsed ?: JsonObject(emptyMap()),
            rawArguments = rawArguments.ifBlank { "{}" },
            argumentsError = error,
        )
    }

    private class SseParser(private val onText: (String) -> Unit) {
        private val content = StringBuilder()
        private val calls = sortedMapOf<Int, CallBuilder>()
        private var finishReason: String? = null
        private var error: String? = null

        private class CallBuilder {
            var id = ""
            val name = StringBuilder()
            val arguments = StringBuilder()
        }

        fun feed(line: String) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return
            val data = trimmed.removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") return
            val root = MuseJson.parseObject(data) ?: return
            root.obj("error")?.let { error = it.string("message") ?: "provider returned an error"; return }
            val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return
            choice.string("finish_reason")?.let { finishReason = it }
            val delta = choice.obj("delta") ?: return
            val text = contentText(delta["content"])
            if (text.isNotEmpty()) {
                content.append(text)
                onText(content.toString())
            }
            (delta["tool_calls"] as? JsonArray)?.forEachIndexed { index, raw ->
                val obj = raw as? JsonObject ?: return@forEachIndexed
                val callIndex = (obj["index"] as? JsonPrimitive)?.intOrNull ?: index
                val builder = calls.getOrPut(callIndex) { CallBuilder() }
                obj.string("id")?.takeIf { it.isNotBlank() }?.let { builder.id = it }
                obj.obj("function")?.let { function ->
                    function.string("name")?.let { builder.name.append(it) }
                    function.string("arguments")?.let { builder.arguments.append(it) }
                }
            }
        }

        fun finish(): OpenAiReply {
            error?.let { throw OpenAiException(it) }
            val toolCalls = calls.toSortedMap().mapNotNull { (index, builder) ->
                if (builder.name.isEmpty()) return@mapNotNull null
                val raw = builder.arguments.toString().ifBlank { "{}" }
                val parsed = MuseJson.parseObject(raw)
                OpenAiToolCall(
                    id = builder.id.ifBlank { "call_$index" },
                    name = builder.name.toString(),
                    arguments = parsed ?: JsonObject(emptyMap()),
                    rawArguments = raw,
                    argumentsError = if (parsed == null) "arguments are not a JSON object" else null,
                )
            }
            return OpenAiReply(content.toString(), toolCalls, finishReason, JsonObject(emptyMap()))
        }
    }

    private fun errorMessage(body: ByteArray, status: Int): String {
        val root = MuseJson.parseObject(body)
        val message = root?.obj("error")?.string("message")
            ?: root?.string("message")
            ?: root?.string("detail")
            ?: body.decodeToString().trim().take(300)
        return if (message.isBlank()) "HTTP $status" else "HTTP $status: $message"
    }
}

private fun contentText(element: JsonElement?): String = when (element) {
    null, is JsonNull -> ""
    is JsonPrimitive -> if (element.isString) element.content else ""
    is JsonArray -> element.mapNotNull { part ->
        val obj = part as? JsonObject ?: return@mapNotNull null
        obj.string("text") ?: obj.string("content")
    }.filter { it.isNotBlank() }.joinToString("\n")
    is JsonObject -> element.string("text") ?: element.string("content") ?: ""
}
