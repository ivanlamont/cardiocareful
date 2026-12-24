package com.explorova.cardiocareful.sync

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * JSON wire format for [ProfileBundle], used both for the phone's local storage and for the
 * Wear Data Layer item the watch reads. Decoding is defensive: the watch must never crash or
 * apply nonsense because of a malformed or newer-format bundle.
 */
object ProfileCodec {
    const val FORMAT_VERSION = 1

    fun encode(bundle: ProfileBundle): String {
        val profiles = JSONArray()
        bundle.profiles.forEach { profile ->
            profiles.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("minHeartRate", profile.minHeartRate)
                    .put("maxHeartRate", profile.maxHeartRate)
                    .put("hapticPattern", profile.hapticPattern)
                    .put("alertCooldownSeconds", profile.alertCooldownSeconds)
                    .put("notificationsEnabled", profile.notificationsEnabled),
            )
        }
        return JSONObject()
            .put("version", FORMAT_VERSION)
            .put("activeProfileId", bundle.activeProfileId)
            .put("updatedAtMillis", bundle.updatedAtMillis)
            .put("profiles", profiles)
            .toString()
    }

    /**
     * Returns null if [json] is not a usable bundle. Invalid profiles are dropped; if the active
     * profile is missing or invalid, the first valid profile becomes active.
     */
    fun decode(json: String): ProfileBundle? = try {
        val root = JSONObject(json)
        if (root.optInt("version", -1) != FORMAT_VERSION) {
            null
        } else {
            val array = root.getJSONArray("profiles")
            val profiles = (0 until array.length())
                .mapNotNull { index -> decodeProfile(array.getJSONObject(index)) }
                .filter { it.isValid }
                .distinctBy { it.id }
            if (profiles.isEmpty()) {
                null
            } else {
                val requestedActive = root.optString("activeProfileId")
                val activeId = profiles.firstOrNull { it.id == requestedActive }?.id ?: profiles.first().id
                ProfileBundle(profiles, activeId, root.optLong("updatedAtMillis", 0L))
            }
        }
    } catch (error: JSONException) {
        null
    }

    private fun decodeProfile(json: JSONObject): HeartRateProfile? = try {
        HeartRateProfile(
            id = json.getString("id"),
            name = json.getString("name"),
            minHeartRate = json.getInt("minHeartRate"),
            maxHeartRate = json.getInt("maxHeartRate"),
            hapticPattern = json.getString("hapticPattern"),
            alertCooldownSeconds = json.getInt("alertCooldownSeconds"),
            notificationsEnabled = json.getBoolean("notificationsEnabled"),
        )
    } catch (error: JSONException) {
        null
    }
}
