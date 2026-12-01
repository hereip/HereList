package com.hereip.herelist.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual fun clearPlatformYouTubeCookies() {
    runCatching {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun YouTubeSignInDialog(
    onCookiesCaptured: (cookieHeader: String, sapisid: String) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = WebView, 1 = Manual cookies
    var isLoading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf("https://accounts.google.com/ServiceLogin?service=youtube&continue=https://music.youtube.com/") }
    var rawCookiesInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var completed by remember { mutableStateOf(false) }

    fun tryCaptureFromCookieManager(showErrorIfMissing: Boolean) {
        if (completed) return
        val cm = CookieManager.getInstance()
        val ytCookies = cm.getCookie("https://music.youtube.com").orEmpty()
        val rootCookies = cm.getCookie("https://youtube.com").orEmpty()
        val merged = listOf(ytCookies, rootCookies).filter { it.isNotBlank() }.joinToString("; ")
        val parsed = CookieParser.parseInput(merged)
        if (parsed != null) {
            completed = true
            cm.flush()
            onCookiesCaptured(parsed.cookieHeader, parsed.sapisid)
        } else if (showErrorIfMissing) {
            errorMessage = "Сессия ещё не завершена. Войдите в Google-аккаунт и дождитесь загрузки YouTube Music."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Вход в YouTube Music",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Авторизация через официальный вход Google",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    SegmentedButton(
                        selected = mode == 0,
                        onClick = { mode = 0; errorMessage = null },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Rounded.Language, contentDescription = null) }
                    ) { Text("Браузер Google") }
                    SegmentedButton(
                        selected = mode == 1,
                        onClick = { mode = 1; errorMessage = null },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Rounded.Cookie, contentDescription = null) }
                    ) { Text("Cookie / cURL") }
                }

                Spacer(Modifier.height(10.dp))

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (mode == 0) {
                    if (isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { context ->
                                WebView(context).apply {
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            isLoading = newProgress < 100
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (url != null) {
                                                currentUrl = url
                                                if (url.contains("music.youtube.com")) {
                                                    tryCaptureFromCookieManager(showErrorIfMissing = false)
                                                }
                                            }
                                        }
                                    }
                                    loadUrl(currentUrl)
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) { Text("Отмена") }
                        Button(
                            onClick = { tryCaptureFromCookieManager(showErrorIfMissing = true) },
                            modifier = Modifier.weight(1.4f)
                        ) { Text("Завершить вход") }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Вставьте строку Cookie, cURL-запрос из DevTools или Netscape cookies.txt с music.youtube.com.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = rawCookiesInput,
                            onValueChange = { rawCookiesInput = it; errorMessage = null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            label = { Text("Cookie или cURL") },
                            placeholder = { Text("SAPISID=...; __Secure-3PAPISID=...; SID=...") },
                            shape = RoundedCornerShape(18.dp)
                        )
                        Button(
                            onClick = {
                                val parsed = CookieParser.parseInput(rawCookiesInput)
                                if (parsed != null) {
                                    onCookiesCaptured(parsed.cookieHeader, parsed.sapisid)
                                } else {
                                    errorMessage = "Не найдены обязательные ключи сессии (SAPISID / __Secure-3PAPISID)."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Подключить аккаунт")
                        }
                    }
                }
            }
        }
    }
}
