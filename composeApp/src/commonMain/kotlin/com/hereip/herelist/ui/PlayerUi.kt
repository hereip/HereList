package com.hereip.herelist.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.hereip.herelist.data.Track
import com.hereip.herelist.lyrics.LrcParser
import com.hereip.herelist.lyrics.SyncedLyricsView
import com.hereip.herelist.player.PlayerController
import com.hereip.herelist.player.RepeatMode
import com.hereip.herelist.settings.AppSettings
import com.hereip.herelist.settings.EqPreset
import com.hereip.herelist.theme.Md3ExpressiveBackdrop

@Composable
fun MiniPlayer(
    controller: PlayerController,
    isFavorite: Boolean,
    animationsEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = controller.currentTrack
    val progress = if (controller.durationMs > 0) {
        (controller.positionMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = track != null, onClick = onExpand),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val showInlineFavorite = track != null && maxWidth >= 500.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(
                        track = track,
                        size = 48.dp,
                        cornerRadius = 14.dp,
                        isPlaying = controller.isPlaying
                    )

                    Crossfade(
                        targetState = track,
                        animationSpec = tween(durationMillis = if (animationsEnabled) 220 else 0),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        label = "mini-player-track"
                    ) { animatedTrack ->
                        Column {
                            Text(
                                text = animatedTrack?.title ?: "Ничего не воспроизводится",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (animatedTrack != null) {
                                    "${animatedTrack.artist} • ${LrcParser.formatTimestamp(controller.positionMs)}"
                                } else {
                                    "Выберите трек из ленты или поиска"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (showInlineFavorite) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Избранное",
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledIconButton(
                        onClick = { controller.togglePlayPause() },
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        when {
                            controller.isResolvingStream -> CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            controller.hasError -> Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Повторить попытку"
                            )
                            else -> Icon(
                                imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (controller.isPlaying) "Пауза" else "Воспроизвести"
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    FilledTonalIconButton(
                        onClick = { controller.skipNext() },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Дальше"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenPlayerSheet(
    controller: PlayerController,
    settings: AppSettings,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onToggleFavorite: () -> Unit,
    onDownloadOrDelete: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenFullSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = controller.currentTrack
    var playerTab by remember { mutableIntStateOf(0) } // 0 = Плеер, 1 = Текст, 2 = Очередь
    var sliderDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableStateOf(0L) }
    val sliderInteractionSource = remember { MutableInteractionSource() }
    val isSliderPressed by sliderInteractionSource.collectIsPressedAsState()
    val isSliderDragged by sliderInteractionSource.collectIsDraggedAsState()
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showEqMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var showAudioSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(track?.id) {
        sliderDragging = false
    }

    LaunchedEffect(isSliderPressed, isSliderDragged, sliderDragging) {
        if (sliderDragging && !isSliderPressed && !isSliderDragged) {
            kotlinx.coroutines.delay(150)
            sliderDragging = false
        }
    }

    val trackPrimary = track?.paletteColors?.firstOrNull()?.let { Color(it) }
        ?: MaterialTheme.colorScheme.primaryContainer
    val trackSecondary = track?.paletteColors?.getOrNull(1)?.let { Color(it) }
        ?: MaterialTheme.colorScheme.secondaryContainer

    val displayPosMs = if (sliderDragging) dragPositionMs else controller.positionMs
    val durationMs = controller.durationMs.coerceAtLeast(1L)

    val playButtonCorner by animateDpAsState(
        targetValue = if (controller.isPlaying) 22.dp else 36.dp,
        animationSpec = tween(if (settings.appearance.animationsEnabled) 220 else 0),
        label = "play-btn-morph"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Md3ExpressiveBackdrop(
                enabled = settings.appearance.backgroundShapesEnabled,
                opacity = (settings.appearance.backgroundShapesOpacity * 1.15f).coerceIn(0.08f, 0.45f),
                animationsEnabled = settings.appearance.animationsEnabled,
                primaryShapeColor = trackPrimary,
                secondaryShapeColor = trackSecondary,
                tertiaryShapeColor = MaterialTheme.colorScheme.tertiaryContainer
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "Свернуть плеер")
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        SegmentedButton(
                            selected = playerTab == 0,
                            onClick = { playerTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 3),
                            icon = {},
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("Плеер", fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                        SegmentedButton(
                            selected = playerTab == 1,
                            onClick = { playerTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 3),
                            icon = {},
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("Текст", fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                        SegmentedButton(
                            selected = playerTab == 2,
                            onClick = { playerTab = 2 },
                            shape = SegmentedButtonDefaults.itemShape(2, 3),
                            icon = {},
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { Text("Очередь", fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    }

                    FilledTonalIconButton(onClick = { showAudioSettingsSheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Настройки звучания")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (playerTab) {
                        0 -> {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val isCompactHeight = maxHeight < 340.dp
                                val artworkSize = if (isCompactHeight) 164.dp else 240.dp
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    TrackArtwork(
                                        track = track,
                                        size = artworkSize,
                                        cornerRadius = 32.dp,
                                        isPlaying = controller.isPlaying
                                    )

                                    Spacer(Modifier.height(if (isCompactHeight) 12.dp else 22.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track?.title ?: "Трек не выбран",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track?.let { "${it.artist} • ${it.album}" } ?: "",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (track != null) {
                                        IconButton(onClick = onAddToPlaylist) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = "В плейлист"
                                            )
                                        }
                                        IconButton(onClick = onDownloadOrDelete) {
                                            when {
                                                downloadProgress != null -> CircularProgressIndicator(
                                                    progress = { downloadProgress },
                                                    modifier = Modifier.size(22.dp),
                                                    strokeWidth = 2.5.dp
                                                )
                                                isDownloaded -> Icon(
                                                    Icons.Rounded.DownloadDone,
                                                    contentDescription = "Скачано офлайн",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                else -> Icon(
                                                    Icons.Rounded.Download,
                                                    contentDescription = "Скачать офлайн"
                                                )
                                            }
                                        }
                                        IconButton(onClick = onToggleFavorite) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "В избранное",
                                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                                ) {
                                        Text(
                                            text = controller.statusMessage,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            Card(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(28.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.82f)
                                )
                            ) {
                                SyncedLyricsView(
                                    parsedLyrics = controller.parsedLyrics,
                                    sourceLabel = controller.lyricsSourceLabel,
                                    isLoading = controller.isLoadingLyrics,
                                    positionMs = controller.positionMs,
                                    settings = settings.lyrics,
                                    animationsEnabled = settings.appearance.animationsEnabled,
                                    onSeekTo = { controller.seekTo(it) },
                                    onOpenLyricsSettings = { showAudioSettingsSheet = true },
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        2 -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(controller.queue) { idx, item ->
                                    QueueRow(
                                        index = idx + 1,
                                        track = item,
                                        isCurrent = idx == controller.currentIndex,
                                        onClick = { controller.playTrack(item, controller.queue) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                ) {
                    Slider(
                        value = (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        interactionSource = sliderInteractionSource,
                        onValueChange = { frac ->
                            sliderDragging = true
                            dragPositionMs = (frac * durationMs).toLong()
                        },
                        onValueChangeFinished = {
                            controller.seekTo(dragPositionMs)
                            sliderDragging = false
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = LrcParser.formatTimestamp(displayPosMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = LrcParser.formatTimestamp(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { controller.shuffleQueueFromCurrent() }) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Перемешать с текущего",
                                tint = if (controller.shuffleEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { controller.skipPrevious() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Назад")
                        }

                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(playButtonCorner))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable {
                                    controller.togglePlayPause()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                controller.isResolvingStream -> CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                                controller.hasError -> Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Повторить попытку",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                                else -> Icon(
                                    imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (controller.isPlaying) "Пауза" else "Играть",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = { controller.skipNext() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Далее")
                        }

                        IconButton(onClick = { controller.cycleRepeatMode() }) {
                            Icon(
                                imageVector = if (controller.repeatMode == RepeatMode.ONE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                                contentDescription = controller.repeatMode.label,
                                tint = if (controller.repeatMode != RepeatMode.OFF) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            FilledTonalButton(onClick = { showSpeedMenu = true }) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("  ${controller.playbackSpeed}x")
                            }
                            DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                                listOf(0.75f, 0.9f, 1.0f, 1.15f, 1.25f, 1.5f).forEach { spd ->
                                    DropdownMenuItem(
                                        text = { Text("${spd}x") },
                                        onClick = {
                                            controller.setSpeed(spd)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Box {
                            FilledTonalButton(onClick = { showEqMenu = true }) {
                                Icon(Icons.Rounded.Equalizer, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("  ${controller.eqPreset.label}")
                            }
                            DropdownMenu(expanded = showEqMenu, onDismissRequest = { showEqMenu = false }) {
                                EqPreset.entries.forEach { preset ->
                                    DropdownMenuItem(
                                        text = { Text(preset.label) },
                                        onClick = {
                                            controller.updateEqPreset(preset)
                                            showEqMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Box {
                            val remMin = controller.sleepTimerRemainingMs?.let { ((it / 60_000L) + 1).toInt() }
                            FilledTonalButton(onClick = { showSleepMenu = true }) {
                                Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(if (remMin != null) "  Сон: ${remMin}м" else "  Таймер")
                            }
                            DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }) {
                                listOf(null to "Выкл", 15 to "15 минут", 30 to "30 минут", 45 to "45 минут", 60 to "60 минут")
                                    .forEach { (mins, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                controller.setSleepTimerMinutes(mins)
                                                showSleepMenu = false
                                            }
                                        )
                                    }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Slider(
                                value = controller.volume,
                                onValueChange = { controller.updateVolume(it) },
                                modifier = Modifier.width(100.dp)
                            )
                        }
                    }
                }
            }

            if (showAudioSettingsSheet) {
                PlayerAudioSettingsSheet(
                    controller = controller,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenFullSettings = {
                        showAudioSettingsSheet = false
                        onOpenFullSettings()
                    },
                    onDismiss = { showAudioSettingsSheet = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlayerAudioSettingsSheet(
    controller: PlayerController,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenFullSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Звучание и плеер",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Эквалайзер, скорость, громкость и текст",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Профиль эквалайзера",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EqPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = controller.eqPreset == preset,
                        onClick = {
                            controller.updateEqPreset(preset)
                            onUpdateSettings(settings.copy(player = settings.player.copy(eqPreset = preset)))
                        },
                        label = { Text(preset.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Нормализация громкости", fontWeight = FontWeight.Medium)
                    Text(
                        "Выравнивает тихие и громкие треки (Loudness DSP)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.player.normalizeVolume,
                    onCheckedChange = { enabled ->
                        onUpdateSettings(settings.copy(player = settings.player.copy(normalizeVolume = enabled)))
                    }
                )
            }

            Column {
                val speedText = "${((controller.playbackSpeed * 100f).roundToInt() / 100f)}x"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Скорость воспроизведения", fontWeight = FontWeight.Medium)
                    Text(speedText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = controller.playbackSpeed,
                    onValueChange = { raw ->
                        val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                        controller.setSpeed(snapped)
                    },
                    onValueChangeFinished = {
                        onUpdateSettings(settings.copy(player = settings.player.copy(defaultSpeed = controller.playbackSpeed)))
                    },
                    valueRange = 0.75f..1.5f
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0.85f, 1.0f, 1.15f, 1.25f, 1.5f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(controller.playbackSpeed - spd) < 0.03f,
                            onClick = {
                                controller.setSpeed(spd)
                                onUpdateSettings(settings.copy(player = settings.player.copy(defaultSpeed = spd)))
                            },
                            label = { Text("${spd}x") }
                        )
                    }
                }
            }

            Column {
                val volPercent = (controller.volume * 100f).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Громкость плеера", fontWeight = FontWeight.Medium)
                    Text("$volPercent%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = controller.volume,
                    onValueChange = { controller.updateVolume(it) },
                    onValueChangeFinished = {
                        onUpdateSettings(settings.copy(player = settings.player.copy(defaultVolume = controller.volume)))
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Таймер сна", fontWeight = FontWeight.Medium)
                val currentMin = controller.sleepTimerRemainingMs?.let { ((it / 60_000L) + 1).toInt() }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(null to "Выкл", 15 to "15 м", 30 to "30 м", 45 to "45 м", 60 to "60 м")
                        .forEach { (mins, label) ->
                            val isSelected = if (mins == null) currentMin == null else currentMin != null && kotlin.math.abs(currentMin - mins) <= 2
                            FilterChip(
                                selected = isSelected,
                                onClick = { controller.setSleepTimerMinutes(mins) },
                                label = { Text(label) }
                            )
                        }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Автопродолжение очереди", fontWeight = FontWeight.Medium)
                Switch(
                    checked = settings.player.autoplayQueue,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(player = settings.player.copy(autoplayQueue = it)))
                    }
                )
            }

            HorizontalDivider()

            Text(
                text = "Текст и синхронизация",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Размер шрифта текста")
                    Text("${settings.lyrics.fontSizeSp} sp", color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = settings.lyrics.fontSizeSp.toFloat(),
                    onValueChange = {
                        onUpdateSettings(settings.copy(lyrics = settings.lyrics.copy(fontSizeSp = it.roundToInt())))
                    },
                    valueRange = 16f..34f
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Смещение синхронизации")
                    Text("${settings.lyrics.syncOffsetMs} мс", color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = settings.lyrics.syncOffsetMs.toFloat(),
                    onValueChange = {
                        onUpdateSettings(settings.copy(lyrics = settings.lyrics.copy(syncOffsetMs = (it / 50f).roundToInt() * 50)))
                    },
                    valueRange = -2000f..2000f
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Автопрокрутка текста")
                Switch(
                    checked = settings.lyrics.autoScroll,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(lyrics = settings.lyrics.copy(autoScroll = it)))
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenFullSettings) {
                    Text("Все настройки приложения")
                }
                FilledTonalButton(onClick = onDismiss) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    index: Int,
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f)
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = index.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(26.dp)
            )
            TrackArtwork(track = track, size = 40.dp, cornerRadius = 10.dp, isPlaying = isCurrent)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = track.title,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = track.duration,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
