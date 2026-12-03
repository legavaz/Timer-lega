package ru.timer.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ru.timer.app.MainActivity
import ru.timer.app.R
import ru.timer.app.domain.timer.TimerPhase
import ru.timer.app.domain.timer.TimerState
import ru.timer.app.domain.timer.formatMmSs

/** Построение foreground-уведомления тренировки. */
class Notifications(private val context: Context) {

    fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(
        state: TimerState,
        isListening: Boolean,
        isModelLoading: Boolean,
        microphoneAction: Boolean,
    ): Notification {
        val phaseLabel = when (state.phase) {
            TimerPhase.Prepare -> context.getString(R.string.notification_phase_prepare)
            TimerPhase.Work -> context.getString(R.string.notification_phase_work)
            TimerPhase.Rest -> context.getString(R.string.notification_phase_rest)
            TimerPhase.Finished -> context.getString(R.string.notification_phase_finished)
            TimerPhase.Idle -> context.getString(R.string.timer_preview_stage)
        }

        val title = when {
            state.programName.isNotBlank() -> state.programName
            state.isQuickTimer -> context.getString(R.string.notification_title_quick)
            state.phase == TimerPhase.Idle && (isListening || isModelLoading) ->
                context.getString(R.string.app_name)

            else -> context.getString(R.string.notification_title_program)
        }

        val text = when {
            state.isFinished -> context.getString(R.string.notification_finished)
            state.isPaused -> context.getString(
                R.string.notification_content,
                context.getString(R.string.notification_action_pause),
                formatMmSs(state.remainingSeconds),
            )

            state.phase != TimerPhase.Idle -> context.getString(
                R.string.notification_content,
                phaseLabel,
                formatMmSs(state.remainingSeconds),
            )

            isModelLoading -> context.getString(R.string.notification_model_loading)
            isListening -> context.getString(R.string.notification_listening)
            else -> context.getString(
                R.string.notification_content,
                phaseLabel,
                formatMmSs(state.remainingSeconds),
            )
        }

        val subText = if (!state.isFinished && state.totalRounds > 1) {
            context.getString(R.string.notification_round, state.round, state.totalRounds)
        } else {
            null
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent())
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(!state.isFinished || isListening || isModelLoading)
            .setAutoCancel(state.isFinished && !isListening && !isModelLoading)

        if (subText != null) {
            builder.setSubText(subText)
        }

        if (state.isRunning && !state.isFinished) {
            builder.addAction(
                if (state.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                context.getString(
                    if (state.isPaused) R.string.notification_action_resume
                    else R.string.notification_action_pause,
                ),
                actionIntent(WorkoutService.ACTION_TOGGLE_PAUSE, REQUEST_PAUSE),
            )
            builder.addAction(
                android.R.drawable.ic_media_next,
                context.getString(R.string.notification_action_skip),
                actionIntent(WorkoutService.ACTION_SKIP, REQUEST_SKIP),
            )
        }

        if (state.phase != TimerPhase.Idle) {
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.notification_action_stop),
                actionIntent(WorkoutService.ACTION_STOP, REQUEST_STOP),
            )
        }

        if (microphoneAction) {
            builder.addAction(
                android.R.drawable.ic_btn_speak_now,
                context.getString(R.string.notification_action_microphone),
                actionIntent(WorkoutService.ACTION_TOGGLE_MICROPHONE, REQUEST_MICROPHONE),
            )
        }

        return builder.build()
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CONTENT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WorkoutService::class.java).setAction(action)
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "workout"
        const val NOTIFICATION_ID = 1001

        private const val REQUEST_CONTENT = 10
        private const val REQUEST_PAUSE = 11
        private const val REQUEST_SKIP = 12
        private const val REQUEST_STOP = 13
        private const val REQUEST_MICROPHONE = 14
    }
}
