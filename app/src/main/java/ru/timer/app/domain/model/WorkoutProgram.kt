package ru.timer.app.domain.model

import ru.timer.app.domain.timer.TimerConfig
import java.util.Locale

/** Программа тренировки в доменной модели. */
data class WorkoutProgram(
    val id: Long = 0L,
    val name: String,
    val prepareSec: Int = DEFAULT_PREPARE_SEC,
    val workSec: Int,
    val restSec: Int,
    val rounds: Int,
    val mediaByRound: List<RoundMedia> = emptyList(),
    val mediaOptimized: Boolean = false,
    val infoByRound: List<RoundInfo> = emptyList(),
) {
    /** Подготовка + все рабочие фазы + отдых только между раундами. */
    val totalDurationSec: Int
        get() = prepareSec + workSec * rounds + restSec * (rounds - 1).coerceAtLeast(0)

    /** Медиа конкретного раунда (1..rounds), если оно добавлено. */
    fun mediaForRound(round: Int): RoundMedia? =
        mediaByRound.firstOrNull { it.round == round && it.files.isNotEmpty() }

    /** Сведения об упражнении раунда (1..rounds), если они заданы. */
    fun infoForRound(round: Int): RoundInfo? =
        infoByRound.firstOrNull { it.round == round && !it.isEmpty }

    val mediaFileCount: Int
        get() = mediaByRound.sumOf { it.files.size }

    val hasMedia: Boolean
        get() = mediaByRound.any { it.files.isNotEmpty() }

    /** Схема для карточки: «30 / 10 × 3». */
    val scheme: String
        get() = "$workSec / $restSec × $rounds"

    fun toTimerConfig(): TimerConfig = TimerConfig(
        name = name,
        prepareSec = prepareSec,
        workSec = workSec,
        restSec = restSec,
        rounds = rounds,
        isQuickTimer = false,
    )

    companion object {
        const val DEFAULT_PREPARE_SEC = 3
    }
}

/** Ключ уникальности имени: без учёта регистра, ё → е, схлопнутые пробелы. */
fun normalizeProgramNameKey(name: String): String = name
    .trim()
    .lowercase(Locale.ROOT)
    .replace('ё', 'е')
    .replace(Regex("\\s+"), " ")

/**
 * Имена уникальны без учёта регистра. Допускаются буквы, цифры, пробел,
 * дефис и подчёркивание. Дополнительно разрешены «/» и «×» — они нужны
 * для стартовых пресетов из PLAN.md («30/10 × 3», «Табата 20/10 × 8»).
 */
object ProgramValidator {
    const val MAX_NAME_LENGTH = 40
    private val allowedName = Regex("^[\\p{L}\\p{N} _\\-/×]+$")

    fun validate(
        name: String,
        prepareSec: Int,
        workSec: Int,
        restSec: Int,
        rounds: Int,
    ): ProgramValidationError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ProgramValidationError.NameBlank
            trimmed.length > MAX_NAME_LENGTH -> ProgramValidationError.NameTooLong
            !allowedName.matches(trimmed) -> ProgramValidationError.NameInvalidCharacters
            prepareSec !in 0..30 -> ProgramValidationError.PrepareOutOfRange
            workSec !in 1..3600 -> ProgramValidationError.WorkOutOfRange
            restSec !in 0..3600 -> ProgramValidationError.RestOutOfRange
            rounds !in 1..99 -> ProgramValidationError.RoundsOutOfRange
            else -> null
        }
    }

    fun validate(program: WorkoutProgram): ProgramValidationError? = validate(
        name = program.name,
        prepareSec = program.prepareSec,
        workSec = program.workSec,
        restSec = program.restSec,
        rounds = program.rounds,
    )
}

enum class ProgramValidationError {
    NameBlank,
    NameTooLong,
    NameInvalidCharacters,
    PrepareOutOfRange,
    WorkOutOfRange,
    RestOutOfRange,
    RoundsOutOfRange,
    DuplicateName,
}
