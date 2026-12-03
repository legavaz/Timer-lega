package ru.timer.app.domain.timer

/**
 * Параметры запуска таймера. Для быстрого таймера используется [quick],
 * для интервальной программы — обычный конструктор с подготовкой и отдыхом.
 */
data class TimerConfig(
    val name: String = "",
    val prepareSec: Int = 3,
    val workSec: Int,
    val restSec: Int = 0,
    val rounds: Int = 1,
    val isQuickTimer: Boolean = false,
) {
    fun validate() {
        require(workSec in MIN_WORK_SEC..MAX_WORK_SEC) {
            "workSec must be in $MIN_WORK_SEC..$MAX_WORK_SEC"
        }
        require(restSec in MIN_REST_SEC..MAX_REST_SEC) {
            "restSec must be in $MIN_REST_SEC..$MAX_REST_SEC"
        }
        require(rounds in MIN_ROUNDS..MAX_ROUNDS) {
            "rounds must be in $MIN_ROUNDS..$MAX_ROUNDS"
        }
        require(prepareSec in MIN_PREPARE_SEC..MAX_PREPARE_SEC) {
            "prepareSec must be in $MIN_PREPARE_SEC..$MAX_PREPARE_SEC"
        }
    }

    companion object {
        const val MIN_WORK_SEC = 1
        const val MAX_WORK_SEC = 3600
        const val MIN_REST_SEC = 0
        const val MAX_REST_SEC = 3600
        const val MIN_ROUNDS = 1
        const val MAX_ROUNDS = 99
        const val MIN_PREPARE_SEC = 0
        const val MAX_PREPARE_SEC = 30

        fun quick(seconds: Int): TimerConfig {
            require(seconds in MIN_WORK_SEC..MAX_WORK_SEC) {
                "Quick timer must be in $MIN_WORK_SEC..$MAX_WORK_SEC seconds"
            }
            return TimerConfig(
                name = "",
                prepareSec = 0,
                workSec = seconds,
                restSec = 0,
                rounds = 1,
                isQuickTimer = true,
            )
        }
    }
}
