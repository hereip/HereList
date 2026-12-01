package com.hereip.herelist.offline

import android.net.Uri
import com.hereip.herelist.platform.AndroidContextHolder
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

actual object PlatformOfflineStorage {
    actual fun buildOfflineFilePath(trackId: String, extension: String): String {
        val safeId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val dir = File(AndroidContextHolder.requireContext().filesDir, "offline_audio")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$safeId.$extension").absolutePath
    }

    actual fun exists(path: String): Boolean {
        val f = File(path)
        return f.exists() && f.length() > 0L
    }

    actual fun delete(path: String): Boolean = runCatching { File(path).delete() }.getOrDefault(false)

    actual fun toPlayableUri(path: String): String = Uri.fromFile(File(path)).toString()

    actual suspend fun writeStreamToFile(
        path: String,
        totalBytesHint: Long?,
        onProgress: (Float) -> Unit,
        block: suspend (appendChunk: suspend (ByteArray, Int) -> Unit) -> Unit
    ): Long {
        val target = File(path)
        target.parentFile?.mkdirs()
        val tmp = File("$path.part")
        var written = 0L
        BufferedOutputStream(FileOutputStream(tmp)).use { out ->
            block { chunk, count ->
                out.write(chunk, 0, count)
                written += count
                if (totalBytesHint != null && totalBytesHint > 0L) {
                    onProgress((written.toFloat() / totalBytesHint.toFloat()).coerceIn(0.05f, 0.99f))
                }
            }
            out.flush()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return written
    }
}
