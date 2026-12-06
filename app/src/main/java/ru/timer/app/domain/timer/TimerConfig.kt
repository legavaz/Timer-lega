package ru.timer.app.domain.timer

/** Тайминги одного упражнения в программе. */
data class TimerItem(
    val workSec: Int,
    val pauseBeforeSec: Int,
)

/**
 * Параметры запуска таймера. Для быстрого таймера используется [quick],
 * для программы — список [items] с индивидуальными таймингами.
 * Если [items] пуст, используется uniform-режим [workSec]/[restSec]/[rounds].
 */
data class TimerConfig(
    val name: String = "",
    val prepareSec: Int = 3,
    val workSec: Int,
    val restSec: Int = 0,
    val rounds: Int = 1,
    val isQuickTimer: Boolean = false,
    val items: List<TimerItem> = emptyList(),
) {
    fun resolvedItems(): List<TimerItem> {
        if (items.isNotEmpty()) return items
        val count = rounds.coerceAtLeast(1)
        return List(count) { index ->
            TimerItem(
                workSec = workSec,
                pauseBeforeSec = if (index == 0) prepareSec else restSec,
            )
        }
    }

    fun validate() {
        val plan = resolvedItems()
        require(plan.isNotEmpty()) { "program must have at least one item" }
        if (items.isEmpty()) {
            require(rounds in MIN_ROUNDS..MAX_ROUNDS) {
                "rounds must be in $MIN_ROUNDS..$MAX_ROUNDS"
            }
        } else {
            require(items.size <= MAX_ROUNDS) { "items must be <= $MAX_ROUNDS" }
        }
        plan.forEach { item ->
            require(item.workSec in MIN_WORK_SEC..MAX_WORK_SEC) {
                "workSec must be in $MIN_WORK_SEC..$MAX_WORK_SEC"
            }
            require(item.pauseBeforeSec in MIN_REST_SEC..MAX_REST_SEC) {
                "pauseBeforeSec must be in $MIN_REST_SEC..$MAX_REST_SEC"
            }
        }
        require(plan.size <= MAX_ROUNDS) { "rounds must be <= $MAX_ROUNDS" }
        require(restSec in MIN_REST_SEC..MAX_REST_SEC) {
            "restSec must be in $MIN_REST_SEC..$MAX_REST_SEC"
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
        const val MAX_ROUNDS = 100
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
