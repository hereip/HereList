package com.hereip.herelist.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

object NetworkImageCache {
    private val cache = linkedMapOf<String, ImageBitmap>()
    private val rawCache = linkedMapOf<String, ByteArray>()
    private val lock = Any()
    private val fetchSemaphore = Semaphore(4)
    private val httpClient by lazy { HttpClient() }

    fun getCachedBytes(url: String?): ByteArray? {
        if (url.isNullOrBlank()) return null
        return synchronized(lock) { rawCache[url] }
    }

    suspend fun loadBytes(url: String): ByteArray? {
        synchronized(lock) {
            rawCache[url]?.let { return it }
        }
        val bytes = fetchSemaphore.withPermit {
            synchronized(lock) {
                rawCache[url]?.let { return@withPermit it }
            }
            withContext(Dispatchers.IO) {
                runCatching { httpClient.get(url).readRawBytes() }.getOrNull()
            }
        } ?: return null

        synchronized(lock) {
            if (rawCache.size >= 60) {
                val firstKey = rawCache.keys.firstOrNull()
                if (firstKey != null) rawCache.remove(firstKey)
            }
            rawCache[url] = bytes
        }
        return bytes
    }

    suspend fun load(url: String): ImageBitmap? {
        synchronized(lock) {
            cache[url]?.let { return it }
        }
        val bytes = loadBytes(url) ?: return null
        val bitmap = withContext(Dispatchers.Default) {
            decodeImageBitmap(bytes)
        } ?: return null

        synchronized(lock) {
            if (cache.size >= 80) {
                val firstKey = cache.keys.firstOrNull()
                if (firstKey != null) cache.remove(firstKey)
            }
            cache[url] = bitmap
        }
        return bitmap
    }

    fun clear() {
        synchronized(lock) {
            cache.clear()
            rawCache.clear()
        }
    }
}

@Composable
fun rememberNetworkImage(url: String?): ImageBitmap? {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url.isNullOrBlank()) null else NetworkImageCache.load(url)
    }
    return bitmap
}
