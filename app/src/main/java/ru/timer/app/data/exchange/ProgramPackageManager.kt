package ru.timer.app.data.exchange

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import ru.timer.app.BuildConfig
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.domain.model.ProgramValidator
import ru.timer.app.domain.model.RoundInfo
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.model.WorkoutProgram
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

sealed interface ExportResult {
    data object Success : ExportResult
    data object TooLarge : ExportResult
    data object IoError : ExportResult
}

sealed interface ShareResult {
    data class Success(val uri: Uri, val file: File) : ShareResult
    data object TooLarge : ShareResult
    data object IoError : ShareResult
}

sealed interface ImportResult {
    data class Success(val program: WorkoutProgram) : ImportResult
    data class Failure(val error: ImportError) : ImportResult
}

enum class ImportError {
    InvalidFile,
    TooLarge,
    UnsupportedVersion,
    InvalidProgram,
    MissingMedia,
    CorruptMedia,
    IoError,
}

/**
 * Экспорт/импорт одной программы в ZIP-контейнер .timerprog:
 * program.json + media/... . Контейнер распаковывается приложением.
 */
class ProgramPackageManager(
    context: Context,
    private val mediaStorage: MediaStorage,
) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    suspend fun export(program: WorkoutProgram, uri: Uri): ExportResult = withContext(Dispatchers.IO) {
        val validation = validateExport(program)
        if (validation != null) return@withContext validation
        runCatching {
            resolver.openOutputStream(uri)?.use { output ->
                writeZip(program, output)
            } ?: ExportResult.IoError
        }.getOrDefault(ExportResult.IoError)
    }

    /** Готовит .timerprog в cache и возвращает FileProvider-ссылку для share sheet. */
    suspend fun exportForShare(program: WorkoutProgram): ShareResult = withContext(Dispatchers.IO) {
        val validation = validateExport(program)
        if (validation != null) {
            return@withContext if (validation == ExportResult.TooLarge) {
                ShareResult.TooLarge
            } else {
                ShareResult.IoError
            }
        }
        runCatching {
            val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
            val safeName = program.name
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim()
                .ifBlank { "program" }
            val file = File(dir, "$safeName.timerprog")
            file.outputStream().use { output ->
                val result = writeZip(program, output)
                if (result != ExportResult.Success) return@runCatching ShareResult.IoError
            }
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file,
            )
            ShareResult.Success(uri, file)
        }.getOrDefault(ShareResult.IoError)
    }

    private fun validateExport(program: WorkoutProgram): ExportResult? {
        val files = program.mediaByRound.flatMap { it.files }.distinct()
        val totalBytes = mediaStorage.totalBytes(files)
        if (totalBytes > MediaStorage.MAX_PROGRAM_BYTES) return ExportResult.TooLarge
        if (files.any { !mediaStorage.file(it).isFile }) return ExportResult.IoError
        return null
    }

    private fun writeZip(program: WorkoutProgram, output: java.io.OutputStream): ExportResult {
        val files = program.mediaByRound.flatMap { it.files }.distinct()
        return runCatching {
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST_NAME))
                zip.write(buildManifest(program).toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                files.forEach { name ->
                    zip.putNextEntry(ZipEntry("$MEDIA_DIR/$name"))
                    mediaStorage.file(name).inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            ExportResult.Success
        }.getOrDefault(ExportResult.IoError)
    }

    suspend fun import(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val entries = mutableMapOf<String, ByteArray>()
        var manifestBytes: ByteArray? = null
        var totalBytes = 0L

        runCatching {
            resolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entriesCount = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entriesCount++
                        if (entriesCount > MAX_ENTRIES) return@withContext ImportResult.Failure(ImportError.TooLarge)

                        val name = entry.name.replace('\\', '/')
                        if (!isSafeName(name)) {
                            return@withContext ImportResult.Failure(ImportError.InvalidFile)
                        }
                        when {
                            name == MANIFEST_NAME -> {
                                val bytes = zip.readLimited(MAX_MANIFEST_BYTES)
                                    ?: return@withContext ImportResult.Failure(ImportError.TooLarge)
                                manifestBytes = bytes
                            }

                            name.startsWith("$MEDIA_DIR/") -> {
                                val fileName = name.removePrefix("$MEDIA_DIR/")
                                if (fileName.isBlank() || fileName.contains('/')) {
                                    return@withContext ImportResult.Failure(ImportError.InvalidFile)
                                }
                                val remaining = MediaStorage.MAX_PROGRAM_BYTES - totalBytes
                                if (remaining <= 0L) {
                                    return@withContext ImportResult.Failure(ImportError.TooLarge)
                                }
                                val bytes = zip.readLimited(remaining)
                                    ?: return@withContext ImportResult.Failure(ImportError.TooLarge)
                                totalBytes += bytes.size
                                entries[fileName] = bytes
                            }
                        }
                        zip.closeEntry()
                    }
                }
            } ?: return@withContext ImportResult.Failure(ImportError.InvalidFile)
        }.getOrElse {
            return@withContext ImportResult.Failure(ImportError.IoError)
        }

        val manifest = manifestBytes
            ?: return@withContext ImportResult.Failure(ImportError.InvalidFile)
        parseAndImport(manifest, entries, totalBytes)
    }

    /** Удаляет медиа неудавшегося/отменённого импорта. */
    fun discard(program: WorkoutProgram) {
        mediaStorage.delete(program.mediaByRound.flatMap { it.files })
    }

    private fun parseAndImport(
        manifestBytes: ByteArray,
        entries: Map<String, ByteArray>,
        totalBytes: Long,
    ): ImportResult {
        if (totalBytes > MediaStorage.MAX_PROGRAM_BYTES) {
            return ImportResult.Failure(ImportError.TooLarge)
        }
        val root = runCatching {
            JSONObject(String(manifestBytes, Charsets.UTF_8))
        }.getOrNull() ?: return ImportResult.Failure(ImportError.InvalidFile)

        if (root.optInt("schemaVersion", 0) != SCHEMA_VERSION) {
            return ImportResult.Failure(ImportError.UnsupportedVersion)
        }

        val name = root.optString("name").trim()
        val prepareSec = root.optInt("prepareSec", 3)
        val workSec = root.optInt("workSec", 0)
        val restSec = root.optInt("restSec", 0)
        val rounds = root.optInt("rounds", 0)
        val candidate = WorkoutProgram(
            name = name,
            prepareSec = prepareSec,
            workSec = workSec,
            restSec = restSec,
            rounds = rounds,
        )
        if (ProgramValidator.validate(candidate) != null) {
            return ImportResult.Failure(ImportError.InvalidProgram)
        }

        val importedFiles = mutableListOf<String>()
        val mediaByRound = mutableListOf<RoundMedia>()
        fun fail(error: ImportError): ImportResult {
            cleanup(importedFiles)
            return ImportResult.Failure(error)
        }
        val mediaArray = root.optJSONArray("mediaByRound") ?: JSONArray()
        for (index in 0 until mediaArray.length()) {
            val item = mediaArray.optJSONObject(index) ?: continue
            val round = item.optInt("round", 0)
            if (round !in 1..rounds) return fail(ImportError.InvalidProgram)

            val type = runCatching {
                RoundMediaType.valueOf(item.optString("type", RoundMediaType.Images.name))
            }.getOrNull() ?: return fail(ImportError.InvalidProgram)
            val interval = item.optInt("intervalSec", RoundMedia.DEFAULT_INTERVAL_SEC)
                .coerceIn(1, 3600)
            val filesArray = item.optJSONArray("files") ?: JSONArray()
            if (filesArray.length() == 0) continue
            if (type != RoundMediaType.Images && filesArray.length() != 1) {
                return fail(ImportError.InvalidProgram)
            }

            val newNames = mutableListOf<String>()
            for (fileIndex in 0 until filesArray.length()) {
                val fileObject = filesArray.optJSONObject(fileIndex)
                    ?: return fail(ImportError.InvalidFile)
                val sourceName = fileObject.optString("name")
                val expectedHash = fileObject.optString("sha256")
                val bytes = entries[sourceName]
                    ?: return fail(ImportError.MissingMedia)
                if (expectedHash.isNotBlank() && sha256(bytes) != expectedHash.lowercase()) {
                    return fail(ImportError.CorruptMedia)
                }
                val file = mediaStorage.importBytes(
                    input = ByteArrayInputStream(bytes),
                    originalName = sourceName,
                    expectedBytes = bytes.size.toLong(),
                ) ?: return fail(ImportError.CorruptMedia)
                // Статичные картинки приводим к стандарту 1024×768 при импорте.
                val normalized = mediaStorage.ensureStandardImage(file.name)
                if (normalized != file.name) importedFiles += file.name
                newNames += normalized
                importedFiles += normalized
            }
            mediaByRound += RoundMedia(
                round = round,
                type = type,
                intervalSec = interval,
                files = newNames,
            )
        }

        val infoByRound = mutableListOf<RoundInfo>()
        val exercisesArray = root.optJSONArray("exercises") ?: JSONArray()
        for (index in 0 until exercisesArray.length()) {
            val item = exercisesArray.optJSONObject(index) ?: continue
            val round = item.optInt("round", 0)
            if (round !in 1..rounds) continue
            val tagsArray = item.optJSONArray("tags") ?: JSONArray()
            val tags = buildList {
                for (tagIndex in 0 until tagsArray.length()) {
                    val tag = tagsArray.optString(tagIndex, "").trim()
                    if (tag.isNotBlank()) add(tag)
                }
            }
            val info = RoundInfo(
                round = round,
                title = item.optString("name", "").trim().take(RoundInfo.MAX_TITLE_LENGTH),
                description = item.optString("description", "").trim()
                    .take(RoundInfo.MAX_DESCRIPTION_LENGTH),
                tags = tags.distinct().take(RoundInfo.MAX_TAGS),
            )
            if (!info.isEmpty) infoByRound += info
        }

        return ImportResult.Success(
            candidate.copy(
                mediaByRound = mediaByRound,
                mediaOptimized = root.optBoolean("mediaOptimized", false),
                infoByRound = infoByRound,
            ),
        )
    }

    private fun cleanup(files: List<String>) {
        mediaStorage.delete(files)
    }

    private fun buildManifest(program: WorkoutProgram): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("id", UUID.randomUUID().toString())
        root.put("name", program.name)
        root.put("prepareSec", program.prepareSec)
        root.put("workSec", program.workSec)
        root.put("restSec", program.restSec)
        root.put("rounds", program.rounds)
        root.put("mediaOptimized", program.mediaOptimized)
        root.put("createdAt", System.currentTimeMillis())

        val mediaArray = JSONArray()
        program.mediaByRound
            .filter { it.files.isNotEmpty() }
            .sortedBy { it.round }
            .forEach { media ->
                val item = JSONObject()
                item.put("round", media.round)
                item.put("type", media.type.name)
                item.put("intervalSec", media.intervalSec)
                val filesArray = JSONArray()
                media.files.forEach { name ->
                    val file = mediaStorage.file(name)
                    if (file.isFile) {
                        filesArray.put(
                            JSONObject()
                                .put("name", name)
                                .put("sha256", mediaStorage.sha256(file))
                                .put("mime", mediaStorage.mimeType(name)),
                        )
                    }
                }
                item.put("files", filesArray)
                mediaArray.put(item)
            }
        root.put("mediaByRound", mediaArray)

        val exercisesArray = JSONArray()
        program.infoByRound
            .filter { !it.isEmpty }
            .sortedBy { it.round }
            .forEach { info ->
                exercisesArray.put(
                    JSONObject()
                        .put("round", info.round)
                        .put("name", info.title)
                        .put("description", info.description)
                        .put("tags", JSONArray(info.tags)),
                )
            }
        root.put("exercises", exercisesArray)
        return root
    }

    private fun isSafeName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.contains("..")) return false
        if (name == MANIFEST_NAME) return true
        if (!name.startsWith("$MEDIA_DIR/")) return false
        val rest = name.removePrefix("$MEDIA_DIR/")
        return rest.isNotBlank() && !rest.contains('/')
    }

    private fun ZipInputStream.readLimited(limit: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val SCHEMA_VERSION = 1
        const val MANIFEST_NAME = "program.json"
        const val MEDIA_DIR = "media"
        const val MAX_ENTRIES = 200
        const val MAX_MANIFEST_BYTES = 1L * 1024L * 1024L
    }
}
