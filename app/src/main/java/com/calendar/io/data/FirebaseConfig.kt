package com.calendar.io.data

import android.content.Context
import com.calendar.io.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Cấu hình kết nối Firebase Online đã được tích hợp sẵn cho dự án:
 * - Project name: calendar
 * - Project ID: calendar-b3db0
 */
object FirebaseConfig {
    val DEFAULT_API_KEY: String = BuildConfig.FIREBASE_API_KEY
    const val DEFAULT_APP_ID = "1:520431161544:android:e063d159830ea22a4d55fd"
    const val DEFAULT_PROJECT_ID = "calendar-b3db0"

    fun ensureInitialized(context: Context): Boolean {
        if (FirebaseApp.getApps(context).isNotEmpty()) return true

        val prefs = context.getSharedPreferences("firebase_online_cfg", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", DEFAULT_API_KEY)?.trim().orEmpty().ifEmpty { DEFAULT_API_KEY }
        val appId = prefs.getString("app_id", DEFAULT_APP_ID)?.trim().orEmpty().ifEmpty { DEFAULT_APP_ID }
        val projectId = prefs.getString("project_id", DEFAULT_PROJECT_ID)?.trim().orEmpty().ifEmpty { DEFAULT_PROJECT_ID }

        return if (apiKey.isNotEmpty() && appId.isNotEmpty() && projectId.isNotEmpty()) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setApplicationId(appId)
                    .setProjectId(projectId)
                    .build()
                FirebaseApp.initializeApp(context, options)
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    fun saveRuntimeConfig(context: Context, apiKey: String, appId: String, projectId: String): Boolean {
        val prefs = context.getSharedPreferences("firebase_online_cfg", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("api_key", apiKey.trim())
            .putString("app_id", appId.trim())
            .putString("project_id", projectId.trim())
            .apply()
        return ensureInitialized(context)
    }

    fun getSavedConfig(context: Context): Triple<String, String, String> {
        val prefs = context.getSharedPreferences("firebase_online_cfg", Context.MODE_PRIVATE)
        return Triple(
            prefs.getString("api_key", DEFAULT_API_KEY).orEmpty().ifEmpty { DEFAULT_API_KEY },
            prefs.getString("app_id", DEFAULT_APP_ID).orEmpty().ifEmpty { DEFAULT_APP_ID },
            prefs.getString("project_id", DEFAULT_PROJECT_ID).orEmpty().ifEmpty { DEFAULT_PROJECT_ID }
        )
    }
}
