package dev.t3memo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.t3memo.App
import dev.t3memo.data.Settings
import dev.t3memo.stt.CATALOG
import dev.t3memo.stt.ModelState
import dev.t3memo.stt.SttModel
import kotlinx.coroutines.launch

@Composable
fun ModelsScreen(app: App, onBack: () -> Unit) {
    val states by app.models.states.collectAsState()
    val settings by app.prefs.flow.collectAsState(Settings())
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(settings.activeModel, states) { active = app.activeModel()?.id }

    Screen("Models", onBack) {
        LazyColumn {
            items(CATALOG, key = { it.id }) { model ->
                ModelRow(
                    model, states[model.id] ?: ModelState.Absent, active == model.id,
                    onSelect = { scope.launch { app.prefs.setActiveModel(model.id) } },
                    onDownload = { app.models.download(model) },
                    onCancel = { app.models.cancel(model) },
                    onDelete = {
                        app.scope.launch {
                            app.transcriber.unload(model.id)
                            app.models.delete(model)
                        }
                    },
                )
                Divider()
            }
        }
    }
}

@Composable
private fun ModelRow(
    model: SttModel, state: ModelState, active: Boolean,
    onSelect: () -> Unit, onDownload: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit,
) {
    val g = LocalGray.current
    val ready = state is ModelState.Ready
    Column(
        Modifier.fillMaxWidth().then(if (ready) Modifier.clickable(onClick = onSelect) else Modifier)
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(18.dp).border(1.5.dp, if (ready) g.g11 else g.g6, CircleShape), Alignment.Center) {
                if (active) Box(Modifier.size(9.dp).clip(CircleShape).background(g.g12))
            }
            Column(Modifier.weight(1f)) {
                Text(model.name, color = g.g12, fontSize = 15.sp)
                Text("${model.languages} · ${size(model.bytes)}", color = g.g10, fontSize = 12.sp, lineHeight = 16.sp)
            }
            when (state) {
                is ModelState.Downloading -> {
                    Text("${(state.progress * 100).toInt()}%", color = g.g11, fontSize = 13.sp)
                    IconBtn(Icons.Outlined.Close, "Cancel", onCancel)
                }
                ModelState.Ready -> IconBtn(Icons.Outlined.DeleteOutline, "Delete", onDelete)
                else -> IconBtn(Icons.Outlined.FileDownload, "Download", onDownload)
            }
        }
        if (state is ModelState.Downloading) {
            Box(Modifier.padding(start = 32.dp, end = 12.dp, top = 8.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(g.g4)) {
                Box(Modifier.fillMaxWidth(state.progress.coerceIn(0f, 1f)).height(3.dp).background(g.g12))
            }
        }
        if (state is ModelState.Failed) {
            Text(state.message, Modifier.padding(start = 32.dp, top = 4.dp), color = g.red, fontSize = 12.sp)
        }
    }
}

private fun size(bytes: Long) = "${bytes / 1_000_000} MB"
