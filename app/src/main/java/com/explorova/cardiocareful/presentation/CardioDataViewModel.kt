package com.explorova.cardiocareful.presentation

import android.util.Log
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import android.content.Context
import android.content.Intent
import androidx.health.services.client.data.DataTypeAvailability
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.explorova.cardiocareful.TAG
import com.explorova.cardiocareful.data.HealthServicesRepository
import com.explorova.cardiocareful.data.UserPreferences
import com.explorova.cardiocareful.background.HeartRateMonitorService
import com.explorova.cardiocareful.background.MonitoringSessionState
import com.explorova.cardiocareful.engine.HeartRateGuidance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class CardioDataViewModel(
    private val healthServicesRepository: HealthServicesRepository,
    private val appContext: Context,
    private val userPreferences: UserPreferences? = null,
) : ViewModel() {
    val enabled: MutableStateFlow<Boolean> = MutableStateFlow(false)

    val hr: MutableState<Double> = mutableStateOf(0.0)
    val availability: MutableState<DataTypeAvailability> =
        mutableStateOf(DataTypeAvailability.UNKNOWN)
    val guidance: MutableState<HeartRateGuidance> = mutableStateOf(HeartRateGuidance.WAITING_FOR_READING)
    val sessionError: MutableState<String?> = mutableStateOf(null)

    val uiState: MutableState<UiState> = mutableStateOf(UiState.Startup)

    // Settings state
    val showSettings: MutableState<Boolean> = mutableStateOf(false)
    val showPatternSelection: MutableState<Boolean> = mutableStateOf(false)
    val minHeartRate: MutableState<Int> = mutableStateOf(UserPreferences.DEFAULT_MIN_HR)
    val maxHeartRate: MutableState<Int> = mutableStateOf(UserPreferences.DEFAULT_MAX_HR)
    val alertsEnabled: MutableState<Boolean> = mutableStateOf(true)
    val hapticPattern: MutableState<String> = mutableStateOf(UserPreferences.DEFAULT_HAPTIC_PATTERN)
    val alertCooldown: MutableState<Int> = mutableStateOf(UserPreferences.DEFAULT_ALERT_COOLDOWN)
    val notificationsEnabled: MutableState<Boolean> = mutableStateOf(true)
    val showStatusNotifications: MutableState<Boolean> = mutableStateOf(false)
    /** Name of the profile last synced from the phone; null until the phone has synced one. */
    val activeProfileName: MutableState<String?> = mutableStateOf(null)

    init {
        viewModelScope.launch {
            val supported = healthServicesRepository.hasHeartRateCapability()
            uiState.value =
                if (supported) {
                    UiState.Supported
                } else {
                    UiState.NotSupported
                }
        }

        // Load user preferences if available
        userPreferences?.let {
            viewModelScope.launch {
                try {
                    it.minHeartRateFlow.collectLatest { value ->
                        minHeartRate.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading min heart rate", e)
                }
            }
            viewModelScope.launch {
                try {
                    it.maxHeartRateFlow.collectLatest { value ->
                        maxHeartRate.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading max heart rate", e)
                }
            }
            viewModelScope.launch {
                try {
                    it.alertsEnabledFlow.collectLatest { value ->
                        alertsEnabled.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading alerts enabled", e)
                }
            }
            viewModelScope.launch {
                try {
                    it.hapticPatternFlow.collectLatest { value ->
                        hapticPattern.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading haptic pattern", e)
                }
            }
            viewModelScope.launch {
                try {
                    it.alertCooldownFlow.collectLatest { value ->
                        alertCooldown.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading alert cooldown", e)
                }
            }
            viewModelScope.launch {
                try {
                    it.notificationsEnabledFlow.collectLatest { value ->
                        notificationsEnabled.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading notifications enabled", e)
                }
            }
            viewModelScope.launch {
                it.activeProfileNameFlow.collectLatest { value -> activeProfileName.value = value }
            }
            viewModelScope.launch {
                try {
                    it.showStatusNotificationsFlow.collectLatest { value ->
                        showStatusNotifications.value = value
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading show status notifications", e)
                }
            }
        }

        viewModelScope.launch {
            MonitoringSessionState.active.collectLatest { enabled.value = it }
        }
        viewModelScope.launch {
            MonitoringSessionState.heartRate.collectLatest { hr.value = it }
        }
        viewModelScope.launch {
            MonitoringSessionState.availability.collectLatest { availability.value = it }
        }
        viewModelScope.launch {
            MonitoringSessionState.guidance.collectLatest { guidance.value = it }
        }
        viewModelScope.launch {
            MonitoringSessionState.error.collectLatest { sessionError.value = it }
        }
    }

    fun toggleEnabled() {
        val intent = Intent(appContext, HeartRateMonitorService::class.java).apply {
            action = if (enabled.value) HeartRateMonitorService.ACTION_STOP else HeartRateMonitorService.ACTION_START
        }
        if (enabled.value) {
            appContext.startService(intent)
        } else {
            appContext.startForegroundService(intent)
        }
    }

    fun toggleShowSettings() {
        showSettings.value = !showSettings.value
    }

    fun toggleShowPatternSelection() {
        showPatternSelection.value = !showPatternSelection.value
    }

    fun selectHapticPattern(patternName: String) {
        hapticPattern.value = patternName
        userPreferences?.let {
            viewModelScope.launch {
                try {
                    it.setHapticPattern(patternName)
                    Log.d(TAG, "Haptic pattern saved: $patternName")
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving haptic pattern", e)
                }
            }
        }
    }

    fun saveSettings(minHr: Int, maxHr: Int, alertsEnabledValue: Boolean) {
        userPreferences?.let {
            viewModelScope.launch {
                try {
                    it.setThresholds(minHr, maxHr)
                    it.setAlertsEnabled(alertsEnabledValue)
                    showSettings.value = false
                    Log.d(TAG, "Settings saved successfully")
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving settings", e)
                }
            }
        } ?: run {
            // No preferences available, just update the state
            minHeartRate.value = minHr
            maxHeartRate.value = maxHr
            alertsEnabled.value = alertsEnabledValue
            showSettings.value = false
        }
    }
}

class CardioDataViewModelFactory(
    private val healthServicesRepository: HealthServicesRepository,
    private val appContext: Context,
    private val userPreferences: UserPreferences? = null,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CardioDataViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CardioDataViewModel(
                healthServicesRepository = healthServicesRepository,
                appContext = appContext,
                userPreferences = userPreferences,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

sealed class UiState {
    object Startup : UiState()

    object NotSupported : UiState()

    object Supported : UiState()
}
