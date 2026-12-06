package ru.timer.app.ui.timer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.timer.app.App
import ru.timer.app.R
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ProgramItem
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.model.TagCatalog
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.domain.timer.TimerPhase
import ru.timer.app.domain.timer.TimerState
import ru.timer.app.domain.timer.formatMmSs
import ru.timer.app.ui.AppViewModelFactory
import ru.timer.app.ui.theme.TimerTheme
import ru.timer.app.ui.util.findActivity
import ru.timer.app.voice.VoiceError
import ru.timer.app.voice.VoiceState
import java.io.File

@Composable
fun TimerScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val viewModel: TimerViewModel = viewModel(
        factory = remember(container) { AppViewModelFactory(container) },
    )

    val state by viewModel.timerState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedProgram by viewModel.selectedProgram.collectAsStateWithLifecycle()
    val runtimeItems by viewModel.runtimeItems.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceLevel by viewModel.voiceLevel.collectAsStateWithLifecycle()
    val ttsSpeaking by viewModel.ttsSpeaking.collectAsStateWithLifecycle()

    var showVoiceWarning by remember { mutableStateOf(false) }
    var showNotificationDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) showNotificationDenied = true
        },
    )
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                showVoiceWarning = true
            } else {
                container.voiceState.update { it.copy(error = VoiceError.PermissionDenied) }
            }
        },
    )

    val requestNotificationsIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    SetKeepScreenOn(enabled = settings.keepScreenOn && state.isActive)

    TimerContent(
        state = state,
        selectedProgram = selectedProgram,
        runtimeItems = runtimeItems,
        voiceState = voiceState,
        voiceLevel = voiceLevel,
        ttsSpeaking = ttsSpeaking,
        quickTimers = settings.quickTimersSec,
        videoSoundEnabled = settings.videoSoundEnabled,
        onStartQuick = { seconds ->
            requestNotificationsIfNeeded()
            viewModel.startQuickTimer(seconds)
        },
        onStart = {
            requestNotificationsIfNeeded()
            val timer = viewModel.timerState.value
            val program = selectedProgram
            when {
                timer.isFinished && timer.isQuickTimer -> viewModel.startLastQuickTimer()
                timer.isFinished && !timer.isQuickTimer -> {
                    if (program != null) {
                        viewModel.startProgram(program)
                    } else {
                        viewModel.startLastQuickTimer()
                    }
                }

                program != null -> viewModel.startProgram(program)
                else -> viewModel.startLastQuickTimer()
            }
        },
        onTogglePause = viewModel::togglePause,
        onSkip = viewModel::skip,
        onStop = viewModel::stop,
        onAdd15 = { viewModel.addSeconds(15) },
        onAddRound = viewModel::addRound,
        onVoiceToggle = { enabled ->
            if (!enabled) {
                viewModel.stopListening()
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    showVoiceWarning = true
                } else {
                    microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
        modifier = modifier,
    )

    if (showVoiceWarning) {
        AlertDialog(
            onDismissRequest = { showVoiceWarning = false },
            title = { Text(stringResource(R.string.voice_battery_title)) },
            text = { Text(stringResource(R.string.voice_battery_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showVoiceWarning = false
                        viewModel.startListening()
                    },
                ) {
                    Text(stringResource(R.string.action_enable))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceWarning = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showNotificationDenied) {
        AlertDialog(
            onDismissRequest = { showNotificationDenied = false },
            title = { Text(stringResource(R.string.notification_permission_title)) },
            text = { Text(stringResource(R.string.notification_permission_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationDenied = false
                        openAppSettings(context)
                    },
                ) {
                    Text(stringResource(R.string.action_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationDenied = false }) {
                    Text(stringResource(R.string.action_later))
                }
            },
        )
    }
}

@Composable
private fun TimerContent(
    state: TimerState,
    selectedProgram: WorkoutProgram?,
    runtimeItems: Map<Int, ProgramItem>,
    voiceState: VoiceState,
    voiceLevel: Float,
    ttsSpeaking: Boolean,
    quickTimers: List<Int>,
    videoSoundEnabled: Boolean,
    onStartQuick: (Int) -> Unit,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onAdd15: () -> Unit,
    onAddRound: () -> Unit,
    onVoiceToggle: (Boolean) -> Unit,
    landscape: Boolean,
    modifier: Modifier = Modifier,
) {
    if (landscape) {
        TimerLandscapeContent(
            state = state,
            selectedProgram = selectedProgram,
            runtimeItems = runtimeItems,
            voiceState = voiceState,
            voiceLevel = voiceLevel,
            ttsSpeaking = ttsSpeaking,
            quickTimers = quickTimers,
            videoSoundEnabled = videoSoundEnabled,
            onStartQuick = onStartQuick,
            onStart = onStart,
            onTogglePause = onTogglePause,
            onSkip = onSkip,
            onStop = onStop,
            onAdd15 = onAdd15,
            onAddRound = onAddRound,
            onVoiceToggle = onVoiceToggle,
            modifier = modifier,
        )
        return
    }
    val startLabel = when {
        state.isRunning && state.isPaused -> stringResource(R.string.action_resume)
        state.isRunning -> stringResource(R.string.action_pause)
        else -> stringResource(R.string.action_start)
    }
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val trainingName = when {
            state.isQuickTimer -> stringResource(R.string.timer_quick_title)
            state.programName.isNotBlank() -> state.programName
            selectedProgram != null -> selectedProgram.name
            else -> stringResource(R.string.timer_quick_title)
        }
        Text(
            text = trainingName,
            style = MaterialTheme.typography.titleLarge,
            color = if (state.phase != ru.timer.app.domain.timer.TimerPhase.Idle) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        val currentItem = itemForRound(state, selectedProgram, runtimeItems, next = false)
        val nextItem = itemForRound(state, selectedProgram, runtimeItems, next = true)
        val roundMedia = if (!state.isQuickTimer && state.phase == TimerPhase.Work) {
            currentItem?.exercise?.media
        } else {
            null
        }
        val headerItem = if (
            state.phase == TimerPhase.Prepare || state.phase == TimerPhase.Rest
        ) {
            nextItem
        } else {
            currentItem
        }
        val infoTitle = headerItem?.exercise?.name
        val infoTags = headerItem?.exercise?.tagSlugs?.map { TagCatalog.label(it) }
        val showDescription = (
            state.phase == TimerPhase.Prepare || state.phase == TimerPhase.Rest
            ) && !nextItem?.exercise?.description.isNullOrBlank()

        if (!infoTitle.isNullOrBlank()) {
            Text(
                text = infoTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!infoTags.isNullOrEmpty()) {
            Text(
                text = infoTags.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val mediaName = roundMedia?.let { media ->
            val elapsed = ((state.phaseDurationMs - state.remainingMs) / 1_000L)
                .toInt()
                .coerceAtLeast(0)
            if (media.type == RoundMediaType.Images) {
                media.files.getOrNull(media.imageIndexAt(elapsed))
            } else {
                media.files.firstOrNull()
            }
        }
        val mediaFile = mediaName?.let { File(context.filesDir, "programs/media/$it") }

        if (roundMedia != null) {
            Text(
                text = formatMmSs(state.remainingSeconds),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(4.dp))
        }

        CircularTimer(
            state = state,
            mediaFile = mediaFile,
            mediaType = roundMedia?.type,
            mediaPaused = state.isPaused,
            mediaSoundEnabled = videoSoundEnabled,
            showText = roundMedia == null,
        )

        if (roundMedia != null) {
            Text(
                text = stringResource(
                    when (state.phase) {
                        TimerPhase.Work -> R.string.timer_phase_work
                        TimerPhase.Rest -> R.string.timer_phase_rest
                        TimerPhase.Prepare -> R.string.timer_phase_prepare
                        TimerPhase.Finished -> R.string.timer_phase_finished
                        TimerPhase.Idle -> R.string.timer_phase_idle
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (state.totalRounds > 1) {
                Text(
                    text = stringResource(
                        R.string.timer_exercise,
                        if (state.phase == TimerPhase.Rest) {
                            (state.round + 1).coerceAtMost(state.totalRounds)
                        } else {
                            state.round.coerceAtLeast(1)
                        },
                        state.totalRounds,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isActive && state.totalRounds > 1) {
            Text(
                text = stringResource(
                    R.string.timer_total_left,
                    formatMmSs(state.totalRemainingSeconds),
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (showDescription) {
            key(state.phase, state.round) {
                RoundDescriptionPanel(
                    exercise = nextItem!!.exercise,
                    remainingMs = state.remainingMs,
                    paused = state.isPaused,
                    compact = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = {
                    if (state.isRunning) onTogglePause() else onStart()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Text(startLabel, style = MaterialTheme.typography.titleMedium)
            }
            FilledTonalButton(
                onClick = onSkip,
                enabled = state.isRunning,
                modifier = Modifier.height(56.dp),
            ) {
                Text(stringResource(R.string.action_skip))
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onAdd15,
                enabled = state.isRunning,
                modifier = Modifier.weight(0.9f),
            ) {
                Text(
                    stringResource(R.string.action_add_15),
                    maxLines = 1,
                )
            }
            OutlinedButton(
                onClick = onAddRound,
                enabled = state.isRunning,
                modifier = Modifier.weight(1.2f),
            ) {
                Text(
                    stringResource(R.string.timer_repeat),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = onStop,
                enabled = state.phase != ru.timer.app.domain.timer.TimerPhase.Idle,
                modifier = Modifier.weight(0.9f),
            ) {
                Text(
                    stringResource(R.string.action_stop),
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.timer_quick_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickTimers.take(4).forEach { seconds ->
                AssistChip(
                    onClick = { onStartQuick(seconds) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(
                            text = quickTimerLabel(seconds),
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        val voiceStatus = voiceStatusText(voiceState, ttsSpeaking)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = voiceState.isListening || voiceState.isModelLoading,
                    enabled = !voiceState.isModelLoading,
                    role = Role.Switch,
                    onValueChange = onVoiceToggle,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                MicIndicator(
                    active = voiceState.isListening,
                    loading = voiceState.isModelLoading,
                    contentDescription = stringResource(R.string.voice_title),
                )
                if (voiceStatus.isNotBlank()) {
                    Text(
                        text = voiceStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            voiceState.error != null -> MaterialTheme.colorScheme.error
                            voiceState.isListening && ttsSpeaking ->
                                MaterialTheme.colorScheme.primary

                            voiceState.isListening -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (voiceState.isModelLoading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .width(22.dp)
                        .height(22.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
            }
            Switch(
                checked = voiceState.isListening || voiceState.isModelLoading,
                onCheckedChange = null,
                enabled = !voiceState.isModelLoading,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }

        if (voiceState.error != null) {
            TextButton(
                onClick = {
                    if (voiceState.error == VoiceError.PermissionDenied) {
                        openAppSettings(context)
                    } else {
                        onVoiceToggle(true)
                    }
                },
            ) {
                Text(
                    stringResource(
                        if (voiceState.error == VoiceError.PermissionDenied) {
                            R.string.voice_error_open_settings
                        } else {
                            R.string.voice_error_retry
                        },
                    ),
                )
            }
        }

        if (voiceState.isListening) {
            Spacer(Modifier.height(6.dp))
            MicWave(
                level = voiceLevel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TimerLandscapeContent(
    state: TimerState,
    selectedProgram: WorkoutProgram?,
    runtimeItems: Map<Int, ProgramItem>,
    voiceState: VoiceState,
    voiceLevel: Float,
    ttsSpeaking: Boolean,
    quickTimers: List<Int>,
    videoSoundEnabled: Boolean,
    onStartQuick: (Int) -> Unit,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onAdd15: () -> Unit,
    onAddRound: () -> Unit,
    onVoiceToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val trainingName = when {
        state.isQuickTimer -> stringResource(R.string.timer_quick_title)
        state.programName.isNotBlank() -> state.programName
        selectedProgram != null -> selectedProgram.name
        else -> stringResource(R.string.timer_quick_title)
    }
    val currentItem = itemForRound(state, selectedProgram, runtimeItems, next = false)
    val nextItem = itemForRound(state, selectedProgram, runtimeItems, next = true)
    val headerItem = if (
        state.phase == TimerPhase.Prepare || state.phase == TimerPhase.Rest
    ) {
        nextItem
    } else {
        currentItem
    }
    val infoTitle = headerItem?.exercise?.name
    val infoTags = headerItem?.exercise?.tagSlugs?.map { TagCatalog.label(it) }
    val descriptionExercise = if (
        state.phase == TimerPhase.Prepare || state.phase == TimerPhase.Rest
    ) {
        nextItem?.exercise?.takeIf { it.description.isNotBlank() }
    } else {
        null
    }
    val media = if (descriptionExercise != null) {
        null
    } else {
        currentMediaFile(context, currentItem, state)
    }
    val startLabel = when {
        state.isRunning && state.isPaused -> stringResource(R.string.action_resume)
        state.isRunning -> stringResource(R.string.action_pause)
        else -> stringResource(R.string.action_start)
    }
    val voiceStatus = voiceStatusText(voiceState, ttsSpeaking)

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (descriptionExercise != null) {
                key(state.phase, state.round) {
                    RoundDescriptionPanel(
                        exercise = descriptionExercise,
                        remainingMs = state.remainingMs,
                        paused = state.isPaused,
                        compact = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                    )
                }
            } else if (media != null) {
                RoundMediaView(
                    file = media.first,
                    type = media.second,
                    paused = state.isPaused,
                    soundEnabled = videoSoundEnabled,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CircularTimer(
                    state = state,
                    modifier = Modifier.padding(12.dp),
                    widthFraction = 0.92f,
                    maxSize = 300.dp,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = trainingName,
                style = MaterialTheme.typography.titleLarge,
                color = if (state.phase != TimerPhase.Idle) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!infoTitle.isNullOrBlank()) {
                Text(
                    text = infoTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!infoTags.isNullOrEmpty()) {
                Text(
                    text = infoTags.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (media != null || descriptionExercise != null) {
                Spacer(Modifier.height(4.dp))
                CircularTimer(
                    state = state,
                    widthFraction = 0.94f,
                    maxSize = 120.dp,
                )
            }

            if (state.totalRounds > 1) {
                Text(
                    text = stringResource(
                        R.string.timer_exercise,
                        if (state.phase == TimerPhase.Rest) {
                            (state.round + 1).coerceAtMost(state.totalRounds)
                        } else {
                            state.round.coerceAtLeast(1)
                        },
                        state.totalRounds,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.isActive && state.totalRounds > 1) {
                Text(
                    text = stringResource(
                        R.string.timer_total_left,
                        formatMmSs(state.totalRemainingSeconds),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        if (state.isRunning) onTogglePause() else onStart()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text(startLabel, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onSkip,
                    enabled = state.isRunning,
                    modifier = Modifier.height(52.dp),
                ) {
                    Text(stringResource(R.string.action_skip), maxLines = 1)
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAdd15,
                    enabled = state.isRunning,
                    modifier = Modifier.weight(0.9f),
                ) {
                    Text(stringResource(R.string.action_add_15), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onAddRound,
                    enabled = state.isRunning,
                    modifier = Modifier.weight(1.2f),
                ) {
                    Text(stringResource(R.string.timer_repeat), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onStop,
                    enabled = state.phase != TimerPhase.Idle,
                    modifier = Modifier.weight(0.9f),
                ) {
                    Text(stringResource(R.string.action_stop), maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.timer_quick_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                quickTimers.take(4).forEach { seconds ->
                    AssistChip(
                        onClick = { onStartQuick(seconds) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                text = quickTimerLabel(seconds),
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = voiceState.isListening || voiceState.isModelLoading,
                        enabled = !voiceState.isModelLoading,
                        role = Role.Switch,
                        onValueChange = onVoiceToggle,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MicIndicator(
                    active = voiceState.isListening,
                    loading = voiceState.isModelLoading,
                    contentDescription = stringResource(R.string.voice_title),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                ) {
                    if (voiceStatus.isNotBlank()) {
                        Text(
                            text = voiceStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                voiceState.error != null -> MaterialTheme.colorScheme.error
                                voiceState.isListening -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (voiceState.isModelLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(20.dp).height(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Switch(
                    checked = voiceState.isListening || voiceState.isModelLoading,
                    onCheckedChange = null,
                    enabled = !voiceState.isModelLoading,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }

            if (voiceState.error != null) {
                TextButton(
                    onClick = {
                        if (voiceState.error == VoiceError.PermissionDenied) {
                            openAppSettings(context)
                        } else {
                            onVoiceToggle(true)
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (voiceState.error == VoiceError.PermissionDenied) {
                                R.string.voice_error_open_settings
                            } else {
                                R.string.voice_error_retry
                            },
                        ),
                    )
                }
            }

            if (voiceState.isListening) {
                MicWave(
                    level = voiceLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun itemForRound(
    state: TimerState,
    program: WorkoutProgram?,
    runtime: Map<Int, ProgramItem>,
    next: Boolean,
): ProgramItem? {
    if (state.isQuickTimer) return null
    val round = if (next) {
        when (state.phase) {
            TimerPhase.Prepare -> 1
            TimerPhase.Rest -> state.round + 1
            else -> state.round
        }
    } else {
        state.round
    }.coerceAtLeast(1)
    return program?.items?.getOrNull(round - 1) ?: runtime[round]
}

/** Описание упражнения с плавной автопрокруткой под длительность фазы. */
@Composable
private fun RoundDescriptionPanel(
    exercise: Exercise,
    remainingMs: Long,
    paused: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(exercise.description, paused, scroll.maxValue) {
        if (paused) return@LaunchedEffect
        if (scroll.maxValue > scroll.value && remainingMs > 0) {
            scroll.animateScrollTo(
                value = scroll.maxValue,
                animationSpec = tween(
                    durationMillis = remainingMs.toInt().coerceAtLeast(1),
                    easing = LinearEasing,
                ),
            )
        }
    }

    val bodyStyle = if (compact) {
        MaterialTheme.typography.bodyMedium.copy(fontSize = 17.sp, lineHeight = 24.sp)
    } else {
        MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp, lineHeight = 31.sp)
    }

    Column(
        modifier = modifier
            .then(if (compact) Modifier.heightIn(max = 220.dp) else Modifier)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.timer_exercise_description),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = exercise.description,
            style = bodyStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

private fun currentMediaFile(
    context: Context,
    item: ProgramItem?,
    state: TimerState,
): Pair<File, RoundMediaType>? {
    if (state.isQuickTimer || state.phase != TimerPhase.Work) return null
    val media = item?.exercise?.media ?: return null
    val elapsed = ((state.phaseDurationMs - state.remainingMs) / 1_000L)
        .toInt()
        .coerceAtLeast(0)
    val name = if (media.type == RoundMediaType.Images) {
        media.files.getOrNull(media.imageIndexAt(elapsed))
    } else {
        media.files.firstOrNull()
    } ?: return null
    return File(context.filesDir, "programs/media/$name") to media.type
}

@Composable
private fun quickTimerLabel(seconds: Int): String =
    if (seconds >= 60 && seconds % 60 == 0) {
        stringResource(R.string.timer_quick_minutes, seconds / 60)
    } else {
        stringResource(R.string.timer_quick_seconds, seconds)
    }

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    context.startActivity(intent)
}

@Composable
private fun voiceStatusText(voiceState: VoiceState, ttsSpeaking: Boolean): String = when {
    voiceState.isModelLoading -> stringResource(R.string.voice_status_loading)
    voiceState.error == VoiceError.PermissionDenied ->
        stringResource(R.string.voice_error_permission)

    voiceState.error == VoiceError.ModelLoadFailed ->
        stringResource(R.string.voice_error_model)

    voiceState.error == VoiceError.AudioInitFailed ->
        stringResource(R.string.voice_error_audio)

    voiceState.isListening && ttsSpeaking -> stringResource(R.string.voice_status_speaking)
    voiceState.isListening -> stringResource(R.string.voice_status_listening)
    else -> ""
}

@Composable
private fun SetKeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        val window = view.context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D1117)
@Composable
private fun TimerContentPreview() {
    TimerTheme {
        TimerContent(
            state = TimerState(
                phase = ru.timer.app.domain.timer.TimerPhase.Work,
                round = 2,
                totalRounds = 3,
                remainingMs = 18_000L,
                phaseDurationMs = 30_000L,
                isRunning = true,
                totalRemainingMs = 78_000L,
            ),
            selectedProgram = null,
            runtimeItems = emptyMap(),
            voiceState = VoiceState(),
            voiceLevel = 0f,
            ttsSpeaking = false,
            quickTimers = listOf(30, 60, 300, 600),
            videoSoundEnabled = false,
            onStartQuick = {},
            onStart = {},
            onTogglePause = {},
            onSkip = {},
            onStop = {},
            onAdd15 = {},
            onAddRound = {},
            onVoiceToggle = {},
            landscape = false,
        )
    }
}

