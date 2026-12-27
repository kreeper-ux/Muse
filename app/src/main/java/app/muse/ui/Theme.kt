package app.muse.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.muse.R

/** Цвета колонки: тёмная ткань, резина подвеса и рыжий диффузор. */
object Ink {
    val ground = Color(0xFF151113)
    val fabric = Color(0xFF211A1D)
    val rubber = Color(0xFF33282C)
    val line = Color(0xFF453539)
    val text = Color(0xFFFFEEE4)
    val muted = Color(0xFFB59F9A)
    val cone = Color(0xFFFF5C35)
    val coneDark = Color(0xFFB9361A)
}

private val Unbounded = FontFamily(Font(R.font.unbounded_medium, FontWeight.Medium))
private val Onest = FontFamily(Font(R.font.onest_regular, FontWeight.Normal), Font(R.font.onest_semibold, FontWeight.SemiBold))

object Type {
    val display = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 31.sp)
    val title = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 23.sp)
    val body = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 23.sp)
    val strong = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val small = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
fun MuseTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Ink.cone, onPrimary = Ink.ground, background = Ink.ground, onBackground = Ink.text,
        surface = Ink.ground, onSurface = Ink.text, surfaceVariant = Ink.fabric, onSurfaceVariant = Ink.muted, outline = Ink.line,
        secondaryContainer = Ink.rubber, onSecondaryContainer = Ink.text,
    ),
    content = content,
)
