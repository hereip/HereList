package com.hereip.herelist.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit

internal sealed interface WebViewSignInEvent {
    data class Status(val message: String, val isOnYouTubeMusic: Boolean = false) : WebViewSignInEvent
    data class Success(val cookieHeader: String, val sapisid: String) : WebViewSignInEvent
    data class Closed(val message: String) : WebViewSignInEvent
    data class Unavailable(val message: String) : WebViewSignInEvent
}

internal class DesktopWebViewSignInSession {
    @Volatile
    private var process: Process? = null
    @Volatile
    private var profileDir: File? = null
    @Volatile
    private var debugPort: Int = -1
    @Volatile
    private var forceCheckRequested: Boolean = false

    fun requestImmediateCheck() {
        forceCheckRequested = true
    }

    suspend fun run(onEvent: (WebViewSignInEvent) -> Unit) = withContext(Dispatchers.IO) {
        val executable = findWebViewHostExecutable()
        if (executable == null) {
            onEvent(
                WebViewSignInEvent.Unavailable(
                    "Не найден Microsoft Edge или Chrome для встроенного окна входа. Воспользуйтесь вкладкой «Cookie / cURL»."
                )
            )
            return@withContext
        }

        val port = runCatching { ServerSocket(0).use { it.localPort } }.getOrNull() ?: 19225
        val tempProfile = File(System.getProperty("java.io.tmpdir"), "herelist_webview_${UUID.randomUUID().toString().replace("-", "")}")
        tempProfile.mkdirs()
        profileDir = tempProfile
        debugPort = port

        val startUrl = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://music.youtube.com/"
        val args = listOf(
            executable,
            "--app=$startUrl",
            "--user-data-dir=${tempProfile.absolutePath}",
            "--remote-debugging-port=$port",
            "--remote-allow-origins=*",
            "--window-size=480,740",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-default-apps"
        )

        onEvent(WebViewSignInEvent.Status("Открытие окна входа Google…"))

        val proc = runCatching {
            ProcessBuilder(args).start()
        }.getOrElse { err ->
            cleanupTempDir()
            onEvent(WebViewSignInEvent.Unavailable("Не удалось запустить окно WebView: ${err.message}"))
            return@withContext
        }
        process = proc

        val http = HttpClient.newBuilder()
            .proxy(ProxySelector.of(null))
            .connectTimeout(Duration.ofSeconds(3))
            .build()

        try {
            var lastStatusText = ""
            while (isActive && proc.isAlive) {
                val targets = fetchCdpTargets(http, port)
                val activeUrls = targets.mapNotNull { it.first }
                val musicTarget = targets.firstOrNull { (url, _) -> isYouTubeHostUrl(url) }
                val onMusicPage = musicTarget != null

                val statusText = when {
                    onMusicPage -> "Переход на YouTube Music, захват сессии…"
                    activeUrls.any { it.contains("accounts.google.", ignoreCase = true) } ->
                        "Ожидание авторизации в окне Google…"
                    else -> "Ожидание завершения входа в окне WebView…"
                }
                if (statusText != lastStatusText) {
                    lastStatusText = statusText
                    onEvent(WebViewSignInEvent.Status(statusText, isOnYouTubeMusic = onMusicPage))
                }

                val shouldPollCookies = onMusicPage || forceCheckRequested
                if (shouldPollCookies) {
                    val pageWsUrl = musicTarget?.second ?: targets.firstOrNull { !it.second.isNullOrBlank() }?.second
                    val rawCookiesJson = when {
                        !pageWsUrl.isNullOrBlank() -> queryCdpCommand(
                            http = http,
                            wsUrl = pageWsUrl,
                            method = "Network.getAllCookies"
                        )
                        else -> null
                    } ?: fetchBrowserWsUrl(http, port)?.let { browserWs ->
                        queryCdpCommand(
                            http = http,
                            wsUrl = browserWs,
                            method = "Storage.getCookies"
                        )
                    }

                    if (!rawCookiesJson.isNullOrBlank()) {
                        val captured = parseCdpCookiesResponse(
                            jsonText = rawCookiesJson,
                            requireLoginSidCookie = !onMusicPage
                        )
                        if (captured != null) {
                            onEvent(WebViewSignInEvent.Success(captured.cookieHeader, captured.sapisid))
                            return@withContext
                        }
                    }
                    forceCheckRequested = false
                }

                delay(700L)
            }

            if (isActive) {
                onEvent(WebViewSignInEvent.Closed("Окно входа закрыто до завершения авторизации."))
            }
        } finally {
            close()
        }
    }

    fun close() {
        val proc = process
        process = null
        debugPort = -1
        if (proc != null) {
            runCatching {
                if (proc.isAlive) {
                    proc.destroy()
                    if (!proc.waitFor(1200, TimeUnit.MILLISECONDS)) {
                        proc.destroyForcibly()
                    }
                }
            }
        }
        cleanupTempDir()
    }

    private fun cleanupTempDir() {
        val dir = profileDir ?: return
        profileDir = null
        runCatching { dir.deleteRecursively() }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        internal fun findWebViewHostExecutable(): String? {
            val isWindows = System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
            if (!isWindows) {
                val linuxPaths = listOf(
                    "/usr/bin/chromium",
                    "/usr/bin/chromium-browser",
                    "/usr/bin/google-chrome",
                    "/usr/bin/brave-browser",
                    "/usr/bin/microsoft-edge",
                    "/snap/bin/chromium",
                    "/run/current-system/sw/bin/chromium",
                    "/run/current-system/sw/bin/google-chrome",
                    "/run/current-system/sw/bin/brave"
                )
                linuxPaths.firstOrNull { File(it).isFile }?.let { return it }
                val pathDirs = System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
                val names = listOf("chromium", "chromium-browser", "google-chrome", "brave-browser", "microsoft-edge")
                for (dir in pathDirs) {
                    for (name in names) {
                        val candidate = File(dir, name)
                        if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
                    }
                }
                return null
            }
            val programFiles = System.getenv("ProgramFiles").orEmpty()
            val programFilesX86 = System.getenv("ProgramFiles(x86)").orEmpty()
            val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
            val candidates = listOfNotNull(
                programFilesX86.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                localAppData.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                programFilesX86.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                localAppData.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\BraveSoftware\\Brave-Browser\\Application\\brave.exe" }
            )
            return candidates.firstOrNull { File(it).isFile }
        }

        internal fun fetchBrowserWsUrl(http: HttpClient, port: Int): String? {
            return runCatching {
                val req = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/json/version"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build()
                val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
                if (resp.statusCode() !in 200..299) return null
                json.parseToJsonElement(resp.body()).jsonObject["webSocketDebuggerUrl"]?.jsonPrimitive?.content
            }.getOrNull()
        }

        internal fun fetchCdpTargets(http: HttpClient, port: Int): List<Pair<String?, String?>> {
            return runCatching {
                val req = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/json/list"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build()
                val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
                if (resp.statusCode() !in 200..299) return emptyList()
                json.parseToJsonElement(resp.body()).jsonArray.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val type = obj["type"]?.jsonPrimitive?.content
                    if (type == null || type == "page") {
                        obj["url"]?.jsonPrimitive?.content to obj["webSocketDebuggerUrl"]?.jsonPrimitive?.content
                    } else {
                        null
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun isYouTubeHostUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
            return host == "music.youtube.com" || host == "www.youtube.com" || host == "youtube.com"
        }

        internal fun queryCdpCommand(http: HttpClient, wsUrl: String, method: String): String? {
            return runCatching {
                val resultFuture = CompletableFuture<String?>()
                val sb = StringBuilder()
                val listener = object : WebSocket.Listener {
                    override fun onOpen(webSocket: WebSocket) {
                        webSocket.request(1)
                        webSocket.sendText("""{"id":1,"method":"$method"}""", true)
                    }

                    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                        sb.append(data)
                        if (last) {
                            val full = sb.toString()
                            sb.setLength(0)
                            val isMatchingReply = runCatching {
                                val obj = json.parseToJsonElement(full).jsonObject
                                obj["id"]?.jsonPrimitive?.content == "1"
                            }.getOrDefault(false)
                            if (isMatchingReply) {
                                resultFuture.complete(full)
                                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "done")
                            } else {
                                webSocket.request(1)
                            }
                        } else {
                            webSocket.request(1)
                        }
                        return null
                    }

                    override fun onError(webSocket: WebSocket, error: Throwable) {
                        resultFuture.complete(null)
                    }
                }
                val ws = http.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .buildAsync(URI(wsUrl), listener)
                    .get(3, TimeUnit.SECONDS)
                val out = resultFuture.get(4, TimeUnit.SECONDS)
                runCatching { ws.abort() }
                out
            }.getOrNull()
        }

        internal fun parseCdpCookiesResponse(
            jsonText: String,
            requireLoginSidCookie: Boolean = true
        ): ParsedCookies? {
            return runCatching {
                val root = json.parseToJsonElement(jsonText).jsonObject
                val cookiesArray = root["result"]?.jsonObject?.get("cookies")?.jsonArray
                    ?: root["cookies"]?.jsonArray
                    ?: return null

                val byName = linkedMapOf<String, Pair<Int, String>>()
                for (entry in cookiesArray) {
                    val obj = entry.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val value = obj["value"]?.jsonPrimitive?.content ?: ""
                    val domain = obj["domain"]?.jsonPrimitive?.content?.lowercase().orEmpty()
                    if (name.isBlank() || value.isBlank()) continue

                    val priority = when {
                        domain == "music.youtube.com" || domain == ".music.youtube.com" -> 3
                        domain == ".youtube.com" || domain == "youtube.com" || domain.endsWith(".youtube.com") -> 2
                        domain == ".google.com" || domain.endsWith(".google.com") -> 1
                        else -> 0
                    }
                    if (priority == 0) continue

                    // Skip expired cookies if an explicit expires > 0 is in the past
                    val sessionOnly = obj["session"]?.jsonPrimitive?.booleanOrNull == true
                    val expires = obj["expires"]?.jsonPrimitive?.content?.toDoubleOrNull()
                    if (!sessionOnly && expires != null && expires > 0 && expires * 1000.0 < System.currentTimeMillis()) {
                        continue
                    }

                    val existing = byName[name]
                    if (existing == null || priority > existing.first) {
                        byName[name] = priority to value
                    }
                }

                // Prefer youtube-domain cookies for session building; allow google SID cookies only if youtube cookies exist
                val youtubeCookieNames = byName.filterValues { it.first >= 2 }
                if (youtubeCookieNames.isEmpty()) return null

                val hasAuthSid = byName.keys.any {
                    it == "SID" || it == "__Secure-3PSID" || it == "__Secure-1PSID" || it == "LOGIN_INFO"
                }
                if (requireLoginSidCookie && !hasAuthSid) return null

                val header = byName.entries.joinToString("; ") { (k, v) -> "$k=${v.second}" }
                CookieParser.parseInput(header)
            }.getOrNull()
        }
    }
}
