package com.explorova.cardiocareful.sync

import com.explorova.cardiocareful.engine.HapticPatterns

/**
 * A named set of heart-rate coaching settings. The phone app owns the list of profiles; the
 * watch applies whichever one is active to its own settings.
 *
 * Limits match what the watch's settings storage accepts, so a profile that passes [problems]
 * can always be applied on the watch.
 */
data class HeartRateProfile(
    val id: String,
    val name: String,
    val minHeartRate: Int,
    val maxHeartRate: Int,
    /** A [HapticPatterns.PatternType] name, such as "SHORT". */
    val hapticPattern: String,
    val alertCooldownSeconds: Int,
    val notificationsEnabled: Boolean,
) {
    /** Human-readable reasons this profile is invalid; empty when it is valid. */
    fun problems(): List<String> = buildList {
        if (name.isBlank()) add("Name is required")
        if (name.length > MAX_NAME_LENGTH) add("Name must be $MAX_NAME_LENGTH characters or fewer")
        if (minHeartRate !in HEART_RATE_RANGE) add("Minimum heart rate must be $HEART_RATE_RANGE bpm")
        if (maxHeartRate !in HEART_RATE_RANGE) add("Maximum heart rate must be $HEART_RATE_RANGE bpm")
        if (minHeartRate > maxHeartRate) add("Minimum heart rate must not exceed the maximum")
        if (HapticPatterns.PatternType.values().none { it.name == hapticPattern }) {
            add("Unknown haptic pattern '$hapticPattern'")
        }
        if (alertCooldownSeconds !in COOLDOWN_RANGE_SECONDS) {
            add("Alert cooldown must be $COOLDOWN_RANGE_SECONDS seconds")
        }
    }

    val isValid: Boolean get() = problems().isEmpty()

    companion object {
        val HEART_RATE_RANGE = 20..220
        val COOLDOWN_RANGE_SECONDS = 5..300
        const val MAX_NAME_LENGTH = 30
    }
}

/** Everything the phone syncs to the watch: all profiles and which one is active. */
data class ProfileBundle(
    val profiles: List<HeartRateProfile>,
    val activeProfileId: String,
    /** When the phone last changed the bundle; newer bundles replace older ones. */
    val updatedAtMillis: Long,
) {
    val activeProfile: HeartRateProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId }

    companion object {
        /** Starter profiles, matching the presets the watch app shipped with. */
        fun defaults(nowMillis: Long): ProfileBundle {
            val profiles = listOf(
                HeartRateProfile("default", "Default", 60, 100, "SHORT", 30, true),
                HeartRateProfile("warm-up", "Warm-up", 70, 120, "LONG", 30, true),
                HeartRateProfile("cardio", "Cardio Workout", 100, 180, "PULSE", 20, true),
                HeartRateProfile("recovery", "Recovery", 40, 80, "DOUBLE_TAP", 60, false),
            )
            return ProfileBundle(profiles, activeProfileId = "default", updatedAtMillis = nowMillis)
        }
    }
}
