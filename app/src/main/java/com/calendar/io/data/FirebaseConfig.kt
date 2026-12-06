package com.calendar.io.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Cấu hình kết nối Firebase Online:
 * - Cách 1: Đặt file google-services.json vào thư mục app/ (hoặc GitHub Secret)
 * - Cách 2: Điền trực tiếp 3 thông số Web/Android App từ Firebase Console bên dưới
 *   (hoặc nhập trực tiếp ngay trên màn hình Đăng nhập của app mà không cần build lại!)
 */
object FirebaseConfig {
    // Điền sẵn thông số project Firebase của bạn tại đây nếu muốn đóng gói cứng vào APK:
    const val DEFAULT_API_KEY = ""
    const val DEFAULT_APP_ID = ""
    const val DEFAULT_PROJECT_ID = ""

    fun ensureInitialized(context: Context): Boolean {
        if (FirebaseApp.getApps(context).isNotEmpty()) return true

        val prefs = context.getSharedPreferences("firebase_online_cfg", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", DEFAULT_API_KEY)?.trim().orEmpty()
        val appId = prefs.getString("app_id", DEFAULT_APP_ID)?.trim().orEmpty()
        val projectId = prefs.getString("project_id", DEFAULT_PROJECT_ID)?.trim().orEmpty()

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
            prefs.getString("api_key", DEFAULT_API_KEY).orEmpty(),
            prefs.getString("app_id", DEFAULT_APP_ID).orEmpty(),
            prefs.getString("project_id", DEFAULT_PROJECT_ID).orEmpty()
        )
    }
}
