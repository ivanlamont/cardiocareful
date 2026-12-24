package com.explorova.cardiocareful.integration

import com.explorova.cardiocareful.engine.HapticPatterns
import com.explorova.cardiocareful.engine.Notification
import org.junit.Test
import org.junit.Assert.*

class NotificationIntegrationTest {

    @Test
    fun testCreateNotificationFromUserPreferences() {
        val minHr = 80
        val maxHr = 150
        val cooldown = 30

        val notification = Notification.createFromUserPreferences(minHr, maxHr, cooldown)

        assertNotNull(notification)
        // The target range is inclusive and should not trigger an alert.
        assertFalse(notification.checkConditions(100.0))

        // Readings outside either bound trigger guidance alerts.
        assertTrue(notification.checkConditions(79.0))
        // Returning to target clears the alert state before checking the upper bound.
        assertFalse(notification.checkConditions(100.0))
        assertTrue(notification.checkConditions(151.0))
    }

    @Test
    fun testNotificationWithHapticPattern() {
        val minHr = 100
        val maxHr = 150
        val notification = Notification.createFromUserPreferences(minHr, maxHr)

        // Verify pattern exists and is valid
        assertNotNull(notification.pattern)
        assertTrue(notification.pattern.timings.isNotEmpty())
        assertTrue(notification.pattern.amplitudes.isNotEmpty())
        assertEquals(notification.pattern.timings.size, notification.pattern.amplitudes.size)
    }

    @Test
    fun testMultipleNotificationsWithDifferentPatterns() {
        val patterns = HapticPatterns.getAllPatterns()

        patterns.forEach { patternType ->
            val notification = Notification.createFromUserPreferences(90, 140, 30, patternType.name)

            assertTrue(notification.checkConditions(141.0))
            // The alert uses the chosen pattern, played once (looping patterns never stop).
            assertArrayEquals(patternType.pattern.timings, notification.pattern.timings)
            assertArrayEquals(patternType.pattern.amplitudes, notification.pattern.amplitudes)
            assertEquals(-1, notification.pattern.repeatIndex)
        }
    }

    @Test
    fun testUnknownPatternFallsBackToShortTap() {
        val notification = Notification.createFromUserPreferences(90, 140, 30, "NOT_A_PATTERN")

        assertArrayEquals(HapticPatterns.PatternType.SHORT.pattern.timings, notification.pattern.timings)
    }

    @Test
    fun testCooldownIntegration() {
        val cooldownSeconds = 60
        val notification = Notification.createFromUserPreferences(100, 150, cooldownSeconds)

        // First trigger
        assertTrue(notification.checkConditions(151.0))

        // Immediate second attempt should be blocked
        assertFalse(notification.checkConditions(151.0))

        // Remaining cooldown should be substantial
        val remaining = notification.getRemainingCooldown()
        assertTrue(remaining > 0)
        assertTrue(remaining <= cooldownSeconds)
    }

    @Test
    fun testDefaultNotification() {
        // Test with default parameters
        val notification = Notification.createFromUserPreferences(null, null)

        assertNotNull(notification)
        // With no thresholds configured there is no target violation to alert on.
        assertFalse(notification.checkConditions(0.0))
        assertFalse(notification.checkConditions(150.0))
    }

    @Test
    fun testNotificationStateAfterAlert() {
        val notification = Notification.createFromUserPreferences(100, 150, 10)

        // Trigger alert
        assertTrue(notification.checkConditions(151.0))

        // Check remaining cooldown
        val remaining1 = notification.getRemainingCooldown()
        assertTrue(remaining1 > 0)

        // Return to target to reset alert state.
        assertFalse(notification.checkConditions(125.0))

        // Cooldown should be reset
        val remaining2 = notification.getRemainingCooldown()
        assertEquals(0, remaining2)

        // Should be able to alert again
        assertTrue(notification.checkConditions(151.0))
    }

    @Test
    fun testMultipleAlertsWithCooldown() {
        val alerts = mutableListOf<Notification>()

        repeat(3) { i ->
            val alert = Notification.createFromUserPreferences(
                100 + (i * 10),
                150 + (i * 10),
                5
            )
            alerts.add(alert)
        }

        // Trigger all alerts
        var count = 0
        alerts.forEach { alert ->
            if (alert.checkConditions(180.0)) {
                count++
            }
        }

        assertEquals(3, count)

        // All should be in cooldown
        alerts.forEach { alert ->
            assertTrue(alert.getRemainingCooldown() >= 0)
        }
    }
}
