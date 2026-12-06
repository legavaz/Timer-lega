package ru.timer.app.voice

/**
 * Чистый Kotlin-парсер голосовых команд. На вход — финальный текст Vosk,
 * на выход — команда, отсутствие префикса или «не расслышал».
 */
class CommandParser(wakeWord: String = DEFAULT_PREFIX) {

    @Volatile
    private var wakeWord: String = normalizeText(wakeWord).ifBlank { DEFAULT_PREFIX }

    val wakeWordTokenCount: Int
        get() = wakeWord.split(' ').count { it.isNotBlank() }.coerceAtLeast(1)

    fun setWakeWord(value: String) {
        wakeWord = normalizeText(value).ifBlank { DEFAULT_PREFIX }
    }

    fun parse(raw: String): ParseResult {
        val normalized = normalizeText(raw)
        if (normalized.isBlank()) return ParseResult.NoPrefix

        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ParseResult.NoPrefix
        val wakeTokens = wakeWord.split(' ').filter { it.isNotBlank() }
        if (wakeTokens.isEmpty()) return ParseResult.NoPrefix
        if (tokens.size < wakeTokens.size) return ParseResult.NoPrefix

        for (index in wakeTokens.indices) {
            if (!tokenMatches(tokens[index], wakeTokens[index])) {
                return ParseResult.NoPrefix
            }
        }

        val body = tokens.drop(wakeTokens.size)
        if (body.isEmpty()) return ParseResult.NotUnderstood

        val command = parseBody(body) ?: return ParseResult.NotUnderstood
        return ParseResult.Command(command)
    }

    fun isTimerPrefix(word: String): Boolean {
        val wakeTokens = wakeWord.split(' ').filter { it.isNotBlank() }
        return wakeTokens.size == 1 && tokenMatches(normalizeText(word), wakeTokens.first())
    }

    private fun tokenMatches(actual: String, expected: String): Boolean {
        if (actual == expected) return true
        if (expected.length < MIN_FUZZY_LENGTH) return false
        return levenshtein(actual, expected) <= 1
    }

    private fun parseBody(tokens: List<String>): VoiceCommand? {
        parseCreateProgram(tokens)?.let { return it }
        parseIntervals(tokens)?.let { return it }
        if (isAddRound(tokens)) return VoiceCommand.AddRound
        parseAddSeconds(tokens)?.let { return it }
        parseControl(tokens)?.let { return it }
        parseQuickTimer(tokens)?.let { return it }
        parseStartProgram(tokens)?.let { return it }
        if (tokens.anyMatches(START_WORDS)) return VoiceCommand.Start
        return null
    }

    // --- Команды управления ---

    private fun parseControl(tokens: List<String>): VoiceCommand? = when {
        tokens.any { it in STOP_WORDS || it.startsWith("останов") } -> VoiceCommand.Stop
        tokens.anyMatches(PAUSE_WORDS) -> VoiceCommand.Pause
        tokens.anyMatches(RESUME_WORDS) -> VoiceCommand.Resume
        tokens.anyMatches(SKIP_WORDS) -> VoiceCommand.Skip
        else -> null
    }

    // --- Добавление времени и раунда ---

    private fun isAddRound(tokens: List<String>): Boolean {
        if (tokens.any { it.startsWith("повтор") }) return true
        val hasRoundWord = tokens.any { it.startsWith("раунд") || it.startsWith("круг") }
        if (!hasRoundWord) return false
        val hasAddWord = tokens.anyMatches(ADD_WORDS)
        return hasAddWord
    }

    private fun parseAddSeconds(tokens: List<String>): VoiceCommand? {
        val addIndex = tokens.indexOfFirstMatches(ADD_WORDS)
        if (addIndex < 0) return null
        val duration = findDuration(tokens, addIndex + 1, tokens.size) ?: return null
        if (duration.seconds !in 1..3600) return null
        return VoiceCommand.AddSeconds(duration.seconds)
    }

    // --- Интервалы ---

    private fun parseIntervals(tokens: List<String>): VoiceCommand? {
        val workIndex = tokens.indexOfFirst { it.startsWith("работ") }
        val roundsIndex = tokens.indexOfFirst {
            it.startsWith("повтор") || it.startsWith("раунд") || it.startsWith("круг")
        }
        if (workIndex < 0 || roundsIndex < 0) return null

        val work = numberNear(tokens, workIndex)?.value ?: return null
        val restIndex = tokens.indexOfFirst { it.startsWith("отдых") }
        val rest = if (restIndex >= 0) {
            numberNear(tokens, restIndex)?.value ?: return null
        } else {
            0
        }
        val rounds = numberNear(tokens, roundsIndex)?.value ?: return null

        if (work !in 1..3600 || rest !in 0..3600 || rounds !in 1..99) return null
        return VoiceCommand.StartIntervals(
            prepareSec = 3,
            workSec = work,
            restSec = rest,
            rounds = rounds,
        )
    }

    // --- Быстрый таймер ---

    private fun parseQuickTimer(tokens: List<String>): VoiceCommand? {
        val duration = findDuration(tokens, 0, tokens.size) ?: return null
        if (duration.seconds !in 1..3600) return null

        for (index in tokens.indices) {
            if (index in duration.start until duration.endExclusive) continue
            if (tokens[index] !in QUICK_ALLOWED_EXTRA) return null
        }
        return VoiceCommand.StartQuickTimer(duration.seconds)
    }

    // --- Запуск программы по имени ---

    private fun parseStartProgram(tokens: List<String>): VoiceCommand? {
        val triggerIndex = tokens.indexOfFirstMatches(START_PROGRAM_WORDS)
        if (triggerIndex < 0) return null

        var nameStart = triggerIndex + 1
        if (nameStart < tokens.size && tokens[nameStart].startsWith("программ")) {
            nameStart++
        }
        val query = tokens.drop(nameStart).joinToString(" ").trim()
        if (query.isBlank()) return VoiceCommand.Start
        return VoiceCommand.StartProgram(query)
    }

    // --- Создание программы голосом ---

    private fun parseCreateProgram(tokens: List<String>): VoiceCommand? {
        val createIndex = tokens.indexOfFirstMatches(CREATE_WORDS)
        if (createIndex < 0) return null
        val programIndex = tokens.indexOfFirst { it.startsWith("программ") }
        if (programIndex < 0 || programIndex <= createIndex) return null

        val nameStart = programIndex + 1
        val workIndex = tokens.indexOfFirstFrom(nameStart) { it.startsWith("работ") }
        if (workIndex < 0) return null

        val workPhrase = numberNear(tokens, workIndex) ?: return null
        val nameEnd = minOf(workPhrase.start, workIndex).coerceAtLeast(nameStart)
        val name = tokens.subList(nameStart, nameEnd).joinToString(" ").trim()
        if (name.isBlank()) return null

        val restIndex = tokens.indexOfFirstFrom(nameEnd) { it.startsWith("отдых") }
        val rest = if (restIndex >= 0) {
            numberNear(tokens, restIndex)?.value ?: return null
        } else {
            0
        }
        val roundsIndex = tokens.indexOfFirstFrom(nameEnd) {
            it.startsWith("повтор") || it.startsWith("раунд") || it.startsWith("круг")
        }
        if (roundsIndex < 0) return null
        val rounds = numberNear(tokens, roundsIndex)?.value ?: return null

        val work = workPhrase.value
        if (work !in 1..3600 || rest !in 0..3600 || rounds !in 1..99) return null
        return VoiceCommand.CreateProgram(name, work, rest, rounds)
    }

    // --- Числа и длительности ---

    private data class DurationPhrase(
        val seconds: Int,
        val start: Int,
        val endExclusive: Int,
    )

    private data class NumberPhrase(
        val value: Int,
        val start: Int,
        val endExclusive: Int,
    )

    private fun findDuration(tokens: List<String>, from: Int, to: Int): DurationPhrase? {
        var index = from
        while (index < to) {
            val token = tokens[index]
            when {
                token == "полминуты" -> return DurationPhrase(30, index, index + 1)
                (token == "полторы" || token == "полтора") &&
                    index + 1 < to && tokens[index + 1].startsWith("минут") ->
                    return DurationPhrase(90, index, index + 2)

                token == "пол" && index + 1 < to && tokens[index + 1].startsWith("минут") ->
                    return DurationPhrase(30, index, index + 2)

                token == "полчаса" -> return DurationPhrase(1800, index, index + 1)
                token == "пол" && index + 1 < to && tokens[index + 1].startsWith("час") ->
                    return DurationPhrase(1800, index, index + 2)

                token == "минуту" -> return DurationPhrase(60, index, index + 1)
                token == "час" || token == "часа" || token == "часов" ->
                    return DurationPhrase(3600, index, index + 1)

                else -> {
                    val number = parseNumber(tokens, index)
                    if (number == null) {
                        index++
                        continue
                    }
                    val unitIndex = number.second
                    val multiplier = if (unitIndex < to) unitMultiplier(tokens[unitIndex]) else null
                    val end = if (multiplier != null) unitIndex + 1 else unitIndex
                    val seconds = number.first * (multiplier ?: 1)
                    if (seconds in 1..3600) {
                        return DurationPhrase(seconds, index, end)
                    }
                    return null
                }
            }
        }
        return null
    }

    /** Число перед ключевым словом (или сразу после него), с учётом единиц. */
    private fun numberNear(tokens: List<String>, keywordIndex: Int): NumberPhrase? {
        val tokenBefore = keywordIndex - 1
        val hasUnitBefore = tokenBefore >= 0 && unitMultiplier(tokens[tokenBefore]) != null
        val beforeEnd = if (hasUnitBefore) tokenBefore else keywordIndex
        val unitIndex = if (hasUnitBefore) tokenBefore else -1
        val multiplierBefore = if (unitIndex >= 0) unitMultiplier(tokens[unitIndex]) ?: 1 else 1

        var best: NumberPhrase? = null
        for (start in 0 until beforeEnd) {
            val parsed = parseNumber(tokens, start) ?: continue
            if (parsed.second == beforeEnd) {
                val length = beforeEnd - start
                val bestLength = best?.let { it.endExclusive - it.start } ?: -1
                if (length > bestLength) {
                    best = NumberPhrase(
                        value = parsed.first * multiplierBefore,
                        start = start,
                        endExclusive = beforeEnd,
                    )
                }
            }
        }
        if (best != null) return best

        val afterStart = keywordIndex + 1
        if (afterStart < tokens.size) {
            val parsed = parseNumber(tokens, afterStart) ?: return null
            val multiplier = if (parsed.second < tokens.size) {
                unitMultiplier(tokens[parsed.second]) ?: 1
            } else {
                1
            }
            return NumberPhrase(
                value = parsed.first * multiplier,
                start = afterStart,
                endExclusive = parsed.second,
            )
        }
        return null
    }

    private fun parseNumber(tokens: List<String>, start: Int): Pair<Int, Int>? {
        if (start >= tokens.size) return null

        tokens[start].toIntOrNull()?.let { return it to start + 1 }

        var index = start
        var total = 0
        var current = 0
        var consumed = false

        while (index < tokens.size && index - start <= 8) {
            val token = tokens[index]
            when {
                token in THOUSAND_WORDS -> {
                    if (current == 0) current = 1
                    total += current * 1000
                    current = 0
                    consumed = true
                    index++
                }

                NUMBER_WORDS[token] != null -> {
                    current += NUMBER_WORDS.getValue(token)
                    consumed = true
                    index++
                }

                else -> break
            }
        }

        return if (consumed) (total + current) to index else null
    }

    private fun unitMultiplier(token: String): Int? = when {
        token.startsWith("секунд") || token == "сек" || token == "с" -> 1
        token.startsWith("минут") || token == "мин" -> 60
        token in HOUR_WORDS -> 3600
        else -> null
    }

    private fun <T> List<T>.indexOfFirstFrom(start: Int, predicate: (T) -> Boolean): Int {
        for (index in start until size) {
            if (predicate(this[index])) return index
        }
        return -1
    }

    private fun List<String>.anyMatches(words: Set<String>): Boolean =
        any { token -> token.matchesAny(words) }

    private fun List<String>.indexOfFirstMatches(words: Set<String>): Int =
        indexOfFirst { token -> token.matchesAny(words) }

    private fun String.matchesAny(words: Set<String>): Boolean {
        if (this in words) return true
        if (length < 5) return false
        return words.any { target ->
            target.length >= 5 && levenshtein(this, target) <= 1
        }
    }

    private companion object {
        const val DEFAULT_PREFIX = "таймер"
        const val MIN_FUZZY_LENGTH = 5

        val ADD_WORDS = setOf("добавь", "добавить", "прибавь", "прибавить", "плюс", "еще", "ещё")

        val STOP_WORDS = setOf("стоп", "заверши", "завершить", "закончи", "закончить")
        val PAUSE_WORDS = setOf("пауза", "паузу", "приостанови", "приостановить")
        val RESUME_WORDS = setOf(
            "продолжай",
            "продолжи",
            "продолжить",
            "продолжаем",
            "дальше",
            "возобнови",
            "возобновить",
        )
        val SKIP_WORDS = setOf("пропусти", "пропустить", "пропускай", "следующая", "следующий")
        val START_WORDS = setOf("старт", "стартуй", "начни", "начать")
        val START_PROGRAM_WORDS = setOf(
            "запусти",
            "запустить",
            "запускай",
            "включи",
            "включить",
        )
        val CREATE_WORDS = setOf("создай", "создать", "сделай", "сформируй")

        val QUICK_ALLOWED_EXTRA = setOf(
            "на",
            "за",
            "по",
            "пожалуйста",
            "запусти",
            "запустить",
            "включи",
            "включить",
            "старт",
            "стартуй",
            "начни",
            "начать",
            "таймер",
            "обратный",
            "отсчет",
            "отсчитай",
        )

        val HOUR_WORDS = setOf("час", "часа", "часов")

        val THOUSAND_WORDS = setOf("тысяча", "тысячи", "тысяч")

        val NUMBER_WORDS = mapOf(
            "ноль" to 0,
            "один" to 1,
            "одна" to 1,
            "одно" to 1,
            "одну" to 1,
            "два" to 2,
            "две" to 2,
            "три" to 3,
            "четыре" to 4,
            "пять" to 5,
            "шесть" to 6,
            "семь" to 7,
            "восемь" to 8,
            "девять" to 9,
            "десять" to 10,
            "одиннадцать" to 11,
            "двенадцать" to 12,
            "тринадцать" to 13,
            "четырнадцать" to 14,
            "пятнадцать" to 15,
            "шестнадцать" to 16,
            "семнадцать" to 17,
            "восемнадцать" to 18,
            "девятнадцать" to 19,
            "двадцать" to 20,
            "тридцать" to 30,
            "сорок" to 40,
            "пятьдесят" to 50,
            "шестьдесят" to 60,
            "семьдесят" to 70,
            "восемьдесят" to 80,
            "девяносто" to 90,
            "сто" to 100,
            "двести" to 200,
            "триста" to 300,
            "четыреста" to 400,
            "пятьсот" to 500,
            "шестьсот" to 600,
            "семьсот" to 700,
            "восемьсот" to 800,
            "девятьсот" to 900,
        )
    }
}
