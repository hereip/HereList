package com.hereip.herelist.storage

import android.content.Context
import com.hereip.herelist.platform.AndroidContextHolder

actual object PlatformStateStore {
    private const val PREFS_NAME = "herelist_state_prefs"
    private const val KEY_STATE = "persisted_app_state_v1"

    actual fun loadRawJson(): String? {
        return runCatching {
            val prefs = AndroidContextHolder.requireContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(KEY_STATE, null)
        }.getOrNull()
    }

    actual fun saveRawJson(json: String) {
        runCatching {
            val prefs = AndroidContextHolder.requireContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_STATE, json).apply()
        }
    }

    actual fun clearAll() {
        runCatching {
            val prefs = AndroidContextHolder.requireContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        }
    }
}
