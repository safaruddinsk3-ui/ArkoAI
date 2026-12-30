package com.arko.assistant.ui.hud

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arko.assistant.data.model.AssistantStatus
import com.arko.assistant.ui.theme.ArkoColors

@Composable
fun AnimatedVoiceOrb(
    status: AssistantStatus,
    userAudioLevel: Float,
    assistantAudioLevel: Float,
    isMuted: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 176.dp
) {
    val primaryGlow by animateColorAsState(
        targetValue = when {
            isMuted -> ArkoColors.TextMuted
            status == AssistantStatus.SPEAKING -> ArkoColors.EmeraldPulse
            status == AssistantStatus.EXECUTING_TOOL -> ArkoColors.AmberTool
            status == AssistantStatus.THINKING || status == AssistantStatus.CONNECTING -> ArkoColors.VioletNova
            status == AssistantStatus.ERROR -> ArkoColors.CrimsonAlert
            status == AssistantStatus.LISTENING -> ArkoColors.CyanPlasma
            else -> Color(0xFF38BDF8)
        },
        animationSpec = tween(420),
        label = "orbPrimaryGlow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.SPEAKING -> ArkoColors.CyanPlasma
            AssistantStatus.EXECUTING_TOOL -> ArkoColors.VioletNova
            AssistantStatus.ERROR -> Color(0xFFFB7185)
            else -> ArkoColors.VioletNova
        },
        animationSpec = tween(420),
        label = "orbSecondaryGlow"
    )

    val energyTarget = when (status) {
        AssistantStatus.SPEAKING -> assistantAudioLevel.coerceIn(0.15f, 1f)
        AssistantStatus.LISTENING -> if (isMuted) 0.04f else userAudioLevel.coerceIn(0.08f, 1f)
        AssistantStatus.THINKING, AssistantStatus.CONNECTING, AssistantStatus.EXECUTING_TOOL -> 0.45f
        else -> 0.05f
    }

    val smoothEnergy by animateFloatAsState(
        targetValue = energyTarget,
        animationSpec = tween(durationMillis = 120),
        label = "orbEnergy"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbLoops")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6200, easing = LinearEasing)
        ),
        label = "outerRotation"
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4100, easing = LinearEasing)
        ),
        label = "innerRotation"
    )
    val breath by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathPulse"
    )

    Box(
        modifier = modifier
            .size(orbSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(orbSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.29f * breath * (1f + smoothEnergy * 0.16f)

            // Outer ambient plasma halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.36f + smoothEnergy * 0.28f),
                        secondaryGlow.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.50f
                ),
                radius = size.minDimension * 0.50f,
                center = center
            )

            // Outer HUD telemetry ring
            val outerRingRadius = size.minDimension * 0.43f
            drawCircle(
                color = primaryGlow.copy(alpha = 0.16f),
                radius = outerRingRadius,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )

            rotate(degrees = outerAngle, pivot = center) {
                val arcSize = Size(outerRingRadius * 2f, outerRingRadius * 2f)
                val topLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius)
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, primaryGlow, secondaryGlow, Color.Transparent)
                    ),
                    startAngle = 0f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondaryGlow.copy(alpha = 0.65f),
                    startAngle = 195f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Counter-rotating energy ring
            val midRingRadius = size.minDimension * 0.36f * (1f + smoothEnergy * 0.08f)
            rotate(degrees = innerAngle, pivot = center) {
                val arcSize = Size(midRingRadius * 2f, midRingRadius * 2f)
                val topLeft = Offset(center.x - midRingRadius, center.y - midRingRadius)
                drawArc(
                    color = primaryGlow.copy(alpha = 0.78f),
                    startAngle = 30f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondaryGlow.copy(alpha = 0.55f),
                    startAngle = 210f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Core glowing sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        primaryGlow,
                        secondaryGlow.copy(alpha = 0.75f),
                        Color(0xFF070D1D)
                    ),
                    center = Offset(center.x - baseRadius * 0.18f, center.y - baseRadius * 0.18f),
                    radius = baseRadius * 1.15f
                ),
                radius = baseRadius,
                center = center
            )
        }

        val icon = when {
            isMuted -> Icons.Rounded.MicOff
            status == AssistantStatus.LISTENING || status == AssistantStatus.SPEAKING -> Icons.Rounded.GraphicEq
            else -> Icons.Rounded.AutoAwesome
        }
        Icon(
            imageVector = icon,
            contentDescription = status.labelEn,
            tint = Color(0xFF040812),
            modifier = Modifier.size(30.dp)
        )
    }
}
