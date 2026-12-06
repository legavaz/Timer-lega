package ru.timer.app.ui.timer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.timer.app.R
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.timer.TimerPhase
import ru.timer.app.domain.timer.TimerState
import ru.timer.app.domain.timer.formatMmSs
import java.io.File

@Composable
fun CircularTimer(
    state: TimerState,
    modifier: Modifier = Modifier,
    mediaFile: File? = null,
    mediaType: RoundMediaType? = null,
    mediaPaused: Boolean = false,
    mediaSoundEnabled: Boolean = false,
    showText: Boolean = true,
    widthFraction: Float = 0.72f,
    maxSize: Dp = 320.dp,
) {
    val targetProgress = if (state.phaseDurationMs > 0L) {
        (1f - state.remainingMs.toFloat() / state.phaseDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 250, easing = LinearEasing),
        label = "timer-progress",
    )

    val accent = when (state.phase) {
        TimerPhase.Work -> MaterialTheme.colorScheme.primary
        TimerPhase.Rest -> MaterialTheme.colorScheme.secondary
        TimerPhase.Prepare -> MaterialTheme.colorScheme.primary
        TimerPhase.Finished -> MaterialTheme.colorScheme.secondary
        TimerPhase.Idle -> MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = modifier
            .widthIn(max = maxSize)
            .fillMaxWidth(widthFraction)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        if (mediaFile != null && mediaType != null) {
            RoundMediaView(
                file = mediaFile,
                type = mediaType,
                paused = mediaPaused,
                soundEnabled = mediaSoundEnabled,
                modifier = Modifier
                    .fillMaxSize(0.82f)
                    .clip(CircleShape),
            )
        }

        Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            val strokeWidth = 18.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        }

        if (showText) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val fontScale = LocalDensity.current.fontScale
            val timeSize = (minOf(80f, maxWidth.value * 0.30f) / fontScale).sp
            val phaseSize = (minOf(22f, maxWidth.value * 0.10f) / fontScale).sp
            val roundSize = (minOf(18f, maxWidth.value * 0.08f) / fontScale).sp

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = formatMmSs(state.remainingSeconds),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = timeSize,
                        lineHeight = timeSize * 1.1f,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = stringResource(
                        when (state.phase) {
                            TimerPhase.Idle -> R.string.timer_phase_idle
                            TimerPhase.Prepare -> R.string.timer_phase_prepare
                            TimerPhase.Work -> R.string.timer_phase_work
                            TimerPhase.Rest -> R.string.timer_phase_rest
                            TimerPhase.Finished -> R.string.timer_phase_finished
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = phaseSize,
                        lineHeight = phaseSize * 1.2f,
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false,
                )
                if (state.totalRounds > 1 && state.phase != TimerPhase.Idle) {
                    Text(
                        text = stringResource(
                            R.string.timer_exercise,
                            state.round.coerceAtLeast(1),
                            state.totalRounds,
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = roundSize,
                            lineHeight = roundSize * 1.2f,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        }
    }
}
