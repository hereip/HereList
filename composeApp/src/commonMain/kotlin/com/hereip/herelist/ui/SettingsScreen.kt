package com.hereip.herelist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.platform.DesktopEnvironmentInfo
import com.hereip.herelist.platform.inspectDesktopEnvironment
import com.hereip.herelist.platform.isAndroidPlatform
import com.hereip.herelist.platform.isBatteryOptimizationIgnored
import com.hereip.herelist.platform.isNotificationPermissionGranted
import com.hereip.herelist.platform.openExternalUrl
import com.hereip.herelist.platform.refreshDesktopMatugenPalette
import com.hereip.herelist.platform.rememberPlatformResumeTick
import com.hereip.herelist.platform.requestIgnoreBatteryOptimizations
import com.hereip.herelist.platform.requestNotificationPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.settings.AudioQuality
import com.hereip.herelist.settings.ColorSourceMode
import com.hereip.herelist.settings.EqPreset
import com.hereip.herelist.settings.LyricsAlignment
import com.hereip.herelist.settings.ThemeMode
import com.hereip.herelist.theme.AccentSeedColors
import kotlin.math.roundToInt

enum class SettingsFocusSection {
    ALL,
    LYRICS,
    DEVELOPER
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    session: YouTubeAccountSession,
    isRefreshingAccount: Boolean,
    focusSection: SettingsFocusSection,
    wallpaperPaletteAvailable: Boolean,
    konataActive: Boolean,
    boykisserActive: Boolean,
    onDeveloperTap: () -> Unit,
    onMePhoneTap: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onSignInClick: () -> Unit,
    onRefreshAccount: () -> Unit,
    onSignOutClick: () -> Unit,
    onClearImageCache: () -> Unit,
    onResetSettings: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(focusSection) {
        mutableIntStateOf(
            when (focusSection) {
                SettingsFocusSection.ALL -> 0
                SettingsFocusSection.LYRICS -> 1
                SettingsFocusSection.DEVELOPER -> 2
            }
        )
    }

    LaunchedEffect(focusSection) {
        selectedTab = when (focusSection) {
            SettingsFocusSection.ALL -> 0
            SettingsFocusSection.LYRICS -> 1
            SettingsFocusSection.DEVELOPER -> 2
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Настройки HereList",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "MD-3, аккаунт YouTube, плеер, текст и разработчик",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    icon = {},
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "Основные",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    icon = {},
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "Текст",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        onDeveloperTap()
                    },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    icon = {},
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text(
                        "Разработчик",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // 1. Account section
                        SettingsSectionCard(
                            title = "Аккаунт YouTube Music",
                            icon = Icons.Rounded.AccountCircle
                        ) {
                            AccountStatusCard(
                                session = session,
                                isRefreshing = isRefreshingAccount,
                                onSignInClick = onSignInClick,
                                onRefreshClick = onRefreshAccount,
                                onSignOutClick = onSignOutClick,
                                containerColor = if (isAndroidPlatform) {
                                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            Text(
                                text = "Серверная доступность потоков и статус подписки определяются вашим аккаунтом на серверах Google. Все визуальные и плеерные возможности работают локально.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // 2. Appearance & MD3 section
                        SettingsSectionCard(
                            title = "Внешний вид и Material Design 3",
                            icon = Icons.Rounded.Palette
                        ) {
                            Text(
                                text = "Тема приложения",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ThemeMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = settings.appearance.themeMode == mode,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(
                                                    appearance = settings.appearance.copy(themeMode = mode)
                                                )
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                                    ) { Text(mode.label) }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Источник палитры MD-3",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ColorSourceMode.entries.forEach { source ->
                                    FilterChip(
                                        selected = settings.appearance.colorSourceMode == source,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(
                                                    appearance = settings.appearance.copy(colorSourceMode = source)
                                                )
                                            )
                                        },
                                        label = { Text(source.label) }
                                    )
                                }
                            }
                            Text(
                                text = buildString {
                                    append(settings.appearance.colorSourceMode.description)
                                    if (settings.appearance.colorSourceMode == ColorSourceMode.WALLPAPER && !wallpaperPaletteAvailable) {
                                        append(" (обои не определены, используется резервная палитра)")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (settings.appearance.colorSourceMode == ColorSourceMode.CUSTOM) {
                                Text(
                                    text = "Акцентный цвет",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AccentSeedColors.forEach { (name, argb) ->
                                        val selected = settings.appearance.customAccentArgb == argb
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb))
                                                    .then(
                                                        if (selected) {
                                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .clickable {
                                                        onUpdateSettings(
                                                            settings.copy(
                                                                appearance = settings.appearance.copy(customAccentArgb = argb)
                                                            )
                                                        )
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = name,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsSwitchRow(
                                title = "Полупразрачные фигуры MD-3 на фоне",
                                subtitle = "Выразительные декоративные формы Material You позади интерфейса",
                                checked = settings.appearance.backgroundShapesEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings(
                                        settings.copy(
                                            appearance = settings.appearance.copy(backgroundShapesEnabled = enabled)
                                        )
                                    )
                                }
                            )

                            if (settings.appearance.backgroundShapesEnabled) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Прозрачность фигур фона", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "${(settings.appearance.backgroundShapesOpacity * 100).roundToInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = settings.appearance.backgroundShapesOpacity,
                                        onValueChange = { value ->
                                            onUpdateSettings(
                                                settings.copy(
                                                    appearance = settings.appearance.copy(backgroundShapesOpacity = value)
                                                )
                                            )
                                        },
                                        valueRange = 0.06f..0.42f
                                    )
                                }
                            }

                            SettingsSwitchRow(
                                title = "Плавные анимации",
                                subtitle = "Анимации переходов, фигур фона и подсветки текста",
                                checked = settings.appearance.animationsEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings(
                                        settings.copy(
                                            appearance = settings.appearance.copy(animationsEnabled = enabled)
                                        )
                                    )
                                }
                            )
                        }

                        // 2.5 Home Screen & Interface visibility (hide unneeded parts)
                        SettingsSectionCard(
                            title = "Главный экран и интерфейс",
                            icon = Icons.Rounded.DashboardCustomize
                        ) {
                            SettingsSwitchRow(
                                title = "Блок аккаунта на главной",
                                subtitle = "Показывать карточку профиля YouTube Music вверху главной",
                                checked = settings.home.showAccountCard,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showAccountCard = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Ваши плейлисты первыми",
                                subtitle = "Показывать плейлисты пользователя в самом верху главной",
                                checked = settings.home.showUserPlaylists,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showUserPlaylists = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Чипы настроений и жанров",
                                subtitle = "Фильтры ленты YouTube Music (Энергия, Релакс и др.)",
                                checked = settings.home.showMoodChips,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showMoodChips = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Быстрый доступ (треки)",
                                subtitle = "Показывать полку быстрых треков на главной",
                                checked = settings.home.showQuickPicks,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showQuickPicks = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Рекомендуемое (альбомы и миксы)",
                                subtitle = "Показывать главную полку рекомендаций YouTube Music",
                                checked = settings.home.showRecommended,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showRecommended = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Дополнительные подборки",
                                subtitle = "Остальные карусели и подборки с главной YouTube Music",
                                checked = settings.home.showExtraShelves,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showExtraShelves = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Кнопка «В очередь» у треков",
                                subtitle = "Упростить строки треков, убрав лишнюю иконку справа",
                                checked = settings.home.showQueueButtonOnTracks,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showQueueButtonOnTracks = v)))
                                }
                            )
                            SettingsSwitchRow(
                                title = "Мини-плеер без активного трека",
                                subtitle = "Показывать пустую панель плеера до выбора первого трека",
                                checked = settings.home.showMiniPlayerWhenIdle,
                                onCheckedChange = { v ->
                                    onUpdateSettings(settings.copy(home = settings.home.copy(showMiniPlayerWhenIdle = v)))
                                }
                            )
                        }

                        // 3. Player & Audio section
                        SettingsSectionCard(
                            title = "Плеер и воспроизведение",
                            icon = Icons.Rounded.GraphicEq
                        ) {
                            Text(
                                text = "Предпочтительное качество потока",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                AudioQuality.entries.forEachIndexed { idx, q ->
                                    SegmentedButton(
                                        selected = settings.player.audioQuality == q,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(player = settings.player.copy(audioQuality = q))
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, AudioQuality.entries.size)
                                    ) { Text(q.label) }
                                }
                            }
                            Text(
                                text = settings.player.audioQuality.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsSwitchRow(
                                title = "Открывать плеер при включении трека",
                                subtitle = "Автоматически разворачивать большой плеер при старте воспроизведения",
                                checked = settings.player.openPlayerOnTrackStart,
                                onCheckedChange = { v ->
                                    onUpdateSettings(
                                        settings.copy(player = settings.player.copy(openPlayerOnTrackStart = v))
                                    )
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Пресет эквалайзера (клиентский)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EqPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = settings.player.eqPreset == preset,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(player = settings.player.copy(eqPreset = preset))
                                            )
                                        },
                                        label = { Text(preset.label) }
                                    )
                                }
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Скорость по умолчанию", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${((settings.player.defaultSpeed * 100).roundToInt() / 100f)}x",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.player.defaultSpeed,
                                    onValueChange = { spd ->
                                        val rounded = (spd * 20f).roundToInt() / 20f
                                        onUpdateSettings(
                                            settings.copy(player = settings.player.copy(defaultSpeed = rounded))
                                        )
                                    },
                                    valueRange = 0.75f..1.5f
                                )
                            }

                            SettingsSwitchRow(
                                title = "Автовоспроизведение очереди",
                                subtitle = "Автоматически запускать следующий трек в списке",
                                checked = settings.player.autoplayQueue,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(player = settings.player.copy(autoplayQueue = checked))
                                    )
                                }
                            )

                            SettingsSwitchRow(
                                title = "Нормализация громкости",
                                subtitle = "Выравнивать уровень громкости между треками",
                                checked = settings.player.normalizeVolume,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(player = settings.player.copy(normalizeVolume = checked))
                                    )
                                }
                            )
                        }

                        // 4. Permissions, Background Work & Initial Setup
                        if (isAndroidPlatform) {
                            val resumeTick = rememberPlatformResumeTick()
                            var permRefresh by remember { mutableIntStateOf(0) }
                            val notifGranted = remember(resumeTick, permRefresh) { isNotificationPermissionGranted() }
                            val batteryIgnored = remember(resumeTick, permRefresh) { isBatteryOptimizationIgnored() }

                            SettingsSectionCard(
                                title = "Разрешения и фоновый режим",
                                icon = Icons.Rounded.AutoAwesome
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Уведомления плеера", fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (notifGranted) "Разрешено — обложка и кнопки активны" else "Не разрешено — включите для мини-плеера в шторке",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!notifGranted) {
                                        FilledTonalButton(onClick = {
                                            requestNotificationPermission()
                                            permRefresh += 1
                                        }) {
                                            Text("Разрешить")
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Энергосбережение Android", fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (batteryIgnored) "Оптимизация батареи отключена для HereList" else "Отключите, чтобы музыка не обрывалась при выключенном экране",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!batteryIgnored) {
                                        FilledTonalButton(onClick = {
                                            requestIgnoreBatteryOptimizations()
                                            permRefresh += 1
                                        }) {
                                            Text("Отключить")
                                        }
                                    }
                                }
                            }
                        } else {
                            var desktopRefresh by remember { mutableIntStateOf(0) }
                            var desktopEnv by remember { mutableStateOf(DesktopEnvironmentInfo()) }
                            LaunchedEffect(desktopRefresh) {
                                desktopEnv = withContext(Dispatchers.IO) { inspectDesktopEnvironment() }
                            }
                            SettingsSectionCard(
                                title = "Среда ПК: Matugen и ffplay",
                                icon = Icons.Rounded.Palette
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Палитра Matugen", fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (desktopEnv.matugenAvailable) {
                                                "Активен (${desktopEnv.matugenVersion ?: "matugen"}) — тема берётся из обоев"
                                            } else {
                                                "matugen не найден (используется встроенный анализатор обоев)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = {
                                        refreshDesktopMatugenPalette()
                                        desktopRefresh += 1
                                    }) {
                                        Text("Обновить")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Аудиодвижок ffplay", fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (desktopEnv.ffplayAvailable) {
                                                "Найден в системе и готов к воспроизведению"
                                            } else {
                                                "Не найден — установите FFmpeg (winget install Gyan.FFmpeg)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { desktopRefresh += 1 }) {
                                        Text("Проверить")
                                    }
                                }
                            }
                        }

                        // 5. Storage & Reset
                        SettingsSectionCard(
                            title = "Данные, кэш и мастер настройки",
                            icon = Icons.Rounded.DeleteOutline
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onClearImageCache,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                    Text("  Очистить кэш")
                                }
                                Button(
                                    onClick = onResetSettings,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                                    Text("  Сброс настроек")
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenOnboarding,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                Text("  Мастер первоначальной настройки")
                            }
                        }
                    }

                    1 -> {
                        // Dedicated Lyrics & Sync Settings Tab!
                        SettingsSectionCard(
                            title = "Текст песен и синхронизация",
                            icon = Icons.Rounded.Lyrics
                        ) {
                            SettingsSwitchRow(
                                title = "Синхронизация по времени (LRC)",
                                subtitle = "Подсветка активной строчки во время воспроизведения",
                                checked = settings.lyrics.syncEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(lyrics = settings.lyrics.copy(syncEnabled = checked))
                                    )
                                }
                            )

                            SettingsSwitchRow(
                                title = "Автопрокрутка текста",
                                subtitle = "Плавно удерживать активную строку в центре экрана",
                                checked = settings.lyrics.autoScroll,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(lyrics = settings.lyrics.copy(autoScroll = checked))
                                    )
                                }
                            )

                            SettingsSwitchRow(
                                title = "Перемотка по нажатию на строку",
                                subtitle = "Клик по строчке LRC переносит воспроизведение к её таймкоду",
                                checked = settings.lyrics.tapToSeek,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(lyrics = settings.lyrics.copy(tapToSeek = checked))
                                    )
                                }
                            )

                            SettingsSwitchRow(
                                title = "Показывать таймкоды",
                                subtitle = "Отображать время [mm:ss] над строками текста",
                                checked = settings.lyrics.showTimestamps,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(lyrics = settings.lyrics.copy(showTimestamps = checked))
                                    )
                                }
                            )

                            SettingsSwitchRow(
                                title = "Автопоиск LRC-текстов онлайн",
                                subtitle = "Подгружать синхронизированные тексты из LRCLIB и YouTube Music",
                                checked = settings.lyrics.autoFetchOnline,
                                onCheckedChange = { checked ->
                                    onUpdateSettings(
                                        settings.copy(lyrics = settings.lyrics.copy(autoFetchOnline = checked))
                                    )
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Выравнивание текста",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                LyricsAlignment.entries.forEachIndexed { idx, alignment ->
                                    SegmentedButton(
                                        selected = settings.lyrics.alignment == alignment,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(lyrics = settings.lyrics.copy(alignment = alignment))
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, LyricsAlignment.entries.size)
                                    ) { Text(alignment.label) }
                                }
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Размер шрифта текста", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${settings.lyrics.fontSizeSp} sp",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.lyrics.fontSizeSp.toFloat(),
                                    onValueChange = { v ->
                                        onUpdateSettings(
                                            settings.copy(lyrics = settings.lyrics.copy(fontSizeSp = v.roundToInt()))
                                        )
                                    },
                                    valueRange = 16f..32f
                                )
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Яркость неактивных строк", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${(settings.lyrics.inactiveOpacity * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.lyrics.inactiveOpacity,
                                    onValueChange = { v ->
                                        onUpdateSettings(
                                            settings.copy(lyrics = settings.lyrics.copy(inactiveOpacity = v))
                                        )
                                    },
                                    valueRange = 0.20f..0.80f
                                )
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Смещение синхронизации", style = MaterialTheme.typography.bodyMedium)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val sign = if (settings.lyrics.syncOffsetMs > 0) "+" else ""
                                        Text(
                                            text = "${sign}${settings.lyrics.syncOffsetMs} мс",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (settings.lyrics.syncOffsetMs != 0) {
                                            FilledTonalButton(
                                                onClick = {
                                                    onUpdateSettings(
                                                        settings.copy(lyrics = settings.lyrics.copy(syncOffsetMs = 0))
                                                    )
                                                }
                                            ) { Text("0 мс") }
                                        }
                                    }
                                }
                                Slider(
                                    value = settings.lyrics.syncOffsetMs.toFloat(),
                                    onValueChange = { v ->
                                        val step100 = (v / 100f).roundToInt() * 100
                                        onUpdateSettings(
                                            settings.copy(lyrics = settings.lyrics.copy(syncOffsetMs = step100))
                                        )
                                    },
                                    valueRange = -2000f..2000f
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val previewAlign = if (settings.lyrics.alignment == LyricsAlignment.CENTER) {
                                    TextAlign.Center
                                } else {
                                    TextAlign.Start
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Предпросмотр текста",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (settings.lyrics.showTimestamps) {
                                        Text(
                                            text = "00:13",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = previewAlign,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Text(
                                        text = "Мы ловим ритм и дышим в такт",
                                        fontSize = settings.lyrics.fontSizeSp.sp,
                                        lineHeight = (settings.lyrics.fontSizeSp * 1.28f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = previewAlign,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "Пусть этот звук ведёт с тобой",
                                        fontSize = settings.lyrics.fontSizeSp.sp,
                                        lineHeight = (settings.lyrics.fontSizeSp * 1.28f).sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = settings.lyrics.inactiveOpacity),
                                        textAlign = previewAlign,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        // Developer Tab with HereIP + Socials + 5-tap Konata Easter Egg!
                        Card(
                            onClick = onDeveloperTap,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "HI",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "HereIP",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "Разработчик",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Создатель HereList • Kotlin Multiplatform & Material Design 3",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (konataActive) {
                                        Text(
                                            text = "★ Коната бегает по экрану!",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // MePhone card + 5-tap Boykisser Easter Egg!
                        Card(
                            onClick = onMePhoneTap,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "MP",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "MePhone",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "Разработчик",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Тестер Linux-сборок",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (boykisserActive) {
                                        Text(
                                            text = "★ Boykisser бегает по экрану!",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        SettingsSectionCard(
                            title = "Социальные сети HereIP",
                            icon = Icons.Rounded.Code
                        ) {
                            SocialLinkRow(
                                title = "GitHub",
                                subtitle = "github.com/hereip • Исходный код HereList",
                                icon = Icons.Rounded.Code,
                                onClick = { openExternalUrl("https://github.com/hereip/HereList") }
                            )
                            SocialLinkRow(
                                title = "Telegram-канал",
                                subtitle = "t.me/hereip_chan • Канал разработчика",
                                icon = Icons.AutoMirrored.Rounded.Send,
                                onClick = { openExternalUrl("https://t.me/hereip_chan") }
                            )
                        }

                        SettingsSectionCard(
                            title = "О проекте",
                            icon = Icons.Rounded.AutoAwesome
                        ) {
                            Text(
                                text = "HereList • Версия 1.0.1 • Лицензия MIT",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Движок поиска и извлечения потоков: InnerTubeX + YouTubeCipherService. Синхронизированные тексты: LRCLIB & YouTube Music.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(110.dp))
            }
        }
    }
}

@Composable
private fun SocialLinkRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Открыть",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (isAndroidPlatform) 2.dp else 0.dp,
            pressedElevation = if (isAndroidPlatform) 2.dp else 0.dp,
            focusedElevation = if (isAndroidPlatform) 2.dp else 0.dp,
            hoveredElevation = if (isAndroidPlatform) 3.dp else 0.dp,
            draggedElevation = if (isAndroidPlatform) 4.dp else 0.dp,
            disabledElevation = 0.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
