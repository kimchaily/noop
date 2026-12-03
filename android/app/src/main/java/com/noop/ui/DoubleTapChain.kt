package com.noop.ui

/**
 * Chained strap double-taps. The strap firmware reports exactly one physical gesture, DOUBLE_TAP (event
 * 14); there is no single-tap or triple-tap event. So "tap counts" are built in the app: double-taps that
 * follow each other within [CHAIN_WINDOW_MS] are counted as one chain, and the chain's length (1, 2 or
 * [MAX_DOUBLE_TAPS]) picks which [DoubleTapAction] runs.
 *
 * Pure (no Android, no BLE) so the counting and key mapping are unit-tested; [AppViewModel] owns the
 * timer and runs the action.
 */
object DoubleTapChain {

    /** Longest chain that can carry its own action (double-tap once, twice, three times). */
    const val MAX_DOUBLE_TAPS = 3

    /**
     * How long after a double-tap the next one still extends the chain. It also caps the delay a lone
     * double-tap waits before acting — but only while a longer chain has an action assigned; with
     * just the single double-tap set up, it fires instantly as before. Covers a relaxed human rhythm
     * plus BLE notification latency on a power-saving link.
     */
    const val CHAIN_WINDOW_MS = 2_000L

    /**
     * SharedPreferences key holding the action for a chain of [count] double-taps (stored as the enum
     * NAME). Count 1 keeps the original pre-chain key so an existing choice carries over untouched.
     */
    fun prefKey(count: Int): String =
        if (count <= 1) "noop.doubleTapAction" else "noop.doubleTapAction.x$count"

    /** The action assigned to a chain of [count] double-taps; [DoubleTapAction.NONE] when out of range. */
    fun actionFor(actions: List<DoubleTapAction>, count: Int): DoubleTapAction =
        actions.getOrNull(count - 1) ?: DoubleTapAction.NONE

    /** The longest chain that has an action (0 when nothing is assigned at all). */
    fun highestAssigned(actions: List<DoubleTapAction>): Int {
        for (i in actions.indices.reversed()) {
            if (actions[i] != DoubleTapAction.NONE) return i + 1
        }
        return 0
    }

    /** Row label in the Automations card: "Once", "Twice", "3 times". */
    fun countLabel(count: Int): String = when (count) {
        1 -> "Once"
        2 -> "Twice"
        else -> "$count times"
    }

    /** The rhythm to tap, shown under the row label: "tap-tap · tap-tap". */
    fun rhythm(count: Int): String = List(count.coerceAtLeast(1)) { "tap-tap" }.joinToString(" · ")
}

/**
 * Counts one chain of strap double-taps. Feed every fresh double-tap to [onDoubleTap]; it either says
 * "act now" ([Step.Fire]) or "wait for a possible next tap" ([Step.Wait]), in which case the caller
 * starts a [Step.Wait.windowMs] timer that a further double-tap cancels, and calls [flush] when it runs
 * out. Not thread-safe: drive it from one thread (the ViewModel uses the main thread).
 */
class DoubleTapSequencer(
    private val windowMs: Long = DoubleTapChain.CHAIN_WINDOW_MS,
    private val maxCount: Int = DoubleTapChain.MAX_DOUBLE_TAPS,
) {
    sealed class Step {
        /** Run the action for a chain of [count] double-taps now; the chain is over. */
        data class Fire(val count: Int) : Step()

        /** [count] double-taps so far; wait up to [windowMs] for another, then call [flush]. */
        data class Wait(val count: Int, val windowMs: Long) : Step()

        /** No chain length has an action: ignore the tap. */
        object Ignore : Step()
    }

    private var count = 0
    private var lastTapAtMs = 0L

    /**
     * A fresh double-tap at [nowMs] (a monotonic clock). [highestAssigned] is
     * [DoubleTapChain.highestAssigned] of the current choices: reaching it fires straight away, since no
     * longer chain could do anything — so a setup with only the single double-tap never waits.
     */
    fun onDoubleTap(nowMs: Long, highestAssigned: Int): Step {
        if (highestAssigned <= 0) {
            reset()
            return Step.Ignore
        }
        // A tap after the window already closed (the timer hasn't run yet) starts a new chain.
        if (count > 0 && nowMs - lastTapAtMs > windowMs) count = 0
        count = (count + 1).coerceAtMost(maxCount)
        lastTapAtMs = nowMs
        if (count >= highestAssigned.coerceAtMost(maxCount)) {
            val fired = count
            reset()
            return Step.Fire(fired)
        }
        return Step.Wait(count, windowMs)
    }

    /** The wait ran out: the chain length to act on (0 when nothing is pending). Ends the chain. */
    fun flush(): Int {
        val pending = count
        reset()
        return pending
    }

    private fun reset() {
        count = 0
        lastTapAtMs = 0L
    }
}
