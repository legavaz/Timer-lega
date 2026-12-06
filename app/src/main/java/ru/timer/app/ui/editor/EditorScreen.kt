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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

    LaunchedEffect(state.saved) {
        if (state.saved) {
            viewModel.clearSaved()
            onSaved()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                text = stringResource(
                    if (state.isEditing) R.string.editor_title_edit else R.string.editor_title_new,
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            state.loadFailed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.editor_load_failed))
            }

            else -> EditorForm(
                state = state,
                onNameChange = viewModel::setName,
                onPrepareChange = viewModel::setPrepareSec,
                onWorkChange = viewModel::setWorkSec,
                onRestChange = viewModel::setRestSec,
                onAddItem = viewModel::addItem,
                onRepeatItem = viewModel::repeatItem,
                onRemoveItem = viewModel::removeItem,
                onExerciseChange = viewModel::setItemExercise,
                onCustomTiming = viewModel::setCustomTiming,
                onItemWork = viewModel::setItemWork,
                onItemPause = viewModel::setItemPause,
                onSave = viewModel::save,
            )
        }
    }
}

@Composable
private fun EditorForm(
    state: EditorUiState,
    onNameChange: (String) -> Unit,
    onPrepareChange: (Int) -> Unit,
    onWorkChange: (Int) -> Unit,
    onRestChange: (Int) -> Unit,
    onAddItem: () -> Unit,
    onRepeatItem: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onExerciseChange: (Int, Long) -> Unit,
    onCustomTiming: (Int, Boolean) -> Unit,
    onItemWork: (Int, Int) -> Unit,
    onItemPause: (Int, Int) -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.editor_field_name)) },
            singleLine = true,
            isError = state.error == ru.timer.app.domain.model.ProgramValidationError.NameBlank,
            modifier = Modifier.fillMaxWidth(),
        )
        state.error?.let { error ->
            Text(
                text = programErrorMessage(error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        NumberField(
            label = stringResource(R.string.editor_field_prepare),
            value = state.prepareSec,
            onValueChange = onPrepareChange,
            range = 0..30,
            step = 1,
        )
        NumberField(
            label = stringResource(R.string.editor_field_work),
            value = state.workSec,
            onValueChange = onWorkChange,
            range = 1..3600,
            step = 5,
        )
        NumberField(
            label = stringResource(R.string.editor_field_rest),
            value = state.restSec,
            onValueChange = onRestChange,
            range = 0..3600,
            step = 5,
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.editor_items_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAddItem) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(" " + stringResource(R.string.editor_add_item))
            }
        }

        if (state.exercises.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_no_exercises),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (state.items.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_empty_items),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        state.items.forEachIndexed { index, item ->
            ProgramItemCard(
                index = index,
                item = item,
                state = state,
                onExerciseChange = { id -> onExerciseChange(index, id) },
                onCustomTiming = { enabled -> onCustomTiming(index, enabled) },
                onWorkChange = { value -> onItemWork(index, value) },
                onPauseChange = { value -> onItemPause(index, value) },
                onRepeat = { onRepeatItem(index) },
                onRemove = { onRemoveItem(index) },
            )
        }

        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.editor_save_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(
            onClick = onSave,
            enabled = !state.isSaving && state.items.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(stringResource(R.string.action_save))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ProgramItemCard(
    index: Int,
    item: ProgramItemDraft,
    state: EditorUiState,
    onExerciseChange: (Long) -> Unit,
    onCustomTiming: (Boolean) -> Unit,
    onWorkChange: (Int) -> Unit,
    onPauseChange: (Int) -> Unit,
    onRepeat: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val work = if (item.customTiming) item.workSec else state.workSec
    val pause = if (item.customTiming) {
        item.pauseBeforeSec
    } else if (index == 0) {
        state.prepareSec
    } else {
        state.restSec
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "%02d".format(index + 1),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = item.exercise?.name
                                ?: stringResource(R.string.editor_choose_exercise),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        state.exercises.forEach { exercise ->
                            DropdownMenuItem(
                                text = { Text(exercise.name) },
                                onClick = {
                                    menuOpen = false
                                    onExerciseChange(exercise.id)
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.editor_work_short) + ": $work с",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = (if (index == 0) {
                        stringResource(R.string.editor_prepare_pause)
                    } else {
                        stringResource(R.string.editor_rest_pause)
                    }) + ": $pause с",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onCustomTiming(!item.customTiming) }) {
                    Text(
                        text = if (item.customTiming) "✓ " else "",
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(stringResource(R.string.editor_custom_timing))
                }
                IconButton(onClick = onRepeat) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.editor_repeat_item))
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.editor_remove_item))
                }
            }

            if (item.customTiming) {
                NumberField(
                    label = stringResource(R.string.editor_work_short) + ", с",
                    value = item.workSec,
                    onValueChange = onWorkChange,
                    range = 1..3600,
                    step = 5,
                )
                NumberField(
                    label = stringResource(R.string.editor_pause_short) + ", с",
                    value = item.pauseBeforeSec,
                    onValueChange = onPauseChange,
                    range = 0..3600,
                    step = 5,
                )
            }
        }
    }
}
