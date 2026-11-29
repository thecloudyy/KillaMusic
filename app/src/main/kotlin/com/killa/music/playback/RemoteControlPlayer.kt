package com.killa.music.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

/**
 * The player exposed to the media session (notification, lock screen, headset buttons).
 * Transport commands are routed to [Controller] so they use the app's own queue logic
 * instead of the single-item ExoPlayer playlist.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class RemoteControlPlayer(
    player: Player,
    private val controller: Controller,
) : ForwardingPlayer(player) {

    interface Controller {
        fun onRemotePlay()
        fun onRemotePause()
        fun onRemoteNext()
        fun onRemotePrevious()
        fun onRemoteSeek(positionMs: Long)
        fun onRemoteStop()
    }

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            )
            .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun play() = controller.onRemotePlay()

    override fun pause() = controller.onRemotePause()

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) controller.onRemotePlay() else controller.onRemotePause()
    }

    override fun stop() = controller.onRemoteStop()

    override fun seekToNext() = controller.onRemoteNext()

    override fun seekToNextMediaItem() = controller.onRemoteNext()

    override fun seekToPrevious() = controller.onRemotePrevious()

    override fun seekToPreviousMediaItem() = controller.onRemotePrevious()

    override fun seekTo(positionMs: Long) = controller.onRemoteSeek(positionMs)

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) = controller.onRemoteSeek(positionMs)

    override fun hasNextMediaItem(): Boolean = true

    override fun hasPreviousMediaItem(): Boolean = true
}
