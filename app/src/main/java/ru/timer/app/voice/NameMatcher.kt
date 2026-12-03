package ru.timer.app.voice

import ru.timer.app.domain.model.WorkoutProgram

sealed interface NameMatchResult {
    data class Match(val program: WorkoutProgram) : NameMatchResult
    data class Ambiguous(val candidates: List<WorkoutProgram>) : NameMatchResult
    data object NotFound : NameMatchResult
}

/**
 * Сопоставление названия программы: точное совпадение, затем Левенштейн ≤ 2
 * или схожесть ≥ 0.75. При равенстве лучших вариантов — уточнение.
 */
class NameMatcher {

    fun match(query: String, programs: List<WorkoutProgram>): NameMatchResult {
        val queryVariants = RussianNumbers.normalizeVariants(query).filter { it.isNotBlank() }
        if (queryVariants.isEmpty()) return NameMatchResult.NotFound

        val exact = programs.filter { program ->
            RussianNumbers.normalizeVariants(program.name).any { it in queryVariants }
        }
        if (exact.size == 1) return NameMatchResult.Match(exact.first())
        if (exact.size > 1) return NameMatchResult.Ambiguous(exact)

        val scored = programs.mapNotNull { program ->
            val nameVariants = RussianNumbers.normalizeVariants(program.name)
                .filter { it.isNotBlank() }
            if (nameVariants.isEmpty()) return@mapNotNull null

            var bestDistance = Int.MAX_VALUE
            var bestScore = 0.0
            for (queryVariant in queryVariants) {
                for (nameVariant in nameVariants) {
                    val distance = levenshtein(queryVariant, nameVariant)
                    val score = similarity(queryVariant, nameVariant)
                    if (distance < bestDistance ||
                        (distance == bestDistance && score > bestScore)
                    ) {
                        bestDistance = distance
                        bestScore = score
                    }
                }
            }

            if (bestDistance <= MAX_DISTANCE || bestScore >= MIN_SIMILARITY) {
                ScoredProgram(program, bestDistance, bestScore)
            } else {
                null
            }
        }

        if (scored.isEmpty()) return NameMatchResult.NotFound

        val best = scored.minWithOrNull(
            compareBy<ScoredProgram> { it.distance }.thenByDescending { it.score },
        ) ?: return NameMatchResult.NotFound

        val tied = scored.filter {
            it.distance == best.distance && kotlin.math.abs(it.score - best.score) < 0.0001
        }
        return if (tied.size > 1) {
            NameMatchResult.Ambiguous(tied.map { it.program })
        } else {
            NameMatchResult.Match(best.program)
        }
    }

    private data class ScoredProgram(
        val program: WorkoutProgram,
        val distance: Int,
        val score: Double,
    )

    private companion object {
        const val MAX_DISTANCE = 2
        const val MIN_SIMILARITY = 0.75
    }
}
