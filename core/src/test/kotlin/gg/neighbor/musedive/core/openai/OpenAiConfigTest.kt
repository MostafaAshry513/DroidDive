// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.core.openai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenAiConfigTest {
    @Test
    fun rootsAndFullEndpointsResolveToTheSameApi() {
        val expected = "https://api.openai.com/v1/chat/completions"
        for (url in listOf(
            "https://api.openai.com",
            "https://api.openai.com/",
            "https://api.openai.com/v1",
            "https://api.openai.com/v1/",
            "https://api.openai.com/v1/chat/completions",
        )) {
            assertEquals(expected, OpenAiConfig(baseUrl = url).chatUrl(), url)
            assertEquals("https://api.openai.com/v1/audio/transcriptions", OpenAiConfig(baseUrl = url).audioUrl(), url)
            assertEquals("https://api.openai.com/v1/models", OpenAiConfig(baseUrl = url).modelsUrl(), url)
        }
    }

    @Test
    fun providerRootsKeepTheirVersionSegment() {
        assertEquals("https://openrouter.ai/api/v1/chat/completions",
            OpenAiConfig(baseUrl = "https://openrouter.ai/api/v1").chatUrl())
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            OpenAiConfig(baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai").chatUrl())
        assertEquals("http://127.0.0.1:11434/v1/chat/completions",
            OpenAiConfig(baseUrl = "http://127.0.0.1:11434").chatUrl())
    }

    @Test
    fun noProviderIsBakedIn() {
        val config = OpenAiConfig()
        assertEquals("", config.baseUrl)
        assertEquals("", config.model)
        assertFalse(config.configured)
    }

    @Test
    fun aProviderNeedsABaseUrlAndModel() {
        assertTrue(OpenAiConfig(baseUrl = "http://localhost:1234/v1", model = "local").configured)
        assertFalse(OpenAiConfig(baseUrl = "", model = "local").configured)
        assertFalse(OpenAiConfig(baseUrl = "http://localhost:1234/v1", model = " ").configured)
    }
}
