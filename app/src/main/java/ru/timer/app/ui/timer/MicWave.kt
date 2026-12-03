package ru.timer.app.ui.timer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Живая волна микрофона: подтверждает, что приложение слышит голос.
 * Уровень 0..1 приходит из аудиопотока Vosk.
 */
@Composable
fun MicWave(
    level: Float,
    modifier: Modifier = Modifier,
) {
    val animatedLevel by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 100, easing = LinearEasing),
        label = "mic-level",
    )
    val transition = rememberInfiniteTransition(label = "mic-wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
        ),
        label = "mic-phase",
    )

    val barColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            val bars = 31
            val gap = 2.dp.toPx()
            val barWidth = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(1f)
            val minHeight = 2.dp.toPx()
            val maxHeight = size.height
            val centerY = size.height / 2f

            for (index in 0 until bars) {
                val wave = 0.25f + 0.75f * abs(sin(index * 0.55f + phase))
                val height = minHeight + (maxHeight - minHeight) * animatedLevel * wave
                drawRoundRect(
                    color = barColor.copy(alpha = 0.35f + 0.65f * animatedLevel),
                    topLeft = Offset(
                        x = index * (barWidth + gap),
                        y = centerY - height / 2f,
                    ),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
        }
    }
}
