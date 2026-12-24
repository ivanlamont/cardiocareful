package com.explorova.cardiocareful.sync

/**
 * Wear Data Layer paths and keys shared by the phone and watch apps. Both apps must keep the
 * same application ID and signing key for the Data Layer to connect them.
 */
object SyncContract {
    /** Data item holding the encoded [ProfileBundle], written by the phone. */
    const val PROFILES_PATH = "/cardio/profiles"
    const val KEY_PROFILE_BUNDLE = "profile_bundle"

    /** Message asking the watch to play a haptic pattern once; payload is the pattern name. */
    const val TEST_HAPTIC_PATH = "/cardio/test-haptic"

    /** Declared by the watch app (res/values/wear.xml) so the phone can find watches running it. */
    const val WATCH_CAPABILITY = "cardio_careful_watch"
}
