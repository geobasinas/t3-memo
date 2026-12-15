package dev.t3memo.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.t3memo.App
import dev.t3memo.data.AgentModel
import dev.t3memo.data.MemoStatus
import dev.t3memo.data.Project
import dev.t3memo.data.Settings
import dev.t3memo.stt.CATALOG
import dev.t3memo.work.SendWorker
import kotlinx.coroutines.launch

private val Modes = listOf(
    "approval-required" to "Supervised",
    "auto-accept-edits" to "Auto-accept edits",
    "auto" to "Auto",
    "full-access" to "Full access",
)

@Composable
fun SettingsScreen(app: App, onBack: () -> Unit, onModels: () -> Unit) {
    val g = LocalGray.current
    val settings by app.prefs.flow.collectAsState(Settings())
    val signedIn by app.vault.signedIn.collectAsState()
    val modelStates by app.models.states.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var speechModel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.serverUrl) { if (address.isBlank()) address = settings.serverUrl }
    LaunchedEffect(signedIn) {
        if (signedIn && !working) runCatching { app.t3.refresh() }.onFailure { error = it.message ?: it.javaClass.simpleName }
    }
    LaunchedEffect(settings.activeModel, modelStates) { speechModel = app.activeModel()?.name }

    Screen("Settings", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Section("Appearance")
            SettingRow("Theme") {
                Segmented(listOf("system" to "System", "light" to "Light", "dark" to "Dark"), settings.theme) {
                    scope.launch { app.prefs.setTheme(it) }
                }
            }

            Section("Speech")
            SettingRow("Model", onClick = onModels) { Text(speechModel ?: "None", color = g.g11, fontSize = 15.sp) }

            Section("T3 Code")
            if (signedIn) {
                SettingRow(settings.serverUrl.substringAfter("://")) {
                    Btn("Sign out", { scope.launch { app.t3.signOut() } })
                }
                Picker("Project", settings.project?.name ?: "No project", listOf(Project("", "No project")) + settings.projects, { it.name }) {
                    scope.launch { app.prefs.setProjectId(it.id) }
                }
                Picker("Agent", settings.agentModel?.label ?: "Default", listOf(AgentModel("", "", "Default")) + settings.agentModels, { it.label }) {
                    scope.launch { app.prefs.setAgentModelKey(if (it.model.isBlank()) "" else it.key) }
                }
                Picker("Access", Modes.first { it.first == settings.runtimeMode }.second, Modes, { it.second }) {
                    scope.launch { app.prefs.setRuntimeMode(it.first) }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).height(40.dp).border(1.dp, g.g7, Radius).padding(horizontal = 12.dp), Alignment.CenterStart) {
                        if (address.isEmpty()) Text("Address", color = g.g9, fontSize = 15.sp)
                        BasicTextField(
                            address, { address = it }, Modifier.fillMaxWidth(), singleLine = true,
                            textStyle = TextStyle(color = g.g12, fontSize = 15.sp), cursorBrush = SolidColor(g.g12),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                    }
                    Btn(
                        "Sign in",
                        {
                            working = true
                            error = null
                            scope.launch {
                                runCatching { app.t3.signIn(context, address) { app.unqueue() } }
                                    .onSuccess { SendWorker.enqueue(app, app.prefs.get().wifiOnly) }
                                    .onFailure { error = it.message ?: "Sign-in failed" }
                                working = false
                            }
                        },
                        solid = true, enabled = address.isNotBlank() && !working,
                    )
                }
            }
            error?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = g.red, fontSize = 13.sp) }

            Section("Sending")
            Toggle("Wi-Fi only", settings.wifiOnly) {
                scope.launch {
                    app.prefs.setWifiOnly(it)
                    if (app.db.memos().byStatus(MemoStatus.QUEUED).isNotEmpty()) SendWorker.enqueue(app, it)
                }
            }
            Toggle("Review before sending", settings.reviewBeforeSend) { scope.launch { app.prefs.setReviewBeforeSend(it) } }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val g = LocalGray.current
    SettingRow(label, onClick = { onChange(!checked) }) {
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = g.g1, checkedTrackColor = g.g12,
                uncheckedThumbColor = g.g9, uncheckedTrackColor = g.g3, uncheckedBorderColor = g.g7,
            ),
        )
    }
}
