package com.hereip.herelist.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Semi-transparent Material Design 3 Expressive geometric/organic shapes in the background.
 * Shapes are precomputed once and animated purely in Canvas draw phase (zero recomposition per frame).
 */
@Composable
fun Md3ExpressiveBackdrop(
    enabled: Boolean,
    opacity: Float,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    primaryShapeColor: Color = MaterialTheme.colorScheme.primaryContainer,
    secondaryShapeColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    tertiaryShapeColor: Color = MaterialTheme.colorScheme.tertiaryContainer,
    accentShapeColor: Color = MaterialTheme.colorScheme.primary
) {
    if (!enabled || opacity <= 0.01f) return

    val flowerUnitPath = remember { buildUnitScallopedFlowerPath(lobes = 8, depth = 0.16f) }
    val cloverUnitPath = remember { buildUnitScallopedFlowerPath(lobes = 4, depth = 0.22f) }

    val phaseState: State<Float> = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "md3-backdrop")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "md3-backdrop-phase"
        )
    } else {
        rememberUpdatedState(0.15f)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val phase = phaseState.value
        val minDim = min(size.width, size.height)
        val angle = phase * 360f
        val driftX = sin(phase * 2f * PI.toFloat()) * minDim * 0.03f
        val driftY = cos(phase * 2f * PI.toFloat()) * minDim * 0.025f

        val flowerRadius = minDim * 0.28f
        val flowerX = size.width * 0.86f + driftX
        val flowerY = size.height * 0.16f - driftY
        withTransform({
            translate(left = flowerX, top = flowerY)
            rotate(degrees = angle * 0.35f, pivot = Offset.Zero)
            scale(scaleX = flowerRadius, scaleY = flowerRadius, pivot = Offset.Zero)
        }) {
            drawPath(
                path = flowerUnitPath,
                color = primaryShapeColor.copy(alpha = (opacity * 1.15f).coerceIn(0f, 0.55f))
            )
        }

        val pillCenter = Offset(
            x = size.width * 0.10f - driftX * 0.8f,
            y = size.height * 0.52f + driftY
        )
        rotate(degrees = -22f + sin(phase * 2f * PI.toFloat()) * 6f, pivot = pillCenter) {
            val w = minDim * 0.42f
            val h = minDim * 0.24f
            drawRoundRect(
                color = secondaryShapeColor.copy(alpha = opacity.coerceIn(0f, 0.5f)),
                topLeft = Offset(pillCenter.x - w / 2f, pillCenter.y - h / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(h * 0.48f, h * 0.48f)
            )
        }

        val cloverRadius = minDim * 0.23f
        val cloverX = size.width * 0.78f - driftX * 0.6f
        val cloverY = size.height * 0.84f + driftY * 0.8f
        withTransform({
            translate(left = cloverX, top = cloverY)
            rotate(degrees = -angle * 0.25f + 18f, pivot = Offset.Zero)
            scale(scaleX = cloverRadius, scaleY = cloverRadius, pivot = Offset.Zero)
        }) {
            drawPath(
                path = cloverUnitPath,
                color = tertiaryShapeColor.copy(alpha = (opacity * 1.05f).coerceIn(0f, 0.5f))
            )
        }

        drawCircle(
            color = accentShapeColor.copy(alpha = (opacity * 0.35f).coerceIn(0f, 0.25f)),
            radius = minDim * 0.13f,
            center = Offset(
                x = size.width * 0.22f + driftX * 0.5f,
                y = size.height * 0.18f + driftY * 0.7f
            )
        )
    }
}

private fun buildUnitScallopedFlowerPath(lobes: Int, depth: Float): Path {
    val steps = lobes * 18
    val path = Path()
    for (i in 0..steps) {
        val theta = (i.toFloat() / steps) * 2f * PI.toFloat()
        val r = 1f - depth * (0.5f - 0.5f * cos(lobes * theta))
        val x = r * cos(theta)
        val y = r * sin(theta)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
