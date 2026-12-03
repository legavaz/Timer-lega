package ru.timer.app.voice

import java.util.Locale

/** Нижний регистр, ё → е, без пунктуации, одиночные пробелы. */
fun normalizeText(input: String): String = input
    .lowercase(Locale.ROOT)
    .replace('ё', 'е')
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()
    .replace(Regex("\\s+"), " ")

fun levenshtein(left: String, right: String): Int {
    if (left == right) return 0
    if (left.isEmpty()) return right.length
    if (right.isEmpty()) return left.length

    var previous = IntArray(right.length + 1) { it }
    var current = IntArray(right.length + 1)

    for (i in 1..left.length) {
        current[0] = i
        for (j in 1..right.length) {
            val substitution = previous[j - 1] + if (left[i - 1] == right[j - 1]) 0 else 1
            current[j] = minOf(
                previous[j] + 1,
                current[j - 1] + 1,
                substitution,
            )
        }
        val swap = previous
        previous = current
        current = swap
    }
    return previous[right.length]
}

fun similarity(left: String, right: String): Double {
    if (left.isEmpty() && right.isEmpty()) return 1.0
    val maxLength = maxOf(left.length, right.length)
    if (maxLength == 0) return 1.0
    return 1.0 - levenshtein(left, right).toDouble() / maxLength
}
