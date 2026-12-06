package ru.timer.app.ui.editor

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import ru.timer.app.App
import ru.timer.app.R
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.domain.model.RoundInfo
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.RoundMediaType
import java.io.File

private enum class PickerAction { Images, Video }

@Composable
fun MediaEditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onAddImages: (Int, List<Uri>) -> Unit,
    onAddVideo: (Int, Uri) -> Unit,
    onCameraFile: (Int, File) -> Unit,
    onRemoveFile: (Int, String) -> Unit,
    onIntervalChange: (Int, Int) -> Unit,
    onClearRound: (Int) -> Unit,
    onTitleChange: (Int, String) -> Unit,
    onDescriptionChange: (Int, String) -> Unit,
    onTagsChange: (Int, List<String>) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val mediaStorage = container.mediaStorage
    val rounds = state.rounds.coerceAtLeast(1)

    var pendingAction by remember { mutableStateOf<Pair<Int, PickerAction>?>(null) }
    var pickImagesRound by remember { mutableStateOf<Int?>(null) }
    var pickVideoRound by remember { mutableStateOf<Int?>(null) }
    var cameraRound by remember { mutableStateOf<Int?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    val imagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20),
        onResult = { uris ->
            val round = pickImagesRound
            pickImagesRound = null
            if (round != null && uris.isNotEmpty()) onAddImages(round, uris)
        },
    )
    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            val round = pickVideoRound
            pickVideoRound = null
            if (round != null && uri != null) onAddVideo(round, uri)
        },
    )
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val round = cameraRound
            val file = cameraFile
            cameraRound = null
            cameraFile = null
            if (success && round != null && file != null) {
                onCameraFile(round, file)
            } else {
                file?.delete()
            }
        },
    )

    fun launchImages(round: Int) {
        pickImagesRound = round
        imagesLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun launchVideo(round: Int) {
        pickVideoRound = round
        videoLauncher.launch(arrayOf("image/gif", "video/*"))
    }

    fun launchCamera(round: Int) {
        val file = mediaStorage.createCameraFile()
        cameraRound = round
        cameraFile = file
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        cameraLauncher.launch(uri)
    }

    fun requestAction(round: Int, action: PickerAction) {
        val media = state.mediaByRound.firstOrNull { it.round == round }
        val needsConfirm = when {
            media == null || media.files.isEmpty() -> false
            action == PickerAction.Images && media.type == RoundMediaType.Images -> false
            else -> true
        }
        if (needsConfirm) {
            pendingAction = round to action
        } else {
            when (action) {
                PickerAction.Images -> launchImages(round)
                PickerAction.Video -> launchVideo(round)
            }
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
                Text("←", style = MaterialTheme.typography.headlineSmall)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.media_editor_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(
                        R.string.media_editor_summary,
                        state.mediaRoundCount,
                        state.mediaFileCount,
                        formatMegabytes(mediaStorage.totalBytes(state.mediaByRound.flatMap { it.files })),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.mediaBusy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        state.mediaError?.let { error ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        when (error) {
                            MediaEditError.TooLarge -> R.string.media_error_size
                            MediaEditError.Unsupported -> R.string.media_error_unsupported
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismissError) {
                    Text(stringResource(R.string.action_ok))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items((1..rounds).toList(), key = { it }) { round ->
                val media = state.mediaByRound.firstOrNull { it.round == round }
                val info = state.infoByRound.firstOrNull { it.round == round }
                RoundMediaCard(
                    round = round,
                    media = media,
                    info = info,
                    mediaStorage = mediaStorage,
                    onAddImages = { requestAction(round, PickerAction.Images) },
                    onAddVideo = { requestAction(round, PickerAction.Video) },
                    onCamera = { launchCamera(round) },
                    onRemoveFile = { name -> onRemoveFile(round, name) },
                    onIntervalChange = { seconds -> onIntervalChange(round, seconds) },
                    onClear = { onClearRound(round) },
                    onTitleChange = { value -> onTitleChange(round, value) },
                    onDescriptionChange = { value -> onDescriptionChange(round, value) },
                    onTagsChange = { tags -> onTagsChange(round, tags) },
                )
            }
        }
    }

    pendingAction?.let { (round, action) ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(stringResource(R.string.media_replace_title)) },
            text = { Text(stringResource(R.string.media_replace_text, round)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingAction = null
                        when (action) {
                            PickerAction.Images -> launchImages(round)
                            PickerAction.Video -> launchVideo(round)
                        }
                    },
                ) {
                    Text(stringResource(R.string.media_replace_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun RoundMediaCard(
    round: Int,
    media: RoundMedia?,
    info: RoundInfo?,
    mediaStorage: MediaStorage,
    onAddImages: () -> Unit,
    onAddVideo: () -> Unit,
    onCamera: () -> Unit,
    onRemoveFile: (String) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onClear: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onTagsChange: (List<String>) -> Unit,
) {
    var tagsText by remember(round) {
        mutableStateOf(info?.tags?.joinToString(", ").orEmpty())
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.media_round_title, round),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        media == null || media.files.isEmpty() -> stringResource(R.string.media_no_media)
                        media.type == RoundMediaType.Images -> stringResource(R.string.media_type_images)
                        media.type == RoundMediaType.Gif -> stringResource(R.string.media_type_gif)
                        else -> stringResource(R.string.media_type_video)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = info?.title.orEmpty(),
                onValueChange = onTitleChange,
                label = { Text(stringResource(R.string.editor_round_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = info?.description.orEmpty(),
                onValueChange = onDescriptionChange,
                label = { Text(stringResource(R.string.editor_round_description)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = tagsText,
                onValueChange = { value ->
                    tagsText = value
                    onTagsChange(value.split(',').map(String::trim).filter(String::isNotBlank))
                },
                label = { Text(stringResource(R.string.editor_round_tags)) },
                supportingText = { Text(stringResource(R.string.editor_round_tags_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            when {
                media == null || media.files.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.media_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                media.type == RoundMediaType.Images -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(media.files, key = { it }) { name ->
                            MediaThumb(
                                name = name,
                                file = mediaStorage.file(name),
                                onRemove = { onRemoveFile(name) },
                            )
                        }
                        item {
                            AddTile(onClick = onAddImages)
                        }
                    }
                    IntervalRow(
                        value = media.intervalSec,
                        onValueChange = onIntervalChange,
                    )
                    Text(
                        text = stringResource(R.string.media_order_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MediaThumb(
                            name = media.files.first(),
                            file = mediaStorage.file(media.files.first()),
                            onRemove = null,
                            video = true,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.files.first(),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.media_looped_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onClear) {
                            Text(stringResource(R.string.media_remove))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAddImages,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.media_add_photo), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCamera,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.media_camera), maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onAddVideo,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.media_gif_video), maxLines = 1)
            }
        }
    }
}

@Composable
private fun MediaThumb(
    name: String,
    file: File,
    onRemove: (() -> Unit)?,
    video: Boolean = false,
) {
    val bitmap = remember(file.absolutePath) {
        if (video) {
            null
        } else {
            decodeThumbnail(file)?.asImageBitmap()
        }
    }
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(12.dp)),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (video) "▶" else "IMG",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onRemove != null) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Text("×", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.size(76.dp),
    ) {
        Text("+", style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun IntervalRow(value: Int, onValueChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.media_interval),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = { onValueChange((value - 1).coerceIn(1, 3600)) },
        ) {
            Text("−")
        }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        OutlinedButton(
            onClick = { onValueChange((value + 1).coerceIn(1, 3600)) },
        ) {
            Text("+")
        }
    }
}

private fun decodeThumbnail(file: File): android.graphics.Bitmap? {
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 320 || bounds.outHeight / sample > 320) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

private fun formatMegabytes(bytes: Long): String =
    String.format(java.util.Locale.ROOT, "%.1f МБ", bytes / (1024.0 * 1024.0))
