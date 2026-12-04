package ru.timer.app.data.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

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

    companion object {
        const val MAX_PROGRAM_BYTES = 10L * 1024L * 1024L
        const val MAX_FILE_BYTES = MAX_PROGRAM_BYTES
        private const val MEDIA_DIR = "programs/media"
        private val SUPPORTED_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "mp4", "m4v",
        )
    }
}
