package com.hereip.herelist.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.net.URI

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual fun clearPlatformYouTubeCookies() {
    // Session cookies on Desktop are stored only in PersistedAppState
}

@Composable
actual fun YouTubeSignInDialog(
    onCookiesCaptured: (cookieHeader: String, sapisid: String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(min = 420.dp, max = 560.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Вход в YouTube Music",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Как войти на Windows:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "1. Откройте music.youtube.com в Firefox, Chrome или Edge и войдите в аккаунт Google.\n" +
                                "2. Нажмите F12 → Сеть (Network) → выберите запрос browse или next → ПКМ → «Копировать как cURL» (Windows или POSIX) / «Копировать заголовки запроса».\n" +
                                "3. Также поддерживаются JSON из Cookie-Editor, таблица cookies из F12 → Хранилище и строка Cookie.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().browse(URI("https://music.youtube.com"))
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                                Text("  music.youtube.com")
                            }
                            FilledTonalButton(
                                onClick = {
                                    val clip = runCatching {
                                        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
                                        if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                                            clipboard.getData(DataFlavor.stringFlavor) as? String
                                        } else {
                                            null
                                        }
                                    }.getOrNull()
                                    if (!clip.isNullOrBlank()) {
                                        input = clip
                                        errorMessage = null
                                    } else {
                                        errorMessage = "Буфер обмена пуст или не содержит текст."
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                                Text("  Вставить")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    shape = RoundedCornerShape(18.dp),
                    label = { Text("cURL / Заголовки / Cookie / JSON") },
                    placeholder = { Text("Вставьте скопированное из Firefox/Chrome (cURL, Headers, JSON или SAPISID=...)") }
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) { Text("Отмена") }
                    Button(
                        onClick = {
                            val parsed = CookieParser.parseInput(input)
                            if (parsed != null) {
                                onCookiesCaptured(parsed.cookieHeader, parsed.sapisid)
                            } else {
                                errorMessage = "Не удалось найти SAPISID или __Secure-3PAPISID. Проверьте вставленную строку."
                            }
                        },
                        modifier = Modifier.weight(1.4f)
                    ) { Text("Войти в аккаунт") }
                }
            }
        }
    }
}
