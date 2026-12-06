package ru.timer.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Файловое хранилище медиа программ. Все картинки/GIF/видео копируются
 * в приватный каталог приложения, чтобы программа не зависела от галереи.
 */
class MediaStorage(context: Context) {

    private val appContext = context.applicationContext
    private val root: File = File(appContext.filesDir, MEDIA_DIR).apply { mkdirs() }

    fun file(name: String): File = File(root, name)

    fun exists(name: String): Boolean = file(name).isFile

    fun createCameraFile(): File = File(
        root,
        "cam_${UUID.randomUUID()}.jpg",
    ).apply { createNewFile() }

    fun importUri(uri: Uri): File? {
        val resolver = appContext.contentResolver
        val mime = resolver.getType(uri)
        val displayName = queryDisplayName(uri)
        val extension = extensionFor(mime, displayName) ?: return null
        if (!isSupportedMime(mime, extension)) return null
        val target = File(root, "${UUID.randomUUID()}.$extension")
        val copied = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    copyWithLimit(input, output, MAX_FILE_BYTES)
                }
            } ?: return null
        }.getOrNull() ?: run {
            target.delete()
            return null
        }
        if (!copied) {
            target.delete()
            return null
        }
        if (target.length() <= 0L) {
            target.delete()
            return null
        }
        return target
    }

    /** Копирует байты из ZIP-контейнера, возвращая новый файл. */
    fun importBytes(input: InputStream, originalName: String, expectedBytes: Long): File? {
        val extension = extensionFor(null, originalName) ?: return null
        val target = File(root, "${UUID.randomUUID()}.$extension")
        val ok = runCatching {
            target.outputStream().use { output ->
                copyWithLimit(input, output, expectedBytes.coerceAtMost(MAX_FILE_BYTES))
            }
        }.getOrDefault(false)
        if (!ok || target.length() <= 0L) {
            target.delete()
            return null
        }
        return target
    }

    fun delete(names: Collection<String>) {
        names.forEach { name ->
            runCatching { file(name).delete() }
        }
    }

    fun totalBytes(names: Collection<String>): Long =
        names.sumOf { name -> runCatching { file(name).length() }.getOrDefault(0L) }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun mimeType(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', ""))
            ?: "application/octet-stream"

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun extensionFor(mime: String?, displayName: String?): String? {
        val fromName = displayName
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it in SUPPORTED_EXTENSIONS }
        if (fromName != null) return fromName

        return when {
            mime == "image/jpeg" -> "jpg"
            mime == "image/png" -> "png"
            mime == "image/webp" -> "webp"
            mime == "image/gif" -> "gif"
            mime == "video/mp4" -> "mp4"
            mime == "video/x-m4v" -> "m4v"
            else -> MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mime)
                ?.lowercase()
                ?.takeIf { it in SUPPORTED_EXTENSIONS }
        }
    }

    private fun isSupportedMime(mime: String?, extension: String): Boolean {
        if (mime == null || mime == "application/octet-stream") {
            return extension in SUPPORTED_EXTENSIONS
        }
        return mime.startsWith("image/") || mime.startsWith("video/") ||
            extension in SUPPORTED_EXTENSIONS
    }

    private fun copyWithLimit(input: InputStream, output: java.io.OutputStream, limit: Long): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) return false
            output.write(buffer, 0, read)
        }
        return true
    }

    /**
     * Приводит статичную картинку к стандарту 1024×768 (4:3) без обрезки:
     * изображение целиком вписывается в прозрачное поле и перекодируется в WebP
     * без EXIF. GIF/видео не трогает. Возвращает новое имя файла (может совпадать).
     */
    fun optimizeImage(name: String): String? {
        val source = file(name)
        if (!source.isFile) return null
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in STATIC_IMAGE_EXTENSIONS) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > MAX_DECODE_SIDE ||
            bounds.outHeight / sample > MAX_DECODE_SIDE
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            source.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null

        val oriented = applyOrientation(source, decoded)
        val standard = fitToStandardCanvas(oriented)

        val outputExtension = "webp"
        val baseName = name.substringBeforeLast('.', name)
        var targetName = "$baseName.$outputExtension"
        if (targetName != name && file(targetName).exists()) {
            targetName = "${baseName}_opt.$outputExtension"
        }

        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        val temp = File(root, "tmp_${UUID.randomUUID()}.$outputExtension")
        val compressed = compressToLimit(standard, temp, format) ?: run {
            temp.delete()
            return null
        }
        if (!compressed) {
            temp.delete()
            return null
        }

        val target = file(targetName)
        if (targetName == name) {
            val backup = File(root, "old_${UUID.randomUUID()}.$extension")
            if (source.renameTo(backup)) {
                if (!temp.renameTo(target)) {
                    backup.renameTo(source)
                    temp.delete()
                    return null
                }
                backup.delete()
            } else {
                temp.delete()
                return null
            }
        } else if (!temp.renameTo(target)) {
            temp.delete()
            return null
        }

        return targetName
    }

    /** Проверяет, что статичная картинка уже стандартного размера. */
    fun ensureStandardImage(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in STATIC_IMAGE_EXTENSIONS) return name
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file(name).absolutePath, bounds)
        if (bounds.outWidth == STANDARD_WIDTH && bounds.outHeight == STANDARD_HEIGHT) {
            return name
        }
        return optimizeImage(name) ?: name
    }

    private fun applyOrientation(source: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(source.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { if (it !== bitmap) bitmap.recycle() }
        }.getOrDefault(bitmap)
    }

    /** Вписывает изображение целиком в прозрачный холст 1024×768 без искажений. */
    private fun fitToStandardCanvas(bitmap: Bitmap): Bitmap {
        val canvasBitmap = Bitmap.createBitmap(
            STANDARD_WIDTH,
            STANDARD_HEIGHT,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(canvasBitmap)
        val scale = minOf(
            STANDARD_WIDTH.toFloat() / bitmap.width,
            STANDARD_HEIGHT.toFloat() / bitmap.height,
        )
        val width = (bitmap.width * scale).roundToInt().coerceIn(1, STANDARD_WIDTH)
        val height = (bitmap.height * scale).roundToInt().coerceIn(1, STANDARD_HEIGHT)
        val left = (STANDARD_WIDTH - width) / 2
        val top = (STANDARD_HEIGHT - height) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(bitmap, null, Rect(left, top, left + width, top + height), paint)
        if (bitmap !== canvasBitmap) bitmap.recycle()
        return canvasBitmap
    }

    private fun compressToLimit(
        bitmap: Bitmap,
        target: File,
        format: Bitmap.CompressFormat,
    ): Boolean? {
        var quality = 82
        while (quality >= 42) {
            FileOutputStream(target).use { output ->
                if (!bitmap.compress(format, quality, output)) return null
            }
            if (target.length() <= MAX_IMAGE_BYTES) return true
            quality -= 10
        }
        return target.length() <= MAX_IMAGE_BYTES
    }

    companion object {
        const val STANDARD_WIDTH = 1024
        const val STANDARD_HEIGHT = 768
        const val MAX_IMAGE_BYTES = 350L * 1024L
        private const val MAX_DECODE_SIDE = 2048
        private val STATIC_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        const val MAX_PROGRAM_BYTES = 10L * 1024L * 1024L
        const val MAX_FILE_BYTES = MAX_PROGRAM_BYTES
        private const val MEDIA_DIR = "programs/media"
        private val SUPPORTED_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "mp4", "m4v",
        )
    }
}
