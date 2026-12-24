package com.explorova.cardiocareful.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.explorova.cardiocareful.engine.HapticPatterns
import com.explorova.cardiocareful.sync.HeartRateProfile
import kotlin.math.roundToInt

private const val SLIDER_MIN_BPM = 30
private const val SLIDER_MAX_BPM = 220
private const val COOLDOWN_STEP_SECONDS = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    profile: HeartRateProfile,
    isNew: Boolean,
    canDelete: Boolean,
    canPreviewOnPhone: Boolean,
    snackbarHostState: SnackbarHostState,
    onSave: (HeartRateProfile) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onPreviewOnPhone: (String) -> Unit,
    onTestOnWatch: (String) -> Unit,
) {
    var draft by remember(profile.id) { mutableStateOf(profile) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "New profile" else "Edit profile") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without saving")
                    }
                },
                actions = {
                    TextButton(onClick = { onSave(draft) }) { Text("Save") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it.take(HeartRateProfile.MAX_NAME_LENGTH)) },
                label = { Text("Profile name") },
                placeholder = { Text("e.g. Morning walk") },
                singleLine = true,
                supportingText = { Text("${draft.name.length} / ${HeartRateProfile.MAX_NAME_LENGTH}") },
                modifier = Modifier.fillMaxWidth(),
            )

            Section("Target heart rate")
            Text(
                "${draft.minHeartRate}–${draft.maxHeartRate} bpm",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            RangeSlider(
                value = draft.minHeartRate.toFloat()..draft.maxHeartRate.toFloat(),
                onValueChange = { range ->
                    draft = draft.copy(
                        minHeartRate = range.start.roundToInt(),
                        maxHeartRate = range.endInclusive.roundToInt(),
                    )
                },
                valueRange = SLIDER_MIN_BPM.toFloat()..SLIDER_MAX_BPM.toFloat(),
            )
            Hint("Your watch alerts you below ${draft.minHeartRate} or above ${draft.maxHeartRate} bpm.")

            Section("Alert vibration")
            Column(Modifier.selectableGroup()) {
                HapticPatterns.getAllPatterns().forEach { type ->
                    val selected = draft.hapticPattern == type.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { draft = draft.copy(hapticPattern = type.name) },
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(type.displayName, style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${type.pattern.timings.sum()} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PatternWaveform(
                                pattern = type.pattern,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onPreviewOnPhone(draft.hapticPattern) },
                    enabled = canPreviewOnPhone,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Feel on phone")
                }
                Button(onClick = { onTestOnWatch(draft.hapticPattern) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Watch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Test on watch")
                }
            }
            Hint("Phone motors feel different from the watch. \"Test on watch\" plays it on your wrist.")

            Section("Repeat alerts")
            Text(
                "Every ${draft.alertCooldownSeconds} seconds while you're out of range",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = draft.alertCooldownSeconds.toFloat(),
                onValueChange = {
                    val snapped = (it / COOLDOWN_STEP_SECONDS).roundToInt() * COOLDOWN_STEP_SECONDS
                    draft = draft.copy(alertCooldownSeconds = snapped)
                },
                valueRange = HeartRateProfile.COOLDOWN_RANGE_SECONDS.first.toFloat()..
                    HeartRateProfile.COOLDOWN_RANGE_SECONDS.last.toFloat(),
            )

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Show a notification", style = MaterialTheme.typography.bodyLarge)
                    Hint("Along with each vibration, post a notification on the watch.")
                }
                Switch(
                    checked = draft.notificationsEnabled,
                    onCheckedChange = { draft = draft.copy(notificationsEnabled = it) },
                )
            }

            if (!isNew) {
                HorizontalDivider()
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = canDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(if (canDelete) "Delete profile" else "Can't delete your only profile") }
            }
            Spacer(Modifier.size(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${profile.name}?") },
            text = { Text("If it's active, your watch switches to your first remaining profile.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
