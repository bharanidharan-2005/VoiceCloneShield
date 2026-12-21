package com.voxaegis.app.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voxaegis.app.presentation.theme.CardSurface
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.PrimaryBlue
import com.voxaegis.app.presentation.theme.VioletAccent

@Composable
fun VoxAegisLogo(
    size: Dp = 72.dp,
    animated: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "voxaegis_wave")
    val waveFactor by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_amplitude"
    )
    val scale = if (animated) waveFactor else 1f

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "VoxAegis Shield and Voice Wave Logo" }
    ) {
        val w = this.size.width
        val h = this.size.height

        val shieldPath = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.24f)
            lineTo(w * 0.86f, h * 0.50f)
            cubicTo(
                w * 0.86f, h * 0.72f,
                w * 0.70f, h * 0.87f,
                w * 0.50f, h * 0.94f
            )
            cubicTo(
                w * 0.30f, h * 0.87f,
                w * 0.14f, h * 0.72f,
                w * 0.14f, h * 0.50f
            )
            lineTo(w * 0.14f, h * 0.24f)
            close()
        }

        drawPath(path = shieldPath, color = CardSurface)
        drawPath(
            path = shieldPath,
            brush = Brush.linearGradient(
                colors = listOf(ElectricBlue, PrimaryBlue, VioletAccent)
            ),
            style = Stroke(
                width = w * 0.055f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        val bars = listOf(
            Triple(0.32f, 0.12f, VioletAccent),
            Triple(0.41f, 0.22f * scale, ElectricBlue),
            Triple(0.50f, 0.30f, PrimaryBlue),
            Triple(0.59f, 0.22f * scale, ElectricBlue),
            Triple(0.68f, 0.12f, VioletAccent)
        )
        val centerY = h * 0.52f
        bars.forEach { (xRatio, halfHeightRatio, color) ->
            val halfH = h * halfHeightRatio
            drawLine(
                color = color,
                start = Offset(w * xRatio, centerY - halfH),
                end = Offset(w * xRatio, centerY + halfH),
                strokeWidth = w * 0.052f,
                cap = StrokeCap.Round
            )
        }
    }
}
