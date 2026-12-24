package com.explorova.cardiocareful.mobile.data

import android.content.Context
import android.util.Log
import com.explorova.cardiocareful.sync.ProfileBundle
import com.explorova.cardiocareful.sync.ProfileCodec
import com.explorova.cardiocareful.sync.SyncContract
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "CardioCarefulPhone"

/** What the phone can currently reach. */
sealed interface WatchStatus {
    /** This device has no Google Play services (e.g. a plain emulator image), so no Data Layer. */
    data object ServicesUnavailable : WatchStatus

    data object NoWatch : WatchStatus

    /** A watch is connected but does not have Cardio Careful installed. */
    data class AppNotInstalled(val watchName: String) : WatchStatus

    data class Connected(val watchName: String) : WatchStatus
}

/** Phone side of the Wear Data Layer. Every call is safe without a watch or Play services. */
class WatchLink(context: Context) {
    private val appContext = context.applicationContext
    private val servicesAvailable =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS

    suspend fun status(): WatchStatus {
        if (!servicesAvailable) return WatchStatus.ServicesUnavailable
        return try {
            val withApp = Wearable.getCapabilityClient(appContext)
                .getCapability(SyncContract.WATCH_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await().nodes
            val connected = Wearable.getNodeClient(appContext).connectedNodes.await()
            when {
                withApp.isNotEmpty() -> WatchStatus.Connected(withApp.first().displayName)
                connected.isNotEmpty() -> WatchStatus.AppNotInstalled(connected.first().displayName)
                else -> WatchStatus.NoWatch
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not query watch status", error)
            WatchStatus.ServicesUnavailable
        }
    }

    /**
     * Publishes [bundle] for the watch. The Data Layer stores it and delivers it whenever the
     * watch next connects, so this succeeds even when no watch is in range right now.
     */
    suspend fun publish(bundle: ProfileBundle): Boolean {
        if (!servicesAvailable) return false
        return try {
            val request = PutDataMapRequest.create(SyncContract.PROFILES_PATH).apply {
                dataMap.putString(SyncContract.KEY_PROFILE_BUNDLE, ProfileCodec.encode(bundle))
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(appContext).putDataItem(request).await()
            Log.i(TAG, "Published profiles; active '${bundle.activeProfile?.name}'")
            true
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not publish profiles", error)
            false
        }
    }

    /** Asks every reachable watch running the app to play [patternName] once. */
    suspend fun sendTestHaptic(patternName: String): String {
        if (!servicesAvailable) return "Watch features need Google Play services on this phone"
        return try {
            val nodes = Wearable.getCapabilityClient(appContext)
                .getCapability(SyncContract.WATCH_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await().nodes
            if (nodes.isEmpty()) {
                "No watch with Cardio Careful is reachable"
            } else {
                val messages = Wearable.getMessageClient(appContext)
                nodes.forEach { node ->
                    messages.sendMessage(node.id, SyncContract.TEST_HAPTIC_PATH, patternName.toByteArray()).await()
                }
                "Sent to ${nodes.joinToString { it.displayName }}"
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not send haptic test", error)
            "Could not reach the watch"
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            error != null -> continuation.resumeWithException(error)
            task.isCanceled -> continuation.cancel()
            else -> continuation.resume(task.result)
        }
    }
}
