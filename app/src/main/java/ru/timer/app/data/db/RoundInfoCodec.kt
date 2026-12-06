package ru.timer.app.data.db

import org.json.JSONArray
import org.json.JSONObject
import ru.timer.app.domain.model.RoundInfo

/** Сериализация описаний упражнений раундов в одну TEXT-колонку Room. */
object RoundInfoCodec {

    fun encode(items: List<RoundInfo>): String {
        val array = JSONArray()
        items
            .filter { !it.isEmpty }
            .sortedBy { it.round }
            .forEach { info ->
                val item = JSONObject()
                item.put("round", info.round)
                if (info.title.isNotBlank()) item.put("title", info.title)
                if (info.description.isNotBlank()) item.put("description", info.description)
                if (info.tags.isNotEmpty()) item.put("tags", JSONArray(info.tags))
                array.put(item)
            }
        return array.toString()
    }

    fun decode(raw: String?): List<RoundInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val round = item.optInt("round", 0)
                    if (round <= 0) continue
                    val tagsArray = item.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (tagIndex in 0 until tagsArray.length()) {
                            val name = tagsArray.optString(tagIndex, "").trim()
                            if (name.isNotBlank()) add(name)
                        }
                    }
                    val info = RoundInfo(
                        round = round,
                        title = item.optString("title", "").take(RoundInfo.MAX_TITLE_LENGTH),
                        description = item.optString("description", "")
                            .take(RoundInfo.MAX_DESCRIPTION_LENGTH),
                        tags = tags.take(RoundInfo.MAX_TAGS),
                    )
                    if (!info.isEmpty) add(info)
                }
            }
        }.getOrDefault(emptyList())
    }
}
