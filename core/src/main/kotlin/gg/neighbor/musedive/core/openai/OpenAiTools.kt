// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.GadgetTools
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Converts the gadget's `commands_v2` table into Chat Completions function tools. The table is already the single
 * source of truth for names, descriptions and parameters, so Muse and OpenAI modes expose the same phone actions.
 */
object OpenAiTools {
    fun schema(commands: JsonObject = GadgetTools.commands): JsonArray = buildJsonArray {
        for ((name, raw) in commands) {
            val spec = raw.jsonObject
            val required = spec["required"] as? JsonObject
            val optional = spec["optional"] as? JsonObject
            add(buildJsonObject {
                put("type", JsonPrimitive("function"))
                put("function", buildJsonObject {
                    put("name", JsonPrimitive(name))
                    put("description", JsonPrimitive(spec["description"]?.jsonPrimitive?.content ?: ""))
                    put("parameters", buildJsonObject {
                        put("type", JsonPrimitive("object"))
                        put("properties", buildJsonObject {
                            required?.forEach { (key, value) -> put(key, property(value)) }
                            optional?.forEach { (key, value) -> put(key, property(value)) }
                        })
                        put("required", JsonArray(required?.keys?.map(::JsonPrimitive).orEmpty()))
                    })
                })
            })
        }
    }

    private fun property(raw: kotlinx.serialization.json.JsonElement): JsonObject {
        val spec = raw.jsonObject
        return buildJsonObject {
            put("type", JsonPrimitive(spec["type"]?.jsonPrimitive?.content ?: "string"))
            put("description", JsonPrimitive(spec["description"]?.jsonPrimitive?.content ?: ""))
        }
    }
}
