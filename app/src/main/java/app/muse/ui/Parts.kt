package app.muse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object Icons {
    private fun icon(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.White)).build()

    val mic = icon("M12,15a3.5,3.5 0,0 0,3.5 -3.5v-5a3.5,3.5 0,0 0,-7 0v5A3.5,3.5 0,0 0,12 15zM18,11.5a1,1 0,0 0,-2 0a4,4 0,0 1,-8 0a1,1 0,0 0,-2 0a6,6 0,0 0,5 5.9V20a1,1 0,0 0,2 0v-2.6a6,6 0,0 0,5 -5.9z")
    val play = icon("M8,5.3v13.4c0,0.8 0.9,1.3 1.5,0.9l10.3,-6.7a1.1,1.1 0,0 0,0 -1.8L9.5,4.4C8.9,4 8,4.5 8,5.3z")
    val pause = icon("M8,5h2a1,1 0,0 1,1 1v12a1,1 0,0 1,-1 1H8a1,1 0,0 1,-1 -1V6a1,1 0,0 1,1 -1zM14,5h2a1,1 0,0 1,1 1v12a1,1 0,0 1,-1 1h-2a1,1 0,0 1,-1 -1V6a1,1 0,0 1,1 -1z")
    val next = icon("M6,6.2v11.6c0,0.8 0.9,1.3 1.6,0.8l7.9,-5.8a1,1 0,0 0,0 -1.6L7.6,5.4C6.9,4.9 6,5.4 6,6.2zM17,6a1,1 0,0 1,2 0v12a1,1 0,0 1,-2 0z")
    val previous = icon("M18,6.2v11.6c0,0.8 -0.9,1.3 -1.6,0.8l-7.9,-5.8a1,1 0,0 1,0 -1.6l7.9,-5.8C17.1,4.9 18,5.4 18,6.2zM5,6a1,1 0,0 1,2 0v12a1,1 0,0 1,-2 0z")
    val settings = icon("M4,7a1,1 0,0 1,1 -1h6.2a3,3 0,0 1,5.6 0H19a1,1 0,0 1,0 2h-2.2a3,3 0,0 1,-5.6 0H5A1,1 0,0 1,4 7zM4,17a1,1 0,0 1,1 -1h2.2a3,3 0,0 1,5.6 0H19a1,1 0,0 1,0 2h-6.2a3,3 0,0 1,-5.6 0H5a1,1 0,0 1,-1 -1z")
    val back = icon("M14.7,5.3a1,1 0,0 1,0 1.4L9.4,12l5.3,5.3a1,1 0,0 1,-1.4 1.4l-6,-6a1,1 0,0 1,0 -1.4l6,-6a1,1 0,0 1,1.4 0z")
    val plus = icon("M12,5a1,1 0,0 1,1 1v5h5a1,1 0,0 1,0 2h-5v5a1,1 0,0 1,-2 0v-5H6a1,1 0,0 1,0 -2h5V6A1,1 0,0 1,12 5z")
    val check = icon("M19.7,6.3a1,1 0,0 1,0 1.4l-9.5,9.6a1,1 0,0 1,-1.4 0l-4.5,-4.6a1,1 0,0 1,1.4 -1.4l3.8,3.9l8.8,-8.9A1,1 0,0 1,19.7 6.3z")
}

@Composable
fun IconBtn(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, fill: Color = Color.Transparent, tint: Color = Ink.text, onClick: () -> Unit) =
    Box(
        modifier.size(size).clip(CircleShape).background(fill).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.54f)) }

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, main: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) = Text(
    text, style = Type.strong, textAlign = TextAlign.Center,
    color = when { !enabled -> Ink.muted; main -> Ink.ground; else -> Ink.text },
    modifier = modifier.clip(RoundedCornerShape(16.dp)).background(if (main && enabled) Ink.cone else Ink.rubber)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
)

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
    text, style = Type.body, maxLines = 1, color = if (selected) Ink.ground else Ink.text,
    modifier = modifier.clip(CircleShape).background(if (selected) Ink.cone else Ink.rubber)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
)

@Composable
fun Toggle(title: String, note: String, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = Type.strong, color = Ink.text)
        Text(note, style = Type.small, color = Ink.muted)
    }
    Switch(
        on, null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Ink.ground, checkedTrackColor = Ink.cone, uncheckedThumbColor = Ink.muted,
            uncheckedTrackColor = Ink.fabric, uncheckedBorderColor = Ink.line,
        ),
    )
}

@Composable
fun TopBar(title: String, onBack: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconBtn(Icons.back, "Назад", onClick = onBack)
    Text(title, style = Type.title, color = Ink.text, modifier = Modifier.padding(start = 4.dp))
}
