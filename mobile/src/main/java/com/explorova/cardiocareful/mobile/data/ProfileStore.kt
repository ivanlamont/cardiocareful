package com.explorova.cardiocareful.mobile.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.explorova.cardiocareful.sync.ProfileBundle
import com.explorova.cardiocareful.sync.ProfileCodec
import kotlinx.coroutines.flow.first

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(name = "profiles")

/**
 * The phone's own copy of the profiles. It is the source of truth, so the app works fully
 * without a watch (or without Google Play services, as on a plain emulator).
 */
class ProfileStore(context: Context) {
    private val dataStore = context.applicationContext.profileDataStore

    /** Loads saved profiles, creating the starter set on first run. */
    suspend fun load(): ProfileBundle {
        val saved = dataStore.data.first()[BUNDLE_KEY]?.let(ProfileCodec::decode)
        return saved ?: ProfileBundle.defaults(System.currentTimeMillis()).also { save(it) }
    }

    suspend fun save(bundle: ProfileBundle) {
        dataStore.edit { it[BUNDLE_KEY] = ProfileCodec.encode(bundle) }
    }

    private companion object {
        val BUNDLE_KEY = stringPreferencesKey("profile_bundle")
    }
}
