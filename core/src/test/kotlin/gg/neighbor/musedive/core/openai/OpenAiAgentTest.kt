// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpReply
import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.LinkResult
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.link.MuseStream
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.string
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class OpenAiAgentTest {
    private val config = OpenAiConfig(baseUrl = "https://example.test/v1", apiKey = "sk-test", model = "model-a", maxSteps = 4)

    private fun reply(content: String? = null, tool: String? = null): HttpReply {
        val message = buildJsonObject {
            put("role", JsonPrimitive("assistant"))
            if (content != null) put("content", JsonPrimitive(content))
            if (tool != null) {
                put("tool_calls", JsonArray(listOf(buildJsonObject {
                    put("id", JsonPrimitive("call_1"))
                    put("type", JsonPrimitive("function"))
                    put("function", buildJsonObject {
                        put("name", JsonPrimitive(tool))
                        put("arguments", JsonPrimitive("""{"label":"OK"}"""))
                    })
                })))
            }
        }
        val body = buildJsonObject {
            put("choices", JsonArray(listOf(buildJsonObject { put("message", message) })))
        }
        return HttpReply(200, MuseJson.sorted(body).encodeToByteArray())
    }

    @Test
    fun streamingAgentReportsAccumulatedText() = runTest {
        val stream = MuseStream { _, onLine ->
            onLine("""data: {"choices":[{"delta":{"content":"Do"}}]}""")
            onLine("""data: {"choices":[{"delta":{"content":"ne"}}]}""")
            onLine("data: [DONE]")
            HttpReply(200, ByteArray(0))
        }
        val agent = OpenAiAgent({ config }, MuseHttp { error("non-streaming path used") }, { _, _ ->
            LinkResult.ok(JsonObject(emptyMap()))
        }, stream = stream)
        val deltas = mutableListOf<String>()
        assertEquals("Done", agent.run("Hi") { deltas += it })
        assertEquals(listOf("Do", "Done"), deltas)
    }

    @Test
    fun aToolCallRunsAndItsResultGoesBackToTheModel() = runTest {
        val requests = mutableListOf<HttpRequest>()
        val responses = ArrayDeque(listOf(reply(tool = "phone.tap"), reply(content = "Tapped it.")))
        val http = MuseHttp { request ->
            requests += request
            responses.removeFirst()
        }
        val toolCalls = mutableListOf<Pair<String, JsonObject>>()
        val agent = OpenAiAgent({ config }, http, { command, params ->
            toolCalls += command to params
            LinkResult.ok(buildJsonObject { put("tapped", JsonPrimitive(true)) })
        })
        assertEquals("Tapped it.", agent.run("Tap OK"))
        assertEquals("phone.tap", toolCalls.single().first)
        assertEquals("OK", toolCalls.single().second.string("label"))
        val second = MuseJson.parseObject(requests[1].body!!)!!
        val messages = second["messages"] as JsonArray
        val toolMessage = messages.last().jsonObject
        assertEquals("tool", toolMessage.string("role"))
        assertEquals("call_1", toolMessage.string("tool_call_id"))
        assertTrue(toolMessage.string("content")!!.contains("\"tapped\":true"))
    }

    @Test
    fun aBareScreenReadDefaultsToTextOnly() = runTest {
        var params: JsonObject? = null
        val responses = ArrayDeque(listOf(reply(tool = "phone.screen"), reply(content = "Read.")))
        val http = MuseHttp { responses.removeFirst() }
        val agent = OpenAiAgent({ config }, http, { _, p -> params = p; LinkResult.ok(JsonObject(emptyMap())) })
        agent.run("Read the screen")
        assertEquals("false", params!!["include_image"]!!.jsonPrimitive.content)
        assertEquals("false", params!!["upload"]!!.jsonPrimitive.content)
    }

    @Test
    fun imagesAreStrippedUnlessVisionIsEnabled() = runTest {
        val requests = mutableListOf<HttpRequest>()
        val responses = ArrayDeque(listOf(reply(tool = "phone.screen"), reply(content = "Seen.")))
        val http = MuseHttp { request -> requests += request; responses.removeFirst() }
        val agent = OpenAiAgent({ config }, http, { _, _ ->
            LinkResult.ok(buildJsonObject {
                put("format", JsonPrimitive("jpeg-base64"))
                put("data_base64", JsonPrimitive("AAAA"))
            })
        })
        agent.run("Look")
        val messages = (MuseJson.parseObject(requests[1].body!!)!!["messages"] as JsonArray)
        val tool = messages.last().jsonObject
        assertTrue(tool.string("content")!!.contains("vision_disabled"))
        assertTrue(!tool.string("content")!!.contains("AAAA"))
    }

    @Test
    fun visionAddsTheScreenshotAsAnImageMessage() = runTest {
        val requests = mutableListOf<HttpRequest>()
        val responses = ArrayDeque(listOf(reply(tool = "phone.screen"), reply(content = "Seen.")))
        val http = MuseHttp { request -> requests += request; responses.removeFirst() }
        val agent = OpenAiAgent({ config.copy(vision = true) }, http, { _, _ ->
            LinkResult.ok(buildJsonObject {
                put("format", JsonPrimitive("jpeg-base64"))
                put("data_base64", JsonPrimitive("AAAA"))
            })
        })
        agent.run("Look")
        val messages = (MuseJson.parseObject(requests[1].body!!)!!["messages"] as JsonArray)
        val image = messages.last().jsonObject
        assertEquals("user", image.string("role"))
        assertTrue(image.toString().contains("data:image/jpeg;base64,AAAA"))
    }

    @Test
    fun aSettingsChangeStartsAFreshConversation() = runTest {
        val requests = mutableListOf<HttpRequest>()
        var current = config
        val http = MuseHttp { request ->
            requests += request
            HttpReply(200, MuseJson.sorted(buildJsonObject {
                put("choices", JsonArray(listOf(buildJsonObject {
                    put("message", buildJsonObject {
                        put("role", JsonPrimitive("assistant"))
                        put("content", JsonPrimitive("ok"))
                    })
                })))
            }).encodeToByteArray())
        }
        val agent = OpenAiAgent({ current }, http, { _, _ -> LinkResult.ok(JsonObject(emptyMap())) })
        agent.run("first")
        agent.run("second")
        val secondMessages = MuseJson.parseObject(requests[1].body!!)!!["messages"] as JsonArray
        assertEquals(4, secondMessages.size, "system + user + assistant + new user")
        current = current.copy(model = "model-b")
        agent.run("third")
        val thirdMessages = MuseJson.parseObject(requests[2].body!!)!!["messages"] as JsonArray
        assertEquals(2, thirdMessages.size, "system + new user after a config change")
    }

    @Test
    fun maxStepsIsEnforced() = runTest {
        val http = MuseHttp { reply(tool = "phone.tap") }
        val agent = OpenAiAgent({ config.copy(maxSteps = 2) }, http, { _, _ -> LinkResult.ok(JsonObject(emptyMap())) })
        val error = assertFailsWith<OpenAiException> { agent.run("loop") }
        assertTrue(error.message!!.contains("did not finish"))
    }

    @Test
    fun deviceGuideIsAnsweredWithoutCallingThePhone() = runTest {
        val responses = ArrayDeque(listOf(reply(tool = "device.guide"), reply(content = "Guide read.")))
        val http = MuseHttp { responses.removeFirst() }
        var called = false
        val agent = OpenAiAgent({ config }, http, { _, _ -> called = true; LinkResult.ok(JsonObject(emptyMap())) }, guide = "GUIDE")
        assertEquals("Guide read.", agent.run("How?"))
        assertTrue(!called)
    }
}
