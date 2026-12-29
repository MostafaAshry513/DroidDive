// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpReply
import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import gg.neighbor.musedive.core.link.MuseStream
import gg.neighbor.musedive.core.muse.MuseJson
import gg.neighbor.musedive.core.muse.obj
import gg.neighbor.musedive.core.muse.string
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class OpenAiChatTest {
    private val config = OpenAiConfig(baseUrl = "https://example.test/v1", apiKey = "sk-test", model = "model-a")

    @Test
    fun requestCarriesModelMessagesToolsAndBearerToken() {
        val messages = listOf(buildJsonObject { put("role", "user"); put("content", "hi") })
        val request = OpenAiChat.request(config, messages)
        assertEquals("https://example.test/v1/chat/completions", request.url)
        assertEquals("Bearer sk-test", request.header("Authorization"))
        val body = MuseJson.parseObject(request.body!!)!!
        assertEquals("model-a", body.string("model"))
        assertEquals("auto", body.string("tool_choice"))
        assertEquals(1, (body["messages"] as JsonArray).size)
        assertTrue((body["tools"] as JsonArray).size > 0)
    }

    @Test
    fun contentAndToolCallsAreParsed() {
        val body = """
            {"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,
            "tool_calls":[{"id":"call_1","type":"function","function":{"name":"phone.tap","arguments":"{\"label\":\"OK\"}"}}]}}]}
        """.trimIndent().encodeToByteArray()
        val reply = OpenAiChat.parseReply(body)
        assertEquals("", reply.content)
        assertEquals("tool_calls", reply.finishReason)
        assertEquals(1, reply.toolCalls.size)
        val call = reply.toolCalls.single()
        assertEquals("call_1", call.id)
        assertEquals("phone.tap", call.name)
        assertEquals("OK", call.arguments.string("label"))
        assertNull(call.argumentsError)
    }

    @Test
    fun plainTextAnswerIsParsed() {
        val body = """{"choices":[{"message":{"role":"assistant","content":"Done."}}]}""".encodeToByteArray()
        val reply = OpenAiChat.parseReply(body)
        assertEquals("Done.", reply.content)
        assertEquals(0, reply.toolCalls.size)
    }

    @Test
    fun streamingContentIsAccumulatedAndSentAsDeltas() = runTest {
        var request: HttpRequest? = null
        val lines = listOf(
            """data: {"choices":[{"delta":{"content":"Hel"}}]}""",
            """data: {"choices":[{"delta":{"content":"lo"}}]}""",
            """data: [DONE]""",
        )
        val stream = MuseStream { req, onLine ->
            request = req
            lines.forEach(onLine)
            HttpReply(200, ByteArray(0))
        }
        val deltas = mutableListOf<String>()
        val reply = OpenAiChat.stream(stream, config, listOf(buildJsonObject { put("role", "user"); put("content", "hi") })) {
            deltas += it
        }
        assertEquals("Hello", reply.content)
        assertEquals(listOf("Hel", "Hello"), deltas)
        assertEquals("true", MuseJson.parseObject(request!!.body!!)!!["stream"].toString())
        assertEquals("text/event-stream", request!!.header("Accept"))
    }

    @Test
    fun streamingToolCallArgumentsAreReassembled() = runTest {
        val lines = listOf(
            """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","function":{"name":"phone.tap","arguments":"{\"label\":"}}]}}]}""",
            """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"OK\"}"}}]}}]}""",
            """data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""",
            """data: [DONE]""",
        )
        val stream = MuseStream { _, onLine -> lines.forEach(onLine); HttpReply(200, ByteArray(0)) }
        val reply = OpenAiChat.stream(stream, config, listOf(buildJsonObject { put("role", "user"); put("content", "tap") }))
        assertEquals("tool_calls", reply.finishReason)
        assertEquals(1, reply.toolCalls.size)
        assertEquals("phone.tap", reply.toolCalls.single().name)
        assertEquals("OK", reply.toolCalls.single().arguments.string("label"))
    }

    @Test
    fun httpErrorsKeepTheirStatusAndProviderMessage() = runTest {
        for ((status, message) in listOf(401 to "bad key", 429 to "rate limited", 500 to "server error")) {
            val http = MuseHttp { HttpReply(status, """{"error":{"message":"$message"}}""".encodeToByteArray()) }
            val error = assertFailsWith<OpenAiException> {
                OpenAiChat.complete(http, config, listOf(buildJsonObject { put("role", "user"); put("content", "hi") }))
            }
            assertEquals(status, error.status)
            assertTrue(error.message!!.contains("HTTP $status"))
            assertTrue(error.message!!.contains(message))
        }
    }

    @Test
    fun networkFailureIsReported() = runTest {
        val http = MuseHttp { null }
        val error = assertFailsWith<OpenAiException> {
            OpenAiChat.complete(http, config, listOf(buildJsonObject { put("role", "user"); put("content", "hi") }))
        }
        assertTrue(error.message!!.contains("network"))
    }

    @Test
    fun providerErrorsBecomeExceptions() {
        val body = """{"error":{"message":"bad key"}}""".encodeToByteArray()
        val error = assertFailsWith<OpenAiException> { OpenAiChat.parseReply(body) }
        assertEquals("bad key", error.message)
        assertFailsWith<OpenAiException> { OpenAiChat.parseReply("not json".encodeToByteArray()) }
    }

    @Test
    fun malformedArgumentsAreReportedButStillKeepTheRawCall() {
        val body = """
            {"choices":[{"message":{"role":"assistant","content":"",
            "tool_calls":[{"id":"call_2","type":"function","function":{"name":"phone.tap","arguments":"{oops"}}]}}]}
        """.trimIndent().encodeToByteArray()
        val call = OpenAiChat.parseReply(body).toolCalls.single()
        assertEquals("{oops", call.rawArguments)
        assertEquals("arguments are not a JSON object", call.argumentsError)
        assertEquals(0, call.arguments.size)
    }
}
