package com.hereip.herelist.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hereip.herelist.auth.YouTubeAccountSession
import com.hereip.herelist.data.HomeCardItem
import com.hereip.herelist.data.Track
import com.hereip.herelist.network.rememberNetworkImage
import com.hereip.herelist.platform.isAndroidPlatform
import kotlinx.coroutines.launch

/**
 * Enables click-and-drag scrolling with a mouse on desktop platforms without stealing
 * normal clicks (drag only begins once pointer movement exceeds touchSlop).
 */
fun Modifier.mouseDragScroll(
    scrollableState: ScrollableState,
    orientation: Orientation,
    enabled: Boolean = !isAndroidPlatform
): Modifier {
    if (!enabled) return this
    return this.pointerInput(scrollableState, orientation) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            val drag = if (orientation == Orientation.Horizontal) {
                awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                    change.consume()
                }
            } else {
                awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                    change.consume()
                }
            }
            if (drag != null) {
                if (orientation == Orientation.Horizontal) {
                    horizontalDrag(drag.id) { change ->
                        val delta = change.positionChange().x
                        if (delta != 0f) {
                            scrollableState.dispatchRawDelta(-delta)
                            change.consume()
                        }
                    }
                } else {
                    verticalDrag(drag.id) { change ->
                        val delta = change.positionChange().y
                        if (delta != 0f) {
                            scrollableState.dispatchRawDelta(-delta)
                            change.consume()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Horizontal list of chips or media cards with desktop scroll arrows, mouse drag-to-scroll,
 * and horizontal / Shift+wheel scrolling.
 */
@Composable
fun HorizontalRowWithArrows(
    showArrows: Boolean,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    content: LazyListScope.() -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun scrollBackward() {
        val step = (listState.layoutInfo.viewportSize.width * 0.65f).coerceAtLeast(180f)
        scope.launch {
            listState.animateScrollBy(-step)
        }
    }

    fun scrollForward() {
        val step = (listState.layoutInfo.viewportSize.width * 0.65f).coerceAtLeast(180f)
        scope.launch {
            listState.animateScrollBy(step)
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showArrows) {
            FilledTonalIconButton(
                onClick = ::scrollBackward,
                enabled = listState.canScrollBackward,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Прокрутить влево"
                )
            }
            Spacer(Modifier.width(6.dp))
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .mouseDragScroll(listState, Orientation.Horizontal)
                .pointerInput(listState) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.type == PointerEventType.Scroll) {
                                val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                val horizontalDelta = when {
                                    delta.x != 0f -> delta.x * 64f
                                    event.keyboardModifiers.isShiftPressed && delta.y != 0f -> delta.y * 64f
                                    else -> 0f
                                }
                                if (horizontalDelta != 0f) {
                                    listState.dispatchRawDelta(horizontalDelta)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                },
            horizontalArrangement = horizontalArrangement,
            content = content
        )

        if (showArrows) {
            Spacer(Modifier.width(6.dp))
            FilledTonalIconButton(
                onClick = ::scrollForward,
                enabled = listState.canScrollForward,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Прокрутить вправо"
                )
            }
        }
    }
}

@Composable
fun ChipRowWithArrows(
    showArrows: Boolean,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    HorizontalRowWithArrows(
        showArrows = showArrows,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun TrackArtwork(
    track: Track?,
    size: Dp,
    cornerRadius: Dp = 14.dp,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    val imageBitmap = rememberNetworkImage(track?.thumbnailUrl)
    val gradientColors = track?.paletteColors
        ?.map { Color(it) }
        ?.takeIf { it.size >= 2 }
        ?: listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(gradientColors)),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = track?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun TrackListItem(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    showQueueButton: Boolean = true,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadOrDelete: () -> Unit = {},
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f)
        },
        label = "track-row-bg"
    )
    val favScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.15f else 1.0f,
        label = "fav-scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onPlay),
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(
                track = track,
                size = 50.dp,
                cornerRadius = 14.dp,
                isPlaying = isCurrent && isPlaying
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${track.duration}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "В избранное",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer {
                        scaleX = favScale
                        scaleY = favScale
                    }
                )
            }

            IconButton(
                onClick = onDownloadOrDelete,
                modifier = Modifier.size(42.dp)
            ) {
                when {
                    downloadProgress != null -> {
                        CircularProgressIndicator(
                            progress = { downloadProgress.coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "Скачано офлайн",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Скачать офлайн",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (showQueueButton) {
                IconButton(
                    onClick = onAddToQueue,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "В очередь",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun HomeMediaCard(
    item: HomeCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbBitmap = rememberNetworkImage(item.thumbnailUrl)
    val gradient = item.paletteColors.map { Color(it) }

    ElevatedCard(
        modifier = modifier
            .width(168.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f)
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (isAndroidPlatform) 1.dp else 0.dp,
            pressedElevation = if (isAndroidPlatform) 1.dp else 0.dp,
            focusedElevation = if (isAndroidPlatform) 1.dp else 0.dp,
            hoveredElevation = if (isAndroidPlatform) 2.dp else 0.dp
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.BottomEnd
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier.padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Открыть",
                        tint = Color.White,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AccountStatusCard(
    session: YouTubeAccountSession,
    isRefreshing: Boolean,
    onSignInClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (isAndroidPlatform) 0.88f else 0.96f
    )
) {
    val avatarBitmap = rememberNetworkImage(session.avatarUrl)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        shadowElevation = 0.dp,
        tonalElevation = if (isAndroidPlatform) 1.dp else 0.dp,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = session.accountName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (session.isSignedIn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = session.accountName.ifBlank { "Аккаунт YouTube" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (session.isPremium) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Premium",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            if (session.accountHandle.isNotBlank()) {
                                append(session.accountHandle)
                                append(" • ")
                            }
                            append(if (session.isPremium) "YouTube Premium" else "Обычный аккаунт")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Аккаунт YouTube Music не подключён",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Войдите, чтобы видеть ваши плейлисты и статус аккаунта Google",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            if (session.isSignedIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = onRefreshClick,
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить профиль")
                    }
                    FilledTonalIconButton(onClick = onSignOutClick) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Выйти")
                    }
                }
            } else {
                Button(onClick = onSignInClick) {
                    Text("Войти")
                }
            }
        }
    }
}
