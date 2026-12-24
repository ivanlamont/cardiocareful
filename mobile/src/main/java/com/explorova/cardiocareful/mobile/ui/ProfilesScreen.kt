package com.explorova.cardiocareful.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.outlined.WatchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.explorova.cardiocareful.engine.HapticPatterns
import com.explorova.cardiocareful.mobile.SyncState
import com.explorova.cardiocareful.mobile.data.WatchStatus
import com.explorova.cardiocareful.sync.HeartRateProfile
import com.explorova.cardiocareful.sync.ProfileBundle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    bundle: ProfileBundle,
    watchStatus: WatchStatus?,
    syncState: SyncState,
    snackbarHostState: SnackbarHostState,
    onRefreshWatch: () -> Unit,
    onActivate: (String) -> Unit,
    onEdit: (String) -> Unit,
    onNewProfile: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Cardio Careful") },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewProfile,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New profile") },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { WatchStatusCard(watchStatus, syncState, onRefreshWatch) }
            item {
                Text(
                    "Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Your watch coaches with the active profile. Tap a profile to change its heart-rate range and alert vibration.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(bundle.profiles, key = { it.id }) { profile ->
                ProfileCard(
                    profile = profile,
                    active = profile.id == bundle.activeProfileId,
                    onActivate = { onActivate(profile.id) },
                    onEdit = { onEdit(profile.id) },
                )
            }
        }
    }
}

@Composable
private fun WatchStatusCard(status: WatchStatus?, syncState: SyncState, onRefresh: () -> Unit) {
    val connected = status is WatchStatus.Connected
    val (title, detail) = when (status) {
        null -> "Looking for your watch…" to ""
        is WatchStatus.Connected -> status.watchName to when (syncState) {
            SyncState.Published -> "Connected · profiles are synced"
            else -> "Connected"
        }
        is WatchStatus.AppNotInstalled ->
            status.watchName to "Connected, but Cardio Careful isn't installed on the watch"
        WatchStatus.NoWatch -> "No watch connected" to
            "Changes are saved and will sync when your watch reconnects"
        WatchStatus.ServicesUnavailable -> "Watch sync unavailable" to
            "This device has no Google Play services, so changes stay on this phone"
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (connected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (connected) Icons.Filled.Watch else Icons.Outlined.WatchOff,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Check watch connection")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileCard(
    profile: HeartRateProfile,
    active: Boolean,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
) {
    val pattern = HapticPatterns.PatternType.values().firstOrNull { it.name == profile.hapticPattern }
    ElevatedCard(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${profile.minHeartRate}–${profile.maxHeartRate} bpm",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (active) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Active", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                } else {
                    OutlinedButton(onClick = onActivate) { Text("Use") }
                }
            }
            Spacer(Modifier.size(8.dp))
            if (pattern != null) {
                PatternWaveform(pattern.pattern, MaterialTheme.colorScheme.secondary)
            }
            Text(
                listOfNotNull(
                    pattern?.displayName ?: profile.hapticPattern,
                    "alerts at most every ${profile.alertCooldownSeconds} s",
                    if (profile.notificationsEnabled) null else "no notifications",
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
