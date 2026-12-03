package ru.timer.app.voice

/** Небольшой разбор русских числительных для имён программ. */
object RussianNumbers {

    private val values = mapOf(
        "ноль" to 0, "один" to 1, "одна" to 1, "одно" to 1, "одну" to 1,
        "два" to 2, "две" to 2, "три" to 3, "четыре" to 4, "пять" to 5,
        "шесть" to 6, "семь" to 7, "восемь" to 8, "девять" to 9,
        "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "тринадцать" to 13, "четырнадцать" to 14, "пятнадцать" to 15,
        "шестнадцать" to 16, "семнадцать" to 17, "восемнадцать" to 18,
        "девятнадцать" to 19, "двадцать" to 20, "тридцать" to 30,
        "сорок" to 40, "пятьдесят" to 50, "шестьдесят" to 60,
        "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90,
        "сто" to 100, "двести" to 200, "триста" to 300, "четыреста" to 400,
        "пятьсот" to 500, "шестьсот" to 600, "семьсот" to 700,
        "восемьсот" to 800, "девятьсот" to 900,
    )

    fun normalizeDigits(text: String): String {
        val tokens = normalizeText(text).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""

        val result = mutableListOf<String>()
        var index = 0
        while (index < tokens.size) {
            val parsed = parse(tokens, index)
            if (parsed != null) {
                result += parsed.first.toString()
                index = parsed.second
            } else {
                result += tokens[index]
                index++
            }
        }
        return result.joinToString(" ")
    }

    /**
     * Два варианта нормализации: каждое числительное отдельно («тридцать
     * десять три» → «30 10 3») и слитно («сорок пять» → «45»). Это позволяет
     * сопоставлять названия вроде «30/10 × 3» и «45/15 × 5» при любом
     * произношении чисел.
     */
    fun normalizeVariants(text: String): List<String> {
        val tokens = normalizeText(text).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        val individual = tokens.joinToString(" ") { token ->
            tokensValue(token)?.toString() ?: token
        }
        val combined = normalizeDigits(text)
        return listOf(individual, combined).distinct()
    }

    private fun tokensValue(token: String): Int? =
        token.toIntOrNull() ?: values[token]

    fun parse(tokens: List<String>, start: Int): Pair<Int, Int>? {
        if (start >= tokens.size) return null
        tokens[start].toIntOrNull()?.let { return it to start + 1 }

        var index = start
        var total = 0
        var current = 0
        var consumed = false
        while (index < tokens.size && index - start <= 8) {
            val token = tokens[index]
            when {
                token in THOUSANDS -> {
                    if (current == 0) current = 1
                    total += current * 1000
                    current = 0
                    consumed = true
                    index++
                }

                values[token] != null -> {
                    current += values.getValue(token)
                    consumed = true
                    index++
                }

                else -> break
            }
        }
        return if (consumed) (total + current) to index else null
    }

    private val THOUSANDS = setOf("тысяча", "тысячи", "тысяч")
}
