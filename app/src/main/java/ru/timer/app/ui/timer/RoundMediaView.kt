package ru.timer.app.ui.timer

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import ru.timer.app.domain.model.RoundMediaType
import java.io.File

/** Картинка, GIF или видео внутри круга таймера. */
@Composable
fun RoundMediaView(
    file: File,
    type: RoundMediaType,
    paused: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (type == RoundMediaType.Video) {
        VideoLoop(
            file = file,
            paused = paused,
            soundEnabled = soundEnabled,
            modifier = modifier,
        )
    } else {
        ImageLoop(
            file = file,
            animated = type == RoundMediaType.Gif,
            modifier = modifier,
        )
    }
}

@Composable
private fun ImageLoop(
    file: File,
    animated: Boolean,
    modifier: Modifier,
) {
    val drawable = remember(file.absolutePath, animated) {
        loadDrawable(file, animated)
    }
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(drawable)
            }
        },
        update = { view -> view.setImageDrawable(drawable) },
        modifier = modifier,
    )
}

private fun loadDrawable(file: File, animated: Boolean): Drawable? {
    if (!file.isFile) return null
    if (animated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
            val source = ImageDecoder.createSource(file)
            val drawable = ImageDecoder.decodeDrawable(source)
            if (drawable is AnimatedImageDrawable) {
                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                drawable.start()
            }
            return drawable
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    return android.graphics.drawable.BitmapDrawable(bitmap)
}

@Composable
private fun VideoLoop(
    file: File,
    paused: Boolean,
    soundEnabled: Boolean,
    modifier: Modifier,
) {
    var player by remember(file.absolutePath) { mutableStateOf<MediaPlayer?>(null) }
    val pausedState = rememberUpdatedState(paused)
    val soundState = rememberUpdatedState(soundEnabled)

    DisposableEffect(file.absolutePath) {
        onDispose {
            player?.release()
            player = null
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        val mediaPlayer = MediaPlayer()
                        runCatching {
                            mediaPlayer.setDataSource(file.absolutePath)
                            mediaPlayer.isLooping = true
                            mediaPlayer.setSurface(Surface(surface))
                            val volume = if (soundState.value) 1f else 0f
                            mediaPlayer.setVolume(volume, volume)
                            mediaPlayer.setOnPreparedListener { prepared ->
                                if (!pausedState.value) prepared.start()
                            }
                            mediaPlayer.prepareAsync()
                        }.onFailure {
                            mediaPlayer.release()
                            return
                        }
                        player = mediaPlayer
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(
                        surface: android.graphics.SurfaceTexture,
                    ): Boolean {
                        player?.release()
                        player = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
                }
            }
        },
        update = {
            player?.let { mediaPlayer ->
                runCatching {
                    val volume = if (soundEnabled) 1f else 0f
                    mediaPlayer.setVolume(volume, volume)
                    if (paused) {
                        if (mediaPlayer.isPlaying) mediaPlayer.pause()
                    } else if (!mediaPlayer.isPlaying) {
                        mediaPlayer.start()
                    }
                }
            }
        },
        modifier = modifier,
    )
}
