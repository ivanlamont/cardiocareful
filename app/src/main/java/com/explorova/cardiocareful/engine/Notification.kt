package com.explorova.cardiocareful.engine

import java.time.LocalDateTime

class Notification(
    name: String,
    alertPattern: AlertPattern,
    minRate: Int? = null,
    maxRate: Int? = null,
    repeatIntervalSeconds: Int? = null,
    repeatable: Boolean? = false,
) {
    val pattern: AlertPattern = alertPattern
    private val name = name
    private val minRate = minRate
    private val maxRate = maxRate
    private val repeatIntervalSecs = repeatIntervalSeconds
    private val repeatable = repeatable
    private var becameHot: LocalDateTime? = null

    /**
     * Classify a reading against the configured range. Bounds are inclusive: a reading exactly
     * at either limit is still in target. Missing bounds leave that side unrestricted.
     */
    fun guidanceFor(currentHeartRate: Double): HeartRateGuidance = when {
        minRate != null && currentHeartRate < minRate -> HeartRateGuidance.INCREASE_EFFORT
        maxRate != null && currentHeartRate > maxRate -> HeartRateGuidance.REDUCE_EFFORT
        else -> HeartRateGuidance.IN_TARGET
    }

    fun checkConditions(currentHeartRate: Double): Boolean {
        if (guidanceFor(currentHeartRate) == HeartRateGuidance.IN_TARGET) {
            return cold()
        }

        val now = LocalDateTime.now()
        val lastAlertAt = becameHot
        if (lastAlertAt == null) {
            becameHot = now
            return true
        }

        val cooldownSeconds = repeatIntervalSecs ?: return true
        val nextAlertAt = lastAlertAt.plusSeconds(cooldownSeconds.toLong())
        if (now.isBefore(nextAlertAt)) {
            return false
        }

        becameHot = now
        return true
    }

    private fun cold(): Boolean {
        becameHot = null
        return false
    }

    /**
     * Get the remaining cooldown time in seconds, or 0 if not in cooldown
     */
    fun getRemainingCooldown(): Int {
        if (repeatIntervalSecs == null || becameHot == null) {
            return 0
        }

        val now = LocalDateTime.now()
        val whenItsOK = becameHot!!.plusSeconds(repeatIntervalSecs.toLong())
        return if (now.isBefore(whenItsOK)) {
            java.time.temporal.ChronoUnit.SECONDS.between(now, whenItsOK).toInt()
        } else {
            0
        }
    }

    override fun toString(): String {
        return "Notification(Name='$name', MinRate=$minRate, MaxRate=$maxRate, MinDuration=$repeatIntervalSecs, becameHot=$becameHot)"
    }

    companion object DemoData {
        private fun getSingler(): Notification {
            val timings: LongArray = longArrayOf(50, 50, 50, 50, 50, 100, 350, 25, 25, 25, 25, 200)
            val amplitudes: IntArray = intArrayOf(33, 51, 75, 113, 170, 255, 0, 38, 62, 100, 160, 255)
            val repeatIndex = -1 // Do not repeat.
            val pattern = AlertPattern(timings, amplitudes, repeatIndex)
            return Notification("Single", pattern, minRate = 60, maxRate = 70)
        }

        private fun getRepeater(): Notification {
            val timings: LongArray = longArrayOf(50, 50, 100, 50, 50)
            val amplitudes: IntArray = intArrayOf(64, 128, 255, 128, 64)
            val repeatIndex = 1 // Repeat from the second entry, index = 1.
            val pattern = AlertPattern(timings, amplitudes, repeatIndex)
            return Notification("Dual", pattern, minRate = 130)
        }

        fun getSampleData(): MutableList<Notification> {
            return mutableListOf(getRepeater(), getSingler())
        }

        /**
         * Create a notification from user-configured thresholds and haptic pattern.
         *
         * The pattern plays once per alert; [cooldownSeconds] spaces out repeats while the heart
         * rate stays out of range. (A looping pattern would vibrate until cancelled, and nothing
         * cancels it.)
         */
        fun createFromUserPreferences(
            minHr: Int?,
            maxHr: Int?,
            cooldownSeconds: Int = 30,
            hapticPatternName: String? = null,
        ): Notification {
            val pattern = HapticPatterns.getPatternByName(hapticPatternName).withoutRepeat()
            return Notification(
                "User Alert",
                pattern,
                minRate = minHr,
                maxRate = maxHr,
                repeatIntervalSeconds = cooldownSeconds
            )
        }
    }
}
