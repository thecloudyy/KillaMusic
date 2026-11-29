package com.killa.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.killa.music.model.PlayerState
import com.killa.music.model.RepeatMode
import com.killa.music.ui.components.CachedImage
import com.killa.music.ui.components.CaptionText
import com.killa.music.ui.components.IconTone
import com.killa.music.ui.components.KIcon
import com.killa.music.ui.components.KIconButton
import com.killa.music.ui.components.KProgressBar
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.TopBarTextAction
import com.killa.music.ui.components.KText
import com.killa.music.ui.components.MutedText
import com.killa.music.ui.components.cardSoft
import com.killa.music.ui.theme.LocalKillaColors
import com.killa.music.util.TimeFormatter

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val state by vm.playbackState.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val colors = LocalKillaColors.current
    val shape = RoundedCornerShape(18.dp)
    val isLoading = state.state == PlayerState.Loading
    val isPlaying = state.state == PlayerState.Playing

    Box(
        modifier
            .padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 10.dp)
            .shadow(8.dp, shape, ambientColor = Color(0x28000000), spotColor = Color(0x28000000))
            .clip(shape)
            .background(colors.miniPlayer)
            .border(1.dp, colors.outline, shape)
            .clickable(onClick = onOpen),
    ) {
        Column {
            Row(
                Modifier.padding(start = 10.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.miniThumb),
                ) {
                    CachedImage(track.thumbnailUrl, Modifier.matchParentSize(), maxPixels = 200)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    KText(track.title, size = 14.sp, semibold = true, maxLines = 1)
                    CaptionText(track.author, maxLines = 1)
                }
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = colors.accent,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        KIconButton(
                            icon = if (isPlaying) KIcon.Pause else KIcon.Play,
                            onClick = vm::togglePlayPause,
                            iconSize = 26.dp,
                            description = if (isPlaying) "Pause" else "Play",
                        )
                    }
                }
                KIconButton(KIcon.Next, onClick = vm::next, description = "Next")
            }
            MiniProgress(vm, state.durationMs)
        }
    }
}

@Composable
private fun MiniProgress(vm: PlayerViewModel, durationMs: Long) {
    val position by vm.positionMs.collectAsStateWithLifecycle()
    val fraction = if (durationMs > 0) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    KProgressBar(fraction, Modifier.padding(horizontal = 12.dp))
}

@Composable
fun NowPlayingScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenQueue: () -> Unit) {
    val state by vm.playbackState.collectAsStateWithLifecycle()
    val sleep by vm.sleepTimerState.collectAsStateWithLifecycle()
    val liked by vm.isLiked.collectAsStateWithLifecycle()
    val downloaded by vm.isDownloaded.collectAsStateWithLifecycle()
    val colors = LocalKillaColors.current
    val track = state.currentTrack
    val isLoading = state.state == PlayerState.Loading
    val isPlaying = state.state == PlayerState.Playing

    Column(Modifier.fillMaxSize()) {
        KTopBar(
            title = "Now playing",
            onBack = onBack,
            actions = { TopBarTextAction("Queue", onOpenQueue) },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, top = 14.dp, end = 24.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val artworkShape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .shadow(24.dp, artworkShape, ambientColor = Color(0x30000000), spotColor = Color(0x30000000))
                    .clip(artworkShape)
                    .background(colors.surfaceAlt),
            ) {
                if (track != null) {
                    CachedImage(
                        url = track.artworkUrl,
                        fallbackUrl = track.artworkFallbackUrl,
                        modifier = Modifier.matchParentSize(),
                        maxPixels = 1280,
                    )
                }
            }

            Column(Modifier.padding(start = 2.dp, top = 4.dp, end = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KText(track?.title.orEmpty(), size = 21.sp, semibold = true, maxLines = 2)
                MutedText(track?.author.orEmpty(), size = 15.sp, maxLines = 1)
            }

            SeekSection(vm, state.durationMs)

            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    KIconButton(
                        KIcon.Shuffle, onClick = vm::toggleShuffle, tone = IconTone.Muted,
                        active = state.shuffle, description = "Shuffle",
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    KIconButton(KIcon.Previous, onClick = vm::previous, iconSize = 32.dp, description = "Previous")
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    val buttonShape = CircleShape
                    Box(
                        Modifier
                            .size(72.dp)
                            .shadow(16.dp, buttonShape, ambientColor = Color(0x4D2563EB), spotColor = Color(0x4D2563EB))
                            .clip(buttonShape)
                            .background(colors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = colors.onAccent,
                                strokeWidth = 3.dp,
                            )
                        } else {
                            KIconButton(
                                icon = if (isPlaying) KIcon.Pause else KIcon.Play,
                                onClick = vm::togglePlayPause,
                                tone = IconTone.OnAccent,
                                iconSize = 34.dp,
                                description = if (isPlaying) "Pause" else "Play",
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    KIconButton(KIcon.Next, onClick = vm::next, iconSize = 32.dp, description = "Next")
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    KIconButton(
                        icon = if (state.repeat == RepeatMode.One) KIcon.RepeatOne else KIcon.Repeat,
                        onClick = vm::cycleRepeat,
                        tone = IconTone.Muted,
                        active = state.repeat != RepeatMode.Off,
                        description = "Repeat",
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .cardSoft(20.dp)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                ActionCell(onClick = vm::showSpeedOptions) {
                    KText(
                        formatSpeed(state.speed),
                        modifier = Modifier.padding(top = 11.dp, bottom = 10.dp),
                        size = 15.sp,
                        semibold = true,
                        textAlign = TextAlign.Center,
                    )
                    CaptionText("Speed", textAlign = TextAlign.Center)
                }
                ActionCell {
                    KIconButton(KIcon.Timer, onClick = vm::showSleepTimerOptions, tone = IconTone.Muted, active = sleep.isActive, description = "Sleep timer")
                    CaptionText(
                        when {
                            !sleep.isActive -> "Sleep"
                            sleep.isEndOfTrack -> "End of track"
                            else -> TimeFormatter.format(sleep.remainingMs)
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
                ActionCell {
                    KIconButton(
                        if (liked) KIcon.HeartFilled else KIcon.Heart, onClick = vm::toggleLike,
                        tone = IconTone.Muted, active = liked, description = "Like",
                    )
                    CaptionText("Like", textAlign = TextAlign.Center)
                }
                ActionCell {
                    KIconButton(
                        if (downloaded || track?.isLocal == true) KIcon.Check else KIcon.Download, onClick = vm::download,
                        tone = IconTone.Muted, active = downloaded || track?.isLocal == true, description = "Download for offline",
                    )
                    CaptionText("Offline", textAlign = TextAlign.Center)
                }
                ActionCell {
                    KIconButton(KIcon.More, onClick = vm::showMore, tone = IconTone.Muted, description = "More options")
                    CaptionText("More", textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun RowScope.ActionCell(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun SeekSection(vm: PlayerViewModel, durationMs: Long) {
    val colors = LocalKillaColors.current
    val position by vm.positionMs.collectAsStateWithLifecycle()
    var dragging by remember { mutableStateOf<Float?>(null) }

    val maxSeconds = (durationMs / 1000f).coerceAtLeast(1f)
    val shownSeconds = (dragging ?: (position / 1000f)).coerceIn(0f, maxSeconds)
    val shownMs = (shownSeconds * 1000f).toLong()
    val remainingText = if (durationMs > 0) "-" + TimeFormatter.format(durationMs - shownMs) else "--:--"

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Slider(
            value = shownSeconds,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { vm.seek((it * 1000f).toLong()) }
                dragging = null
            },
            valueRange = 0f..maxSeconds,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.outline,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            CaptionText(TimeFormatter.format(shownMs), Modifier.weight(1f))
            CaptionText(remainingText, Modifier.weight(1f), textAlign = TextAlign.End)
        }
    }
}
