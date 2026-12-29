// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.DeviceGuide
import gg.neighbor.musedive.core.link.LinkResult
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.link.MuseStream
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.obj
import gg.neighbor.musedive.core.muse.string
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * Runs one user turn against an OpenAI-compatible provider: send the conversation and the phone tools, execute
 * every returned tool call through [onTool], send the results back, and repeat until the model answers in text.
 *
 * The phone's own command queue still serializes actions. This class only keeps the conversation and the tool
 * protocol, so it can be tested on the JVM without Android.
 */
class OpenAiAgent(
    private val config: () -> OpenAiConfig,
    private val http: MuseHttp,
    private val onTool: suspend (command: String, params: JsonObject) -> JsonObject,
    private val guide: String = DeviceGuide.text,
    private val stream: MuseStream? = null,
) {
    private val mutex = Mutex()
    private val history = ArrayDeque<List<JsonObject>>()
    private var lastConfig: OpenAiConfig? = null

    /** Runs one turn. A settings change starts a fresh conversation. [onText] receives streamed content deltas. */
    suspend fun run(userText: String, onText: (String) -> Unit = {}): String = mutex.withLock {
        val cfg = config()
        if (cfg != lastConfig) {
            history.clear()
            lastConfig = cfg
        }
        val turn = mutableListOf<JsonObject>()
        turn += userMessage(userText)
        var final = ""
        val maxSteps = cfg.maxSteps.coerceAtLeast(1)
        for (step in 0 until maxSteps) {
            val messages = buildList {
                add(systemMessage(cfg))
                history.forEach { addAll(it) }
                addAll(turn)
            }
            val reply = if (stream != null) {
                OpenAiChat.stream(stream, cfg, messages, onText = onText)
            } else {
                OpenAiChat.complete(http, cfg, messages)
            }
            turn += assistantMessage(reply)
            if (reply.toolCalls.isEmpty()) {
                final = reply.content.trim()
                if (final.isEmpty()) throw OpenAiException("provider returned an empty answer")
                break
            }
            for (call in reply.toolCalls) {
                val result = execute(call)
                val image = result.obj("payload")?.string("data_base64")?.takeIf { it.isNotEmpty() }
                turn += toolMessage(call, stripImage(result, image != null, cfg.vision))
                if (image != null && cfg.vision) turn += imageMessage(image)
            }
        }
        if (final.isEmpty()) throw OpenAiException("model did not finish within $maxSteps steps")
        history.addLast(turn)
        val keep = cfg.maxHistoryTurns.coerceAtLeast(0)
        while (history.size > keep) history.removeFirst()
        final
    }

    fun reset() {
        history.clear()
        lastConfig = null
    }

    private suspend fun execute(call: OpenAiToolCall): JsonObject {
        if (call.name == "device.guide") {
            return LinkResult.ok(buildJsonObject {
                put("format", JsonPrimitive("markdown"))
                put("guide", JsonPrimitive(guide))
            })
        }
        if (call.argumentsError != null) {
            return LinkResult.error("invalid arguments for ${call.name}: ${call.argumentsError}")
        }
        return try {
            val params = if (call.name == "phone.screen" && "include_image" !in call.arguments && "upload" !in call.arguments) {
                JsonObject(call.arguments + mapOf(
                    "include_image" to JsonPrimitive(false),
                    "upload" to JsonPrimitive(false),
                ))
            } else {
                call.arguments
            }
            onTool(call.name, params)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LinkResult.error(e.message ?: "tool failed")
        }
    }

    private fun systemMessage(cfg: OpenAiConfig): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("system"))
        put("content", JsonPrimitive(systemPrompt(cfg)))
    }

    private fun systemPrompt(cfg: OpenAiConfig): String = buildString {
        appendLine("You are the AI controlling an Android phone through the MuseDive tools.")
        appendLine("Use the tools to observe and act. Prefer phone.screen with include_image=false, upload=false for text.")
        appendLine("Action results already include the new screen texts; do not call phone.screen before every action.")
        appendLine("For several simple actions, prefer phone.run with an ADVPILOT 1 plan to reduce round trips.")
        appendLine("Phone actions are sequential. When the task is complete, answer the user briefly.")
        appendLine()
        appendLine(guide.trim())
        if (cfg.systemPrompt.isNotBlank()) {
            appendLine()
            appendLine("Owner instructions:")
            append(cfg.systemPrompt.trim())
        }
    }

    private fun userMessage(text: String): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("user"))
        put("content", JsonPrimitive(text))
    }

    private fun assistantMessage(reply: OpenAiReply): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("assistant"))
        if (reply.content.isNotEmpty()) put("content", JsonPrimitive(reply.content)) else put("content", JsonNull)
        if (reply.toolCalls.isNotEmpty()) {
            put("tool_calls", buildJsonArray {
                reply.toolCalls.forEach { call ->
                    add(buildJsonObject {
                        put("id", JsonPrimitive(call.id))
                        put("type", JsonPrimitive("function"))
                        put("function", buildJsonObject {
                            put("name", JsonPrimitive(call.name))
                            put("arguments", JsonPrimitive(call.rawArguments.ifBlank { "{}" }))
                        })
                    })
                }
            })
        }
    }

    private fun toolMessage(call: OpenAiToolCall, result: JsonObject): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("tool"))
        put("tool_call_id", JsonPrimitive(call.id))
        put("content", JsonPrimitive(MuseJson.sorted(result)))
    }

    private fun imageMessage(base64: String): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("user"))
        put("content", buildJsonArray {
            add(buildJsonObject {
                put("type", JsonPrimitive("text"))
                put("text", JsonPrimitive("Screenshot returned by the phone tool."))
            })
            add(buildJsonObject {
                put("type", JsonPrimitive("image_url"))
                put("image_url", buildJsonObject {
                    put("url", JsonPrimitive("data:image/jpeg;base64,$base64"))
                })
            })
        })
    }

    private fun stripImage(result: JsonObject, hasImage: Boolean, vision: Boolean): JsonObject {
        if (!hasImage) return result
        val payload = result.obj("payload") ?: return result
        val slim = JsonObject(payload - "data_base64" + ("image_omitted" to JsonPrimitive(
            if (vision) "sent_as_image" else "vision_disabled",
        )))
        return JsonObject(result + ("payload" to slim))
    }
}
