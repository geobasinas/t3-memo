package dev.t3memo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Radius = RoundedCornerShape(10.dp)

@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = LocalGray.current
    Column(Modifier.fillMaxSize().background(g.g1).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            else Spacer(Modifier.width(12.dp))
            Text(title, Modifier.weight(1f).padding(start = 4.dp), color = g.g12, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            actions()
        }
        content()
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), tint = LocalGray.current.g11)
    }
}

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, solid: Boolean = false, enabled: Boolean = true) {
    val g = LocalGray.current
    val base = modifier.heightIn(min = 40.dp).clip(Radius)
    val look = if (solid) base.background(if (enabled) g.g12 else g.g8) else base.border(1.dp, g.g7, Radius)
    Box(look.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp), Alignment.Center) {
        Text(text, color = if (solid) g.g1 else if (enabled) g.g12 else g.g9, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Section(title: String) {
    Text(
        title.uppercase(), Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
        color = LocalGray.current.g10, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp,
    )
}

@Composable
fun SettingRow(label: String, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, color = LocalGray.current.g12, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun <T> Picker(label: String, value: String, options: List<T>, name: (T) -> String, onPick: (T) -> Unit) {
    val g = LocalGray.current
    var open by remember { mutableStateOf(false) }
    SettingRow(label, onClick = { open = true }) {
        Box {
            Text(value, color = g.g11, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            DropdownMenu(open, { open = false }, containerColor = g.g2) {
                options.forEach {
                    DropdownMenuItem({ Text(name(it), color = g.g12, fontSize = 15.sp) }, {
                        open = false
                        onPick(it)
                    })
                }
            }
        }
    }
}

@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val g = LocalGray.current
    Row(Modifier.clip(Radius).background(g.g3).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) g.g1 else g.g3)
                    .clickable { onSelect(value) }.padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(label, color = if (on) g.g12 else g.g11, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalGray.current.g4))
