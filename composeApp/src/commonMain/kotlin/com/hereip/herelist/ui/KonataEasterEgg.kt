package com.hereip.herelist.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hereip.herelist.resources.Res
import com.hereip.herelist.resources.boykisser
import com.hereip.herelist.resources.konata
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.sin

private val KonataQuotes = listOf(
    "Что слушаем?",
    "Давай выбирай уже!",
    "Опять этот трек на репите? 😏",
    "Включи что-нибудь с синхронным текстом!",
    "HereIP плохого не накодит ✨",
    "Ну ты долго ещё в списке копаться будешь?",
    "Я тут бегаю, а музыка сама себя не включит!"
)

private val BoykisserQuotes = listOf(
    "Ты ведь любишь слушать музыку, да? :3",
    "MePhone всё проверил на Linux ✨",
    "Отличный вкус, мур!",
    "Скроллится гладко, как надо~",
    "Включай ещё трек, я побежал дальше!",
    "Linux-сборка одобрена тестером! 🐧"
)

@Composable
fun KonataRunnerOverlay(
    visible: Boolean,
    isPlaying: Boolean,
    isForeground: Boolean,
    currentTrackTitle: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    MascotRunnerOverlay(
        visible = visible,
        isPlaying = isPlaying,
        isForeground = isForeground,
        currentTrackTitle = currentTrackTitle,
        drawableRes = Res.drawable.konata,
        quotes = KonataQuotes,
        contentDescription = "Konata",
        dismissDescription = "Скрыть Конату",
        playingReaction = { title -> "О, играет «$title»! 🎧" },
        startAtEnd = false,
        initialDirection = 1,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

@Composable
fun BoykisserRunnerOverlay(
    visible: Boolean,
    isPlaying: Boolean,
    isForeground: Boolean,
    currentTrackTitle: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    MascotRunnerOverlay(
        visible = visible,
        isPlaying = isPlaying,
        isForeground = isForeground,
        currentTrackTitle = currentTrackTitle,
        drawableRes = Res.drawable.boykisser,
        quotes = BoykisserQuotes,
        contentDescription = "Boykisser",
        dismissDescription = "Скрыть Boykisser",
        playingReaction = { title -> "Ого, играет «$title»! :3" },
        startAtEnd = true,
        initialDirection = -1,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

@Composable
private fun MascotRunnerOverlay(
    visible: Boolean,
    isPlaying: Boolean,
    isForeground: Boolean,
    currentTrackTitle: String?,
    drawableRes: DrawableResource,
    quotes: List<String>,
    contentDescription: String,
    dismissDescription: String,
    playingReaction: (String) -> String,
    startAtEnd: Boolean,
    initialDirection: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp)
                .height(136.dp)
        ) {
            val density = LocalDensity.current
            val spriteSizeDp = 72.dp
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val marginPx = with(density) { 10.dp.toPx() }
            val spriteSizePx = with(density) { spriteSizeDp.toPx() }
            val bounceAmpPx = with(density) { 7.dp.toPx() }
            val minX = marginPx
            val maxX = (containerWidthPx - spriteSizePx - marginPx).coerceAtLeast(minX + 20f)
            val speedSlowPx = with(density) { 48.dp.toPx() }
            val speedFastPx = with(density) { 64.dp.toPx() }

            var posX by remember { mutableFloatStateOf(if (startAtEnd) maxX else minX) }
            var direction by remember { mutableIntStateOf(initialDirection) }
            var stridePhase by remember { mutableFloatStateOf(0f) }
            var quoteIndex by remember { mutableIntStateOf(0) }
            var customReaction by remember { mutableStateOf<String?>(null) }
            var bubbleWidthPx by remember { mutableIntStateOf(0) }

            LaunchedEffect(visible, isForeground, isPlaying, minX, maxX) {
                if (!visible || !isForeground) return@LaunchedEffect
                posX = posX.coerceIn(minX, maxX)
                val speedPx = if (isPlaying) speedFastPx else speedSlowPx
                val phaseRate = if (isPlaying) 8.5f else 6.5f
                var lastNanos = 0L
                while (isActive) {
                    withFrameNanos { frameNanos ->
                        if (lastNanos != 0L) {
                            val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.033f)
                            var nextX = posX + direction * speedPx * dt
                            if (nextX >= maxX) {
                                nextX = maxX
                                direction = -1
                            } else if (nextX <= minX) {
                                nextX = minX
                                direction = 1
                            }
                            posX = nextX
                            stridePhase += dt * phaseRate
                        }
                        lastNanos = frameNanos
                    }
                }
            }

            LaunchedEffect(visible, isForeground) {
                if (!visible || !isForeground) return@LaunchedEffect
                while (isActive) {
                    delay(4500)
                    customReaction = null
                    quoteIndex = (quoteIndex + 1) % quotes.size
                }
            }

            LaunchedEffect(currentTrackTitle, isPlaying) {
                if (visible && isPlaying && !currentTrackTitle.isNullOrBlank()) {
                    customReaction = playingReaction(currentTrackTitle)
                }
            }

            val displayedQuote = customReaction ?: quotes[quoteIndex]

            // Speech bubble reads posX solely inside graphicsLayer (zero 60fps recompositions)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .widthIn(max = 230.dp)
                    .onSizeChanged { bubbleWidthPx = it.width }
                    .graphicsLayer {
                        val bubbleMaxX = (containerWidthPx - bubbleWidthPx - marginPx).coerceAtLeast(marginPx)
                        val bubbleDesiredX = posX + spriteSizePx * 0.5f - bubbleWidthPx * 0.5f
                        translationX = bubbleDesiredX.coerceIn(marginPx, bubbleMaxX)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayedQuote,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = dismissDescription,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onDismiss)
                    )
                }
            }

            // Sprite reads animation state only inside graphicsLayer
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(spriteSizeDp)
                    .graphicsLayer {
                        translationX = posX
                        translationY = -abs(sin(stridePhase)) * bounceAmpPx
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        customReaction = null
                        quoteIndex = (quoteIndex + 1) % quotes.size
                    }
            ) {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(spriteSizeDp)
                        .graphicsLayer {
                            scaleX = if (direction < 0) -1f else 1f
                            rotationZ = sin(stridePhase) * 3.5f
                        }
                )
            }
        }
    }
}
