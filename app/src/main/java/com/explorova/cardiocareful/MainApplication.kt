package com.explorova.cardiocareful

import android.app.Application
import com.explorova.cardiocareful.data.HealthServicesRepository
import com.explorova.cardiocareful.sync.PhoneProfileSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

const val TAG = "Cardio Careful"
const val PERMISSION = android.Manifest.permission.BODY_SENSORS

class MainApplication : Application() {
    val healthServicesRepository by lazy { HealthServicesRepository(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Pick up a profile the phone published while this app was not listening.
        appScope.launch { PhoneProfileSync(this@MainApplication).catchUp() }
    }
}
