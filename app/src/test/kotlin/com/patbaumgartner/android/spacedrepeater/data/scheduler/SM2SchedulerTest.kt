package com.patbaumgartner.android.spacedrepeater.data.scheduler

import com.patbaumgartner.android.spacedrepeater.domain.model.CardPhase
import com.patbaumgartner.android.spacedrepeater.domain.model.CardState
import com.patbaumgartner.android.spacedrepeater.domain.model.ReviewRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SM2SchedulerTest {
    private val scheduler = SM2Scheduler()
    private val now = Instant.now()

    private fun reviewState(interval: Int, ef: Float, phase: CardPhase = CardPhase.REVIEW) = CardState(
        cardId = 1L,
        repetitions = 5,
        easeFactor = ef,
        interval = interval,
        dueAt = now,
        phase = phase,
    )

    @Test
    fun `new card Good graduates to 1 day interval`() {
        val schedule = scheduler.calculateNextReview(reviewState(0, 2.5f, CardPhase.NEW), ReviewRating.GOOD, now)
        assertEquals(1, schedule.interval)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofDays(1)), schedule.dueAt)
    }

    @Test
    fun `new card Easy graduates to 6 day interval`() {
        val schedule = scheduler.calculateNextReview(reviewState(0, 2.5f, CardPhase.NEW), ReviewRating.EASY, now)
        assertEquals(6, schedule.interval)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofDays(6)), schedule.dueAt)
    }

    @Test
    fun `second correct answer after graduation takes the 6 day step`() {
        // ADR-0004: first correct -> 1 day, second -> 6 days, then previous x EF.
        val schedule = scheduler.calculateNextReview(reviewState(1, 2.5f), ReviewRating.GOOD, now)
        assertEquals(6, schedule.interval)
        assertEquals(now.plus(Duration.ofDays(6)), schedule.dueAt)
    }

    @Test
    fun `third correct answer multiplies the 6 day interval by ease factor`() {
        val schedule = scheduler.calculateNextReview(reviewState(6, 2.5f), ReviewRating.GOOD, now)
        assertEquals(15, schedule.interval)
    }

    @Test
    fun `learning Again stays in learning with 1 minute step`() {
        val schedule = scheduler.calculateNextReview(reviewState(0, 2.5f, CardPhase.LEARNING), ReviewRating.AGAIN, now)
        assertEquals(CardPhase.LEARNING, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofMinutes(1)), schedule.dueAt)
    }

    @Test
    fun `learning Good graduates to review`() {
        val schedule = scheduler.calculateNextReview(reviewState(0, 2.5f, CardPhase.LEARNING), ReviewRating.GOOD, now)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofDays(1)), schedule.dueAt)
    }

    @Test
    fun `ease factor never drops below 13`() {
        val schedule = scheduler.calculateNextReview(reviewState(100, 1.3f), ReviewRating.AGAIN, now)
        assertTrue("ease factor must be >= 1.3 but was ${schedule.easeFactor}", schedule.easeFactor >= 1.3f)
    }

    @Test
    fun `good with interval 10 and ef 25 yields interval 25`() {
        val schedule = scheduler.calculateNextReview(reviewState(10, 2.5f), ReviewRating.GOOD, now)
        assertEquals(25, schedule.interval)
        assertEquals(2.5f, schedule.easeFactor, 0.001f)
    }

    @Test
    fun `easy adds bonus to interval`() {
        val schedule = scheduler.calculateNextReview(reviewState(10, 2.5f), ReviewRating.EASY, now)
        @Suppress("MATH_ROUND_IS_LONG") // Intentionally uses Java's round-half-up to verify scheduler's rounding
        val expected = Math.round(Math.round(10 * 2.65f) * 1.3f).toInt()
        assertEquals(expected, schedule.interval)
        assertEquals(2.65f, schedule.easeFactor, 0.001f)
    }

    @Test
    fun `lapse resets to relearning phase with 1 minute step`() {
        val schedule = scheduler.calculateNextReview(reviewState(50, 2.5f), ReviewRating.AGAIN, now)
        assertEquals(CardPhase.RELEARNING, schedule.nextPhase)
        assertEquals(1, schedule.interval)
        assertEquals(now.plus(Duration.ofMinutes(1)), schedule.dueAt)
    }

    @Test
    fun `relearning Good graduates back to review`() {
        val schedule = scheduler.calculateNextReview(reviewState(1, 2.5f, CardPhase.RELEARNING), ReviewRating.GOOD, now)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofDays(1)), schedule.dueAt)
    }

    // ─── Golden tests for ADR-0004 Anki deltas ─────────────────────────────────────

    @Test
    fun `easy on review multiplies interval by updated ease then easy bonus`() {
        // ADR-0004 golden value: interval 10, EF 2.5 → updated ef = 2.65;
        // base = round(10 * 2.65) = 27, easy = round(27 * 1.3) = 35 (matches Anki).
        val schedule = scheduler.calculateNextReview(reviewState(10, 2.5f), ReviewRating.EASY, now)
        assertEquals(35, schedule.interval)
        assertEquals(2.65f, schedule.easeFactor, 0.001f)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
    }

    @Test
    fun `learning EASY graduates to 6 days`() {
        // Learning EASY bypasses the learning steps and graduates straight to REVIEW at 6 days
        val schedule = scheduler.calculateNextReview(reviewState(0, 2.5f, CardPhase.LEARNING), ReviewRating.EASY, now)
        assertEquals(6, schedule.interval)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(now.plus(Duration.ofDays(6)), schedule.dueAt)
    }

    @Test
    fun `learning AGAIN with low EF floors at 13`() {
        val schedule = scheduler.calculateNextReview(reviewState(0, 1.31f, CardPhase.NEW), ReviewRating.AGAIN, now)
        assertEquals(1.3f, schedule.easeFactor, 0.001f)
    }

    @Test
    fun `easy right after graduation yields an 8 day interval`() {
        // Card with interval=1 (just graduated), rated EASY:
        // interval <= 1 takes the 6-day first review-step interval, then the
        // easy bonus: round(6 * 1.3) = 8.
        val schedule = scheduler.calculateNextReview(reviewState(1, 2.5f), ReviewRating.EASY, now)
        assertEquals(8, schedule.interval)
        assertEquals(CardPhase.REVIEW, schedule.nextPhase)
        assertEquals(2.65f, schedule.easeFactor, 0.001f)
    }
}
