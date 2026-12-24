package com.explorova.cardiocareful.mobile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.explorova.cardiocareful.engine.HapticPatterns
import com.explorova.cardiocareful.mobile.data.PhoneHaptics
import com.explorova.cardiocareful.mobile.data.ProfileStore
import com.explorova.cardiocareful.mobile.data.WatchLink
import com.explorova.cardiocareful.mobile.data.WatchStatus
import com.explorova.cardiocareful.sync.HeartRateProfile
import com.explorova.cardiocareful.sync.ProfileBundle
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Whether the latest profile change has been handed to the Data Layer. */
enum class SyncState { NotYet, Published, PhoneOnly }

data class ProfilesUiState(
    val bundle: ProfileBundle? = null,
    val watchStatus: WatchStatus? = null,
    val syncState: SyncState = SyncState.NotYet,
    /** The profile open in the editor, or null when showing the list. */
    val editing: HeartRateProfile? = null,
    val editingIsNew: Boolean = false,
)

class ProfilesViewModel(application: Application) : AndroidViewModel(application) {
    private val store = ProfileStore(application)
    private val watch = WatchLink(application)
    private val phoneHaptics = PhoneHaptics(application)

    private val _state = MutableStateFlow(ProfilesUiState())
    val state: StateFlow<ProfilesUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** One-off messages for a snackbar. */
    val messages = _messages.receiveAsFlow()

    val canPreviewOnPhone: Boolean get() = phoneHaptics.available

    init {
        viewModelScope.launch {
            val bundle = store.load()
            _state.update { it.copy(bundle = bundle) }
            // Publish on open, so a newly paired or reinstalled watch gets the current profile.
            publish(bundle)
            refreshWatchStatus()
        }
    }

    fun refreshWatchStatus() {
        viewModelScope.launch {
            val status = watch.status()
            _state.update { it.copy(watchStatus = status) }
        }
    }

    fun activate(profileId: String) {
        val bundle = _state.value.bundle ?: return
        if (bundle.activeProfileId == profileId) return
        commit(bundle.copy(activeProfileId = profileId))
        bundle.profiles.firstOrNull { it.id == profileId }?.let { send("${it.name} is now active") }
    }

    fun startEditing(profileId: String) {
        val profile = _state.value.bundle?.profiles?.firstOrNull { it.id == profileId } ?: return
        _state.update { it.copy(editing = profile, editingIsNew = false) }
    }

    fun startNewProfile() {
        val profile = HeartRateProfile(
            id = UUID.randomUUID().toString(),
            name = "",
            minHeartRate = 60,
            maxHeartRate = 100,
            hapticPattern = HapticPatterns.PatternType.SHORT.name,
            alertCooldownSeconds = 30,
            notificationsEnabled = true,
        )
        _state.update { it.copy(editing = profile, editingIsNew = true) }
    }

    fun closeEditor() {
        _state.update { it.copy(editing = null, editingIsNew = false) }
    }

    /** Saves [profile] (new or edited). Returns false, with a message, if it is invalid. */
    fun saveProfile(profile: HeartRateProfile): Boolean {
        val bundle = _state.value.bundle ?: return false
        val cleaned = profile.copy(name = profile.name.trim())
        val problem = cleaned.problems().firstOrNull()
        if (problem != null) {
            send(problem)
            return false
        }
        val exists = bundle.profiles.any { it.id == cleaned.id }
        val profiles =
            if (exists) bundle.profiles.map { if (it.id == cleaned.id) cleaned else it } else bundle.profiles + cleaned
        commit(bundle.copy(profiles = profiles))
        closeEditor()
        send(if (exists) "Saved ${cleaned.name}" else "Added ${cleaned.name}")
        return true
    }

    fun deleteProfile(profileId: String) {
        val bundle = _state.value.bundle ?: return
        if (bundle.profiles.size <= 1) {
            send("Keep at least one profile")
            return
        }
        val removed = bundle.profiles.firstOrNull { it.id == profileId } ?: return
        val remaining = bundle.profiles - removed
        val activeId = if (bundle.activeProfileId == profileId) remaining.first().id else bundle.activeProfileId
        commit(bundle.copy(profiles = remaining, activeProfileId = activeId))
        closeEditor()
        send("Deleted ${removed.name}")
    }

    fun previewOnPhone(patternName: String) {
        phoneHaptics.preview(HapticPatterns.getPatternByName(patternName))
    }

    fun testOnWatch(patternName: String) {
        viewModelScope.launch { send(watch.sendTestHaptic(patternName)) }
    }

    private fun commit(changed: ProfileBundle) {
        val bundle = changed.copy(updatedAtMillis = System.currentTimeMillis())
        _state.update { it.copy(bundle = bundle) }
        viewModelScope.launch {
            store.save(bundle)
            publish(bundle)
        }
    }

    private suspend fun publish(bundle: ProfileBundle) {
        val published = watch.publish(bundle)
        _state.update { it.copy(syncState = if (published) SyncState.Published else SyncState.PhoneOnly) }
    }

    private fun send(message: String) {
        _messages.trySend(message)
    }
}
