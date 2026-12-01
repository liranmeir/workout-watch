package com.liranmeir.workoutwatch

import android.content.Context
import android.content.Intent

/**
 * Server URL and the user's WATCH_SECRET token, kept on the watch.
 * Set once over adb (nothing secret is built into the APK):
 *   adb shell am start -n com.liranmeir.workoutwatch/.MainActivity --es token <WATCH_SECRET>
 * Optional: --es baseUrl https://… to point at another deployment.
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val baseUrl: String get() = prefs.getString(KEY_URL, null) ?: BuildConfig.DEFAULT_BASE_URL

    /** Stores token/baseUrl passed as intent extras. Returns true if anything changed. */
    fun applyIntent(intent: Intent?): Boolean {
        val token = intent?.getStringExtra(KEY_TOKEN)?.trim()
        val url = intent?.getStringExtra(KEY_URL)?.trim()
        if (token.isNullOrEmpty() && url.isNullOrEmpty()) return false
        prefs.edit().apply {
            if (!token.isNullOrEmpty()) putString(KEY_TOKEN, token)
            if (!url.isNullOrEmpty()) putString(KEY_URL, url)
        }.apply()
        intent?.removeExtra(KEY_TOKEN)
        intent?.removeExtra(KEY_URL)
        return true
    }

    companion object {
        const val KEY_TOKEN = "token"
        const val KEY_URL = "baseUrl"
    }
}
