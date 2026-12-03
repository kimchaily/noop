package com.noop.protocol

import kotlin.math.floor

/**
 * Haptic battery read-out: turn the strap's charge into a countable run of wrist buzzes, one buzz per
 * full 10 %, so the charge can be read off the wrist without a screen (70-79 % → 7 buzzes,
 * 80-89 % → 8, 100 % → 10).
 *
 * PURE, like [HapticClock]: percent in, pulse list out, no I/O and no BLE. The trigger
 * ([com.noop.ble.WhoopBleClient.buzzBatteryNow]) plays the list through the same hardware-confirmed
 * buzz the Haptic Clock uses, so the two read-outs feel alike on the wrist.
 *
 * Reading the buzzes:
 *  - one SHORT buzz per full 10 %, spaced by the Haptic Clock's intra-group gap;
 *  - after the fifth buzz the pause is the Haptic Clock's wider group gap, so 7 reads as "5 … 2" and
 *    is easy to count by feel (still exactly 7 buzzes);
 *  - under 10 % there is no full ten to count, so it plays ONE LONG buzz instead of nothing — silence
 *    would be indistinguishable from "the tap didn't register".
 */
object HapticBattery {

    /** Buzzes per group before the wider counting pause. */
    const val GROUP_SIZE = 5

    /** Full tens in [pct] (clamped to 0..100): 79.9 → 7, 80 → 8, 100 → 10, 9.9 → 0. */
    fun tens(pct: Double): Int = floor(pct.coerceIn(0.0, 100.0) / 10.0).toInt()

    /**
     * The buzz schedule for [pct]. Empty when the charge is unknown (null / NaN) — callers treat an
     * empty list as "nothing to buzz yet". The last pulse carries no trailing gap.
     */
    fun pulses(pct: Double?): List<HapticClock.Pulse> {
        if (pct == null || pct.isNaN()) return emptyList()
        val n = tens(pct)
        if (n == 0) return listOf(HapticClock.Pulse(HapticClock.LONG_MS, 0))
        return List(n) { i ->
            val gap = when {
                i == n - 1 -> 0
                (i + 1) % GROUP_SIZE == 0 -> HapticClock.GROUP_GAP_MS
                else -> HapticClock.INTRA_GAP_MS
            }
            HapticClock.Pulse(HapticClock.SHORT_MS, gap)
        }
    }
}
