// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import gg.neighbor.musedive.ProviderMode
import gg.neighbor.musedive.droidDive
import gg.neighbor.musedive.ui.theme.LocalPalette
import gg.neighbor.musedive.ui.theme.DroidDiveTheme

/** The app's one activity: setup until the essentials are done, then home, details and pairing. */
class MainActivity : ComponentActivity() {
    /** Bumped on every resume, so screens re-read the live setup state after a trip to Settings. */
    private val resumes = mutableIntStateOf(0)

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(Language.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DroidDiveTheme {
                Box(Modifier.fillMaxSize().background(LocalPalette.current.paper).safeDrawingPadding()) {
                    Root(resumes.intValue)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes.intValue++
        droidDive.status.appInFront.value = true
    }

    override fun onPause() {
        droidDive.status.appInFront.value = false
        super.onPause()
    }
}

enum class Screen { SETUP, HOME, DETAILS, PAIRING, PROVIDER, CHAT }

@Composable
private fun Root(resumes: Int) {
    val context = LocalContext.current
    val holder = rememberSaveableStateHolder()
    val paired by context.droidDive.pairing.paired.collectAsState()
    val provider by context.droidDive.prefs.provider.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    val setup = remember(resumes, refresh, paired, provider) { SetupState.read(context) }
    var screen by rememberSaveable { mutableStateOf(if (setup.essentials && context.droidDive.prefs.setupStep == null) Screen.HOME else Screen.SETUP) }
    var returnTo by rememberSaveable { mutableStateOf(Screen.HOME) }
    var providerInitialMode by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = screen == Screen.DETAILS || screen == Screen.PAIRING || screen == Screen.PROVIDER || screen == Screen.CHAT) {
        screen = if (screen == Screen.DETAILS) Screen.HOME else returnTo
    }
    val openPair = {
        returnTo = screen
        screen = Screen.PAIRING
    }
    val openProvider: (ProviderMode?) -> Unit = { mode ->
        returnTo = screen
        providerInitialMode = mode?.name
        screen = Screen.PROVIDER
    }
    val openChat = {
        returnTo = screen
        screen = Screen.CHAT
    }
    when (screen) {
        Screen.SETUP -> holder.SaveableStateProvider("guide") {
            Onboarding(resumes, onPair = openPair, onProvider = { openProvider(ProviderMode.OPENAI) }, onDone = {
                context.droidDive.prefs.setupStep = null
                holder.removeState("guide")
                refresh++
                screen = Screen.HOME
            })
        }
        Screen.HOME -> HomeScreen(setup, onDetails = { screen = Screen.DETAILS },
            onSetup = { screen = Screen.SETUP },
            onPair = openPair, onChat = openChat, onProvider = { openProvider(ProviderMode.OPENAI) })
        Screen.DETAILS -> DetailsScreen(setup, onBack = { screen = Screen.HOME },
            onPair = openPair, onSetup = { screen = Screen.SETUP }, onProvider = { openProvider(null) }, onChat = openChat)
        Screen.PAIRING -> PairingScreen(onBack = { screen = returnTo })
        Screen.PROVIDER -> ProviderScreen(
            initialMode = providerInitialMode?.let { runCatching { ProviderMode.valueOf(it) }.getOrNull() },
            onBack = { screen = returnTo },
        )
        Screen.CHAT -> ChatScreen(onBack = { screen = returnTo })
    }
}
