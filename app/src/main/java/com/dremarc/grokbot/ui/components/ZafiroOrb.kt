package com.dremarc.grokbot.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.grokbot.data.voice.VoicePhase
import com.dremarc.grokbot.ui.theme.ZafiroColors

/**
 * Zafiro's animated "gem" orb. It breathes when idle, swells with the microphone level
 * while listening, spins its halo while thinking and pulses while speaking.
 */
@Composable
fun ZafiroOrb(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    phase: VoicePhase = VoicePhase.Idle,
    level: Float = 0f,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400), RepeatMode.Reverse),
        label = "breath",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(if (phase == VoicePhase.Thinking) 1_200 else 9_000, easing = LinearEasing),
        ),
        label = "spin",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )
    val voice by animateFloatAsState(
        targetValue = if (phase == VoicePhase.Listening) level else 0f,
        animationSpec = tween(120),
        label = "level",
    )

    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val swell = when (phase) {
            VoicePhase.Listening -> 0.08f + voice * 0.22f
            VoicePhase.Speaking -> 0.06f + pulse * 0.1f
            VoicePhase.Thinking -> 0.05f
            VoicePhase.Idle -> breath * 0.05f
        }
        val core = radius * (0.62f + swell)

        // Soft glow.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ZafiroColors.Sapphire.copy(alpha = 0.45f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
        // Rotating halo.
        rotate(spin, center) {
            drawCircle(
                brush = Brush.sweepGradient(ZafiroColors.brandColors + ZafiroColors.Sapphire, center),
                radius = core + radius * 0.12f,
                center = center,
                style = Stroke(width = radius * (if (phase == VoicePhase.Thinking) 0.07f else 0.035f)),
                alpha = 0.9f,
            )
        }
        // Gem core.
        drawCircle(
            brush = Brush.linearGradient(
                colors = ZafiroColors.brandColors,
                start = Offset(center.x - core, center.y - core),
                end = Offset(center.x + core, center.y + core),
            ),
            radius = core,
            center = center,
        )
        // Highlight.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(center.x - core * 0.35f, center.y - core * 0.4f),
                radius = core * 0.6f,
            ),
            radius = core * 0.6f,
            center = Offset(center.x - core * 0.35f, center.y - core * 0.4f),
        )
    }
}
