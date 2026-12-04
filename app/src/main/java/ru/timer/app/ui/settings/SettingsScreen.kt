package ru.timer.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.timer.app.App
import ru.timer.app.BuildConfig
import ru.timer.app.R
import ru.timer.app.audio.TtsStatus
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.domain.settings.AsrModel
import ru.timer.app.domain.settings.WakeWordPresets
import ru.timer.app.ui.AppViewModelFactory
import ru.timer.app.ui.components.NumberField
import ru.timer.app.voice.VoiceError
import ru.timer.app.voice.VoiceState

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val viewModel: SettingsViewModel = viewModel(
        factory = remember(container) { AppViewModelFactory(container) },
    )
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                viewModel.startVoiceTest()
            } else {
                container.voiceState.update { it.copy(error = VoiceError.PermissionDenied) }
            }
        },
    )
    val onTestVoice = {
        if (voiceState.isListening || voiceState.isModelLoading) {
            viewModel.stopVoiceTest()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceTest()
            } else {
                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    SettingsContent(
        settings = settings,
        ttsStatus = ttsStatus,
        voiceState = voiceState,
        onTtsChange = viewModel::setTtsEnabled,
        onSoundChange = viewModel::setSoundEnabled,
        onVibrationChange = viewModel::setVibrationEnabled,
        onVideoSoundChange = viewModel::setVideoSoundEnabled,
        onKeepScreenOnChange = viewModel::setKeepScreenOn,
        onAutoOffChange = viewModel::setListeningAutoOffMinutes,
        onQuickTimerChange = viewModel::setQuickTimer,
        onWakeWordChange = viewModel::setWakeWord,
        onTestVoice = onTestVoice,
        modifier = modifier,
    )
}

@Composable
private fun SettingsContent(
    settings: AppSettings,
    ttsStatus: TtsStatus,
    voiceState: VoiceState,
    onTtsChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onVideoSoundChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoOffChange: (Int) -> Unit,
    onQuickTimerChange: (Int, Int) -> Unit,
    onWakeWordChange: (String) -> Unit,
    onTestVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.screen_settings_title),
                style = MaterialTheme.typography.headlineLarge,
            )
        }

        if (ttsStatus == TtsStatus.RussianUnavailable || ttsStatus == TtsStatus.Error) {
            item {
                Text(
                    text = stringResource(R.string.settings_tts_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_signals)) {
                SwitchRow(
                    title = stringResource(R.string.settings_tts),
                    description = stringResource(R.string.settings_tts_desc),
                    checked = settings.ttsEnabled,
                    onCheckedChange = onTtsChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow(
                    title = stringResource(R.string.settings_sound),
                    description = stringResource(R.string.settings_sound_desc),
                    checked = settings.soundEnabled,
                    onCheckedChange = onSoundChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow(
                    title = stringResource(R.string.settings_vibration),
                    description = stringResource(R.string.settings_vibration_desc),
                    checked = settings.vibrationEnabled,
                    onCheckedChange = onVibrationChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SwitchRow(
                    title = stringResource(R.string.settings_video_sound),
                    description = stringResource(R.string.settings_video_sound_desc),
                    checked = settings.videoSoundEnabled,
                    onCheckedChange = onVideoSoundChange,
                )
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_screen)) {
                SwitchRow(
                    title = stringResource(R.string.settings_keep_screen_on),
                    description = stringResource(R.string.settings_keep_screen_on_desc),
                    checked = settings.keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange,
                )
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_quick_timers)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_quick_timers_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    settings.quickTimersSec.forEachIndexed { index, seconds ->
                        NumberField(
                            label = stringResource(
                                R.string.settings_quick_timer_field,
                                index + 1,
                            ),
                            value = seconds,
                            onValueChange = { onQuickTimerChange(index, it) },
                            range = 1..3600,
                            step = 5,
                            error = null,
                        )
                    }
                }
            }
        }

        item {
            WakeWordSettings(
                settings = settings,
                voiceState = voiceState,
                onWakeWordChange = onWakeWordChange,
                onTestVoice = onTestVoice,
            )
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_listening)) {
                AutoOffSelector(
                    value = settings.listeningAutoOffMinutes,
                    onValueChange = onAutoOffChange,
                )
                Text(
                    text = stringResource(R.string.settings_voice_desc, settings.wakeWord),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_model)) {
                ModelRow(
                    title = stringResource(R.string.settings_model_small),
                    description = stringResource(R.string.settings_model_small_desc),
                    status = if (settings.activeModel == AsrModel.Small) {
                        stringResource(R.string.settings_model_active)
                    } else {
                        null
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ModelRow(
                    title = stringResource(R.string.settings_model_full),
                    description = stringResource(R.string.settings_model_full_desc),
                    status = if (settings.fullModelDownloaded) {
                        stringResource(R.string.settings_model_downloaded)
                    } else {
                        stringResource(R.string.settings_model_not_available)
                    },
                )
            }
        }

        item {
            BatterySection()
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_section_about)) {
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_licenses),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.settings_releases_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_releases_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    val releasesUrl = stringResource(R.string.settings_releases_url)
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .clickable { openUrl(context, releasesUrl) }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.qr_releases),
                            contentDescription = stringResource(R.string.settings_releases_qr_desc),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = releasesUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { openUrl(context, releasesUrl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WakeWordSettings(
    settings: AppSettings,
    voiceState: VoiceState,
    onWakeWordChange: (String) -> Unit,
    onTestVoice: () -> Unit,
) {
    var custom by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }

    SettingsCard(title = stringResource(R.string.settings_section_voice)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_wake_word_current),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = settings.wakeWord,
                style = MaterialTheme.typography.headlineSmall,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WakeWordPresets.all.forEach { preset ->
                    FilterChip(
                        selected = settings.wakeWord == preset,
                        onClick = {
                            custom = preset
                            onWakeWordChange(preset)
                        },
                        label = { Text(preset) },
                    )
                }
            }

            OutlinedTextField(
                value = custom,
                onValueChange = { custom = it.take(WakeWordPresets.MAX_LENGTH) },
                label = { Text(stringResource(R.string.settings_wake_word_custom)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onWakeWordChange(custom) },
                enabled = custom.trim().isNotEmpty() && custom.trim() != settings.wakeWord,
            ) {
                Text(stringResource(R.string.settings_wake_word_apply))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onTestVoice,
                    enabled = !voiceState.isModelLoading,
                ) {
                    Text(
                        stringResource(
                            if (voiceState.isListening) {
                                R.string.settings_wake_word_stop
                            } else {
                                R.string.settings_wake_word_test
                            },
                        ),
                    )
                }
                Text(
                    text = when {
                        voiceState.isModelLoading -> stringResource(R.string.voice_status_loading)
                        voiceState.error == VoiceError.PermissionDenied ->
                            stringResource(R.string.voice_error_permission)

                        voiceState.isListening -> stringResource(R.string.voice_status_listening)
                        voiceState.lastHeard.isNotBlank() ->
                            stringResource(R.string.settings_wake_word_heard, voiceState.lastHeard)

                        else -> stringResource(R.string.settings_wake_word_not_tested)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = stringResource(R.string.settings_wake_word_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoOffSelector(
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = autoOffLabel(value)

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.padding(16.dp),
    ) {
        OutlinedTextField(
            value = currentLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.settings_auto_off)) },
            supportingText = { Text(stringResource(R.string.settings_auto_off_desc)) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            listOf(0, 15, 30, 60).forEach { minutes ->
                DropdownMenuItem(
                    text = { Text(autoOffLabel(minutes)) },
                    onClick = {
                        expanded = false
                        onValueChange(minutes)
                    },
                )
            }
        }
    }
}

@Composable
private fun autoOffLabel(minutes: Int): String = stringResource(
    when (minutes) {
        15 -> R.string.settings_auto_off_15
        30 -> R.string.settings_auto_off_30
        60 -> R.string.settings_auto_off_60
        else -> R.string.settings_auto_off_never
    },
)

@Composable
private fun ModelRow(
    title: String,
    description: String,
    status: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = status,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun BatterySection() {
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var ignoring by remember {
        mutableStateOf(
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true,
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, powerManager, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoring = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SettingsCard(title = stringResource(R.string.settings_section_battery)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.settings_battery_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_battery_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (ignoring) {
                Text(
                    text = stringResource(R.string.settings_battery_granted),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else {
                Button(
                    onClick = {
                        val request = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}"),
                        )
                        runCatching { context.startActivity(request) }
                            .onFailure {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                )
                            }
                    },
                ) {
                    Text(stringResource(R.string.settings_battery_open))
                }
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
