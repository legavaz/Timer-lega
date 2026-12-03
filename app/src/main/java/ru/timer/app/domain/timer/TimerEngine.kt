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
 */
class TimerEngine(private val clock: Clock) {

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TimerEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<TimerEvent> = _events.asSharedFlow()

    private var config: TimerConfig? = null
    private var deadlineMs: Long = 0L
    private var pausedRemainingMs: Long = 0L

    /** Быстрый таймер: одна рабочая фаза без подготовки и отдыха. */
    fun startQuickTimer(seconds: Int) {
        start(TimerConfig.quick(seconds))
    }

    /** Интервальная программа: подготовка → работа/отдых → финиш. */
    fun startProgram(config: TimerConfig) {
        start(config)
    }

    private fun start(newConfig: TimerConfig) {
        newConfig.validate()
        config = newConfig

        val usePrepare = newConfig.prepareSec > 0
        val phase = if (usePrepare) TimerPhase.Prepare else TimerPhase.Work
        val round = if (usePrepare) 0 else 1
        val durationMs = if (usePrepare) {
            newConfig.prepareSec * 1_000L
        } else {
            newConfig.workSec * 1_000L
        }

        val now = clock.nowMs()
        deadlineMs = now + durationMs
        pausedRemainingMs = 0L

        _state.value = TimerState(
            phase = phase,
            round = round,
            totalRounds = newConfig.rounds,
            remainingMs = durationMs,
            phaseDurationMs = durationMs,
            isPaused = false,
            isRunning = true,
            programName = newConfig.name,
            isQuickTimer = newConfig.isQuickTimer,
            totalRemainingMs = computeTotalRemaining(
                phase,
                round,
                durationMs,
                newConfig,
                newConfig.rounds,
            ),
        )
        _events.tryEmit(TimerEvent.PhaseStarted(phase, round, newConfig.rounds))
    }

    /** Вызывается периодически (250 мс). Обновляет остаток и двигает фазы. */
    fun tick() {
        val currentConfig = config ?: return
        val state = _state.value
        if (!state.isRunning || state.isPaused) return

        val now = clock.nowMs()
        advanceTo(now)
        if (!_state.value.isRunning) return
        refreshRemaining(now, currentConfig)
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
                config ?: return,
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
        refreshRemaining(now, config ?: return)
    }

    /** Завершает текущую фазу досрочно и переходит к следующей. */
    fun skip() {
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return
        val currentConfig = config ?: return
        val now = clock.nowMs()

        if (state.isPaused) {
            // В паузе дедлайн «заморожен»; пропуск отсчитывается от текущего момента.
            transitionAfterPhase(now, currentConfig)
        } else {
            advanceTo(now)
            if (_state.value.isRunning) {
                transitionAfterPhase(now, currentConfig)
            }
        }

        if (_state.value.isRunning) {
            refreshRemaining(now, currentConfig)
        }
    }

    /** Добавляет секунды к текущей фазе (в паузе — к сохранённому остатку). */
    fun addSeconds(seconds: Int) {
        if (seconds <= 0) return
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return

        val currentConfig = config ?: return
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
            totalRemainingMs = computeTotalRemaining(
                state.phase,
                state.round,
                remaining,
                currentConfig,
            ),
        )
        _events.tryEmit(TimerEvent.SecondsAdded(seconds))
    }

    /** «Ещё раунд»: увеличивает общее число раундов на 1. */
    fun addRound() {
        val state = _state.value
        if (!state.isRunning || state.phase == TimerPhase.Finished) return
        if (state.totalRounds >= MAX_ROUNDS) return

        val currentConfig = config ?: return
        val newTotal = state.totalRounds + 1
        _state.value = state.copy(
            totalRounds = newTotal,
            totalRemainingMs = computeTotalRemaining(
                state.phase,
                state.round,
                state.remainingMs,
                currentConfig,
                newTotal,
            ),
        )
        _events.tryEmit(TimerEvent.RoundAdded(newTotal))
    }

    fun stop() {
        config = null
        deadlineMs = 0L
        pausedRemainingMs = 0L
        _state.value = TimerState()
        _events.tryEmit(TimerEvent.Stopped)
    }

    /**
     * Продвигает фазы, пока не достигнуто «настоящее» время. Новый дедлайн
     * считается от предыдущего, поэтому задержка тика не съедает время.
     */
    private fun advanceTo(now: Long) {
        val currentConfig = config ?: return
        var guard = 0
        while (_state.value.isRunning && now >= deadlineMs && guard < MAX_TRANSITION_STEPS) {
            guard++
            val phaseEnd = deadlineMs
            transitionAfterPhase(phaseEnd, currentConfig)
        }
    }

    private fun transitionAfterPhase(phaseEnd: Long, currentConfig: TimerConfig) {
        val current = _state.value
        _events.tryEmit(TimerEvent.PhaseFinished(current.phase, current.round))

        val next = nextPhase(current, currentConfig)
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
            totalRemainingMs = computeTotalRemaining(
                next.phase,
                next.round,
                durationMs,
                currentConfig,
                current.totalRounds,
            ),
        )
        _events.tryEmit(
            TimerEvent.PhaseStarted(next.phase, next.round, current.totalRounds),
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

    private fun refreshRemaining(now: Long, currentConfig: TimerConfig) {
        val state = _state.value
        if (!state.isRunning) return

        val remaining = if (state.isPaused) {
            pausedRemainingMs
        } else {
            (deadlineMs - now).coerceAtLeast(0L)
        }
        _state.value = state.copy(
            remainingMs = remaining,
            totalRemainingMs = computeTotalRemaining(
                state.phase,
                state.round,
                remaining,
                currentConfig,
                state.totalRounds,
            ),
        )
    }

    private fun nextPhase(
        state: TimerState,
        currentConfig: TimerConfig,
    ): NextPhase? = when (state.phase) {
        TimerPhase.Prepare -> NextPhase(
            phase = TimerPhase.Work,
            round = 1,
            durationMs = currentConfig.workSec * 1_000L,
        )

        TimerPhase.Work -> when {
            state.round >= state.totalRounds -> null
            currentConfig.restSec > 0 -> NextPhase(
                phase = TimerPhase.Rest,
                round = state.round,
                durationMs = currentConfig.restSec * 1_000L,
            )

            else -> NextPhase(
                phase = TimerPhase.Work,
                round = state.round + 1,
                durationMs = currentConfig.workSec * 1_000L,
            )
        }

        TimerPhase.Rest -> NextPhase(
            phase = TimerPhase.Work,
            round = state.round + 1,
            durationMs = currentConfig.workSec * 1_000L,
        )

        TimerPhase.Idle, TimerPhase.Finished -> null
    }

    /**
     * Суммарный остаток тренировки: текущая фаза + все последующие.
     * Нужен для превью и уведомления.
     */
    private fun computeTotalRemaining(
        phase: TimerPhase,
        round: Int,
        remainingMs: Long,
        currentConfig: TimerConfig,
        totalRounds: Int = _state.value.totalRounds,
    ): Long {
        val workMs = currentConfig.workSec * 1_000L
        val restMs = currentConfig.restSec * 1_000L
        val rounds = totalRounds.coerceAtLeast(0)

        return when (phase) {
            TimerPhase.Idle, TimerPhase.Finished -> 0L

            TimerPhase.Prepare -> remainingMs + workMs * rounds + restMs * (rounds - 1).coerceAtLeast(0)

            TimerPhase.Work -> {
                val roundsAfter = (rounds - round).coerceAtLeast(0)
                remainingMs + workMs * roundsAfter + restMs * roundsAfter
            }

            TimerPhase.Rest -> {
                val roundsAfter = (rounds - round).coerceAtLeast(0)
                remainingMs + workMs * roundsAfter + restMs * (roundsAfter - 1).coerceAtLeast(0)
            }
        }
    }

    private data class NextPhase(
        val phase: TimerPhase,
        val round: Int,
        val durationMs: Long,
    )

    companion object {
        const val MAX_PHASE_DURATION_MS = 3_600_000L
        const val MAX_ROUNDS = 99
        private const val MAX_TRANSITION_STEPS = 10_000
    }
}
