package com.hereip.herelist.storage

import java.io.File

actual object PlatformStateStore {
    private val stateFile: File
        get() {
            val dir = File(System.getProperty("user.home"), ".herelist")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, "state_v1.json")
        }

    actual fun loadRawJson(): String? {
        return runCatching {
            if (stateFile.exists()) stateFile.readText(Charsets.UTF_8) else null
        }.getOrNull()
    }

    actual fun saveRawJson(json: String) {
        runCatching {
            stateFile.writeText(json, Charsets.UTF_8)
        }
    }

    actual fun clearAll() {
        runCatching {
            if (stateFile.exists()) stateFile.delete()
        }
    }
}
