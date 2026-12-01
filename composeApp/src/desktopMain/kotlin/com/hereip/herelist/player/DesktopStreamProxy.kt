package com.hereip.herelist.player

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.prepareHead
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Local 127.0.0.1 HTTP range-relay proxy for desktop ffplay playback.
 * Forces upstream connections through JVM's IPv4 OkHttp stack with exact stream headers,
 * transparent range passthrough, and automatic mid-stream reconnects on CDN drops.
 */
internal object DesktopStreamProxy {
    private data class StreamEntry(
        val upstreamUrl: String,
        val headers: Map<String, String>,
        @Volatile var lastError: String? = null
    )

    private const val MAX_RECONNECTS_PER_REQUEST = 5
    private const val STREAM_BUFFER_SIZE = 32 * 1024

    private val entries = ConcurrentHashMap<String, StreamEntry>()
    private val recentIds = ArrayDeque<String>()

    private val client: HttpClient by lazy {
        runCatching { System.setProperty("java.net.preferIPv4Stack", "true") }
        HttpClient(OkHttp) {
            engine {
                config {
                    followRedirects(true)
                    followSslRedirects(true)
                    retryOnConnectionFailure(true)
                    dns { hostname ->
                        val resolved = InetAddress.getAllByName(hostname)
                        val ipv4Only = resolved.filterIsInstance<Inet4Address>()
                        ipv4Only.ifEmpty { resolved.toList() }
                    }
                }
            }
        }
    }

    private val defaultDnsClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    followRedirects(true)
                    followSslRedirects(true)
                    retryOnConnectionFailure(true)
                }
            }
        }
    }

    private fun clientForUrl(url: String): HttpClient {
        val ipParam = Regex("[?&]ip=([^&]+)").find(url)?.groupValues?.getOrNull(1)
        val isIpv6Bound = ipParam != null && (ipParam.contains(':') || ipParam.contains("%3A", ignoreCase = true))
        return if (isIpv6Bound) defaultDnsClient else client
    }

    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "HereListStreamProxy").apply { isDaemon = true }
    }

    @Volatile
    private var boundPort: Int = -1
    private var serverSocket: ServerSocket? = null
    private val startLock = Any()

    fun register(upstreamUrl: String, headers: Map<String, String>): String {
        val port = ensureStarted()
        val id = UUID.randomUUID().toString().replace("-", "")
        synchronized(recentIds) {
            recentIds.addLast(id)
            while (recentIds.size > 8) {
                val oldest = recentIds.removeFirst()
                entries.remove(oldest)
            }
        }
        entries[id] = StreamEntry(upstreamUrl = upstreamUrl, headers = headers.toMap())
        return "http://127.0.0.1:$port/stream?id=$id"
    }

    fun lastErrorFor(localOrRemoteUrl: String?): String? {
        val id = extractId(localOrRemoteUrl ?: return null) ?: return null
        return entries[id]?.lastError
    }

    private fun extractId(url: String): String? {
        val match = Regex("[?&]id=([a-zA-Z0-9_-]+)").find(url) ?: return null
        return match.groupValues[1]
    }

    private fun ensureStarted(): Int {
        if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
        synchronized(startLock) {
            if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
            val ss = ServerSocket(0, 32, InetAddress.getLoopbackAddress())
            serverSocket = ss
            boundPort = ss.localPort
            thread(start = true, isDaemon = true, name = "HereListStreamProxyAccept") {
                while (!ss.isClosed) {
                    val socket = runCatching { ss.accept() }.getOrNull() ?: break
                    executor.submit { handleClient(socket) }
                }
            }
            return boundPort
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val out = sock.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev = 0
            while (headerBytes.size() < 16 * 1024) {
                val b = input.read()
                if (b == -1) return
                headerBytes.write(b)
                val arr = headerBytes.toByteArray()
                val n = arr.size
                if (n >= 4 && arr[n - 4] == '\r'.code.toByte() && arr[n - 3] == '\n'.code.toByte() &&
                    arr[n - 2] == '\r'.code.toByte() && arr[n - 1] == '\n'.code.toByte()
                ) {
                    break
                }
                if (b == '\n'.code && prev == '\n'.code) break
                prev = b
            }

            val rawHeaders = headerBytes.toString(Charsets.ISO_8859_1.name())
            val lines = rawHeaders.split("\r\n", "\n").filter { it.isNotEmpty() }
            if (lines.isEmpty()) return
            val parts = lines[0].split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1]
            val id = extractId("http://127.0.0.1$path")
            val entry = id?.let { entries[it] }
            if (entry == null) {
                writeSimpleResponse(out, 404, "Not Found")
                return
            }

            val rangeHeader = lines.drop(1)
                .firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                ?.substringAfter(':', "")
                ?.trim()

            if (method == "HEAD") {
                handleHead(entry, out)
            } else {
                handleGet(entry, rangeHeader, out)
            }
        }
    }

    private fun handleHead(entry: StreamEntry, out: OutputStream) {
        val meta = runBlocking {
            runCatching {
                clientForUrl(entry.upstreamUrl).prepareHead(entry.upstreamUrl) {
                    applyUpstreamHeaders(entry.headers, range = null)
                }.execute { resp ->
                    Triple(
                        resp.status.value,
                        resp.headers[HttpHeaders.ContentType] ?: "application/octet-stream",
                        resp.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                    )
                }
            }.getOrNull()
        }
        val status = meta?.first ?: 502
        if (status !in 200..299) {
            if (status in 400..599) entry.lastError = "HTTP $status от аудиосервера"
            writeSimpleResponse(out, status, "Upstream Error")
            return
        }
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ").append(meta?.second ?: "application/octet-stream").append("\r\n")
            append("Accept-Ranges: bytes\r\n")
            meta?.third?.let { append("Content-Length: ").append(it).append("\r\n") }
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun handleGet(entry: StreamEntry, clientRange: String?, out: OutputStream) {
        val parsedRange = parseByteRange(clientRange)
        val rangeStart = parsedRange?.first ?: 0L
        val reqEnd = parsedRange?.second

        var headersSent = false
        var totalSize: Long? = null
        var expectedBytes: Long? = null
        var bytesSent = 0L

        for (attempt in 0..MAX_RECONNECTS_PER_REQUEST) {
            val currentOffset = rangeStart + bytesSent
            val attemptRange: String? = when {
                parsedRange != null -> {
                    val endPart = reqEnd?.toString() ?: ""
                    "bytes=$currentOffset-$endPart"
                }
                attempt > 0 -> {
                    val endPart = totalSize?.let { (it - 1).toString() } ?: ""
                    "bytes=$currentOffset-$endPart"
                }
                else -> null
            }

            var shouldRetryAfterDrop = false
            var clientClosed = false
            var fatalStatus: Int? = null

            runBlocking {
                runCatching {
                    clientForUrl(entry.upstreamUrl).prepareGet(entry.upstreamUrl) {
                        applyUpstreamHeaders(entry.headers, attemptRange)
                    }.execute { resp ->
                        val status = resp.status.value
                        if (status !in 200..299) {
                            fatalStatus = status
                            return@execute
                        }

                        if (!headersSent) {
                            val contentRange = resp.headers[HttpHeaders.ContentRange]
                            val parsedContentRange = parseContentRange(contentRange)
                            val contentLength = resp.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                            val contentType = resp.headers[HttpHeaders.ContentType] ?: "application/octet-stream"

                            totalSize = parsedContentRange?.third
                                ?: if (status == 200 && parsedRange == null) contentLength else null
                            expectedBytes = when {
                                parsedRange != null && reqEnd != null && totalSize != null ->
                                    (minOf(reqEnd, totalSize!! - 1) - rangeStart + 1).coerceAtLeast(0L)
                                parsedRange != null && totalSize != null ->
                                    (totalSize!! - rangeStart).coerceAtLeast(0L)
                                else -> contentLength
                            }

                            val respHeader = buildString {
                                if (parsedRange != null && status == 206) {
                                    append("HTTP/1.1 206 Partial Content\r\n")
                                    if (!contentRange.isNullOrBlank()) {
                                        append("Content-Range: ").append(contentRange).append("\r\n")
                                    } else if (totalSize != null) {
                                        val endIdx = minOf(reqEnd ?: (totalSize!! - 1), totalSize!! - 1)
                                        append("Content-Range: bytes ").append(rangeStart).append("-").append(endIdx).append("/").append(totalSize!!).append("\r\n")
                                    }
                                } else {
                                    append("HTTP/1.1 200 OK\r\n")
                                }
                                append("Content-Type: ").append(contentType).append("\r\n")
                                append("Accept-Ranges: bytes\r\n")
                                expectedBytes?.let { append("Content-Length: ").append(it).append("\r\n") }
                                append("Connection: close\r\n\r\n")
                            }
                            if (!writeClientBytes(out, respHeader.toByteArray(Charsets.ISO_8859_1), flush = true)) {
                                clientClosed = true
                                return@execute
                            }
                            headersSent = true
                        }

                        val channel = resp.bodyAsChannel()
                        val buf = ByteArray(STREAM_BUFFER_SIZE)
                        while (true) {
                            val read = channel.readAvailable(buf, 0, buf.size)
                            if (read <= 0) {
                                if (channel.isClosedForRead) break
                                continue
                            }
                            if (!writeClientBytes(out, buf, len = read)) {
                                clientClosed = true
                                return@execute
                            }
                            bytesSent += read
                        }
                        runCatching { out.flush() }
                    }
                }.onFailure { err ->
                    if (!clientClosed) {
                        if (!headersSent || (expectedBytes != null && bytesSent < expectedBytes!! && totalSize != null)) {
                            shouldRetryAfterDrop = true
                        } else {
                            entry.lastError = err.message ?: "Ошибка чтения потока"
                        }
                    }
                }
            }

            if (clientClosed) return

            if (fatalStatus != null) {
                val code = fatalStatus!!
                if ((code >= 500 || code == 429) && !headersSent && attempt < 2) {
                    Thread.sleep(250L * (attempt + 1))
                    continue
                }
                entry.lastError = "HTTP $code от аудиосервера"
                if (!headersSent) {
                    writeSimpleResponse(out, if (code == 403) 403 else 502, "Upstream HTTP $code")
                }
                return
            }

            val done = expectedBytes != null && bytesSent >= expectedBytes!!
            if (done) {
                entry.lastError = null
                return
            }

            val canResume = totalSize != null && (rangeStart + bytesSent) < totalSize!! &&
                (shouldRetryAfterDrop || headersSent)
            if (canResume && attempt < MAX_RECONNECTS_PER_REQUEST) {
                Thread.sleep(150L)
                continue
            }
            return
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.applyUpstreamHeaders(
        upstreamHeaders: Map<String, String>,
        range: String?
    ) {
        upstreamHeaders.forEach { (k, v) ->
            if (!k.equals("Host", ignoreCase = true) &&
                !k.equals("Range", ignoreCase = true) &&
                !k.equals("Connection", ignoreCase = true) &&
                !k.equals("Content-Length", ignoreCase = true)
            ) {
                header(k, v)
            }
        }
        if (!range.isNullOrBlank()) {
            header(HttpHeaders.Range, range)
        }
    }

    private fun parseByteRange(range: String?): Pair<Long, Long?>? {
        if (range.isNullOrBlank()) return null
        val match = Regex("bytes=(\\d+)-(\\d*)").find(range) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].takeIf { it.isNotEmpty() }?.toLongOrNull()
        return start to end
    }

    private fun parseContentRange(header: String?): Triple<Long, Long, Long>? {
        if (header.isNullOrBlank()) return null
        val match = Regex("bytes\\s+(\\d+)-(\\d+)/(\\d+)").find(header) ?: return null
        val s = match.groupValues[1].toLongOrNull() ?: return null
        val e = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        return Triple(s, e, total)
    }

    private fun writeClientBytes(
        out: OutputStream,
        bytes: ByteArray,
        len: Int = bytes.size,
        flush: Boolean = false
    ): Boolean {
        return runCatching {
            out.write(bytes, 0, len)
            if (flush) out.flush()
            true
        }.getOrDefault(false)
    }

    private fun writeSimpleResponse(out: OutputStream, status: Int, reason: String) {
        runCatching {
            val payload = "HTTP/1.1 $status $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(payload.toByteArray(Charsets.ISO_8859_1))
            out.flush()
        }
    }
}
