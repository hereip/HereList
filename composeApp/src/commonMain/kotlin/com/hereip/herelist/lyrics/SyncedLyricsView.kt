package com.hereip.herelist.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereip.herelist.settings.LyricsAlignment
import com.hereip.herelist.settings.LyricsSettings

@Composable
fun SyncedLyricsView(
    parsedLyrics: ParsedLyrics,
    sourceLabel: String?,
    isLoading: Boolean,
    positionMs: Long,
    settings: LyricsSettings,
    animationsEnabled: Boolean,
    onSeekTo: (Long) -> Unit,
    onOpenLyricsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val activeIndex = if (settings.syncEnabled) {
        LrcParser.findActiveLineIndex(parsedLyrics, positionMs, settings.syncOffsetMs)
    } else {
        -1
    }

    LaunchedEffect(activeIndex, settings.autoScroll, settings.syncEnabled) {
        if (settings.syncEnabled && settings.autoScroll && activeIndex >= 0) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            if (animationsEnabled) {
                listState.animateScrollToItem(target)
            } else {
                listState.scrollToItem(target)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = buildString {
                            append(if (parsedLyrics.isSynced && settings.syncEnabled) "Синхр. LRC" else "Текст")
                            if (!sourceLabel.isNullOrBlank()) {
                                append(" • ")
                                append(sourceLabel)
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (settings.syncOffsetMs != 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        val sign = if (settings.syncOffsetMs > 0) "+" else ""
                        Text(
                            text = "${sign}${settings.syncOffsetMs} мс",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            FilledTonalIconButton(onClick = onOpenLyricsSettings) {
                Icon(Icons.Rounded.Tune, contentDescription = "Настройки текста")
            }
        }

        Spacer(Modifier.height(6.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Поиск синхронизированного текста…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            parsedLyrics.lines.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Текст для этого трека не найден",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Для демонстрационных треков и популярных композиций LRCLIB / YouTube Music поддерживается пошаговая синхронизация.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                val align = if (settings.alignment == LyricsAlignment.CENTER) {
                    TextAlign.Center
                } else {
                    TextAlign.Start
                }
                val itemAlign = if (settings.alignment == LyricsAlignment.CENTER) {
                    Alignment.CenterHorizontally
                } else {
                    Alignment.Start
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 36.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(parsedLyrics.lines) { index, line ->
                        val isActive = index == activeIndex
                        val targetAlpha = when {
                            !parsedLyrics.isSynced || !settings.syncEnabled -> 0.92f
                            isActive -> 1f
                            else -> settings.inactiveOpacity.coerceIn(0.2f, 0.85f)
                        }
                        val targetScale = if (isActive && animationsEnabled) 1.03f else 1f
                        val animDuration = if (animationsEnabled) 220 else 0

                        val alpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = tween(animDuration),
                            label = "lyric-alpha"
                        )
                        val scale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = tween(animDuration),
                            label = "lyric-scale"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            animationSpec = tween(animDuration),
                            label = "lyric-color"
                        )

                        val canSeek = settings.tapToSeek && line.timestampMs != null

                        Column(
                            horizontalAlignment = itemAlign,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (isActive) {
                                        Modifier.background(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (canSeek) {
                                        Modifier.clickable {
                                            line.timestampMs.let { ts ->
                                                onSeekTo((ts - parsedLyrics.offsetMs - settings.syncOffsetMs).coerceAtLeast(0L))
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .graphicsLayer {
                                    this.alpha = alpha
                                    scaleX = scale
                                    scaleY = scale
                                }
                        ) {
                            if (settings.showTimestamps && line.timestampMs != null) {
                                Text(
                                    text = LrcParser.formatTimestamp(line.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = align
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                text = line.text,
                                fontSize = settings.fontSizeSp.sp,
                                lineHeight = (settings.fontSizeSp * 1.32f).sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = textColor,
                                textAlign = align,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
