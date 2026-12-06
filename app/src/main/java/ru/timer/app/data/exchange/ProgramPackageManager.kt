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
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ExerciseMedia
import ru.timer.app.domain.model.ProgramItem
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.model.TagCatalog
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

data class ImportedProgram(
    val program: WorkoutProgram,
    val exercises: List<Exercise>,
)

sealed interface ImportResult {
    data class Success(val imported: ImportedProgram) : ImportResult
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
 * program.json + media/... .
 *
 * Новый формат — schemaVersion 2: справочник упражнений + линейные пункты.
 * Формат v1 читается для старых файлов и конвертируется.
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
            resolver.openOutputStream(uri)?.use { output -> writeZip(program, output) }
                ?: ExportResult.IoError
        }.getOrDefault(ExportResult.IoError)
    }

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
        val files = program.items.flatMap { it.exercise.mediaFiles }.distinct()
        val totalBytes = mediaStorage.totalBytes(files)
        if (totalBytes > MediaStorage.MAX_PROGRAM_BYTES) return ExportResult.TooLarge
        if (files.any { !mediaStorage.file(it).isFile }) return ExportResult.IoError
        return null
    }

    private fun writeZip(program: WorkoutProgram, output: java.io.OutputStream): ExportResult {
        val files = program.items.flatMap { it.exercise.mediaFiles }.distinct()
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
                        if (entriesCount > MAX_ENTRIES) {
                            return@withContext ImportResult.Failure(ImportError.TooLarge)
                        }

                        val name = entry.name.replace('\\', '/')
                        if (!isSafeName(name)) {
                            return@withContext ImportResult.Failure(ImportError.InvalidFile)
                        }
                        when {
                            name == MANIFEST_NAME -> {
                                manifestBytes = zip.readLimited(MAX_MANIFEST_BYTES)
                                    ?: return@withContext ImportResult.Failure(ImportError.TooLarge)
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

    fun discard(imported: ImportedProgram) {
        mediaStorage.delete(imported.exercises.flatMap { it.mediaFiles })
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

        val version = root.optInt("schemaVersion", 0)
        val importedFiles = mutableListOf<String>()
        val importedCache = mutableMapOf<String, String>()
        val expectedHashes = collectMediaHashes(root)

        fun fail(error: ImportError): ImportResult {
            mediaStorage.delete(importedFiles)
            return ImportResult.Failure(error)
        }

        fun importedName(sourceName: String): String? {
            importedCache[sourceName]?.let { return it }
            val bytes = entries[sourceName] ?: throw MissingMediaException()
            val expected = expectedHashes[sourceName]
            if (expected != null && sha256(bytes) != expected) {
                throw CorruptMediaException()
            }
            val file = mediaStorage.importBytes(
                input = ByteArrayInputStream(bytes),
                originalName = sourceName,
                expectedBytes = bytes.size.toLong(),
            ) ?: throw CorruptMediaException()
            val normalized = mediaStorage.ensureStandardImage(file.name)
            if (normalized != file.name) importedFiles += file.name
            importedFiles += normalized
            importedCache[sourceName] = normalized
            return normalized
        }

        return try {
            when (version) {
                2 -> importV2(root, ::importedName, ::fail)
                1 -> importV1(root, ::importedName, ::fail)
                else -> fail(ImportError.UnsupportedVersion)
            }
        } catch (_: MissingMediaException) {
            fail(ImportError.MissingMedia)
        } catch (_: CorruptMediaException) {
            fail(ImportError.CorruptMedia)
        }
    }

    /** Хэши файлов из манифеста: v2 `exercises[].media[]` и v1 `mediaByRound[].files[]`. */
    private fun collectMediaHashes(root: JSONObject): Map<String, String> {
        val hashes = mutableMapOf<String, String>()

        fun addFiles(array: JSONArray?) {
            if (array == null) return
            for (index in 0 until array.length()) {
                val file = array.optJSONObject(index) ?: continue
                val name = file.optString("name")
                val hash = file.optString("sha256")
                if (name.isNotBlank() && hash.isNotBlank()) {
                    hashes[name] = hash.lowercase()
                }
            }
        }

        val exercises = root.optJSONArray("exercises")
        if (exercises != null) {
            for (index in 0 until exercises.length()) {
                addFiles(exercises.optJSONObject(index)?.optJSONArray("media"))
            }
        }
        val mediaByRound = root.optJSONArray("mediaByRound")
        if (mediaByRound != null) {
            for (index in 0 until mediaByRound.length()) {
                addFiles(mediaByRound.optJSONObject(index)?.optJSONArray("files"))
            }
        }
        return hashes
    }

    private fun importV2(
        root: JSONObject,
        importedName: (String) -> String?,
        fail: (ImportError) -> ImportResult,
    ): ImportResult {
        val name = root.optString("name").trim()
        val defaults = root.optJSONObject("defaults")
        val prepareSec = defaults?.optInt("prepareSec", 3) ?: root.optInt("prepareSec", 3)
        val workSec = defaults?.optInt("workSec", 30) ?: root.optInt("workSec", 30)
        val restSec = defaults?.optInt("restSec", 10) ?: root.optInt("restSec", 10)
        val rounds = root.optInt("rounds", 0)

        val exercisesArray = root.optJSONArray("exercises") ?: JSONArray()
        val exercises = mutableListOf<Exercise>()
        val byExternalId = mutableMapOf<String, Exercise>()

        for (index in 0 until exercisesArray.length()) {
            val item = exercisesArray.optJSONObject(index) ?: continue
            val externalId = item.optString("id").ifBlank { UUID.randomUUID().toString() }
            val media = parseMediaArray(
                item.optJSONArray("media"),
                importedName,
                item.optInt("mediaIntervalSec", ExerciseMedia.DEFAULT_INTERVAL_SEC),
            )
            val exercise = Exercise(
                externalId = externalId,
                name = item.optString("name", "Упражнение ${index + 1}")
                    .take(Exercise.MAX_NAME_LENGTH),
                description = item.optString("description", "")
                    .take(Exercise.MAX_DESCRIPTION_LENGTH),
                tagSlugs = parseTags(item.optJSONArray("tags")),
                media = media,
                mediaIntervalSec = item.optInt(
                    "mediaIntervalSec",
                    media?.intervalSec ?: ExerciseMedia.DEFAULT_INTERVAL_SEC,
                ).coerceIn(1, 3600),
                mediaOptimized = true,
            )
            exercises += exercise
            byExternalId[externalId] = exercise
        }

        val itemsArray = root.optJSONArray("items") ?: JSONArray()
        val items = mutableListOf<ProgramItem>()
        for (index in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(index) ?: continue
            val exercise = byExternalId[item.optString("exerciseId")] ?: continue
            val custom = item.optBoolean("customTiming", false)
            items += ProgramItem(
                position = index + 1,
                exercise = exercise,
                workSec = if (custom) item.optInt("workSec", workSec) else null,
                pauseBeforeSec = if (custom) item.optInt("pauseBeforeSec", restSec) else null,
                customTiming = custom,
            )
        }

        if (name.length < 2 || items.isEmpty() || items.size > WorkoutProgram.MAX_ITEMS) {
            return fail(ImportError.InvalidProgram)
        }
        val program = WorkoutProgram(
            name = name,
            prepareSec = prepareSec,
            workSec = workSec,
            restSec = restSec,
            items = items,
        )
        return ImportResult.Success(ImportedProgram(program, exercises))
    }

    private fun importV1(
        root: JSONObject,
        importedName: (String) -> String?,
        fail: (ImportError) -> ImportResult,
    ): ImportResult {
        val name = root.optString("name").trim()
        val prepareSec = root.optInt("prepareSec", 3)
        val workSec = root.optInt("workSec", 30)
        val restSec = root.optInt("restSec", 10)
        val rounds = root.optInt("rounds", 0)
        if (name.length < 2 || rounds !in 1..WorkoutProgram.MAX_ITEMS) {
            return fail(ImportError.InvalidProgram)
        }

        val metaArray = root.optJSONArray("exercises") ?: JSONArray()
        val metaByRound = mutableMapOf<Int, JSONObject>()
        for (index in 0 until metaArray.length()) {
            val item = metaArray.optJSONObject(index) ?: continue
            val round = item.optInt("round", 0)
            if (round > 0) metaByRound[round] = item
        }

        val mediaArray = root.optJSONArray("mediaByRound") ?: JSONArray()
        val mediaByRound = mutableMapOf<Int, JSONObject>()
        for (index in 0 until mediaArray.length()) {
            val item = mediaArray.optJSONObject(index) ?: continue
            val round = item.optInt("round", 0)
            if (round > 0) mediaByRound[round] = item
        }

        val exercises = mutableListOf<Exercise>()
        val byKey = mutableMapOf<String, Exercise>()
        val items = mutableListOf<ProgramItem>()
        for (round in 1..rounds) {
            val meta = metaByRound[round]
            val roundMedia = mediaByRound[round]
            val title = meta?.optString("name", "").orEmpty().trim()
            val description = meta?.optString("description", "").orEmpty().trim()
            val tags = meta?.optJSONArray("tags")
            val media = parseMedia(roundMedia, importedName, round)
            val key = "$title|$description|${media?.files?.joinToString(",").orEmpty()}"
            val exercise = byKey.getOrPut(key) {
                Exercise(
                    externalId = meta?.optString("id").orEmpty().ifBlank {
                        UUID.randomUUID().toString()
                    },
                    name = title.ifBlank { "Упражнение $round" }.take(Exercise.MAX_NAME_LENGTH),
                    description = description.take(Exercise.MAX_DESCRIPTION_LENGTH),
                    tagSlugs = parseTags(tags),
                    media = media,
                    mediaIntervalSec = media?.intervalSec ?: ExerciseMedia.DEFAULT_INTERVAL_SEC,
                    mediaOptimized = true,
                ).also { exercises += it }
            }
            items += ProgramItem(position = round, exercise = exercise)
        }
        if (items.isEmpty()) return fail(ImportError.InvalidProgram)

        return ImportResult.Success(
            ImportedProgram(
                program = WorkoutProgram(
                    name = name,
                    prepareSec = prepareSec,
                    workSec = workSec,
                    restSec = restSec,
                    items = items,
                ),
                exercises = exercises,
            ),
        )
    }

    private fun parseMediaArray(
        array: JSONArray?,
        importedName: (String) -> String?,
        intervalSec: Int = ExerciseMedia.DEFAULT_INTERVAL_SEC,
    ): ExerciseMedia? {
        if (array == null || array.length() == 0) return null
        var type = RoundMediaType.Images
        val files = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val source = item.optString("name")
            val mime = item.optString("mime")
            val local = importedName(source) ?: continue
            if (mime == "image/gif") type = RoundMediaType.Gif
            files += local
        }
        val selected = if (type == RoundMediaType.Gif) files.take(1) else files
        if (selected.isEmpty()) return null
        return ExerciseMedia(
            type = type,
            intervalSec = intervalSec.coerceIn(1, 3600),
            files = selected.take(Exercise.MAX_MEDIA_FILES),
        )
    }

    private fun parseMedia(
        item: JSONObject?,
        importedName: (String) -> String?,
        round: Int = 0,
    ): ExerciseMedia? {
        item ?: return null
        val type = runCatching {
            RoundMediaType.valueOf(item.optString("type", RoundMediaType.Images.name))
        }.getOrDefault(RoundMediaType.Images)
        if (type == RoundMediaType.Video) return null
        val interval = item.optInt("intervalSec", ExerciseMedia.DEFAULT_INTERVAL_SEC)
            .coerceIn(1, 3600)
        val filesArray = item.optJSONArray("files") ?: JSONArray()
        val files = mutableListOf<String>()
        for (index in 0 until filesArray.length()) {
            val fileObject = filesArray.optJSONObject(index) ?: continue
            val source = fileObject.optString("name")
            val local = importedName(source) ?: continue
            files += local
        }
        if (files.isEmpty()) return null
        return ExerciseMedia(
            type = type,
            intervalSec = interval,
            files = files.take(Exercise.MAX_MEDIA_FILES),
        )
    }

    private fun parseTags(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val slugs = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val raw = array.opt(index)
            val slug = when (raw) {
                is String -> raw
                is JSONObject -> raw.optString("slug").ifBlank {
                    TagCatalog.byName(raw.optString("nameRu"))?.slug
                        ?: TagCatalog.byName(raw.optString("nameEn"))?.slug
                        ?: ""
                }
                else -> ""
            }
            if (slug.isNotBlank()) slugs += slug
        }
        return slugs.distinct().take(Exercise.MAX_TAGS)
    }

    private fun buildManifest(program: WorkoutProgram): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", 2)
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("id", UUID.randomUUID().toString())
        root.put("name", program.name)
        root.put("defaults", JSONObject()
            .put("prepareSec", program.prepareSec)
            .put("workSec", program.workSec)
            .put("restSec", program.restSec))
        root.put("mediaOptimized", true)
        root.put("createdAt", System.currentTimeMillis())

        val exercisesArray = JSONArray()
        val seenExercises = mutableSetOf<Long>()
        program.items.forEach { item ->
            val exercise = item.exercise
            if (!seenExercises.add(exercise.id)) return@forEach
            val mediaArray = JSONArray()
            exercise.media?.files?.forEach { name ->
                val file = mediaStorage.file(name)
                if (file.isFile) {
                    mediaArray.put(
                        JSONObject()
                            .put("name", name)
                            .put("sha256", mediaStorage.sha256(file))
                            .put("mime", mediaStorage.mimeType(name)),
                    )
                }
            }
            val tagsArray = JSONArray()
            exercise.tagSlugs.forEach { slug ->
                val tag = TagCatalog.bySlug(slug)
                tagsArray.put(
                    JSONObject()
                        .put("slug", slug)
                        .put("nameRu", tag?.nameRu ?: slug)
                        .put("nameEn", tag?.nameEn ?: slug),
                )
            }
            exercisesArray.put(
                JSONObject()
                    .put("id", exercise.externalId.ifBlank { exercise.id.toString() })
                    .put("name", exercise.name)
                    .put("description", exercise.description)
                    .put("mediaIntervalSec", exercise.mediaIntervalSec)
                    .put("tags", tagsArray)
                    .put("media", mediaArray),
            )
        }
        root.put("exercises", exercisesArray)

        val itemsArray = JSONArray()
        program.items.sortedBy { it.position }.forEachIndexed { index, item ->
            itemsArray.put(
                JSONObject()
                    .put("exerciseId", item.exercise.externalId.ifBlank { item.exercise.id.toString() })
                    .put("workSec", item.effectiveWork(program.workSec))
                    .put("pauseBeforeSec", item.effectivePause(program.prepareSec, program.restSec, index))
                    .put("customTiming", item.customTiming),
            )
        }
        root.put("items", itemsArray)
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

    private class MissingMediaException : Exception()

    private class CorruptMediaException : Exception()

    private companion object {
        const val SCHEMA_VERSION = 2
        const val MANIFEST_NAME = "program.json"
        const val MEDIA_DIR = "media"
        const val MAX_ENTRIES = 200
        const val MAX_MANIFEST_BYTES = 1L * 1024L * 1024L
    }
}
