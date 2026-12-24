package com.explorova.cardiocareful.sync

import android.content.Context
import android.util.Log
import com.explorova.cardiocareful.TAG
import com.explorova.cardiocareful.data.UserPreferences
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.suspendCancellableCoroutine
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Applies the phone's active profile to the watch's settings. The heart-rate monitor already
 * watches those settings, so a running workout picks up the change immediately.
 */
class PhoneProfileSync(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = UserPreferences(appContext)

    /** Applies [item] if it holds a profile bundle newer than the one last applied. */
    suspend fun applyIfNewer(item: DataItem) {
        if (item.uri.path != SyncContract.PROFILES_PATH) return
        val json = DataMapItem.fromDataItem(item).dataMap.getString(SyncContract.KEY_PROFILE_BUNDLE)
        val bundle = json?.let(ProfileCodec::decode)
        val active = bundle?.activeProfile
        if (bundle == null || active == null) {
            Log.w(TAG, "Ignoring unreadable profile bundle from phone")
            return
        }
        if (bundle.updatedAtMillis <= preferences.appliedBundleAtMillis()) {
            Log.d(TAG, "Profile bundle ${bundle.updatedAtMillis} already applied")
            return
        }
        preferences.applyProfile(active, bundle.updatedAtMillis)
        Log.i(
            TAG,
            "Applied phone profile '${active.name}': ${active.minHeartRate}-${active.maxHeartRate} bpm, " +
                "${active.hapticPattern}, cooldown ${active.alertCooldownSeconds}s",
        )
    }

    /**
     * Catches up on a change made while this app was not installed or not listening.
     * Safe to call on every start: an already-applied bundle is skipped.
     */
    suspend fun catchUp() {
        try {
            val items = Wearable.getDataClient(appContext).dataItems.await()
            try {
                items.forEach { applyIfNewer(it) }
            } finally {
                items.release()
            }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            Log.w(TAG, "Could not read profiles from the Data Layer", error)
        }
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            error != null -> continuation.resumeWithException(error)
            task.isCanceled -> continuation.cancel()
            else -> continuation.resume(task.result)
        }
    }
}
