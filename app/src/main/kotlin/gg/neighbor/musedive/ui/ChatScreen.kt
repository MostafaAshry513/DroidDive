// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gg.neighbor.musedive.ProviderMode
import gg.neighbor.musedive.R
import gg.neighbor.musedive.link.DroidLinkService
import gg.neighbor.musedive.droidDive
import gg.neighbor.musedive.ui.theme.Key
import gg.neighbor.musedive.ui.theme.Module
import gg.neighbor.musedive.ui.theme.DroidType
import gg.neighbor.musedive.ui.theme.PageColumn
import gg.neighbor.musedive.ui.theme.PageTop
import gg.neighbor.musedive.ui.theme.SectionHeading
import gg.neighbor.musedive.ui.theme.Signal
import gg.neighbor.musedive.ui.theme.Space

/** Typed requests for the OpenAI-compatible agent. Voice still works through the normal Talk button. */
@Composable
fun ChatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.droidDive
    val prefs = app.prefs
    val provider by prefs.provider.collectAsState()
    val running by DroidLinkService.running.collectAsState()
    val heard by app.status.heard.collectAsState()
    val reply by app.status.reply.collectAsState()
    var text by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }

    PageColumn {
        PageTop(stringResource(R.string.chat_title), onBack)
        SectionHeading("01", stringResource(R.string.chat_request))
        Module {
            if (provider.mode != ProviderMode.OPENAI) {
                Text(stringResource(R.string.chat_openai_only), style = DroidType.note)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; problem = "" },
                label = { Text(stringResource(R.string.chat_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Key(
                stringResource(R.string.chat_send),
                {
                    val sent = DroidLinkService.instance?.sendText(text) == true
                    if (sent) text = "" else problem = context.getString(
                        if (provider.mode == ProviderMode.OPENAI) R.string.chat_start_first else R.string.chat_openai_only,
                    )
                },
                Modifier.fillMaxWidth().padding(top = Space.s),
                fill = Signal.hero,
                enabled = text.isNotBlank(),
            )
            if (!running) {
                Key(
                    stringResource(R.string.chat_start_link),
                    { DroidLinkService.start(context, withMicrophone = false) },
                    Modifier.fillMaxWidth().padding(top = Space.s),
                )
            }
            if (problem.isNotBlank()) Text(problem, style = DroidType.note)
        }
        if (heard.isNotBlank() || reply.isNotBlank()) {
            SectionHeading("02", stringResource(R.string.chat_last))
            Module {
                if (heard.isNotBlank()) Text(stringResource(R.string.home_you, heard), style = DroidType.note)
                if (reply.isNotBlank()) Text(stringResource(
                    if (provider.mode == ProviderMode.OPENAI) R.string.home_ai else R.string.home_muse,
                    reply,
                ), style = DroidType.note)
            }
        }
    }
}
