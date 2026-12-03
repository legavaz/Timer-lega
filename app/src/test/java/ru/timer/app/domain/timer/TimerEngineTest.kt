package ru.timer.app.domain.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerEngineTest {

    private class FakeClock(var now: Long = 0L) : Clock {
        override fun nowMs(): Long = now
        fun advance(ms: Long) {
            now += ms
        }
    }

    private fun engineWith(clock: FakeClock = FakeClock()): Pair<TimerEngine, FakeClock> =
        TimerEngine(clock) to clock

    @Test
    fun `quick timer counts down and finishes`() {
        val (engine, clock) = engineWith()
        engine.startQuickTimer(30)

        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(1, round)
            assertEquals(1, totalRounds)
            assertEquals(30_000L, remainingMs)
            assertEquals(30_000L, totalRemainingMs)
            assertTrue(isRunning)
            assertTrue(isQuickTimer)
        }

        clock.advance(10_000)
        engine.tick()
        assertEquals(20_000L, engine.state.value.remainingMs)

        clock.advance(20_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Finished, phase)
            assertEquals(0L, remainingMs)
            assertFalse(isRunning)
            assertFalse(isPaused)
        }
    }

    @Test
    fun `program goes prepare work rest work and no rest after last round`() {
        val (engine, clock) = engineWith()
        engine.startProgram(
            TimerConfig(
                name = "Тест",
                prepareSec = 3,
                workSec = 30,
                restSec = 10,
                rounds = 2,
            ),
        )

        with(engine.state.value) {
            assertEquals(TimerPhase.Prepare, phase)
            assertEquals(0, round)
            assertEquals(73_000L, totalRemainingMs)
        }

        clock.advance(3_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(1, round)
            assertEquals(30_000L, remainingMs)
        }

        clock.advance(30_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Rest, phase)
            assertEquals(1, round)
            assertEquals(10_000L, remainingMs)
            assertEquals(40_000L, totalRemainingMs)
        }

        clock.advance(10_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(2, round)
            assertEquals(30_000L, remainingMs)
            assertEquals(30_000L, totalRemainingMs)
        }

        clock.advance(30_000)
        engine.tick()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `zero rest is skipped`() {
        val (engine, clock) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 10, restSec = 0, rounds = 2))

        assertEquals(TimerPhase.Work, engine.state.value.phase)
        clock.advance(10_000)
        engine.tick()

        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(2, round)
        }
    }

    @Test
    fun `zero preparation starts work immediately`() {
        val (engine, _) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 20, restSec = 5, rounds = 3))

        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(1, round)
            assertEquals(20_000L, remainingMs)
        }
    }

    @Test
    fun `pause keeps remaining time regardless of elapsed wall time`() {
        val (engine, clock) = engineWith()
        engine.startQuickTimer(30)
        clock.advance(10_000)
        engine.tick()
        engine.pause()

        with(engine.state.value) {
            assertTrue(isPaused)
            assertEquals(20_000L, remainingMs)
        }

        clock.advance(5 * 60_000L)
        engine.tick()
        assertEquals(20_000L, engine.state.value.remainingMs)

        engine.resume()
        assertFalse(engine.state.value.isPaused)
        assertEquals(20_000L, engine.state.value.remainingMs)

        clock.advance(19_999)
        engine.tick()
        assertEquals(TimerPhase.Work, engine.state.value.phase)

        clock.advance(1)
        engine.tick()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `skip moves through prepare work rest and finish`() {
        val (engine, _) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 3, workSec = 30, restSec = 10, rounds = 2))

        engine.skip()
        assertEquals(TimerPhase.Work, engine.state.value.phase)
        assertEquals(1, engine.state.value.round)

        engine.skip()
        assertEquals(TimerPhase.Rest, engine.state.value.phase)
        assertEquals(1, engine.state.value.round)

        engine.skip()
        assertEquals(TimerPhase.Work, engine.state.value.phase)
        assertEquals(2, engine.state.value.round)

        engine.skip()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `skip while paused goes to next phase without fast-forwarding`() {
        val (engine, clock) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 30, restSec = 10, rounds = 2))
        engine.pause()
        clock.advance(10 * 60_000L)

        engine.skip()
        assertEquals(TimerPhase.Rest, engine.state.value.phase)
        assertEquals(10_000L, engine.state.value.remainingMs)
        assertFalse(engine.state.value.isPaused)
    }

    @Test
    fun `add seconds extends current phase and deadline`() {
        val (engine, clock) = engineWith()
        engine.startQuickTimer(30)
        clock.advance(10_000)
        engine.addSeconds(15)

        with(engine.state.value) {
            assertEquals(35_000L, remainingMs)
            assertEquals(45_000L, phaseDurationMs)
            assertEquals(35_000L, totalRemainingMs)
        }

        clock.advance(34_999)
        engine.tick()
        assertEquals(TimerPhase.Work, engine.state.value.phase)
        assertEquals(1L, engine.state.value.remainingMs)

        clock.advance(1)
        engine.tick()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `add seconds while paused extends paused remainder`() {
        val (engine, clock) = engineWith()
        engine.startQuickTimer(30)
        clock.advance(10_000)
        engine.tick()
        engine.pause()

        engine.addSeconds(15)
        assertEquals(35_000L, engine.state.value.remainingMs)

        clock.advance(60_000)
        engine.resume()
        clock.advance(34_999)
        engine.tick()
        assertEquals(TimerPhase.Work, engine.state.value.phase)
        clock.advance(1)
        engine.tick()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `add round inserts rest before the new last round`() {
        val (engine, clock) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 10, restSec = 5, rounds = 1))
        clock.advance(5_000)
        engine.tick()
        engine.addRound()

        assertEquals(2, engine.state.value.totalRounds)
        assertEquals(20_000L, engine.state.value.totalRemainingMs)

        clock.advance(5_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Rest, phase)
            assertEquals(1, round)
            assertEquals(5_000L, remainingMs)
        }

        clock.advance(5_000)
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(2, round)
        }

        clock.advance(10_000)
        engine.tick()
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `timer does not drift over 20 minutes with coarse ticks`() {
        val (engine, clock) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 60, restSec = 0, rounds = 20))

        val totalMs = 20 * 60_000L
        var elapsed = 0L
        while (elapsed < totalMs) {
            val step = minOf(7_000L, totalMs - elapsed)
            clock.advance(step)
            elapsed += step
            engine.tick()
            if (elapsed < totalMs) {
                assertFalse(
                    "Timer finished early at ${elapsed}ms",
                    engine.state.value.isFinished,
                )
            }
        }

        assertEquals(totalMs, clock.now)
        assertEquals(TimerPhase.Finished, engine.state.value.phase)
    }

    @Test
    fun `timer stays accurate when ticks are delayed`() {
        val (engine, clock) = engineWith()
        engine.startProgram(TimerConfig(prepareSec = 0, workSec = 60, restSec = 0, rounds = 3))

        // Один тик раз в 25 секунд: движок обязан доехать по дедлайнам.
        clock.advance(25_000)
        engine.tick()
        assertEquals(35_000L, engine.state.value.remainingMs)

        clock.advance(70_000) // now = 95s, должны пройти работа 1 и отдыха нет
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(2, round)
            assertEquals(25_000L, remainingMs)
        }

        clock.advance(70_000) // now = 165s, третий раунд идёт
        engine.tick()
        with(engine.state.value) {
            assertEquals(TimerPhase.Work, phase)
            assertEquals(3, round)
            assertEquals(15_000L, remainingMs)
        }
    }

    @Test
    fun `stop resets to idle`() {
        val (engine, _) = engineWith()
        engine.startQuickTimer(30)
        engine.stop()

        with(engine.state.value) {
            assertEquals(TimerPhase.Idle, phase)
            assertEquals(0, totalRounds)
            assertEquals(0L, remainingMs)
            assertFalse(isRunning)
        }
    }

    @Test
    fun `remaining seconds round up`() {
        val state = TimerState(remainingMs = 29_001L)
        assertEquals(30, state.remainingSeconds)

        assertEquals(1, TimerState(remainingMs = 1L).remainingSeconds)
        assertEquals(0, TimerState(remainingMs = 0L).remainingSeconds)
    }
}
