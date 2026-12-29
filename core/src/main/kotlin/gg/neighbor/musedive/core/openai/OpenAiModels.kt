// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.obj
import gg.neighbor.musedive.core.muse.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Lists the models a provider advertises at `GET /models`. */
object OpenAiModels {
    suspend fun list(http: MuseHttp, config: OpenAiConfig): List<String> {
        if (config.baseUrl.isBlank()) throw OpenAiException("base URL is empty")
        val headers = buildList {
            add("Accept" to "application/json")
            add("User-Agent" to "droiddive-openai")
            if (config.apiKey.isNotBlank()) add("Authorization" to "Bearer ${config.apiKey.trim()}")
        }
        val reply = http.send(HttpRequest("GET", config.modelsUrl(), headers)) ?: throw OpenAiException("network error")
        if (reply.status !in 200..299) {
            val message = MuseJson.parseObject(reply.body)?.let { root ->
                root.obj("error")?.string("message") ?: root.string("message") ?: root.string("detail")
            } ?: reply.body.decodeToString().trim().take(300)
            throw OpenAiException("HTTP ${reply.status}: $message", reply.status)
        }
        return parse(reply.body)
    }

    fun parse(body: ByteArray): List<String> {
        val root = MuseJson.parse(body) ?: throw OpenAiException("models response is not JSON")
        val entries = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray)
            else -> null
        } ?: throw OpenAiException("models response has no data array")
        return entries.mapNotNull { entry ->
            when (entry) {
                is JsonPrimitive -> entry.takeIf { it.isString }?.content
                is JsonObject -> entry.string("id") ?: entry.string("name") ?: entry.string("model")
                else -> null
            }
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
}
