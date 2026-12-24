package com.explorova.cardiocareful.background

import androidx.health.services.client.data.ExerciseEndReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutEndReasonTest {

    @Test
    fun userEndingTheWorkoutIsSilent() {
        assertNull(HeartRateMonitorService.messageForEndReason(ExerciseEndReason.USER_END))
    }

    @Test
    fun anotherAppTakingOverExplainsWhatHappened() {
        assertEquals(
            HeartRateMonitorService.SUPERSEDED_MESSAGE,
            HeartRateMonitorService.messageForEndReason(ExerciseEndReason.AUTO_END_SUPERSEDED),
        )
    }

    @Test
    fun everyOtherReasonStillTellsTheUser() {
        listOf(
            ExerciseEndReason.UNKNOWN,
            ExerciseEndReason.AUTO_END_PERMISSION_LOST,
            ExerciseEndReason.AUTO_END_PAUSE_EXPIRED,
            ExerciseEndReason.AUTO_END_MISSING_LISTENER,
            ExerciseEndReason.AUTO_END_PREPARE_EXPIRED,
        ).forEach { reason ->
            assertNotNull("reason $reason", HeartRateMonitorService.messageForEndReason(reason))
        }
    }
}
