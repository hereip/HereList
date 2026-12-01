package com.hereip.herelist.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

internal sealed interface WebViewSignInEvent {
    data class Status(val message: String, val isOnYouTubeMusic: Boolean = false) : WebViewSignInEvent
    data class Success(val cookieHeader: String, val sapisid: String) : WebViewSignInEvent
    data class Closed(val message: String) : WebViewSignInEvent
    data class Unavailable(val message: String) : WebViewSignInEvent
}

internal enum class BrowserHostKind {
    CHROMIUM,
    FIREFOX
}

internal data class BrowserHost(
    val executable: String,
    val kind: BrowserHostKind
)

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
        val host = findWebViewHost()
        if (host == null) {
            onEvent(
                WebViewSignInEvent.Unavailable(
                    "На вашем устройстве не найден браузер для встроенного окна входа. Воспользуйтесь вкладкой «Cookie / cURL»."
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
        val args = when (host.kind) {
            BrowserHostKind.CHROMIUM -> listOf(
                host.executable,
                "--app=$startUrl",
                "--user-data-dir=${tempProfile.absolutePath}",
                "--remote-debugging-port=$port",
                "--remote-allow-origins=*",
                "--window-size=480,740",
                "--no-first-run",
                "--no-default-browser-check",
                "--disable-default-apps"
            )
            BrowserHostKind.FIREFOX -> {
                prepareFirefoxProfile(tempProfile)
                listOf(
                    host.executable,
                    "--no-remote",
                    "--profile", tempProfile.absolutePath,
                    "--remote-debugging-port=$port",
                    startUrl
                )
            }
        }

        onEvent(WebViewSignInEvent.Status("Открытие окна входа Google…"))

        val proc = runCatching {
            ProcessBuilder(args).start()
        }.getOrElse { err ->
            cleanupTempDir()
            onEvent(WebViewSignInEvent.Unavailable("Не удалось запустить окно входа: ${err.message}"))
            return@withContext
        }
        process = proc

        val http = HttpClient.newBuilder()
            .proxy(ProxySelector.of(null))
            .connectTimeout(Duration.ofSeconds(3))
            .build()

        var bidiSession: FirefoxBidiClient? = null
        try {
            var lastStatusText = ""
            while (isActive && proc.isAlive) {
                if (host.kind == BrowserHostKind.CHROMIUM) {
                    val targets = fetchCdpTargets(http, port)
                    val activeUrls = targets.mapNotNull { it.first }
                    val musicTarget = targets.firstOrNull { (url, _) -> isYouTubeHostUrl(url) }
                    val onMusicPage = musicTarget != null

                    val statusText = when {
                        onMusicPage -> "Переход на YouTube Music, захват сессии…"
                        activeUrls.any { it.contains("accounts.google.", ignoreCase = true) } ->
                            "Ожидание авторизации в окне Google…"
                        else -> "Ожидание завершения входа в окне браузера…"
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
                } else {
                    if (bidiSession == null) {
                        bidiSession = FirefoxBidiClient.tryConnect(http, port)
                    }
                    val urls = bidiSession?.getBrowsingContextUrls().orEmpty()
                    val onMusicPage = urls.any { isYouTubeHostUrl(it) }
                    val statusText = when {
                        onMusicPage -> "Переход на YouTube Music, захват сессии…"
                        urls.any { it.contains("accounts.google.", ignoreCase = true) } ->
                            "Ожидание авторизации в Firefox…"
                        else -> "Войдите в Google в окне Firefox…"
                    }
                    if (statusText != lastStatusText) {
                        lastStatusText = statusText
                        onEvent(WebViewSignInEvent.Status(statusText, isOnYouTubeMusic = onMusicPage))
                    }

                    if (onMusicPage || forceCheckRequested) {
                        val rawBiDiCookies = bidiSession?.getCookiesJson()
                        val capturedFromBiDi = rawBiDiCookies?.let {
                            parseCdpCookiesResponse(
                                jsonText = it,
                                requireLoginSidCookie = !onMusicPage
                            )
                        }
                        val captured = capturedFromBiDi ?: readFirefoxSqliteCookies(
                            profileDir = tempProfile,
                            requireLoginSidCookie = !onMusicPage
                        )
                        if (captured != null) {
                            onEvent(WebViewSignInEvent.Success(captured.cookieHeader, captured.sapisid))
                            return@withContext
                        }
                        forceCheckRequested = false
                    }
                }

                delay(700L)
            }

            if (isActive && host.kind == BrowserHostKind.FIREFOX) {
                val capturedOnExit = readFirefoxSqliteCookies(
                    profileDir = tempProfile,
                    requireLoginSidCookie = true
                )
                if (capturedOnExit != null) {
                    onEvent(WebViewSignInEvent.Success(capturedOnExit.cookieHeader, capturedOnExit.sapisid))
                    return@withContext
                }
            }

            if (isActive) {
                onEvent(WebViewSignInEvent.Closed("Окно входа закрыто до завершения авторизации."))
            }
        } finally {
            bidiSession?.close()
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

        internal fun findWebViewHostExecutable(): String? = findWebViewHost()?.executable

        internal fun findWebViewHost(): BrowserHost? {
            val isWindows = System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
            if (!isWindows) {
                val linuxChromiumPaths = listOf(
                    "/usr/bin/chromium",
                    "/usr/bin/chromium-browser",
                    "/usr/bin/google-chrome",
                    "/usr/bin/brave-browser",
                    "/usr/bin/microsoft-edge",
                    "/snap/bin/chromium",
                    "/var/lib/flatpak/exports/bin/org.chromium.Chromium",
                    "/var/lib/flatpak/exports/bin/com.google.Chrome",
                    "/var/lib/flatpak/exports/bin/com.brave.Browser",
                    "/run/current-system/sw/bin/chromium",
                    "/run/current-system/sw/bin/google-chrome",
                    "/run/current-system/sw/bin/brave"
                )
                linuxChromiumPaths.firstOrNull { File(it).isFile }?.let {
                    return BrowserHost(it, BrowserHostKind.CHROMIUM)
                }
                val pathDirs = System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
                val chromiumNames = listOf("chromium", "chromium-browser", "google-chrome", "brave-browser", "microsoft-edge")
                for (dir in pathDirs) {
                    for (name in chromiumNames) {
                        val candidate = File(dir, name)
                        if (candidate.isFile && candidate.canExecute()) {
                            return BrowserHost(candidate.absolutePath, BrowserHostKind.CHROMIUM)
                        }
                    }
                }
                val linuxFirefoxPaths = listOf(
                    "/usr/bin/firefox",
                    "/usr/bin/firefox-esr",
                    "/usr/bin/librewolf",
                    "/snap/bin/firefox",
                    "/var/lib/flatpak/exports/bin/org.mozilla.firefox",
                    "/run/current-system/sw/bin/firefox",
                    "/run/current-system/sw/bin/librewolf"
                )
                linuxFirefoxPaths.firstOrNull { File(it).isFile }?.let {
                    return BrowserHost(it, BrowserHostKind.FIREFOX)
                }
                val firefoxNames = listOf("firefox", "firefox-esr", "librewolf")
                for (dir in pathDirs) {
                    for (name in firefoxNames) {
                        val candidate = File(dir, name)
                        if (candidate.isFile && candidate.canExecute()) {
                            return BrowserHost(candidate.absolutePath, BrowserHostKind.FIREFOX)
                        }
                    }
                }
                return null
            }
            val programFiles = System.getenv("ProgramFiles").orEmpty()
            val programFilesX86 = System.getenv("ProgramFiles(x86)").orEmpty()
            val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
            val chromiumCandidates = listOfNotNull(
                programFilesX86.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                localAppData.takeIf { it.isNotBlank() }?.let { "$it\\Microsoft\\Edge\\Application\\msedge.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                programFilesX86.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                localAppData.takeIf { it.isNotBlank() }?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\BraveSoftware\\Brave-Browser\\Application\\brave.exe" }
            )
            chromiumCandidates.firstOrNull { File(it).isFile }?.let {
                return BrowserHost(it, BrowserHostKind.CHROMIUM)
            }
            val firefoxCandidates = listOfNotNull(
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\Mozilla Firefox\\firefox.exe" },
                programFilesX86.takeIf { it.isNotBlank() }?.let { "$it\\Mozilla Firefox\\firefox.exe" },
                localAppData.takeIf { it.isNotBlank() }?.let { "$it\\Mozilla Firefox\\firefox.exe" },
                programFiles.takeIf { it.isNotBlank() }?.let { "$it\\LibreWolf\\librewolf.exe" }
            )
            return firefoxCandidates.firstOrNull { File(it).isFile }?.let {
                BrowserHost(it, BrowserHostKind.FIREFOX)
            }
        }

        private fun prepareFirefoxProfile(profileDir: File) {
            runCatching {
                File(profileDir, "user.js").writeText(
                    """
                    user_pref("browser.shell.checkDefaultBrowser", false);
                    user_pref("browser.startup.homepage_override.mstone", "ignore");
                    user_pref("datareporting.policy.dataSubmissionEnabled", false);
                    user_pref("toolkit.telemetry.reportingpolicy.firstRun", false);
                    user_pref("remote.active-protocols", 1);
                    """.trimIndent(),
                    Charsets.UTF_8
                )
            }
        }

        internal fun readFirefoxSqliteCookies(
            profileDir: File,
            requireLoginSidCookie: Boolean = true
        ): ParsedCookies? {
            val dbFile = File(profileDir, "cookies.sqlite")
            if (!dbFile.isFile) return null
            val snapshotDir = File(System.getProperty("java.io.tmpdir"), "herelist_ffsnap_${UUID.randomUUID().toString().replace("-", "")}")
            snapshotDir.mkdirs()
            return try {
                val snapDb = File(snapshotDir, "cookies.sqlite")
                dbFile.copyTo(snapDb, overwrite = true)
                File(profileDir, "cookies.sqlite-wal").takeIf { it.isFile }?.copyTo(File(snapshotDir, "cookies.sqlite-wal"), overwrite = true)
                File(profileDir, "cookies.sqlite-shm").takeIf { it.isFile }?.copyTo(File(snapshotDir, "cookies.sqlite-shm"), overwrite = true)

                val jsonOutput = querySqliteViaCliOrPython(snapDb) ?: return null
                parseCdpCookiesResponse(jsonOutput, requireLoginSidCookie = requireLoginSidCookie)
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { snapshotDir.deleteRecursively() }
            }
        }

        private fun querySqliteViaCliOrPython(dbFile: File): String? {
            val sqliteCli = runCatching {
                val p = ProcessBuilder(
                    "sqlite3", "-json", dbFile.absolutePath,
                    "SELECT name, value, host AS domain, expiry AS expires FROM moz_cookies WHERE host LIKE '%youtube.com%' OR host LIKE '%google.com%';"
                ).redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText()
                if (p.waitFor(3, TimeUnit.SECONDS) && p.exitValue() == 0 && out.trim().startsWith("[")) {
                    """{"cookies":$out}"""
                } else {
                    null
                }
            }.getOrNull()
            if (sqliteCli != null) return sqliteCli

            return runCatching {
                val pyCode = """
                    import json, sqlite3, sys
                    conn = sqlite3.connect(sys.argv[1])
                    rows = conn.execute("SELECT name, value, host, expiry FROM moz_cookies WHERE host LIKE '%youtube.com%' OR host LIKE '%google.com%'").fetchall()
                    print(json.dumps({"cookies": [{"name": r[0], "value": r[1], "domain": r[2], "expires": r[3]} for r in rows]}))
                """.trimIndent()
                val p = ProcessBuilder("python3", "-c", pyCode, dbFile.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                val out = p.inputStream.bufferedReader().readText().trim()
                if (p.waitFor(3, TimeUnit.SECONDS) && p.exitValue() == 0 && out.startsWith("{")) out else null
            }.getOrNull()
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
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val rawVal = obj["value"]
                    val value = when (rawVal) {
                        is JsonObject -> rawVal["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        else -> rawVal?.jsonPrimitive?.contentOrNull.orEmpty()
                    }
                    val domain = obj["domain"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                    if (name.isBlank() || value.isBlank()) continue

                    val priority = when {
                        domain == "music.youtube.com" || domain == ".music.youtube.com" -> 3
                        domain == ".youtube.com" || domain == "youtube.com" || domain.endsWith(".youtube.com") -> 2
                        domain == ".google.com" || domain.endsWith(".google.com") -> 1
                        else -> 0
                    }
                    if (priority == 0) continue

                    // Skip expired cookies if an explicit expires/expiry > 0 is in the past
                    val sessionOnly = obj["session"]?.jsonPrimitive?.booleanOrNull == true
                    val expires = (obj["expires"] ?: obj["expiry"])?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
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

private class FirefoxBidiClient private constructor(
    private val ws: WebSocket,
    private val pending: ConcurrentHashMap<Int, CompletableFuture<String?>>,
    private val nextId: AtomicInteger
) {
    fun getBrowsingContextUrls(): List<String> {
        val raw = sendCommand("browsingContext.getTree", "{}") ?: return emptyList()
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val urls = mutableListOf<String>()
            fun collect(elem: kotlinx.serialization.json.JsonElement) {
                when (elem) {
                    is JsonObject -> {
                        elem["url"]?.jsonPrimitive?.contentOrNull?.let { urls += it }
                        elem.values.forEach(::collect)
                    }
                    is kotlinx.serialization.json.JsonArray -> elem.forEach(::collect)
                    else -> Unit
                }
            }
            root["result"]?.let(::collect)
            urls
        }.getOrDefault(emptyList())
    }

    fun getCookiesJson(): String? = sendCommand("storage.getCookies", "{}")

    private fun sendCommand(method: String, paramsJson: String): String? {
        val id = nextId.getAndIncrement()
        val future = CompletableFuture<String?>()
        pending[id] = future
        return try {
            ws.sendText("""{"id":$id,"method":"$method","params":$paramsJson}""", true)
            future.get(3, TimeUnit.SECONDS)
        } catch (_: Throwable) {
            null
        } finally {
            pending.remove(id)
        }
    }

    fun close() {
        pending.values.forEach { it.complete(null) }
        pending.clear()
        runCatching { ws.abort() }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun tryConnect(http: HttpClient, port: Int): FirefoxBidiClient? {
            return runCatching {
                val pending = ConcurrentHashMap<Int, CompletableFuture<String?>>()
                val nextId = AtomicInteger(1)
                val sb = StringBuilder()
                val listener = object : WebSocket.Listener {
                    override fun onOpen(webSocket: WebSocket) {
                        webSocket.request(1)
                    }

                    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                        sb.append(data)
                        if (last) {
                            val msg = sb.toString()
                            sb.setLength(0)
                            val id = runCatching {
                                json.parseToJsonElement(msg).jsonObject["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                            }.getOrNull()
                            if (id != null) {
                                pending.remove(id)?.complete(msg)
                            }
                        }
                        webSocket.request(1)
                        return null
                    }

                    override fun onError(webSocket: WebSocket, error: Throwable) {
                        pending.values.forEach { it.complete(null) }
                        pending.clear()
                    }
                }
                val ws = http.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .buildAsync(URI("ws://127.0.0.1:$port/session"), listener)
                    .get(2, TimeUnit.SECONDS)
                val client = FirefoxBidiClient(ws, pending, nextId)
                val sessionReply = client.sendCommand("session.new", """{"capabilities":{}}""")
                if (sessionReply.isNullOrBlank()) {
                    client.close()
                    null
                } else {
                    client
                }
            }.getOrNull()
        }
    }
}
