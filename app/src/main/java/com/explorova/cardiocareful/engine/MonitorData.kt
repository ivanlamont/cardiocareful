package com.explorova.cardiocareful.engine

import android.util.Log
import com.explorova.cardiocareful.TAG
import com.explorova.cardiocareful.data.HeartRateRepository
import com.explorova.cardiocareful.data.UserPreferences
import com.explorova.cardiocareful.presentation.Haptics
import com.explorova.cardiocareful.presentation.NotificationManager
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel

class MonitorData(
    context: android.content.Context,
    private val userPreferences: UserPreferences? = null,
    private val heartRateRepository: HeartRateRepository? = null,
) {
    private var notifications: MutableList<Notification> = loadNotifications()
    private val haptics: Haptics = Haptics(context)
    private val notificationManager: NotificationManager = NotificationManager(context)
    private val scope = kotlinx.coroutines.MainScope()
    private var alertsEnabled = true
    private var notificationsEnabled = true
    private var showStatusNotifications = false

    init {
        // Watch for user preference changes and update notifications
        userPreferences?.let {
            scope.launch {
                try {
                    combine(
                        it.minHeartRateFlow,
                        it.maxHeartRateFlow,
                        it.alertCooldownFlow,
                        it.hapticPatternFlow,
                    ) { minHr, maxHr, cooldown, pattern ->
                        Notification.createFromUserPreferences(minHr, maxHr, cooldown, pattern).also {
                            Log.d(
                                TAG,
                                "Preferences changed: minHr=$minHr, maxHr=$maxHr, cooldown=$cooldown, pattern=$pattern",
                            )
                        }
                    }.collect { alert ->
                        notifications = mutableListOf(alert)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error watching preferences", e)
                }
            }
            scope.launch {
                try {
                    combine(
                        it.alertsEnabledFlow,
                        it.notificationsEnabledFlow,
                        it.showStatusNotificationsFlow
                    ) { alerts, notifEnabled, statusNotif ->
                        Triple(alerts, notifEnabled, statusNotif)
                    }.collect { (alerts, notifEnabled, statusNotif) ->
                        alertsEnabled = alerts
                        notificationsEnabled = notifEnabled
                        showStatusNotifications = statusNotif
                        Log.d(TAG, "Alert prefs changed: alerts=$alerts, notifications=$notifEnabled, status=$statusNotif")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error watching notification preferences", e)
                }
            }
        }
    }

    fun loadNotifications(): MutableList<Notification> {
        // Use the same target range as the app's initial settings, not demo alert rules.
        return mutableListOf(
            Notification.createFromUserPreferences(
                UserPreferences.DEFAULT_MIN_HR,
                UserPreferences.DEFAULT_MAX_HR,
                UserPreferences.DEFAULT_ALERT_COOLDOWN,
            ),
        )
    }

    fun checkData(currentHeartRate: Double) {
        Log.d(TAG, "heart rate $currentHeartRate")
        var alertTriggered = false
        var alertType: String? = null

        for (item in notifications) {
            Log.d(TAG, "checking condition $item")
            val shouldAlert = item.checkConditions(currentHeartRate)
            if (shouldAlert && alertsEnabled) {
                alertTriggered = true
                alertType = when (item.guidanceFor(currentHeartRate)) {
                    HeartRateGuidance.INCREASE_EFFORT -> "Below target: increase effort gradually"
                    HeartRateGuidance.REDUCE_EFFORT -> "Above target: slow down"
                    HeartRateGuidance.IN_TARGET -> "In target"
                    HeartRateGuidance.WAITING_FOR_READING,
                    HeartRateGuidance.WAITING_FOR_STABLE_READING,
                    HeartRateGuidance.STALE -> "Heart rate guidance unavailable"
                }

                haptics.sendVibration(item.pattern)

                // Send notification if enabled
                if (notificationsEnabled && alertType != null) {
                    notificationManager.showHeartRateAlert(currentHeartRate, alertType)
                }
            } else if (!shouldAlert) {
                Log.d(TAG, "condition not fired")
            }
        }

        // Log the reading to the database
        heartRateRepository?.let {
            scope.launch {
                try {
                    it.logReading(currentHeartRate, alertTriggered, alertType)
                } catch (e: Exception) {
                    Log.e(TAG, "Error logging heart rate reading", e)
                }
            }
        }

        // Show status notification if enabled
        if (showStatusNotifications) {
            val status = when {
                currentHeartRate < 60 -> "Low"
                currentHeartRate < 100 -> "Normal"
                currentHeartRate < 140 -> "Elevated"
                else -> "High"
            }
            notificationManager.showStatusNotification(currentHeartRate, status)
        }
    }

    fun close() {
        scope.cancel()
    }
}
