package ru.timer.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.timer.app.App
import ru.timer.app.R
import ru.timer.app.domain.timer.formatMmSs
import ru.timer.app.ui.AppViewModelFactory
import ru.timer.app.ui.components.NumberField
import ru.timer.app.ui.components.programErrorMessage

@Composable
fun EditorScreen(
    programId: Long,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val viewModel: EditorViewModel = viewModel(
        key = "editor-$programId",
        factory = remember(container, programId) {
            AppViewModelFactory(container, editorProgramId = programId)
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showMediaEditor by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (!showMediaEditor) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
                Text(
                    text = stringResource(
                        if (state.isEditing) R.string.editor_title_edit
                        else R.string.editor_title_new,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.loadFailed -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.editor_load_failed),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            else -> {
                if (showMediaEditor) {
                    MediaEditorScreen(
                        state = state,
                        onBack = { showMediaEditor = false },
                        onAddImages = viewModel::addImages,
                        onAddVideo = viewModel::addVideo,
                        onCameraFile = viewModel::addCameraFile,
                        onRemoveFile = viewModel::removeMediaFile,
                        onIntervalChange = viewModel::setMediaInterval,
                        onClearRound = viewModel::clearRoundMedia,
                        onTitleChange = viewModel::setRoundTitle,
                        onDescriptionChange = viewModel::setRoundDescription,
                        onTagsChange = viewModel::setRoundTags,
                        onDismissError = viewModel::dismissMediaError,
                    )
                } else {
                    EditorForm(
                        state = state,
                        onNameChange = viewModel::setName,
                        onPrepareChange = viewModel::setPrepareSec,
                        onWorkChange = viewModel::setWorkSec,
                        onRestChange = viewModel::setRestSec,
                        onRoundsChange = viewModel::setRounds,
                        onSave = { viewModel.save() },
                        onOpenMedia = { showMediaEditor = true },
                    )
                }
            }
        }
    }

    if (state.orphanMediaPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOrphanPrompt,
            title = { Text(stringResource(R.string.media_orphan_title)) },
            text = { Text(stringResource(R.string.media_orphan_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissOrphanPrompt()
                        viewModel.save(dropOrphanMedia = true)
                    },
                ) {
                    Text(stringResource(R.string.media_orphan_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissOrphanPrompt) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun EditorForm(
    state: EditorUiState,
    onNameChange: (String) -> Unit,
    onPrepareChange: (Int) -> Unit,
    onWorkChange: (Int) -> Unit,
    onRestChange: (Int) -> Unit,
    onRoundsChange: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenMedia: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.editor_field_name)) },
            singleLine = true,
            isError = state.nameError != null,
            supportingText = state.nameError?.let { error ->
                { Text(programErrorMessage(error)) }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        NumberField(
            label = stringResource(R.string.editor_field_work),
            value = state.workSec,
            onValueChange = onWorkChange,
            range = 1..3600,
            step = 5,
            error = state.workError,
        )

        NumberField(
            label = stringResource(R.string.editor_field_rest),
            value = state.restSec,
            onValueChange = onRestChange,
            range = 0..3600,
            step = 5,
            error = state.restError,
        )

        NumberField(
            label = stringResource(R.string.editor_field_rounds),
            value = state.rounds,
            onValueChange = onRoundsChange,
            range = 1..99,
            step = 1,
            error = state.roundsError,
        )

        NumberField(
            label = stringResource(R.string.editor_field_prepare),
            value = state.prepareSec,
            onValueChange = onPrepareChange,
            range = 0..30,
            step = 1,
            error = state.prepareError,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Text(
                text = stringResource(
                    R.string.editor_total,
                    formatMmSs(state.totalDurationSec),
                ),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(18.dp),
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.editor_media_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (state.mediaFileCount == 0) {
                        stringResource(R.string.editor_media_empty)
                    } else {
                        stringResource(
                            R.string.editor_media_summary,
                            state.mediaRoundCount,
                            state.mediaFileCount,
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onOpenMedia,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(
                            if (state.mediaFileCount == 0) {
                                R.string.editor_media_add
                            } else {
                                R.string.editor_media_edit
                            },
                        ),
                    )
                }
            }
        }

        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.editor_save_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Button(
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(R.string.action_save))
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}
