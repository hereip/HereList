package com.hereip.herelist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.platform.DesktopEnvironmentInfo
import com.hereip.herelist.platform.inspectDesktopEnvironment
import com.hereip.herelist.platform.isAndroidPlatform
import com.hereip.herelist.platform.isBatteryOptimizationIgnored
import com.hereip.herelist.platform.isNotificationPermissionGranted
import com.hereip.herelist.platform.refreshDesktopMatugenPalette
import com.hereip.herelist.platform.rememberPlatformResumeTick
import com.hereip.herelist.platform.requestIgnoreBatteryOptimizations
import com.hereip.herelist.platform.requestNotificationPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.settings.AudioQuality
import com.hereip.herelist.settings.ColorSourceMode
import com.hereip.herelist.settings.ThemeMode
import com.hereip.herelist.theme.Md3ExpressiveBackdrop

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    settings: AppSettings,
    session: YouTubeAccountSession,
    wallpaperPaletteAvailable: Boolean,
    animationsActive: Boolean,
    onUpdateSettings: (AppSettings) -> Unit,
    onSignInClick: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableIntStateOf(0) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    val resumeTick = rememberPlatformResumeTick()
    val notificationsGranted = remember(resumeTick, refreshNonce) { isNotificationPermissionGranted() }
    val batteryUnrestricted = remember(resumeTick, refreshNonce) { isBatteryOptimizationIgnored() }
    var desktopEnv by remember { mutableStateOf(DesktopEnvironmentInfo()) }

    LaunchedEffect(refreshNonce) {
        if (!isAndroidPlatform) {
            desktopEnv = withContext(Dispatchers.IO) { inspectDesktopEnvironment() }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
            Md3ExpressiveBackdrop(
                enabled = settings.appearance.backgroundShapesEnabled,
                opacity = settings.appearance.backgroundShapesOpacity,
                animationsEnabled = animationsActive
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Настройка HereList",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    TextButton(onClick = onComplete) {
                        Text("Пропустить", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Шаг ${step + 1} из 3",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearProgressIndicator(
                        progress = { (step + 1) / 3f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (step) {
                        0 -> {
                            Text(
                                text = "Добро пожаловать в HereList",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Настройте внешний вид Material Design 3 и структуру главного экрана.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Тема и палитра", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }

                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        ThemeMode.entries.forEachIndexed { idx, mode ->
                                            SegmentedButton(
                                                selected = settings.appearance.themeMode == mode,
                                                onClick = {
                                                    onUpdateSettings(
                                                        settings.copy(appearance = settings.appearance.copy(themeMode = mode))
                                                    )
                                                },
                                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                                icon = {},
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) {
                                                Text(mode.label, fontSize = 13.sp, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ColorSourceMode.entries.forEach { source ->
                                            val enabled = source != ColorSourceMode.WALLPAPER || wallpaperPaletteAvailable
                                            FilterChip(
                                                selected = settings.appearance.colorSourceMode == source,
                                                onClick = {
                                                    if (enabled) {
                                                        onUpdateSettings(
                                                            settings.copy(appearance = settings.appearance.copy(colorSourceMode = source))
                                                        )
                                                    }
                                                },
                                                enabled = enabled,
                                                label = {
                                                    val label = if (!isAndroidPlatform && source == ColorSourceMode.WALLPAPER && desktopEnv.matugenAvailable) {
                                                        "Обои (Matugen)"
                                                    } else {
                                                        source.label
                                                    }
                                                    Text(label)
                                                }
                                            )
                                        }
                                    }

                                    OnboardingSwitchRow(
                                        title = "Плавные анимации и фон MD3",
                                        subtitle = "Объёмные фигуры и морфинг элементов интерфейса",
                                        checked = settings.appearance.animationsEnabled,
                                        onCheckedChange = { checked ->
                                            onUpdateSettings(
                                                settings.copy(appearance = settings.appearance.copy(animationsEnabled = checked))
                                            )
                                        }
                                    )

                                    OnboardingSwitchRow(
                                        title = "Ваши плейлисты первыми",
                                        subtitle = "Показывать созданные плейлисты в самом верху главной",
                                        checked = settings.home.showUserPlaylists,
                                        onCheckedChange = { checked ->
                                            onUpdateSettings(
                                                settings.copy(home = settings.home.copy(showUserPlaylists = checked))
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        1 -> {
                            if (isAndroidPlatform) {
                                Text(
                                    text = "Разрешения и фоновая работа",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Эти разрешения нужны для плеера в уведомлениях и стабильного звука при выключенном экране.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                PermissionSetupCard(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "Уведомления и мини-плеер",
                                    description = "Позволяет показывать обложку трека и кнопки переключения в шторке и на экране блокировки.",
                                    granted = notificationsGranted,
                                    grantedLabel = "Разрешено",
                                    pendingLabel = "Требуется",
                                    actionLabel = "Разрешить уведомления",
                                    onAction = {
                                        requestNotificationPermission()
                                        refreshNonce += 1
                                    }
                                )

                                PermissionSetupCard(
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    title = "Отключить энергосбережение",
                                    description = "Добавляет HereList в исключения оптимизации батареи Android, чтобы музыка не обрывалась в фоне при блокировке экрана.",
                                    granted = batteryUnrestricted,
                                    grantedLabel = "Оптимизация отключена",
                                    pendingLabel = "Ограничено системой",
                                    actionLabel = "Отключить энергосбережение",
                                    onAction = {
                                        requestIgnoreBatteryOptimizations()
                                        refreshNonce += 1
                                    }
                                )
                            } else {
                                Text(
                                    text = "Среда ПК: Matugen и аудиодвижок",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Проверьте интеграцию с палитрой Matugen и наличие аудиодвижка ffplay на вашем компьютере.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                PermissionSetupCard(
                                    icon = Icons.Rounded.Palette,
                                    title = "Палитра обоев Matugen",
                                    description = if (desktopEnv.matugenAvailable) {
                                        "Обнаружен ${desktopEnv.matugenVersion ?: "matugen"}. HereList может строить точную Material You палитру прямо из обоев рабочего стола."
                                    } else {
                                        "Matugen не найден в системе. Используется встроенный извлекатель оттенков обоев; вы можете установить matugen позже."
                                    },
                                    granted = desktopEnv.matugenAvailable,
                                    grantedLabel = desktopEnv.matugenVersion ?: "Matugen активен",
                                    pendingLabel = "Встроенный режим",
                                    actionLabel = "Пересчитать палитру с обоев",
                                    showActionWhenGranted = true,
                                    onAction = {
                                        refreshDesktopMatugenPalette()
                                        onUpdateSettings(
                                            settings.copy(
                                                appearance = settings.appearance.copy(
                                                    colorSourceMode = ColorSourceMode.WALLPAPER
                                                )
                                            )
                                        )
                                        refreshNonce += 1
                                    }
                                )

                                PermissionSetupCard(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = "Аудиодвижок ffplay (FFmpeg)",
                                    description = if (desktopEnv.ffplayAvailable) {
                                        "ffplay найден и готов к декодированию аудиопотоков YouTube Music с управлением скоростью и громкостью."
                                    } else {
                                        "Установите FFmpeg (например, winget install Gyan.FFmpeg), чтобы воспроизводить музыку на Windows."
                                    },
                                    granted = desktopEnv.ffplayAvailable,
                                    grantedLabel = "Готов к работе",
                                    pendingLabel = "Не найден",
                                    actionLabel = "Проверить ffplay снова",
                                    onAction = { refreshNonce += 1 }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { refreshNonce += 1 }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Обновить статус")
                                }
                            }
                        }

                        else -> {
                            Text(
                                text = "Звук и аккаунт YouTube Music",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Выберите качество аудиопотока и при желании войдите в аккаунт.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Качество потока и воспроизведение", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }

                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        AudioQuality.entries.forEachIndexed { idx, q ->
                                            SegmentedButton(
                                                selected = settings.player.audioQuality == q,
                                                onClick = {
                                                    onUpdateSettings(
                                                        settings.copy(player = settings.player.copy(audioQuality = q))
                                                    )
                                                },
                                                shape = SegmentedButtonDefaults.itemShape(idx, AudioQuality.entries.size),
                                                icon = {},
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) {
                                                Text(q.label, fontSize = 13.sp, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }

                                    OnboardingSwitchRow(
                                        title = "Нормализация громкости",
                                        subtitle = "Выравнивает громкость между разными треками",
                                        checked = settings.player.normalizeVolume,
                                        onCheckedChange = { checked ->
                                            onUpdateSettings(
                                                settings.copy(player = settings.player.copy(normalizeVolume = checked))
                                            )
                                        }
                                    )

                                    OnboardingSwitchRow(
                                        title = "Автопродолжение очереди",
                                        subtitle = "Автоматически включать следующий трек",
                                        checked = settings.player.autoplayQueue,
                                        onCheckedChange = { checked ->
                                            onUpdateSettings(
                                                settings.copy(player = settings.player.copy(autoplayQueue = checked))
                                            )
                                        }
                                    )
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("YouTube Music", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (session.isSignedIn) {
                                        Text(
                                            text = "Вы вошли как ${session.accountName} • личные плейлисты и лайки доступны.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Text(
                                            text = "Можно войти сейчас, чтобы подтянуть ваши плейлисты, или сделать это позже в Настройках.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FilledTonalButton(onClick = onSignInClick) {
                                            Text("Войти в YouTube Music")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        FilledTonalButton(onClick = { step -= 1 }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Назад")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (step < 2) {
                        Button(onClick = { step += 1 }) {
                            Text("Далее")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(onClick = onComplete) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Начать слушать")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSetupCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    grantedLabel: String,
    pendingLabel: String,
    actionLabel: String,
    showActionWhenGranted: Boolean = false,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (granted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (granted) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (granted) grantedLabel else pendingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (granted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!granted || showActionWhenGranted) {
                FilledTonalButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun OnboardingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
