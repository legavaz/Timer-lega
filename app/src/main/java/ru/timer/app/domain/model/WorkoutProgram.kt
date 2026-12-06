package ru.timer.app.domain.model

import ru.timer.app.domain.timer.TimerConfig
import ru.timer.app.domain.timer.TimerItem
import java.util.Locale

/** Линейная программа: последовательность упражнений с общими и частными таймингами. */
data class WorkoutProgram(
    val id: Long = 0L,
    val name: String,
    val prepareSec: Int = DEFAULT_PREPARE_SEC,
    val workSec: Int,
    val restSec: Int,
    val items: List<ProgramItem> = emptyList(),
) {
    val totalRounds: Int
        get() = items.size

    /** Подготовка + работа и паузы всех упражнений. */
    val totalDurationSec: Int
        get() = items.indices.sumOf { index ->
            val item = items[index]
            item.effectivePause(prepareSec, restSec, index) + item.effectiveWork(workSec)
        }

    fun itemAt(position: Int): ProgramItem? =
        items.firstOrNull { it.position == position } ?: items.getOrNull(position - 1)

    val mediaFileCount: Int
        get() = items.flatMap { it.exercise.mediaFiles }.distinct().size

    val hasMedia: Boolean
        get() = items.any { it.exercise.hasMedia }

    val scheme: String
        get() = "$workSec / $restSec × ${items.size}"

    fun toTimerConfig(): TimerConfig = TimerConfig(
        name = name,
        prepareSec = prepareSec,
        workSec = workSec,
        restSec = restSec,
        rounds = items.size.coerceAtLeast(1),
        isQuickTimer = false,
        items = items.mapIndexed { index, item ->
            TimerItem(
                workSec = item.effectiveWork(workSec),
                pauseBeforeSec = item.effectivePause(prepareSec, restSec, index),
            )
        },
    )

    companion object {
        const val DEFAULT_PREPARE_SEC = 3
        const val MAX_ITEMS = 100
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
            rounds !in 1..WorkoutProgram.MAX_ITEMS -> ProgramValidationError.RoundsOutOfRange
            else -> null
        }
    }

    fun validate(program: WorkoutProgram): ProgramValidationError? = validate(
        name = program.name,
        prepareSec = program.prepareSec,
        workSec = program.workSec,
        restSec = program.restSec,
        rounds = program.items.size,
    ) ?: when {
        program.items.isEmpty() -> ProgramValidationError.RoundsOutOfRange
        else -> null
    }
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
