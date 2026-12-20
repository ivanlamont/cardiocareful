package com.explorova.cardiocareful.engine

import kotlin.math.abs

/** Effort guidance relative to the user's configured target range. */
enum class HeartRateGuidance {
    WAITING_FOR_READING,
    WAITING_FOR_STABLE_READING,
    STALE,
    IN_TARGET,
    INCREASE_EFFORT,
    REDUCE_EFFORT,
}

data class GuidanceReading(
    val acceptedHeartRate: Double?,
    val guidance: HeartRateGuidance,
    /** True once an out-of-range state has persisted for the confirmation window. */
    val confirmedOutOfRange: Boolean,
)

/** Filters implausible jumps and requires repeated out-of-range readings before coaching. */
class HeartRateGuidanceMonitor(
    minTargetBpm: Int = 60,
    maxTargetBpm: Int = 100,
    private val outOfRangeReadingsToConfirm: Int = 3,
    private val spikeConfirmations: Int = 2,
    private val spikeThresholdBpm: Double = 30.0,
    private val staleAfterMillis: Long = 10_000,
) {
    private var minTargetBpm = minTargetBpm
    private var maxTargetBpm = maxTargetBpm
    private var lastAcceptedBpm: Double? = null
    private var lastAcceptedAtMillis: Long? = null
    private var spikeCandidate: Double? = null
    private var spikeCandidateCount = 0
    private var outOfRangeCandidate: HeartRateGuidance? = null
    private var outOfRangeCount = 0
    private var currentGuidance = HeartRateGuidance.WAITING_FOR_READING

    init {
        require(minTargetBpm in 20..220)
        require(maxTargetBpm in minTargetBpm..220)
        require(outOfRangeReadingsToConfirm > 0)
        require(spikeConfirmations > 0)
        require(staleAfterMillis > 0)
    }

    fun updateTargetRange(minBpm: Int, maxBpm: Int) {
        require(minBpm in 20..220)
        require(maxBpm in minBpm..220)
        minTargetBpm = minBpm
        maxTargetBpm = maxBpm
        outOfRangeCandidate = null
        outOfRangeCount = 0
        currentGuidance = HeartRateGuidance.WAITING_FOR_STABLE_READING
    }

    fun onReading(
        heartRateBpm: Double,
        elapsedRealtimeMillis: Long,
    ): GuidanceReading {
        if (!heartRateBpm.isFinite() || heartRateBpm !in 20.0..240.0) {
            currentGuidance = HeartRateGuidance.WAITING_FOR_STABLE_READING
            return GuidanceReading(null, currentGuidance, false)
        }

        val lastAccepted = lastAcceptedBpm
        if (lastAccepted != null && abs(heartRateBpm - lastAccepted) > spikeThresholdBpm) {
            val priorCandidate = spikeCandidate
            if (priorCandidate != null && abs(heartRateBpm - priorCandidate) <= 8.0) {
                spikeCandidateCount += 1
            } else {
                spikeCandidate = heartRateBpm
                spikeCandidateCount = 1
            }
            if (spikeCandidateCount < spikeConfirmations) {
                currentGuidance = HeartRateGuidance.WAITING_FOR_STABLE_READING
                return GuidanceReading(null, currentGuidance, false)
            }
        }

        spikeCandidate = null
        spikeCandidateCount = 0
        lastAcceptedBpm = heartRateBpm
        lastAcceptedAtMillis = elapsedRealtimeMillis

        val readingGuidance = when {
            heartRateBpm < minTargetBpm -> HeartRateGuidance.INCREASE_EFFORT
            heartRateBpm > maxTargetBpm -> HeartRateGuidance.REDUCE_EFFORT
            else -> HeartRateGuidance.IN_TARGET
        }

        if (readingGuidance == HeartRateGuidance.IN_TARGET) {
            outOfRangeCandidate = null
            outOfRangeCount = 0
            currentGuidance = HeartRateGuidance.IN_TARGET
            return GuidanceReading(heartRateBpm, currentGuidance, false)
        }

        if (outOfRangeCandidate == readingGuidance) {
            outOfRangeCount += 1
        } else {
            outOfRangeCandidate = readingGuidance
            outOfRangeCount = 1
        }

        currentGuidance =
            if (outOfRangeCount >= outOfRangeReadingsToConfirm) {
                readingGuidance
            } else {
                HeartRateGuidance.WAITING_FOR_STABLE_READING
            }
        return GuidanceReading(
            acceptedHeartRate = heartRateBpm,
            guidance = currentGuidance,
            confirmedOutOfRange = currentGuidance == readingGuidance,
        )
    }

    fun currentGuidance(elapsedRealtimeMillis: Long): HeartRateGuidance {
        val lastReading = lastAcceptedAtMillis
        if (lastReading == null || elapsedRealtimeMillis - lastReading > staleAfterMillis) {
            currentGuidance = HeartRateGuidance.STALE
        }
        return currentGuidance
    }
}
