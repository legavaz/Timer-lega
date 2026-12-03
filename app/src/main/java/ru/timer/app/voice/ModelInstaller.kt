package ru.timer.app.voice

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/** Копирует встроенную Vosk-модель из assets в filesDir при первом запуске. */
object ModelInstaller {

    private const val ASSET_DIR = "vosk-model-small-ru-0.22"
    private const val TARGET_DIR = "vosk-model-small-ru-0.22"
    private const val MARKER = ".installed"
    private const val BUFFER_SIZE = 64 * 1024

    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, TARGET_DIR)
        val marker = File(target, MARKER)
        if (marker.exists() && File(target, "am/final.mdl").exists()) {
            return target
        }

        if (target.exists()) {
            target.deleteRecursively()
        }
        target.mkdirs()

        copyAssetDirectory(context, ASSET_DIR, target)
        marker.writeText("1")
        return target
    }

    private fun copyAssetDirectory(context: Context, assetPath: String, target: File) {
        val assets = context.assets
        val children = assets.list(assetPath).orEmpty()

        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                }
            }
            return
        }

        target.mkdirs()
        for (child in children) {
            copyAssetDirectory(
                context = context,
                assetPath = "$assetPath/$child",
                target = File(target, child),
            )
        }
    }
}
