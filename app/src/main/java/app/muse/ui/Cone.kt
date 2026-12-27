package app.muse.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.cos
import kotlin.math.sin

/**
 * Динамик на пол-экрана: кнопка и индикатор сразу. Ход диффузора повторяет громкость голоса.
 * lit: диффузор рыжий (слушаем), иначе тёмный.
 */
@Composable
fun Cone(level: State<Float>, lit: Boolean, awake: Boolean, label: String, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val push by animateFloatAsState(
        if (awake) level.value else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "push",
    )
    val heat by animateFloatAsState(if (lit) 1f else 0f, spring(stiffness = Spring.StiffnessLow), label = "heat")
    Box(
        modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, role = Role.Button, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { frame() }
        Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = 1f + push * 0.07f; scaleY = scaleX }) { membrane(heat) }
        Icon(
            Icons.mic, label, tint = lerp(Ink.text, Ink.ground, heat),
            modifier = Modifier.fillMaxSize(0.14f).graphicsLayer { scaleX = 1f + push * 0.22f; scaleY = scaleX },
        )
    }
}

/** Неподвижное: корзина с винтами и резиновый подвес. */
private fun DrawScope.frame() {
    val r = size.minDimension / 2
    drawCircle(Ink.fabric, r)
    drawCircle(Ink.line, r - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
    for (i in 0 until 8) {
        val a = Math.toRadians(22.5 + i * 45.0)
        val at = Offset(center.x + (r * 0.93f * cos(a)).toFloat(), center.y + (r * 0.93f * sin(a)).toFloat())
        drawCircle(Ink.ground, r * 0.026f, at)
        drawCircle(Ink.line, r * 0.026f, at, style = Stroke(1.dp.toPx()))
    }
    drawCircle(Ink.ground, r * 0.86f)
}

/** Подвижное: гофр подвеса, диффузор и колпачок. */
private fun DrawScope.membrane(heat: Float) {
    val r = size.minDimension / 2
    drawCircle(
        Brush.radialGradient(0.80f to Ink.ground, 0.90f to Ink.rubber, 1f to Ink.ground, radius = r * 0.84f), r * 0.84f,
    )
    val outer = lerp(Ink.rubber, Ink.cone, heat)
    val inner = lerp(Ink.fabric, Ink.coneDark, heat)
    drawCircle(Brush.radialGradient(0.2f to inner, 1f to outer, radius = r * 0.68f), r * 0.68f)
    val rib = lerp(Ink.line, Ink.coneDark, heat)
    for (k in listOf(0.60f, 0.52f, 0.44f, 0.36f)) drawCircle(rib, r * k, style = Stroke(1.dp.toPx()))
    val cap = lerp(Ink.line, Ink.text, heat)
    drawCircle(
        Brush.radialGradient(listOf(lerp(cap, Ink.text, 0.12f), cap), center = Offset(center.x, center.y - r * 0.1f), radius = r * 0.3f),
        r * 0.27f,
    )
}
