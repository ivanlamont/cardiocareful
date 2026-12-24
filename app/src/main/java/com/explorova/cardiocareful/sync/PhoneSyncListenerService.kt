package com.explorova.cardiocareful.sync

import android.util.Log
import com.explorova.cardiocareful.TAG
import com.explorova.cardiocareful.engine.HapticPatterns
import com.explorova.cardiocareful.presentation.Haptics
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives profile changes and "test haptic" requests from the phone app. The system starts this
 * service when a matching Data Layer event arrives, even if the app is not running.
 */
class PhoneSyncListenerService : WearableListenerService() {
    private val profileSync by lazy { PhoneProfileSync(this) }

    override fun onDataChanged(events: DataEventBuffer) {
        // Callbacks run on a background thread; block it until the settings are written so
        // the system does not stop the service mid-write.
        val changed = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        runBlocking {
            withTimeoutOrNull(WRITE_TIMEOUT_MILLIS) {
                changed.forEach { profileSync.applyIfNewer(it) }
            } ?: Log.w(TAG, "Timed out applying profile from phone")
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != SyncContract.TEST_HAPTIC_PATH) return
        val patternName = String(event.data, Charsets.UTF_8)
        val pattern = HapticPatterns.PatternType.values().firstOrNull { it.name == patternName }
        if (pattern == null) {
            Log.w(TAG, "Phone asked to test unknown haptic pattern '$patternName'")
            return
        }
        Log.i(TAG, "Testing haptic pattern ${pattern.name} from phone")
        // Play once: some alert patterns repeat until cancelled.
        Haptics(this).sendVibration(pattern.pattern.withoutRepeat())
    }

    private companion object {
        const val WRITE_TIMEOUT_MILLIS = 5_000L
    }
}
