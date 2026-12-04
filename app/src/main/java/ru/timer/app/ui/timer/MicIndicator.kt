package ru.timer.app.ui.timer

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun MicIndicator(
    active: Boolean,
    loading: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "mic-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mic-pulse-alpha",
    )
    val accent = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val background = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Box(
        modifier = modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(background)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val capsuleWidth = w * 0.34f
            val capsuleHeight = h * 0.50f
            val capsuleLeft = (w - capsuleWidth) / 2f
            val capsuleTop = h * 0.08f

            drawRoundRect(
                color = accent,
                topLeft = Offset(capsuleLeft, capsuleTop),
                size = Size(capsuleWidth, capsuleHeight),
                cornerRadius = CornerRadius(capsuleWidth / 2f),
                style = if (active) {
                    androidx.compose.ui.graphics.drawscope.Fill
                } else {
                    Stroke(width = 2.dp.toPx())
                },
            )
            drawArc(
                color = accent,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.22f, h * 0.30f),
                size = Size(w * 0.56f, h * 0.38f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            drawLine(
                color = accent,
                start = Offset(w * 0.5f, h * 0.68f),
                end = Offset(w * 0.5f, h * 0.84f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = accent,
                start = Offset(w * 0.34f, h * 0.86f),
                end = Offset(w * 0.66f, h * 0.86f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            if (active && !loading) {
                drawCircle(
                    color = Color.White.copy(alpha = pulse * 0.5f),
                    radius = w * 0.48f,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
    }
}
