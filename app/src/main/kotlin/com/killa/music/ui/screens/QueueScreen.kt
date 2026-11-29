package com.killa.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.killa.music.AppContainer
import com.killa.music.ui.components.CachedImage
import com.killa.music.ui.components.CaptionText
import com.killa.music.ui.components.IconTone
import com.killa.music.ui.components.KIcon
import com.killa.music.ui.components.KIconButton
import com.killa.music.ui.components.KText
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.SectionLabel
import com.killa.music.ui.components.TopBarTextAction
import com.killa.music.ui.components.cardSoft
import com.killa.music.ui.containerViewModel
import com.killa.music.ui.theme.LocalKillaColors

class QueueViewModel(container: AppContainer) : ViewModel() {
    private val playback = container.playback

    val state = playback.state

    fun moveUp(index: Int) = playback.moveInQueue(index, index - 1)

    fun moveDown(index: Int) = playback.moveInQueue(index, index + 1)

    fun remove(index: Int) = playback.removeFromQueue(index)

    fun play(index: Int) = playback.playQueueIndex(index)

    fun clearUpcoming() = playback.clearUpcoming()
}

@Composable
fun QueueScreen(onBack: () -> Unit) {
    val vm = containerViewModel { QueueViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = LocalKillaColors.current
    val current = state.currentTrack
    val first = state.currentIndex + 1
    val count = state.queue.size
    val upcomingIndices = if (first in 0 until count) (first until count).toList() else emptyList()

    Column(Modifier.fillMaxSize()) {
        KTopBar(
            title = "Queue",
            onBack = onBack,
            actions = { TopBarTextAction("Clear", vm::clearUpcoming) },
        )
        LazyColumn(Modifier.weight(1f)) {
            if (current != null) {
                item {
                    Column {
                        SectionLabel("Now playing", top = 14.dp)
                        Row(
                            Modifier
                                .padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                                .fillMaxWidth()
                                .cardSoft()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(width = 96.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface),
                            ) {
                                CachedImage(current.thumbnailUrl, Modifier.matchParentSize(), maxPixels = 400)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                KText(current.title, semibold = true, color = colors.accent, maxLines = 2)
                                CaptionText(current.author, maxLines = 1)
                            }
                        }
                        SectionLabel("Next up", top = 18.dp, bottom = 6.dp)
                    }
                }
            } else {
                item { SectionLabel("Next up", top = 18.dp, bottom = 6.dp) }
            }

            if (upcomingIndices.isEmpty()) {
                item {
                    EmptyHint(
                        "Nothing queued next. Use “Play next” or “Add to queue” from any ⋮ menu.",
                        vertical = 36.dp,
                    )
                }
            } else {
                itemsIndexed(upcomingIndices) { _, index ->
                    val track = state.queue[index]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.play(index) }
                            .padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(width = 80.dp, height = 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceAlt),
                        ) {
                            CachedImage(track.thumbnailUrl, Modifier.matchParentSize(), maxPixels = 320)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            KText(track.title, size = 14.sp, semibold = true, maxLines = 2)
                            CaptionText(track.author, maxLines = 1)
                        }
                        if (index > first) {
                            KIconButton(KIcon.ArrowUp, onClick = { vm.moveUp(index) }, tone = IconTone.Muted, iconSize = 20.dp, description = "Move up")
                        }
                        if (index < count - 1) {
                            KIconButton(KIcon.ArrowDown, onClick = { vm.moveDown(index) }, tone = IconTone.Muted, iconSize = 20.dp, description = "Move down")
                        }
                        KIconButton(KIcon.Close, onClick = { vm.remove(index) }, tone = IconTone.Muted, iconSize = 20.dp, description = "Remove from queue")
                    }
                }
            }
        }
    }
}
