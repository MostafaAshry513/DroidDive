// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import gg.neighbor.musedive.ProviderMode
import gg.neighbor.musedive.ProviderSettings
import gg.neighbor.musedive.droidDive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = Shots.PHONE, sdk = [35])
class ProviderShots {
    @get:Rule val compose = createComposeRule()

    @Test fun openAiInitialModeShowsConnectionFields() {
        compose.setContent { ProviderScreen(initialMode = ProviderMode.OPENAI) {} }
        compose.onNodeWithText("Base URL").assertExists()
        compose.onNodeWithText("Load models").assertExists().assertIsNotEnabled()
    }

    @Test fun openAiSettings() {
        val app = RuntimeEnvironment.getApplication()
        app.droidDive.prefs.setProvider(ProviderSettings(
            mode = ProviderMode.OPENAI,
            baseUrl = "https://provider.example/v1",
            apiKey = "sk-test",
            model = "model-name",
        ))
        compose.shoot("provider_openai") { ProviderScreen {} }
    }
}
