package com.explorova.cardiocareful.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateGuidanceMonitorTest {
    @Test
    fun requiresThreeConsecutiveReadingsOutsideTarget() {
        val monitor = HeartRateGuidanceMonitor(minTargetBpm = 80, maxTargetBpm = 150)

        assertEquals(HeartRateGuidance.WAITING_FOR_STABLE_READING, monitor.onReading(155.0, 1_000).guidance)
        assertEquals(HeartRateGuidance.WAITING_FOR_STABLE_READING, monitor.onReading(156.0, 2_000).guidance)
        val confirmed = monitor.onReading(157.0, 3_000)

        assertEquals(HeartRateGuidance.REDUCE_EFFORT, confirmed.guidance)
        assertTrue(confirmed.confirmedOutOfRange)
    }

    @Test
    fun singleSpikeDoesNotChangeGuidanceOrBecomeAccepted() {
        val monitor = HeartRateGuidanceMonitor(minTargetBpm = 80, maxTargetBpm = 150)
        assertEquals(HeartRateGuidance.IN_TARGET, monitor.onReading(100.0, 1_000).guidance)

        val spike = monitor.onReading(190.0, 2_000)
        assertNull(spike.acceptedHeartRate)
        assertFalse(spike.confirmedOutOfRange)
        assertEquals(HeartRateGuidance.WAITING_FOR_STABLE_READING, spike.guidance)

        assertEquals(HeartRateGuidance.IN_TARGET, monitor.onReading(101.0, 3_000).guidance)
    }

    @Test
    fun consistentStepChangeIsAcceptedButStillNeedsZoneConfirmation() {
        val monitor = HeartRateGuidanceMonitor(minTargetBpm = 80, maxTargetBpm = 150)
        monitor.onReading(100.0, 1_000)

        assertNull(monitor.onReading(140.0, 2_000).acceptedHeartRate)
        val confirmedStep = monitor.onReading(142.0, 3_000)

        assertEquals(142.0, confirmedStep.acceptedHeartRate!!, 0.0)
        assertEquals(HeartRateGuidance.IN_TARGET, confirmedStep.guidance)
    }

    @Test
    fun returningToTargetClearsOutOfRangeConfirmation() {
        val monitor = HeartRateGuidanceMonitor(minTargetBpm = 80, maxTargetBpm = 150)
        monitor.onReading(155.0, 1_000)
        monitor.onReading(156.0, 2_000)

        val returned = monitor.onReading(150.0, 3_000)
        assertEquals(HeartRateGuidance.IN_TARGET, returned.guidance)
        assertFalse(returned.confirmedOutOfRange)
        assertEquals(HeartRateGuidance.WAITING_FOR_STABLE_READING, monitor.onReading(155.0, 4_000).guidance)
    }

    @Test
    fun readingBecomesStaleAfterTimeout() {
        val monitor = HeartRateGuidanceMonitor(minTargetBpm = 80, maxTargetBpm = 150)
        monitor.onReading(100.0, 1_000)

        assertEquals(HeartRateGuidance.IN_TARGET, monitor.currentGuidance(11_000))
        assertEquals(HeartRateGuidance.STALE, monitor.currentGuidance(11_001))
    }
}
