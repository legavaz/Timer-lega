package ru.timer.app.data.db

import org.json.JSONArray
import org.json.JSONObject
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.RoundMediaType

/** Сериализация медиа раундов в одну TEXT-колонку Room. */
object RoundMediaCodec {

    fun encode(items: List<RoundMedia>): String {
        val array = JSONArray()
        items
            .filter { it.files.isNotEmpty() }
            .sortedBy { it.round }
            .forEach { media ->
                val item = JSONObject()
                item.put("round", media.round)
                item.put("type", media.type.name)
                item.put("intervalSec", media.intervalSec)
                item.put("files", JSONArray(media.files))
                array.put(item)
            }
        return array.toString()
    }

    fun decode(raw: String?): List<RoundMedia> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val round = item.optInt("round", 0)
                    if (round <= 0) continue
                    val type = runCatching {
                        RoundMediaType.valueOf(item.optString("type", RoundMediaType.Images.name))
                    }.getOrDefault(RoundMediaType.Images)
                    val interval = item.optInt("intervalSec", RoundMedia.DEFAULT_INTERVAL_SEC)
                        .coerceIn(1, 3600)
                    val filesArray = item.optJSONArray("files") ?: JSONArray()
                    val files = buildList {
                        for (fileIndex in 0 until filesArray.length()) {
                            val name = filesArray.optString(fileIndex, "")
                            if (name.isNotBlank()) add(name)
                        }
                    }
                    if (files.isNotEmpty()) {
                        add(
                            RoundMedia(
                                round = round,
                                type = type,
                                intervalSec = interval,
                                files = files,
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
