package ru.timer.app.domain.model

/** Структурированные теги упражнений. */
enum class TagKind {
    PURPOSE,
    MUSCLE,
    EQUIPMENT,
    DIFFICULTY,
}

data class SystemTag(
    val slug: String,
    val kind: TagKind,
    val nameRu: String,
    val nameEn: String,
)

object TagCatalog {
    val tags: List<SystemTag> = listOf(
        SystemTag("purpose:warmup", TagKind.PURPOSE, "Разминка", "Warm-up"),
        SystemTag("purpose:strength", TagKind.PURPOSE, "Сила", "Strength"),
        SystemTag("purpose:cardio", TagKind.PURPOSE, "Кардио", "Cardio"),
        SystemTag("purpose:mobility", TagKind.PURPOSE, "Мобильность", "Mobility"),
        SystemTag("purpose:coordination", TagKind.PURPOSE, "Координация", "Coordination"),
        SystemTag("purpose:recovery", TagKind.PURPOSE, "Восстановление", "Recovery"),
        SystemTag("muscle:legs", TagKind.MUSCLE, "Ноги", "Legs"),
        SystemTag("muscle:glutes", TagKind.MUSCLE, "Ягодицы", "Glutes"),
        SystemTag("muscle:back", TagKind.MUSCLE, "Спина", "Back"),
        SystemTag("muscle:chest", TagKind.MUSCLE, "Грудь", "Chest"),
        SystemTag("muscle:shoulders", TagKind.MUSCLE, "Плечи", "Shoulders"),
        SystemTag("muscle:arms", TagKind.MUSCLE, "Руки", "Arms"),
        SystemTag("muscle:core", TagKind.MUSCLE, "Кор", "Core"),
        SystemTag("muscle:fullbody", TagKind.MUSCLE, "Всё тело", "Full body"),
        SystemTag("equipment:none", TagKind.EQUIPMENT, "Без оборудования", "No equipment"),
        SystemTag("equipment:dumbbells", TagKind.EQUIPMENT, "Гантели", "Dumbbells"),
        SystemTag("equipment:kettlebells", TagKind.EQUIPMENT, "Гири", "Kettlebells"),
        SystemTag("equipment:bands", TagKind.EQUIPMENT, "Резинки", "Bands"),
        SystemTag("equipment:machines", TagKind.EQUIPMENT, "Тренажёры", "Machines"),
        SystemTag("difficulty:easy", TagKind.DIFFICULTY, "Лёгкое", "Easy"),
        SystemTag("difficulty:medium", TagKind.DIFFICULTY, "Среднее", "Medium"),
        SystemTag("difficulty:hard", TagKind.DIFFICULTY, "Сложное", "Hard"),
    )

    private val bySlug = tags.associateBy { it.slug }

    fun bySlug(slug: String): SystemTag? = bySlug[slug]

    fun byName(name: String): SystemTag? {
        val normalized = name.trim().lowercase()
        return tags.firstOrNull {
            it.nameRu.lowercase() == normalized || it.nameEn.lowercase() == normalized
        }
    }

    fun resolveSlugs(names: List<String>): List<String> =
        names.mapNotNull { byName(it)?.slug }.distinct()

    fun label(slug: String): String = bySlug[slug]?.nameRu ?: slug

    fun grouped(): Map<TagKind, List<SystemTag>> = tags.groupBy { it.kind }
}
