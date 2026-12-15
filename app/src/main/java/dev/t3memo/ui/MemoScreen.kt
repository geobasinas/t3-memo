package dev.t3memo.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.t3memo.App
import dev.t3memo.data.MemoStatus
import dev.t3memo.data.Project
import dev.t3memo.data.Settings
import kotlinx.coroutines.launch

private val NoProject = Project("", "No project")

@Composable
fun MemoScreen(app: App, id: String, onBack: () -> Unit) {
    val g = LocalGray.current
    val memo = app.db.memos().observe(id).collectAsState(null).value
    val settings by app.prefs.flow.collectAsState(Settings())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var loadedFor by remember { mutableStateOf<String?>(null) }

    // Reload the field only when the stored transcript changes underneath it.
    LaunchedEffect(memo?.text, memo?.status) {
        val key = "${memo?.status}:${memo?.text}"
        if (memo != null && loadedFor != key) {
            text = memo.text
            loadedFor = key
        }
    }
    // Edits made without sending are kept when the screen closes.
    val latest by rememberUpdatedState(text)
    DisposableEffect(id) {
        onDispose {
            app.scope.launch {
                val stored = app.db.memos().get(id) ?: return@launch
                val draft = stored.status == MemoStatus.DRAFT || stored.status == MemoStatus.FAILED
                if (draft && loadedFor != null && stored.text != latest) app.db.memos().upsert(stored.copy(text = latest))
            }
        }
    }
    if (memo == null) {
        Screen("", onBack) {}
        return
    }
    val editable = memo.status == MemoStatus.DRAFT || memo.status == MemoStatus.FAILED
    val busy = memo.status == MemoStatus.TRANSCRIBING

    Screen(
        statusLabel(memo), onBack,
        actions = {
            if (!busy && memo.status != MemoStatus.SENT && memo.status != MemoStatus.QUEUED) {
                IconBtn(Icons.Outlined.Refresh, "Transcribe") { app.transcribe(id) }
            }
            IconBtn(Icons.Outlined.DeleteOutline, "Delete") {
                scope.launch { app.delete(memo) }
                onBack()
            }
        },
    ) {
        BasicTextField(
            text, { text = it },
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), enabled = editable,
            textStyle = TextStyle(color = g.g12, fontSize = 17.sp, lineHeight = 26.sp),
            cursorBrush = SolidColor(g.g12),
        )
        memo.error?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = g.red, fontSize = 13.sp) }
        Divider()
        Column(Modifier.padding(bottom = 12.dp)) {
            if (editable) {
                Picker(
                    "Project", memo.projectName ?: NoProject.name, listOf(NoProject) + settings.projects, { it.name },
                ) { scope.launch { app.db.memos().upsert(memo.copy(text = text, projectId = it.id.ifBlank { null }, projectName = it.name.takeIf { _ -> it.id.isNotBlank() })) } }
            } else if (!busy && memo.status != MemoStatus.RECORDED) {
                SettingRow("Project") { Text(memo.projectName ?: NoProject.name, color = g.g11, fontSize = 15.sp) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (memo.status) {
                    MemoStatus.DRAFT, MemoStatus.FAILED -> Btn(
                        "Send", { scope.launch { app.queue(memo.copy(text = text.trim())) } },
                        Modifier.weight(1f), solid = true, enabled = text.isNotBlank(),
                    )
                    MemoStatus.QUEUED -> Btn(
                        "Edit", { scope.launch { app.db.memos().upsert(memo.copy(status = MemoStatus.DRAFT, error = null)) } },
                        Modifier.weight(1f),
                    )
                    MemoStatus.SENT -> memo.threadLink?.let { link ->
                        Btn("Open thread", { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
