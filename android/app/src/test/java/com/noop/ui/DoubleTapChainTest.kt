package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Chained strap double-taps (once / twice / three times): the pref keys, which chain length is the
 * highest one in use, and the sequencer that turns a stream of double-taps into one action.
 */
class DoubleTapChainTest {
    private val none = DoubleTapAction.NONE
    private val buzz = DoubleTapAction.BUZZ_BACK
    private val battery = DoubleTapAction.BATTERY_BUZZ
    private val window = DoubleTapChain.CHAIN_WINDOW_MS

    // --- keys + lookups ---

    /** The single double-tap keeps the original key, so a choice made before chains carries over. */
    @Test
    fun prefKey_singleKeepsOriginalKey() {
        assertEquals("noop.doubleTapAction", DoubleTapChain.prefKey(1))
        assertEquals("noop.doubleTapAction.x2", DoubleTapChain.prefKey(2))
        assertEquals("noop.doubleTapAction.x3", DoubleTapChain.prefKey(3))
    }

    @Test
    fun actionFor_outOfRangeIsNone() {
        val actions = listOf(buzz, battery, none)
        assertEquals(buzz, DoubleTapChain.actionFor(actions, 1))
        assertEquals(battery, DoubleTapChain.actionFor(actions, 2))
        assertEquals(none, DoubleTapChain.actionFor(actions, 0))
        assertEquals(none, DoubleTapChain.actionFor(actions, 4))
    }

    @Test
    fun highestAssigned_findsLongestChainInUse() {
        assertEquals(0, DoubleTapChain.highestAssigned(listOf(none, none, none)))
        assertEquals(1, DoubleTapChain.highestAssigned(listOf(buzz, none, none)))
        assertEquals(2, DoubleTapChain.highestAssigned(listOf(none, battery, none)))
        assertEquals(3, DoubleTapChain.highestAssigned(listOf(buzz, none, battery)))
    }

    /** The new action round-trips through its stored NAME; an unknown name falls back to Nothing. */
    @Test
    fun batteryBuzz_roundTripsThroughStoredName() {
        assertEquals(battery, DoubleTapAction.fromRaw(battery.name))
        assertEquals(none, DoubleTapAction.fromRaw("NOT_AN_ACTION"))
    }

    @Test
    fun labels() {
        assertEquals("Once", DoubleTapChain.countLabel(1))
        assertEquals("Twice", DoubleTapChain.countLabel(2))
        assertEquals("3 times", DoubleTapChain.countLabel(3))
        assertEquals("tap-tap · tap-tap", DoubleTapChain.rhythm(2))
    }

    // --- sequencer ---

    /** Only the single double-tap set up → fires instantly, exactly as before chains existed. */
    @Test
    fun onlySingleAssigned_firesImmediately() {
        val seq = DoubleTapSequencer()
        assertEquals(DoubleTapSequencer.Step.Fire(1), seq.onDoubleTap(0, highestAssigned = 1))
        assertEquals(DoubleTapSequencer.Step.Fire(1), seq.onDoubleTap(300, highestAssigned = 1))
    }

    @Test
    fun nothingAssigned_ignores() {
        val seq = DoubleTapSequencer()
        assertEquals(DoubleTapSequencer.Step.Ignore, seq.onDoubleTap(0, highestAssigned = 0))
        assertEquals(0, seq.flush())
    }

    /** With "twice" set, a lone double-tap waits, then the timer's flush reports a chain of 1. */
    @Test
    fun loneTap_waitsThenFlushesOne() {
        val seq = DoubleTapSequencer()
        assertEquals(DoubleTapSequencer.Step.Wait(1, window), seq.onDoubleTap(0, highestAssigned = 2))
        assertEquals(1, seq.flush())
        assertEquals(0, seq.flush())
    }

    /** Two double-taps inside the window reach the highest chain in use → fire at once, no wait. */
    @Test
    fun twoTaps_fireTwiceImmediately() {
        val seq = DoubleTapSequencer()
        seq.onDoubleTap(0, highestAssigned = 2)
        assertEquals(DoubleTapSequencer.Step.Fire(2), seq.onDoubleTap(900, highestAssigned = 2))
        assertEquals(0, seq.flush())
    }

    @Test
    fun threeTaps_fireThreeTimes() {
        val seq = DoubleTapSequencer()
        assertEquals(DoubleTapSequencer.Step.Wait(1, window), seq.onDoubleTap(0, highestAssigned = 3))
        assertEquals(DoubleTapSequencer.Step.Wait(2, window), seq.onDoubleTap(800, highestAssigned = 3))
        assertEquals(DoubleTapSequencer.Step.Fire(3), seq.onDoubleTap(1_600, highestAssigned = 3))
    }

    /** "3 times" set but the user stops at two: the flush reports 2 (runs the "twice" action). */
    @Test
    fun stopAtTwo_flushesTwo() {
        val seq = DoubleTapSequencer()
        seq.onDoubleTap(0, highestAssigned = 3)
        seq.onDoubleTap(800, highestAssigned = 3)
        assertEquals(2, seq.flush())
    }

    /** A double-tap after the window closed starts a new chain even if the timer hasn't run yet. */
    @Test
    fun tapAfterWindow_startsNewChain() {
        val seq = DoubleTapSequencer()
        seq.onDoubleTap(0, highestAssigned = 3)
        assertEquals(DoubleTapSequencer.Step.Wait(1, window), seq.onDoubleTap(window + 1, highestAssigned = 3))
    }

    /** Right at the window edge still chains. */
    @Test
    fun tapAtWindowEdge_stillChains() {
        val seq = DoubleTapSequencer()
        seq.onDoubleTap(0, highestAssigned = 2)
        assertEquals(DoubleTapSequencer.Step.Fire(2), seq.onDoubleTap(window, highestAssigned = 2))
    }

    /** After a chain fires, the next double-tap starts counting from 1 again. */
    @Test
    fun afterFire_nextTapStartsFresh() {
        val seq = DoubleTapSequencer()
        seq.onDoubleTap(0, highestAssigned = 2)
        seq.onDoubleTap(500, highestAssigned = 2)
        assertEquals(DoubleTapSequencer.Step.Wait(1, window), seq.onDoubleTap(1_000, highestAssigned = 2))
    }
}
