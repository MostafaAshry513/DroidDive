// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.GadgetTools
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class OpenAiToolsTest {
    @Test
    fun everyGadgetToolBecomesAFunctionTool() {
        val tools = OpenAiTools.schema()
        assertEquals(GadgetTools.names, tools.map { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }.toSet())
        val type = tools.first { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content == "phone.type" }
        val parameters = type.jsonObject["function"]!!.jsonObject["parameters"]!!.jsonObject
        assertEquals("object", parameters["type"]!!.jsonPrimitive.content)
        assertEquals(listOf("text"), parameters["required"]!!.jsonArray.map { it.jsonPrimitive.content })
        val properties = parameters["properties"]!!.jsonObject
        assertEquals("string", properties["text"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("boolean", properties["enter"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(properties.containsKey("x"))
    }

    @Test
    fun optionalParametersAreNotRequired() {
        val tools = OpenAiTools.schema()
        val tap = tools.first { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content == "phone.tap" }
        val required = tap.jsonObject["function"]!!.jsonObject["parameters"]!!.jsonObject["required"] as JsonArray
        assertTrue(required.isEmpty())
        assertNotNull(tap.jsonObject["function"]!!.jsonObject["parameters"]!!.jsonObject["properties"]!!.jsonObject["label"])
    }
}
