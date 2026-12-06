package ru.timer.app.ui.exercise

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.timer.app.App
import ru.timer.app.R
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.TagCatalog
import ru.timer.app.domain.model.TagKind
import ru.timer.app.ui.AppViewModelFactory
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditorScreen(
    exerciseId: Long,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val viewModel: ExerciseEditorViewModel = viewModel(
        key = "exercise-$exerciseId",
        factory = remember(container, exerciseId) {
            AppViewModelFactory(container, exerciseId = exerciseId)
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mediaStorage = container.mediaStorage

    var cameraFile by remember { mutableStateOf<File?>(null) }
    val imagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(8),
    ) { uris -> viewModel.addImages(uris) }
    val gifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.addGif(uri) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = cameraFile
        cameraFile = null
        if (success && file != null) {
            viewModel.addCameraFile(file)
        } else {
            file?.delete()
        }
    }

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
                    if (state.isEditing) R.string.exercises_edit else R.string.exercises_new,
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (state.loadFailed) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.editor_load_failed))
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text(stringResource(R.string.exercise_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.description,
                onValueChange = viewModel::setDescription,
                label = { Text(stringResource(R.string.exercise_description)) },
                minLines = 4,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = stringResource(R.string.exercise_tags) +
                    " · " + stringResource(R.string.exercise_tags_optional),
                style = MaterialTheme.typography.titleSmall,
            )
            TagKind.values().forEach { kind ->
                Text(
                    text = when (kind) {
                        TagKind.PURPOSE -> "Назначение"
                        TagKind.MUSCLE -> "Группа мышц"
                        TagKind.EQUIPMENT -> "Оборудование"
                        TagKind.DIFFICULTY -> "Сложность"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TagCatalog.tags.filter { it.kind == kind }.forEach { tag ->
                        val selected = tag.slug in state.tagSlugs
                        OutlinedButton(
                            onClick = { viewModel.toggleTag(tag.slug) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp,
                                vertical = 4.dp,
                            ),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = tag.nameRu,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.exercise_media),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.exercise_media_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.media?.let { media ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    media.files.forEach { name ->
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        ) {
                            ExerciseMediaThumb(file = mediaStorage.file(name))
                            IconButton(
                                onClick = { viewModel.removeFile(name) },
                                modifier = Modifier.align(Alignment.TopEnd),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        imagesLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" " + stringResource(R.string.exercise_media_add))
                }
                OutlinedButton(
                    onClick = { gifLauncher.launch(arrayOf("image/gif")) },
                    modifier = Modifier.weight(0.7f),
                ) {
                    Text(stringResource(R.string.exercise_media_gif))
                }
            }
            OutlinedButton(
                onClick = {
                    val file = mediaStorage.createCameraFile()
                    cameraFile = file
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    cameraLauncher.launch(uri)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.exercise_media_camera))
            }
            OutlinedTextField(
                value = state.mediaIntervalSec.toString(),
                onValueChange = { value ->
                    value.toIntOrNull()?.let(viewModel::setInterval)
                },
                label = { Text(stringResource(R.string.exercise_interval)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            state.error?.let { error ->
                Text(
                    text = stringResource(
                        when (error) {
                            ExerciseEditError.TooLarge -> R.string.exercise_media_limit
                            ExerciseEditError.Unsupported -> R.string.exercise_media_unsupported
                            ExerciseEditError.Empty -> R.string.exercise_error_empty
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving && state.name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }
            Text(
                text = "",
                modifier = Modifier.height(8.dp),
            )
        }
    }
}

@Composable
private fun ExerciseMediaThumb(file: File) {
    val bitmap = remember(file.absolutePath) {
        decodeThumb(file)?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text("IMG", style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun decodeThumb(file: File): android.graphics.Bitmap? {
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 320 || bounds.outHeight / sample > 320) sample *= 2
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}
