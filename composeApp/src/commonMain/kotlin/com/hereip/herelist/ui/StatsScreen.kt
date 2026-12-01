package com.hereip.herelist.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hereip.herelist.auth.currentEpochMillis
import com.hereip.herelist.data.Track
import com.hereip.herelist.stats.AlbumStat
import com.hereip.herelist.stats.ArtistStat
import com.hereip.herelist.stats.DailyListeningStat
import com.hereip.herelist.stats.ListeningEvent
import com.hereip.herelist.stats.ListeningStatsCalculator
import com.hereip.herelist.stats.TrackStat

@Composable
fun StatsScreen(
    isWideScreen: Boolean,
    listeningHistory: List<ListeningEvent>,
    currentTrack: Track?,
    isPlaying: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onClearStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterTab by remember { mutableIntStateOf(0) } // 0=Обзор, 1=Исполнители, 2=Треки, 3=Альбомы
    var showClearConfirm by remember { mutableStateOf(false) }

    val summary = remember(listeningHistory) {
        ListeningStatsCalculator.computeWeeklySummary(
            history = listeningHistory,
            nowMs = currentEpochMillis()
        )
    }

    val topTrackQueue = remember(summary.topTracks) {
        summary.topTracks.map { it.track }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (isWideScreen) 32.dp else 20.dp,
            end = if (isWideScreen) 32.dp else 20.dp,
            top = 22.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "stats-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Статистика за неделю",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Последние 7 дней: артисты, треки и альбомы",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (listeningHistory.isNotEmpty()) {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Очистить статистику",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "stats-summary-row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCard(
                    icon = Icons.Rounded.MusicNote,
                    value = summary.totalPlays.toString(),
                    label = pluralPlays(summary.totalPlays),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    icon = Icons.Rounded.Schedule,
                    value = ListeningStatsCalculator.formatDuration(summary.totalListenedMs),
                    label = "Время за неделю",
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    icon = Icons.Rounded.Person,
                    value = "${summary.uniqueArtists} / ${summary.uniqueAlbums}",
                    label = "Артисты / альбомы",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (summary.totalPlays == 0) {
            item(key = "stats-empty") {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "За последние 7 дней прослушиваний пока нет",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Включите любой трек — здесь появятся ваши любимые исполнители, самые прослушиваемые треки, альбомы и график по дням недели.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "stats-filter-chips") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "sf0") {
                        FilterChip(
                            selected = filterTab == 0,
                            onClick = { filterTab = 0 },
                            leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Всё за неделю") }
                        )
                    }
                    item(key = "sf1") {
                        FilterChip(
                            selected = filterTab == 1,
                            onClick = { filterTab = 1 },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Артисты (${summary.uniqueArtists})") }
                        )
                    }
                    item(key = "sf2") {
                        FilterChip(
                            selected = filterTab == 2,
                            onClick = { filterTab = 2 },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Треки (${summary.uniqueTracks})") }
                        )
                    }
                    item(key = "sf3") {
                        FilterChip(
                            selected = filterTab == 3,
                            onClick = { filterTab = 3 },
                            leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Альбомы (${summary.uniqueAlbums})") }
                        )
                    }
                }
            }

            if (filterTab == 0) {
                item(key = "stats-daily-chart") {
                    WeeklyActivityChartCard(daily = summary.dailyActivity)
                }
            }

            if (filterTab == 0 || filterTab == 1) {
                item(key = "stats-artists-hdr") {
                    StatsSectionTitle(
                        icon = Icons.Rounded.Person,
                        title = "Кого слушали",
                        subtitle = "Топ исполнителей за 7 дней"
                    )
                }
                val displayedArtists = if (filterTab == 0) summary.topArtists.take(5) else summary.topArtists
                if (displayedArtists.isEmpty()) {
                    item(key = "stats-artists-empty") {
                        SmallStatsPlaceholder("Исполнители появятся после нескольких треков")
                    }
                } else {
                    itemsIndexed(displayedArtists, key = { idx, item -> "art_${idx}_${item.artist}" }) { index, stat ->
                        ArtistStatRow(
                            rank = index + 1,
                            stat = stat,
                            onClick = { onPlayTrack(stat.topTrack, listOf(stat.topTrack) + topTrackQueue.filterNot { it.id == stat.topTrack.id }) }
                        )
                    }
                }
            }

            if (filterTab == 0 || filterTab == 2) {
                item(key = "stats-tracks-hdr") {
                    StatsSectionTitle(
                        icon = Icons.Rounded.MusicNote,
                        title = "Какие треки слушали",
                        subtitle = "Нажмите на трек, чтобы сразу включить"
                    )
                }
                val displayedTracks = if (filterTab == 0) summary.topTracks.take(8) else summary.topTracks
                itemsIndexed(displayedTracks, key = { idx, item -> "trk_${idx}_${item.track.id}" }) { index, stat ->
                    TrackStatRow(
                        rank = index + 1,
                        stat = stat,
                        isCurrent = currentTrack?.id == stat.track.id,
                        isPlaying = isPlaying,
                        onClick = { onPlayTrack(stat.track, topTrackQueue) }
                    )
                }
            }

            if (filterTab == 0 || filterTab == 3) {
                item(key = "stats-albums-hdr") {
                    StatsSectionTitle(
                        icon = Icons.Rounded.Album,
                        title = "Какие альбомы слушали",
                        subtitle = "Самые частые альбомы и релизы за неделю"
                    )
                }
                val displayedAlbums = if (filterTab == 0) summary.topAlbums.take(6) else summary.topAlbums
                if (displayedAlbums.isEmpty()) {
                    item(key = "stats-albums-empty") {
                        SmallStatsPlaceholder("Альбомы появятся при прослушивании треков с указанным альбомом")
                    }
                } else {
                    itemsIndexed(displayedAlbums, key = { idx, item -> "alb_${idx}_${item.album}" }) { index, stat ->
                        AlbumStatRow(
                            rank = index + 1,
                            stat = stat,
                            onClick = { onPlayTrack(stat.sampleTrack, topTrackQueue) }
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Очистить статистику?") },
            text = { Text("История прослушиваний для недельной статистики будет удалена без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearStats()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Очистить") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun SummaryStatCard(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WeeklyActivityChartCard(daily: List<DailyListeningStat>) {
    val maxPlays = (daily.maxOfOrNull { it.playCount } ?: 0).coerceAtLeast(1)
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Активность по дням недели",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                daily.forEach { day ->
                    val fraction = if (day.playCount == 0) 0.06f else (day.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.14f, 1f)
                    val barColor = when {
                        day.playCount == 0 -> MaterialTheme.colorScheme.surfaceContainerHighest
                        day.isToday -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = if (day.playCount > 0) day.playCount.toString() else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height((82f * fraction).dp)
                                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                .background(barColor)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = day.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (day.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSectionTitle(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ArtistStatRow(
    rank: Int,
    stat: ArtistStat,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadge(rank)
            TrackArtwork(track = stat.topTrack, size = 48.dp, cornerRadius = 24.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stat.artist,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildStatLine(stat.playCount, stat.listenedMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { stat.share },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    strokeCap = StrokeCap.Round
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Включить популярный трек",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun TrackStatRow(
    rank: Int,
    stat: TrackStat,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadge(rank)
            TrackArtwork(track = stat.track, size = 50.dp, cornerRadius = 14.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stat.track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val albumSuffix = stat.track.album
                    .takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
                    ?.let { " • $it" }
                    .orEmpty()
                Text(
                    text = "${stat.track.artist}$albumSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildStatLine(stat.playCount, stat.listenedMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = if (isCurrent && isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                contentDescription = "Воспроизвести",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AlbumStatRow(
    rank: Int,
    stat: AlbumStat,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadge(rank)
            TrackArtwork(track = stat.sampleTrack, size = 52.dp, cornerRadius = 14.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stat.album,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stat.artist} • треков: ${stat.uniqueTracksCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildStatLine(stat.playCount, stat.listenedMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Включить трек с альбома",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun RankBadge(rank: Int) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                if (rank <= 3) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (rank <= 3) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SmallStatsPlaceholder(text: String) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

private fun buildStatLine(playCount: Int, listenedMs: Long): String {
    val playsPart = "$playCount ${pluralPlays(playCount)}"
    return if (listenedMs >= 1_000L) {
        "$playsPart • ${ListeningStatsCalculator.formatDuration(listenedMs)}"
    } else {
        playsPart
    }
}

private fun pluralPlays(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "прослушиваний"
        mod10 == 1 -> "прослушивание"
        mod10 in 2..4 -> "прослушивания"
        else -> "прослушиваний"
    }
}
