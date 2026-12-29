// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import gg.neighbor.musedive.ProviderMode
import gg.neighbor.musedive.R
import gg.neighbor.musedive.core.openai.OpenAiChat
import gg.neighbor.musedive.core.openai.OpenAiException
import gg.neighbor.musedive.core.openai.OpenAiModels
import gg.neighbor.musedive.link.DroidLinkService
import gg.neighbor.musedive.link.OkHttpMuseHttp
import gg.neighbor.musedive.link.OpenAiClient
import gg.neighbor.musedive.droidDive
import gg.neighbor.musedive.ui.theme.Key
import gg.neighbor.musedive.ui.theme.Module
import gg.neighbor.musedive.ui.theme.DroidType
import gg.neighbor.musedive.ui.theme.PageColumn
import gg.neighbor.musedive.ui.theme.PageTop
import gg.neighbor.musedive.ui.theme.SectionHeading
import gg.neighbor.musedive.ui.theme.Signal
import gg.neighbor.musedive.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Selects Muse or an OpenAI-compatible provider and stores the connection settings. */
@Composable
fun ProviderScreen(initialMode: ProviderMode? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.droidDive.prefs
    var settings by remember {
        mutableStateOf(prefs.provider.value.let { saved -> if (initialMode != null) saved.copy(mode = initialMode) else saved })
    }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsOpen by remember { mutableStateOf(false) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf("") }
    var modelSearch by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val canLoadModels = settings.baseUrl.isNotBlank() && settings.apiKey.isNotBlank() && !loadingModels
    val canTest = settings.baseUrl.isNotBlank() && settings.apiKey.isNotBlank() && settings.model.isNotBlank() && !testing

    fun save() {
        prefs.setProvider(settings)
        DroidLinkService.instance?.restartLink()
    }

    PageColumn {
        PageTop(stringResource(R.string.provider_title), onBack)
        SectionHeading("01", stringResource(R.string.provider_mode))
        Module {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Key(
                    stringResource(R.string.provider_muse),
                    { settings = settings.copy(mode = ProviderMode.MUSE) },
                    Modifier.weight(1f).height(64.dp),
                    fill = if (settings.mode == ProviderMode.MUSE) Signal.hero else null,
                )
                Key(
                    stringResource(R.string.provider_openai),
                    { settings = settings.copy(mode = ProviderMode.OPENAI) },
                    Modifier.weight(1f).height(64.dp),
                    fill = if (settings.mode == ProviderMode.OPENAI) Signal.hero else null,
                )
            }
            Text(stringResource(R.string.provider_mode_body), style = DroidType.note)
        }
        if (settings.mode == ProviderMode.OPENAI) {
            SectionHeading("02", stringResource(R.string.provider_connection))
            Module {
                OutlinedTextField(
                    value = settings.baseUrl,
                    onValueChange = {
                        settings = settings.copy(baseUrl = it)
                        models = emptyList()
                        modelsOpen = false
                        modelSearch = ""
                        modelsError = ""
                    },
                    label = { Text(stringResource(R.string.provider_base_url)) },
                    placeholder = { Text("https://provider.example/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = settings.apiKey,
                    onValueChange = {
                        settings = settings.copy(apiKey = it)
                        models = emptyList()
                        modelsOpen = false
                        modelSearch = ""
                        modelsError = ""
                    },
                    label = { Text(stringResource(R.string.provider_api_key)) },
                    placeholder = { Text("sk-…") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Key(stringResource(if (showKey) R.string.provider_hide_key else R.string.provider_show_key), { showKey = !showKey })
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = settings.model,
                        onValueChange = { settings = settings.copy(model = it) },
                        label = { Text(stringResource(R.string.provider_model)) },
                        placeholder = { Text(stringResource(R.string.provider_model_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Key(
                            stringResource(if (models.isNotEmpty()) R.string.provider_choose_model else R.string.provider_load_models),
                            {
                                if (models.isNotEmpty()) {
                                    modelsOpen = true
                                    return@Key
                                }
                                if (loadingModels) return@Key
                                loadingModels = true
                                modelsError = ""
                                modelSearch = ""
                                val config = settings.openAiConfig()
                                scope.launch {
                                    try {
                                        val list = withContext(Dispatchers.IO) {
                                            OpenAiModels.list(OkHttpMuseHttp(OpenAiClient.okHttp), config)
                                        }
                                        models = list
                                        if (list.isEmpty()) {
                                            modelsError = context.getString(R.string.provider_no_models)
                                        } else {
                                            modelsOpen = true
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        modelsError = e.message ?: "Failed"
                                    } finally {
                                        loadingModels = false
                                    }
                                }
                            },
                            enabled = canLoadModels,
                            modifier = Modifier.height(56.dp),
                        )
                        DropdownMenu(expanded = modelsOpen, onDismissRequest = { modelsOpen = false }) {
                            OutlinedTextField(
                                value = modelSearch,
                                onValueChange = { modelSearch = it },
                                label = { Text(stringResource(R.string.provider_search_models)) },
                                singleLine = true,
                                modifier = Modifier.width(280.dp).padding(horizontal = Space.s),
                            )
                            val filtered = models.filter { it.contains(modelSearch.trim(), ignoreCase = true) }
                            filtered.take(50).forEach { model ->
                                DropdownMenuItem(
                                    text = { Text(model) },
                                    onClick = {
                                        settings = settings.copy(model = model)
                                        modelsOpen = false
                                        modelSearch = ""
                                    },
                                )
                            }
                            if (filtered.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.provider_no_matching_models)) },
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
                if (modelsError.isNotBlank()) Text(modelsError, style = DroidType.note)
                OutlinedTextField(
                    value = settings.sttModel,
                    onValueChange = { settings = settings.copy(sttModel = it) },
                    label = { Text(stringResource(R.string.provider_stt_model)) },
                    placeholder = { Text("whisper-1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().toggleable(settings.vision, role = Role.Switch) { settings = settings.copy(vision = it) }
                        .padding(vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.provider_vision), Modifier.weight(1f), style = DroidType.note)
                    Switch(checked = settings.vision, onCheckedChange = null)
                }
                OutlinedTextField(
                    value = settings.systemPrompt,
                    onValueChange = { settings = settings.copy(systemPrompt = it) },
                    label = { Text(stringResource(R.string.provider_system_prompt)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.provider_key_note), style = DroidType.small)
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Key(stringResource(R.string.provider_test), {
                    if (testing) return@Key
                    testing = true
                    testResult = ""
                    val config = settings.openAiConfig()
                    scope.launch {
                        testResult = try {
                            val reply = withContext(Dispatchers.IO) {
                                OpenAiChat.complete(
                                    http = OkHttpMuseHttp(OpenAiClient.okHttp),
                                    config = config,
                                    messages = listOf(buildJsonObject {
                                        put("role", JsonPrimitive("user"))
                                        put("content", JsonPrimitive("Reply with OK."))
                                    }),
                                    tools = JsonArray(emptyList()),
                                )
                            }
                            context.getString(R.string.provider_test_ok, reply.content.take(80).ifBlank { "OK" })
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: OpenAiException) {
                            e.message ?: "Failed"
                        } catch (e: Exception) {
                            e.message ?: "Failed"
                        } finally {
                            testing = false
                        }
                    }
                }, Modifier.weight(1f), enabled = canTest)
                Key(stringResource(R.string.provider_save), { save() }, Modifier.weight(1f), fill = Signal.hero)
            }
            if (testResult.isNotBlank()) Text(testResult, style = DroidType.note, modifier = Modifier.padding(top = Space.m))
        } else {
            Key(stringResource(R.string.provider_save), { save() }, Modifier.fillMaxWidth().padding(top = Space.m), fill = Signal.hero)
        }
    }
}
