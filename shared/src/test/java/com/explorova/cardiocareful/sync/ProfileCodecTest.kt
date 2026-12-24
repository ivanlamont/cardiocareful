package com.explorova.cardiocareful.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCodecTest {
    private val walking = HeartRateProfile("walk", "Walking", 70, 110, "WAVE", 45, true)
    private val intervals = HeartRateProfile("int", "Intervals", 110, 170, "EMERGENCY", 15, false)

    @Test
    fun roundTripPreservesEveryField() {
        val bundle = ProfileBundle(listOf(walking, intervals), activeProfileId = "int", updatedAtMillis = 1234L)

        val decoded = ProfileCodec.decode(ProfileCodec.encode(bundle))

        assertEquals(bundle, decoded)
        assertEquals(intervals, decoded?.activeProfile)
    }

    @Test
    fun defaultsAreValidAndHaveAnActiveProfile() {
        val defaults = ProfileBundle.defaults(nowMillis = 0L)

        assertTrue(defaults.profiles.all { it.isValid })
        assertEquals("default", defaults.activeProfile?.id)
        assertEquals(defaults, ProfileCodec.decode(ProfileCodec.encode(defaults)))
    }

    @Test
    fun malformedJsonDecodesToNull() {
        assertNull(ProfileCodec.decode("not json"))
        assertNull(ProfileCodec.decode("{}"))
        assertNull(ProfileCodec.decode("""{"version":1,"profiles":[]}"""))
    }

    @Test
    fun unknownFormatVersionDecodesToNull() {
        val json = ProfileCodec.encode(ProfileBundle(listOf(walking), "walk", 1L))
            .replace("\"version\":1", "\"version\":99")

        assertNull(ProfileCodec.decode(json))
    }

    @Test
    fun invalidProfilesAreDroppedAndActiveFallsBackToFirstValid() {
        val broken = walking.copy(id = "broken", minHeartRate = 150, maxHeartRate = 100)
        val json = ProfileCodec.encode(ProfileBundle(listOf(broken, intervals), "broken", 1L))

        val decoded = ProfileCodec.decode(json)

        assertEquals(listOf(intervals), decoded?.profiles)
        assertEquals("int", decoded?.activeProfileId)
    }

    @Test
    fun validationRejectsOutOfRangeValues() {
        assertFalse(walking.copy(name = " ").isValid)
        assertFalse(walking.copy(name = "x".repeat(31)).isValid)
        assertFalse(walking.copy(minHeartRate = 19).isValid)
        assertFalse(walking.copy(maxHeartRate = 221).isValid)
        assertFalse(walking.copy(hapticPattern = "BUZZ").isValid)
        assertFalse(walking.copy(alertCooldownSeconds = 4).isValid)
        assertFalse(walking.copy(alertCooldownSeconds = 301).isValid)
        assertTrue(walking.copy(minHeartRate = 100, maxHeartRate = 100).isValid)
    }
}
