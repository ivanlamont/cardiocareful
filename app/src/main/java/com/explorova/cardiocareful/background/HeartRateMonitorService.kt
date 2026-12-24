package com.explorova.cardiocareful.background

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.concurrent.futures.await
import androidx.core.app.NotificationCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.BatchingMode
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseEndReason
import androidx.health.services.client.data.ExerciseState
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.health.services.client.data.ExerciseLapSummary
import com.explorova.cardiocareful.R
import com.explorova.cardiocareful.TAG
import com.explorova.cardiocareful.data.HeartRateRepository
import com.explorova.cardiocareful.data.UserPreferences
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import com.explorova.cardiocareful.engine.HeartRateGuidance
import com.explorova.cardiocareful.engine.HeartRateGuidanceMonitor
import com.explorova.cardiocareful.engine.AlertPattern
import com.explorova.cardiocareful.engine.MonitorData
import com.explorova.cardiocareful.presentation.Haptics
import com.explorova.cardiocareful.presentation.NotificationManager as AlertNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

object MonitoringSessionState {
    private val _active = MutableStateFlow(false)
    private val _heartRate = MutableStateFlow(0.0)
    private val _availability = MutableStateFlow(DataTypeAvailability.UNKNOWN)
    private val _guidance = MutableStateFlow(HeartRateGuidance.WAITING_FOR_READING)
    private val _error = MutableStateFlow<String?>(null)

    val active = _active.asStateFlow()
    val heartRate = _heartRate.asStateFlow()
    val availability = _availability.asStateFlow()
    val guidance = _guidance.asStateFlow()
    val error = _error.asStateFlow()

    internal fun reset() {
        _active.value = false
        _heartRate.value = 0.0
        _availability.value = DataTypeAvailability.UNKNOWN
        _guidance.value = HeartRateGuidance.WAITING_FOR_READING
        _error.value = null
    }

    internal fun fail(message: String) {
        _error.value = message
        _active.value = false
        _availability.value = DataTypeAvailability.UNKNOWN
        _guidance.value = HeartRateGuidance.WAITING_FOR_READING
    }

    internal fun setActive(active: Boolean) {
        _active.value = active
        if (active) _error.value = null
    }

    internal fun setAvailability(availability: DataTypeAvailability) {
        _availability.value = availability
    }

    internal fun setReading(heartRate: Double, guidance: HeartRateGuidance) {
        _heartRate.value = heartRate
        _availability.value = DataTypeAvailability.AVAILABLE
        _guidance.value = guidance
    }

    internal fun setGuidance(guidance: HeartRateGuidance) {
        _guidance.value = guidance
    }
}

/** Owns the workout sensor session for as long as monitoring is enabled. */
class HeartRateMonitorService : android.app.Service(), ExerciseUpdateCallback {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val exerciseClient by lazy { HealthServices.getClient(this).exerciseClient }
    private lateinit var preferences: UserPreferences
    private lateinit var monitorData: MonitorData
    private lateinit var heartRateRepository: HeartRateRepository
    private val guidanceMonitor = HeartRateGuidanceMonitor()
    private var sessionStartRequested = false
    private var lastGuidance: HeartRateGuidance = HeartRateGuidance.WAITING_FOR_READING

    override fun onCreate() {
        super.onCreate()
        preferences = UserPreferences(this)
        monitorData = MonitorData(this, preferences)
        heartRateRepository = HeartRateRepository(this)
        createNotificationChannel()
        serviceScope.launch {
            combine(preferences.minHeartRateFlow, preferences.maxHeartRateFlow) { min, max -> min to max }
                .collect { (min, max) -> guidanceMonitor.updateTargetRange(min, max) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> stopSession()
            else -> {
                if (!sessionStartRequested) {
                    sessionStartRequested = true
                    startForegroundSession()
                    startOrResumeExercise()
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundSession() {
        val notification = buildOngoingNotification("Starting workout monitoring")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                ONGOING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH,
            )
        } else {
            startForeground(ONGOING_NOTIFICATION_ID, notification)
        }
    }

    private fun startOrResumeExercise() {
        exerciseClient.setUpdateCallback(this)
        serviceScope.launch {
            try {
                val current = exerciseClient.getCurrentExerciseInfoAsync().await()
                when (current.exerciseTrackedStatus) {
                    ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS -> {
                        // Keeps the batching mode it was started with (see heartRateBatchingOverrides).
                        Log.i(TAG, "Resuming existing Cardio Careful exercise")
                        MonitoringSessionState.setActive(true)
                        startStaleReadingWatch()
                    }
                    ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS -> {
                        throw IllegalStateException(OTHER_APP_WORKOUT_MESSAGE)
                    }
                    else -> {
                        val config =
                            ExerciseConfig.Builder(ExerciseType.RUNNING)
                                .setDataTypes(setOf(DataType.HEART_RATE_BPM))
                                .setIsAutoPauseAndResumeEnabled(false)
                                .setIsGpsEnabled(false)
                                .setBatchingModeOverrides(heartRateBatchingOverrides())
                                .build()
                        exerciseClient.startExerciseAsync(config).await()
                        MonitoringSessionState.setActive(true)
                        startStaleReadingWatch()
                        Log.i(TAG, "Started Health Services running exercise")
                        updateOngoingNotification("Workout monitoring active")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "Unable to start workout monitoring", error)
                MonitoringSessionState.fail(error.message ?: "Could not start workout monitoring")
                finishService()
            }
        }
    }

    /**
     * With the screen off, Health Services batches workout data by default and delivers it only
     * every few minutes, which stalls live coaching. Ask for heart rate every 5 seconds instead,
     * where the watch supports it; requesting an unsupported mode would fail the whole exercise.
     */
    private suspend fun heartRateBatchingOverrides(): Set<BatchingMode> {
        val supported = try {
            exerciseClient.getCapabilitiesAsync().await().supportedBatchingModeOverrides
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Could not read batching capabilities", error)
            emptySet()
        }
        return if (BatchingMode.HEART_RATE_5_SECONDS in supported) {
            Log.i(TAG, "Screen-off heart rate batching: every 5 seconds")
            setOf(BatchingMode.HEART_RATE_5_SECONDS)
        } else {
            Log.w(TAG, "5-second heart rate batching unsupported; screen-off updates will be delayed")
            emptySet()
        }
    }

    private fun startStaleReadingWatch() {
        serviceScope.launch {
            while (MonitoringSessionState.active.value) {
                delay(STALE_CHECK_INTERVAL_MILLIS)
                val guidance = guidanceMonitor.currentGuidance(SystemClock.elapsedRealtime())
                if (guidance != lastGuidance) {
                    lastGuidance = guidance
                    MonitoringSessionState.setGuidance(guidance)
                }
            }
        }
    }

    override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
        when (update.exerciseStateInfo.state) {
            ExerciseState.ACTIVE, ExerciseState.AUTO_RESUMING -> {
                if (!MonitoringSessionState.active.value) {
                    MonitoringSessionState.setActive(true)
                    startStaleReadingWatch()
                }
                // A batched update can hold several samples; feed each one, oldest first, with
                // its own timestamp so out-of-range confirmation counts every reading.
                val samples = update.latestMetrics.getData(DataType.HEART_RATE_BPM)
                    .sortedBy { it.timeDurationFromBoot }
                var lastGuidanceInBatch: HeartRateGuidance? = null
                for (sample in samples) {
                    lastGuidanceInBatch =
                        acceptReading(sample.value, sample.timeDurationFromBoot.toMillis())
                }
                lastGuidanceInBatch?.let { updateOngoingNotification(notificationTextFor(it)) }
            }
            ExerciseState.AUTO_PAUSED, ExerciseState.AUTO_PAUSING -> {
                MonitoringSessionState.setGuidance(HeartRateGuidance.WAITING_FOR_READING)
            }
            ExerciseState.ENDED -> {
                val reason = update.exerciseStateInfo.endReason
                val message = messageForEndReason(reason)
                if (message == null) {
                    Log.i(TAG, "Workout ended by the user")
                    MonitoringSessionState.reset()
                } else {
                    // Not the user's doing (e.g. Samsung Health started its own workout): make
                    // sure a runner with the screen off notices, rather than stopping quietly.
                    Log.w(TAG, "Health Services ended the workout, reason=$reason: $message")
                    MonitoringSessionState.fail(message)
                    Haptics(this).sendVibration(STOPPED_ALERT_PATTERN)
                    AlertNotifications(this).showMonitoringStopped(message)
                }
                finishService()
            }
            else -> Unit
        }
    }

    /** Returns the guidance after this reading, or null if the reading was rejected. */
    private fun acceptReading(heartRate: Double, sampleTimeMillis: Long): HeartRateGuidance? {
        val result = guidanceMonitor.onReading(heartRate, sampleTimeMillis)
        val acceptedRate = result.acceptedHeartRate ?: run {
            MonitoringSessionState.setGuidance(result.guidance)
            return null
        }

        if (result.guidance != lastGuidance) {
            lastGuidance = result.guidance
        }
        MonitoringSessionState.setReading(acceptedRate, result.guidance)
        recordReading(acceptedRate, sampleTimeMillis)
        if (result.guidance == HeartRateGuidance.IN_TARGET || result.confirmedOutOfRange) {
            monitorData.checkData(acceptedRate)
        }
        return result.guidance
    }

    /**
     * Save every accepted reading so a workout can be reviewed afterwards. The sample time is
     * boot-relative; convert it to wall-clock time so batched screen-off samples keep their
     * real times instead of all sharing the moment the batch arrived.
     */
    private fun recordReading(heartRate: Double, sampleTimeMillis: Long) {
        val wallMillis = System.currentTimeMillis() - SystemClock.elapsedRealtime() + sampleTimeMillis
        val timestamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(wallMillis), ZoneId.systemDefault())
        serviceScope.launch(Dispatchers.IO) {
            try {
                heartRateRepository.logReading(heartRate, timestamp = timestamp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not save heart rate reading", e)
            }
        }
    }

    override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
        if (dataType == DataType.HEART_RATE_BPM && availability is DataTypeAvailability) {
            MonitoringSessionState.setAvailability(availability)
            if (availability != DataTypeAvailability.AVAILABLE && lastGuidance == HeartRateGuidance.IN_TARGET) {
                MonitoringSessionState.setGuidance(HeartRateGuidance.WAITING_FOR_READING)
            }
        }
    }

    override fun onRegistered() {
        Log.d(TAG, "Exercise update callback registered")
    }

    override fun onRegistrationFailed(throwable: Throwable) {
        Log.e(TAG, "Exercise update callback registration failed", throwable)
        MonitoringSessionState.fail(throwable.message ?: "Health Services could not start monitoring")
        finishService()
    }

    override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit

    private fun notificationTextFor(guidance: HeartRateGuidance): String = when (guidance) {
        HeartRateGuidance.INCREASE_EFFORT -> "Below target · increase effort gradually"
        HeartRateGuidance.IN_TARGET -> "In your target zone"
        HeartRateGuidance.REDUCE_EFFORT -> "Above target · slow down"
        HeartRateGuidance.STALE -> "No recent heart rate reading"
        HeartRateGuidance.WAITING_FOR_READING,
        HeartRateGuidance.WAITING_FOR_STABLE_READING -> "Monitoring workout heart rate"
    }

    private fun stopSession() {
        serviceScope.launch {
            try {
                exerciseClient.endExerciseAsync().await()
            } catch (error: Exception) {
                Log.w(TAG, "Exercise had already ended or could not be stopped", error)
            } finally {
                try {
                    exerciseClient.clearUpdateCallbackAsync(this@HeartRateMonitorService).await()
                } catch (error: Exception) {
                    Log.w(TAG, "Could not clear exercise callback", error)
                }
                MonitoringSessionState.reset()
                finishService()
            }
        }
    }

    private fun finishService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Workout monitoring",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun buildOngoingNotification(content: String) =
        NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(content)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun updateOngoingNotification(content: String) {
        getSystemService(NotificationManager::class.java)
            .notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification(content))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        monitorData.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    companion object {
        const val ACTION_START = "com.explorova.cardiocareful.action.START_MONITORING"
        const val ACTION_STOP = "com.explorova.cardiocareful.action.STOP_MONITORING"
        private const val NOTIFICATION_CHANNEL_ID = "workout_monitoring"
        private const val ONGOING_NOTIFICATION_ID = 2001
        private const val STALE_CHECK_INTERVAL_MILLIS = 1_000L

        internal const val OTHER_APP_WORKOUT_MESSAGE =
            "Another app (like Samsung Health) is running a workout. End it there, then tap Start."
        internal const val SUPERSEDED_MESSAGE =
            "Another app (like Samsung Health) took over the workout. Only one app can track " +
                "a workout at a time. End it there, then tap Start."

        /** Three long, strong buzzes: distinct from every heart rate alert pattern. */
        private val STOPPED_ALERT_PATTERN = AlertPattern(
            timings = longArrayOf(0, 400, 200, 400, 200, 400),
            amplitudes = intArrayOf(0, 255, 0, 255, 0, 255),
            repeatIndex = -1,
        )

        /** What to tell the user when a workout ends; null when they ended it themselves. */
        internal fun messageForEndReason(reason: Int): String? = when (reason) {
            ExerciseEndReason.USER_END -> null
            ExerciseEndReason.AUTO_END_SUPERSEDED -> SUPERSEDED_MESSAGE
            ExerciseEndReason.AUTO_END_PERMISSION_LOST ->
                "Monitoring stopped: the heart rate permission was turned off."
            ExerciseEndReason.AUTO_END_MISSING_LISTENER ->
                "Monitoring stopped because the app was closed by the system. Tap Start to resume."
            else -> "Monitoring stopped unexpectedly. Tap Start to resume."
        }
    }
}
