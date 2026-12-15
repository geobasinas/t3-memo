package dev.t3memo.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.t3memo.App
import dev.t3memo.data.Memo
import dev.t3memo.data.MemoStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun HomeScreen(app: App, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val g = LocalGray.current
    val memos by app.db.memos().observeAll().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }

    fun start() {
        app.recorder.start()
        startedAt = System.currentTimeMillis()
        elapsed = 0
        recording = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) start() }

    LaunchedEffect(recording) {
        while (recording) {
            elapsed = System.currentTimeMillis() - startedAt
            delay(200)
        }
    }

    Screen("Memos", actions = { IconBtn(Icons.Outlined.Settings, "Settings", onSettings) }) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(memos, key = { it.id }) { memo ->
                MemoRow(memo) { onOpen(memo.id) }
                Divider()
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (recording) {
                Text(clock(elapsed), color = g.g12, fontSize = 28.sp, fontFamily = FontFamily.Monospace)
                Level(app.recorder.level.collectAsState().value)
            }
            val inner by animateDpAsState(if (recording) 24.dp else 56.dp, label = "inner")
            val corner by animateDpAsState(if (recording) 6.dp else 28.dp, label = "corner")
            Box(
                Modifier.size(76.dp).clip(CircleShape).border(2.dp, g.g8, CircleShape)
                    .semantics { contentDescription = if (recording) "Stop" else "Record" }
                    .clickable {
                        if (recording) {
                            recording = false
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                val file = app.audioFile(id)
                                val duration = app.recorder.stop(file)
                                if (duration < 300) {
                                    file.delete()
                                    return@launch
                                }
                                app.db.memos().upsert(Memo(id, System.currentTimeMillis(), file.absolutePath, duration))
                                app.transcribe(id)
                            }
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            start()
                        } else {
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                Alignment.Center,
            ) {
                Box(Modifier.size(inner).clip(RoundedCornerShape(corner)).background(g.g12))
            }
        }
    }
}

@Composable
private fun Level(level: Float) {
    val g = LocalGray.current
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), label = "level")
    Box(Modifier.width(160.dp).height(3.dp).clip(CircleShape).background(g.g4)) {
        Box(Modifier.fillMaxWidth(shown).height(3.dp).background(g.g11))
    }
}

@Composable
private fun MemoRow(memo: Memo, onClick: () -> Unit) {
    val g = LocalGray.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(
            memo.text.ifBlank { clock(memo.durationMs) },
            color = g.g12, fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(statusLabel(memo), color = if (memo.status == MemoStatus.FAILED) g.red else g.g11, fontSize = 12.sp)
            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(memo.createdAt)), color = g.g9, fontSize = 12.sp)
        }
    }
}

fun statusLabel(memo: Memo) = when (memo.status) {
    MemoStatus.RECORDED -> "Recorded"
    MemoStatus.TRANSCRIBING -> "Transcribing"
    MemoStatus.DRAFT -> "Draft"
    MemoStatus.QUEUED -> "Queued"
    MemoStatus.SENT -> "Sent"
    else -> "Failed"
}

fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
