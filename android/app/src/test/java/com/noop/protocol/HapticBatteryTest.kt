package com.noop.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-logic tests for the battery read-out encoder: one buzz per full 10 %, a wider counting pause after
 * every fifth buzz, one long buzz under 10 %, and nothing when the charge is unknown.
 */
class HapticBatteryTest {
    private val i = HapticClock.INTRA_GAP_MS
    private val g = HapticClock.GROUP_GAP_MS
    private fun shrt(gap: Int) = HapticClock.Pulse(HapticClock.SHORT_MS, gap)

    /** "70 % and up" is 7, up to but not including 80 %; 80 % is 8; a full strap is 10. */
    @Test
    fun tens_countsFullTensOnly() {
        assertEquals(7, HapticBattery.tens(70.0))
        assertEquals(7, HapticBattery.tens(79.9))
        assertEquals(8, HapticBattery.tens(80.0))
        assertEquals(10, HapticBattery.tens(100.0))
        assertEquals(0, HapticBattery.tens(9.9))
    }

    /** Out-of-range readings are clamped, never crash or buzz more than 10 times. */
    @Test
    fun tens_clampsOutOfRange() {
        assertEquals(10, HapticBattery.tens(150.0))
        assertEquals(0, HapticBattery.tens(-5.0))
    }

    /** 70 % → exactly 7 short buzzes: five, a wider pause, two more; the last has no trailing gap. */
    @Test
    fun pulses_70_isSevenShortBuzzes() {
        val expected = listOf(shrt(i), shrt(i), shrt(i), shrt(i), shrt(g), shrt(i), shrt(0))
        assertEquals(expected, HapticBattery.pulses(70.0))
        assertEquals(expected, HapticBattery.pulses(74.5))
    }

    /** 80 % → exactly 8 short buzzes. */
    @Test
    fun pulses_80_isEightShortBuzzes() {
        val expected = listOf(shrt(i), shrt(i), shrt(i), shrt(i), shrt(g), shrt(i), shrt(i), shrt(0))
        assertEquals(expected, HapticBattery.pulses(80.0))
    }

    /** 100 % → 10 buzzes; the pause after the fifth only, the last ends the run. */
    @Test
    fun pulses_100_isTenWithOnePause() {
        val expected = listOf(
            shrt(i), shrt(i), shrt(i), shrt(i), shrt(g),
            shrt(i), shrt(i), shrt(i), shrt(i), shrt(0),
        )
        assertEquals(expected, HapticBattery.pulses(100.0))
    }

    /** Exactly five: the group pause would be trailing, so it is dropped like any last gap. */
    @Test
    fun pulses_50_endsWithoutTrailingPause() {
        assertEquals(listOf(shrt(i), shrt(i), shrt(i), shrt(i), shrt(0)), HapticBattery.pulses(50.0))
    }

    /** Under 10 % there's no full ten: one long buzz, so the tap visibly (feelably) registered. */
    @Test
    fun pulses_under10_isOneLongBuzz() {
        val pulses = HapticBattery.pulses(5.0)
        assertEquals(listOf(HapticClock.Pulse(HapticClock.LONG_MS, 0)), pulses)
        assertTrue(pulses.single().isLong)
    }

    /** Every per-ten buzz is a SHORT one (one light buzz each, never the heavier long). */
    @Test
    fun pulses_tensAreAllShort() {
        for (pct in 10..100 step 10) {
            val pulses = HapticBattery.pulses(pct.toDouble())
            assertEquals(pct / 10, pulses.size)
            assertFalse(pulses.any { it.isLong })
        }
    }

    /** No reading yet → nothing to buzz (the caller asks the strap for one instead). */
    @Test
    fun pulses_unknownIsEmpty() {
        assertEquals(emptyList<HapticClock.Pulse>(), HapticBattery.pulses(null))
        assertEquals(emptyList<HapticClock.Pulse>(), HapticBattery.pulses(Double.NaN))
    }
}
