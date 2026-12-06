package ru.timer.app.data.db

import org.json.JSONArray
import org.json.JSONObject
import ru.timer.app.domain.model.ExerciseMedia
import ru.timer.app.domain.model.RoundMediaType

/** Сериализация медиа упражнения в одну TEXT-колонку. */
object ExerciseMediaCodec {

    fun encode(media: ExerciseMedia?): String {
        if (media == null || media.files.isEmpty()) return "null"
        val item = JSONObject()
        item.put("type", media.type.name)
        item.put("intervalSec", media.intervalSec)
        item.put("files", JSONArray(media.files))
        return item.toString()
    }

    fun decode(raw: String?): ExerciseMedia? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            val item = JSONObject(raw)
            val type = runCatching {
                RoundMediaType.valueOf(item.optString("type", RoundMediaType.Images.name))
            }.getOrDefault(RoundMediaType.Images)
            if (type == RoundMediaType.Video) return null
            val interval = item.optInt("intervalSec", ExerciseMedia.DEFAULT_INTERVAL_SEC)
                .coerceIn(1, 3600)
            val filesArray = item.optJSONArray("files") ?: JSONArray()
            val files = buildList {
                for (index in 0 until filesArray.length()) {
                    val name = filesArray.optString(index, "")
                    if (name.isNotBlank()) add(name)
                }
            }
            if (files.isEmpty()) null else ExerciseMedia(
                type = type,
                intervalSec = interval,
                files = files,
            )
        }.getOrNull()
    }
}
