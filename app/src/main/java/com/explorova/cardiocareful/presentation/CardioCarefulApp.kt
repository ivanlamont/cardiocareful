package com.explorova.cardiocareful.presentation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import com.explorova.cardiocareful.PERMISSION
import com.explorova.cardiocareful.data.HealthServicesRepository
import com.explorova.cardiocareful.data.UserPreferences
import com.explorova.cardiocareful.theme.cardioCarefulTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun cardioCarefulApp(
    healthServicesRepository: HealthServicesRepository,
    userPreferences: UserPreferences,
    appContext: android.content.Context,
) {
    cardioCarefulTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            timeText = { TimeText() },
        ) {
            val viewModel: CardioDataViewModel =
                viewModel(
                    factory = CardioDataViewModelFactory(
                        healthServicesRepository = healthServicesRepository,
                        appContext = appContext,
                        userPreferences = userPreferences,
                    ),
                )

            val enabled by viewModel.enabled.collectAsState()
            val hr by viewModel.hr
            val availability by viewModel.availability
            val uiState by viewModel.uiState
            val guidance by viewModel.guidance
            val sessionError by viewModel.sessionError
            val activeProfileName by viewModel.activeProfileName
            val context = LocalContext.current
            val showBackgroundPermissionExplanation = remember { mutableStateOf(false) }
            val heartRatePermission = rememberPermissionState(
                permission = if (Build.VERSION.SDK_INT >= 36) {
                    "android.permission.health.READ_HEART_RATE"
                } else {
                    PERMISSION
                },
            )
            val activityPermission = rememberPermissionState(Manifest.permission.ACTIVITY_RECOGNITION)

            if (uiState == UiState.Supported) {
                mainScreen(
                    hr = hr,
                    availability = availability,
                    enabled = enabled,
                    guidance = guidance,
                    sessionError = sessionError,
                    profileName = activeProfileName,
                    onButtonClick = {
                        if (enabled) {
                            viewModel.toggleEnabled()
                        } else if (!hasPermission(context, heartRatePermission.permission)) {
                            heartRatePermission.launchPermissionRequest()
                        } else if (!hasPermission(context, Manifest.permission.ACTIVITY_RECOGNITION)) {
                            activityPermission.launchPermissionRequest()
                        } else if (requiresBackgroundSensorPermission() &&
                            !hasPermission(context, backgroundSensorPermission())
                        ) {
                            showBackgroundPermissionExplanation.value = true
                        } else {
                            viewModel.toggleEnabled()
                        }
                    },
                )
            } else if (uiState == UiState.NotSupported) {
                notSupportedScreen()
            }

            if (showBackgroundPermissionExplanation.value) {
                AlertDialog(
                    onDismissRequest = { showBackgroundPermissionExplanation.value = false },
                    title = { Text("Allow background heart-rate access") },
                    text = {
                        Text(
                            "To keep coaching while the screen is off, open App permissions and allow heart-rate access all the time.",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showBackgroundPermissionExplanation.value = false
                            val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(settingsIntent)
                        }) {
                            Text("Open settings")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBackgroundPermissionExplanation.value = false }) {
                            Text("Cancel")
                        }
                    },
                )
            }
        }
    }
}

private fun requiresBackgroundSensorPermission(): Boolean = Build.VERSION.SDK_INT >= 33

private fun backgroundSensorPermission(): String =
    if (Build.VERSION.SDK_INT >= 36) {
        "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    } else {
        "android.permission.BODY_SENSORS_BACKGROUND"
    }

private fun hasPermission(context: android.content.Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
