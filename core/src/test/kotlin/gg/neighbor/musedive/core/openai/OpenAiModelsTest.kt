// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import gg.neighbor.musedive.core.link.HttpReply
import gg.neighbor.musedive.core.link.HttpRequest
import gg.neighbor.musedive.core.link.MuseHttp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class OpenAiModelsTest {
    @Test
    fun listsIdsFromTheStandardDataArray() {
        val models = OpenAiModels.parse("""{"object":"list","data":[{"id":"model-b"},{"id":"model-a"},{"id":"model-b"}]}""".encodeToByteArray())
        assertEquals(listOf("model-b", "model-a"), models)
    }

    @Test
    fun acceptsModelsArraysAndPlainStrings() {
        assertEquals(listOf("llama3.2", "qwen2.5"), OpenAiModels.parse(
            """{"models":[{"name":"llama3.2"},{"id":"qwen2.5"}]}""".encodeToByteArray(),
        ))
        assertEquals(listOf("one", "two"), OpenAiModels.parse("""["one","two"]""".encodeToByteArray()))
    }

    @Test
    fun aMissingArrayIsAnError() {
        assertFailsWith<OpenAiException> { OpenAiModels.parse("""{"object":"list"}""".encodeToByteArray()) }
        assertFailsWith<OpenAiException> { OpenAiModels.parse("not json".encodeToByteArray()) }
    }

    @Test
    fun unauthorizedModelListReportsTheProviderMessage() = runTest {
        val http = MuseHttp { HttpReply(401, """{"error":{"message":"missing or invalid token"}}""".encodeToByteArray()) }
        val error = assertFailsWith<OpenAiException> {
            OpenAiModels.list(http, OpenAiConfig(baseUrl = "https://example.test/v1", apiKey = "bad", model = "m"))
        }
        assertEquals(401, error.status)
        assertTrue(error.message!!.contains("missing or invalid token"))
    }

    @Test
    fun listSendsTheModelsRequestWithTheProviderKey() = runTest {
        var request: HttpRequest? = null
        val http = MuseHttp { req ->
            request = req
            HttpReply(200, """{"data":[{"id":"local-model"}]}""".encodeToByteArray())
        }
        val models = OpenAiModels.list(http, OpenAiConfig(
            baseUrl = "http://127.0.0.1:1234/v1", apiKey = "sk-local", model = "local-model",
        ))
        assertEquals(listOf("local-model"), models)
        assertEquals("http://127.0.0.1:1234/v1/models", request!!.url)
        assertEquals("Bearer sk-local", request!!.header("Authorization"))
        assertTrue(request!!.header("Accept")!!.contains("json"))
    }
}
