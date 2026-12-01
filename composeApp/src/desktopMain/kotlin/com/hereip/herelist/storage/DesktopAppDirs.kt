package com.hereip.herelist.storage

import java.io.File

internal object DesktopAppDirs {
    fun resolveDataDir(
        appDirOverride: File? = null,
        userHomeOverride: String? = null
    ): File {
        val explicitDataDir = System.getProperty("herelist.dataDir")?.takeIf { it.isNotBlank() }
        if (explicitDataDir != null) {
            return File(explicitDataDir).also { if (!it.exists()) it.mkdirs() }
        }

        val appDir = appDirOverride ?: resolveExecutableDirectory()
        val portableEnabled = System.getProperty("herelist.portable").equals("true", ignoreCase = true) ||
            (appDir != null && (File(appDir, "portable.txt").isFile || File(appDir, "data").isDirectory))

        if (portableEnabled && appDir != null) {
            val portableData = File(appDir, "data")
            val writable = runCatching {
                if (!portableData.exists()) portableData.mkdirs()
                portableData.isDirectory && portableData.canWrite()
            }.getOrDefault(false)
            if (writable) return portableData
        }

        val home = userHomeOverride ?: System.getProperty("user.home")
        return File(home, ".herelist").also { if (!it.exists()) it.mkdirs() }
    }

    private fun resolveExecutableDirectory(): File? {
        val jpackagePath = System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }
        if (jpackagePath != null) {
            File(jpackagePath).parentFile?.takeIf { it.isDirectory }?.let { return it }
        }
        val codeSourceDir = runCatching {
            val uri = DesktopAppDirs::class.java.protectionDomain?.codeSource?.location?.toURI() ?: return@runCatching null
            val file = File(uri)
            val parent = if (file.isFile) file.parentFile else file
            // Inside jpackage layout, jars live under <AppRoot>/app/
            if (parent?.name == "app" && parent.parentFile?.isDirectory == true) {
                parent.parentFile
            } else {
                parent
            }
        }.getOrNull()
        return codeSourceDir?.takeIf { it.isDirectory }
    }
}
