package ru.timer.app.domain.timer

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Чистый Kotlin-движок таймера без зависимостей от Android.
 *
 * Время считается от абсолютного дедлайна ([Clock.nowMs]), а не вычитанием
 * тиков, поэтому задержки тиков не накапливают дрейф. Движок не запускает
 * собственный цикл: сервис/контроллер вызывает [tick] каждые 250 мс.
 *
 * Программа — линейный список [TimerItem]: работа и пауза перед упражнением.
 */
class TimerEngine(private val clock: Clock) {

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TimerEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<TimerEvent> = _events.asSharedFlow()

    private var config: TimerConfig? = null
    private var plan: MutableList<TimerItem> = mutableListOf()
    private var deadlineMs: Long = 0L
    private var pausedRemainingMs: Long = 0L

    /** Быстрый таймер: одна рабочая фаза без подготовки и отдыха. */
    fun startQuickTimer(seconds: Int) {
        start(TimerConfig.quick(seconds))
    }

    /** Программа: пауза перед упражнением → работа → пауза → … */
    fun startProgram(config: TimerConfig) {
        start(config)
    }

    private fun start(newConfig: TimerConfig) {
        newConfig.validate()
        config = newConfig
        plan = newConfig.resolvedItems().toMutableList()

        val first = plan.first()
        val usePrepare = first.pauseBeforeSec > 0
        val phase = if (usePrepare) TimerPhase.Prepare else TimerPhase.Work
        val round = 1
        val durationMs = if (usePrepare) {
            first.pauseBeforeSec * 1_000L
        } else {
            first.workSec * 1_000L
        }

        val now = clock.nowMs()
        deadlineMs = now + durationMs
        pausedRemainingMs = 0L

        _state.value = TimerState(
            phase = phase,
            round = round,
            totalRounds = plan.size,
            remainingMs = durationMs,
            phaseDurationMs = durationMs,
            isPaused = false,
            isRunning = true,
            programName = newConfig.name,
            isQuickTimer = newConfig.isQuickTimer,
            totalRemainingMs = computeTotalRemaining(phase, round, durationMs),
        )
        _events.tryEmit(TimerEvent.PhaseStarted(phase, round, plan.size))
    }

    /** Вызывается периодически (250 мс). Обновляет остаток и двигает фазы. */
    fun tick() {
        val state = _state.value
        if (!state.isRunning || state.isPaused) return

        val now = clock.nowMs()
        advanceTo(now)
        if (!_state.value.isRunning) return
        refreshRemaining(now)
    }

    fun pause() {
        val state = _state.value
        if (!state.isRunning || state.isPaused) return

        val now = clock.nowMs()
        advanceTo(now)
        val afterAdvance = _state.value
        if (!afterAdvance.isRunning || afterAdvance.isPaused) return

        pausedRemainingMs = (deadlineMs - now).coerceAtLeast(0L)
        _state.value = afterAdvance.copy(
            isPaused = true,
            remainingMs = pausedRemainingMs,
            totalRemainingMs = computeTotalRemaining(
                afterAdvance.phase,
                afterAdvance.round,
                pausedRemainingMs,
            ),
        )
        _events.tryEmit(TimerEvent.Paused(pausedRemainingMs))
    }

    fun resume() {
        val state = _state.value
        if (!state.isRunning || !state.isPaused) return

        val now = clock.nowMs()
        deadlineMs = now + pausedRemainingMs
        _state.value = state.copy(
            isPaused = false,
            remainingMs = pausedRemainingMs,
        )
        _events.tryEmit(TimerEvent.Resumed)
        refreshRemaining(now)
    }

    /** Завершает текущую фазу досрочно и переходит к следующей. */
    fun skip() {
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return
        val now = clock.nowMs()

        if (state.isPaused) {
            transitionAfterPhase(now)
        } else {
            advanceTo(now)
            if (_state.value.isRunning) {
                transitionAfterPhase(now)
            }
        }

        if (_state.value.isRunning) {
            refreshRemaining(now)
        }
    }

    /** Добавляет секунды к текущей фазе (в паузе — к сохранённому остатку). */
    fun addSeconds(seconds: Int) {
        if (seconds <= 0) return
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return

        val newDuration = (state.phaseDurationMs + seconds * 1_000L)
            .coerceAtMost(MAX_PHASE_DURATION_MS)
        val delta = newDuration - state.phaseDurationMs
        if (delta <= 0L) return

        val now = clock.nowMs()
        val baseRemaining = if (state.isPaused) {
            pausedRemainingMs
        } else {
            (deadlineMs - now).coerceAtLeast(0L)
        }
        val remaining = baseRemaining + delta

        if (state.isPaused) {
            pausedRemainingMs = remaining
        } else {
            deadlineMs += delta
        }

        _state.value = state.copy(
            remainingMs = remaining,
            phaseDurationMs = newDuration,
            totalRemainingMs = computeTotalRemaining(state.phase, state.round, remaining),
        )
        _events.tryEmit(TimerEvent.SecondsAdded(seconds))
    }

    /** «Повторить»: добавляет копию текущего упражнения в конец программы. */
    fun addRound(pauseBeforeSec: Int? = null) {
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return
        if (plan.size >= MAX_ROUNDS) return

        val current = plan.getOrNull(state.round - 1) ?: plan.lastOrNull() ?: return
        val pause = pauseBeforeSec
            ?: if (config?.items.isNullOrEmpty()) {
                config?.restSec ?: current.pauseBeforeSec
            } else {
                current.pauseBeforeSec
            }
        plan.add(current.copy(pauseBeforeSec = pause.coerceIn(0, 3600)))

        _state.value = state.copy(
            totalRounds = plan.size,
            totalRemainingMs = computeTotalRemaining(
                state.phase,
                state.round,
                state.remainingMs,
            ),
        )
        _events.tryEmit(TimerEvent.RoundAdded(plan.size))
    }

    fun stop() {
        config = null
        plan = mutableListOf()
        deadlineMs = 0L
        pausedRemainingMs = 0L
        _state.value = TimerState()
        _events.tryEmit(TimerEvent.Stopped)
    }

    private fun advanceTo(now: Long) {
        var guard = 0
        while (_state.value.isRunning && now >= deadlineMs && guard < MAX_TRANSITION_STEPS) {
            guard++
            val phaseEnd = deadlineMs
            transitionAfterPhase(phaseEnd)
        }
    }

    private fun transitionAfterPhase(phaseEnd: Long) {
        val current = _state.value
        _events.tryEmit(TimerEvent.PhaseFinished(current.phase, current.round))

        val next = nextPhase(current)
        if (next == null) {
            finish()
            return
        }

        val durationMs = next.durationMs
        deadlineMs = phaseEnd + durationMs
        pausedRemainingMs = 0L
        _state.value = current.copy(
            phase = next.phase,
            round = next.round,
            remainingMs = durationMs,
            phaseDurationMs = durationMs,
            isPaused = false,
            totalRemainingMs = computeTotalRemaining(next.phase, next.round, durationMs),
        )
        _events.tryEmit(
            TimerEvent.PhaseStarted(next.phase, next.round, plan.size),
        )
    }

    private fun finish() {
        val state = _state.value
        deadlineMs = 0L
        pausedRemainingMs = 0L
        _state.value = state.copy(
            phase = TimerPhase.Finished,
            remainingMs = 0L,
            isPaused = false,
            isRunning = false,
            totalRemainingMs = 0L,
        )
        _events.tryEmit(TimerEvent.Finished)
    }

    private fun refreshRemaining(now: Long) {
        val state = _state.value
        if (!state.isRunning) return

        val remaining = if (state.isPaused) {
            pausedRemainingMs
        } else {
            (deadlineMs - now).coerceAtLeast(0L)
        }
        _state.value = state.copy(
            remainingMs = remaining,
            totalRemainingMs = computeTotalRemaining(state.phase, state.round, remaining),
        )
    }

    private fun nextPhase(state: TimerState): NextPhase? = when (state.phase) {
        TimerPhase.Prepare -> NextPhase(
            phase = TimerPhase.Work,
            round = 1,
            durationMs = plan.first().workSec * 1_000L,
        )

        TimerPhase.Work -> when {
            state.round >= plan.size -> null
            plan[state.round].pauseBeforeSec > 0 -> NextPhase(
                phase = TimerPhase.Rest,
                round = state.round,
                durationMs = plan[state.round].pauseBeforeSec * 1_000L,
            )

            else -> NextPhase(
                phase = TimerPhase.Work,
                round = state.round + 1,
                durationMs = plan[state.round].workSec * 1_000L,
            )
        }

        TimerPhase.Rest -> NextPhase(
            phase = TimerPhase.Work,
            round = state.round + 1,
            durationMs = plan[state.round].workSec * 1_000L,
        )

        TimerPhase.Idle, TimerPhase.Finished -> null
    }

    /**
     * Суммарный остаток: текущая фаза + все последующие работы и паузы.
     */
    private fun computeTotalRemaining(
        phase: TimerPhase,
        round: Int,
        remainingMs: Long,
    ): Long = when (phase) {
        TimerPhase.Idle, TimerPhase.Finished -> 0L

        TimerPhase.Prepare -> {
            var total = remainingMs
            plan.forEachIndexed { index, item ->
                if (index > 0) total += item.pauseBeforeSec * 1_000L
                total += item.workSec * 1_000L
            }
            total
        }

        TimerPhase.Work -> {
            var total = remainingMs
            for (index in round until plan.size) {
                total += plan[index].pauseBeforeSec * 1_000L
                total += plan[index].workSec * 1_000L
            }
            total
        }

        TimerPhase.Rest -> {
            var total = remainingMs
            val nextWork = plan.getOrNull(round) ?: return total
            total += nextWork.workSec * 1_000L
            for (index in round + 1 until plan.size) {
                total += plan[index].pauseBeforeSec * 1_000L
                total += plan[index].workSec * 1_000L
            }
            total
        }
    }

    private data class NextPhase(
        val phase: TimerPhase,
        val round: Int,
        val durationMs: Long,
    )

    companion object {
        const val MAX_PHASE_DURATION_MS = 3_600_000L
        const val MAX_ROUNDS = 100
        private const val MAX_TRANSITION_STEPS = 10_000
    }
}
