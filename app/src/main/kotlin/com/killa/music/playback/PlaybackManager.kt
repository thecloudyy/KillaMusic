package com.killa.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.killa.music.data.DownloadService
import com.killa.music.data.ImageCacheService
import com.killa.music.data.LibraryService
import com.killa.music.data.SettingsService
import com.killa.music.data.SleepTimerService
import com.killa.music.model.MusicAppException
import com.killa.music.model.MusicErrorKind
import com.killa.music.model.PlayerState
import com.killa.music.model.RepeatMode
import com.killa.music.model.Track
import com.killa.music.util.ConnectivityMonitor
import com.killa.music.youtube.YouTubeService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random

/** Snapshot of everything the UI needs to render the player and the queue. */
data class PlaybackState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val state: PlayerState = PlayerState.Idle,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    val speed: Double = 1.0,
    val durationMs: Long = 0L,
) {
    val currentTrack: Track? get() = queue.getOrNull(currentIndex)
}

/**
 * Owns the queue (shuffle / repeat / editing) and drives a Media3 [ExoPlayer].
 * All methods must be called on the main thread.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackManager(
    private val context: Context,
    private val youTube: YouTubeService,
    private val settings: SettingsService,
    private val downloads: DownloadService,
    private val library: LibraryService,
    private val images: ImageCacheService,
    private val sleepTimer: SleepTimerService,
    private val connectivity: ConnectivityMonitor,
    private val httpClient: OkHttpClient,
) : RemoteControlPlayer.Controller {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    /** The player given to the media session; routes notification buttons into this manager. */
    val sessionPlayer: Player = RemoteControlPlayer(player, this)

    private val queue = mutableListOf<Track>()
    private val originalOrder = mutableListOf<Track>()
    private var currentIndex = -1
    private var playerState = PlayerState.Idle
    private var lastPositionMs = 0L
    private var durationMs = 0L
    private var isPrepared = false
    private var shuffle = false
    private var repeat = RepeatMode.Off
    private var speed = 1.0
    private var consecutiveFailures = 0
    private var isRecovering = false
    private var lastRecoveryAt = 0L
    private var loadJob: Job? = null
    private var positionJob: Job? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors: SharedFlow<String> = _errors

    val currentTrack: Track? get() = queue.getOrNull(currentIndex)

    init {
        player.addListener(
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) onPlayerEnded()
                }

                override fun onPlayerError(error: PlaybackException) {
                    onPlayerFailure()
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    syncWithPlayer(playWhenReady)
                }
            },
        )
        scope.launch { sleepTimer.elapsed.collect { pause() } }
    }

    // ---------------------------------------------------------------- playback entry points

    fun play(track: Track, trackList: List<Track>? = null) {
        val list = if (!trackList.isNullOrEmpty()) trackList.toMutableList() else mutableListOf(track)
        var index = list.indexOfFirst { it.id == track.id }
        if (index < 0) {
            list.add(0, track)
            index = 0
        }
        queue.clear()
        queue.addAll(list)
        originalOrder.clear()
        originalOrder.addAll(list)
        currentIndex = index
        if (shuffle) shuffleAroundCurrent()
        publish()
        load(currentIndex, 0L)
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        shuffle = true
        play(tracks[Random.nextInt(tracks.size)], tracks)
    }

    fun playQueueIndex(index: Int) {
        if (index in queue.indices) load(index, 0L)
    }

    fun togglePlayPause() {
        when (playerState) {
            PlayerState.Playing -> {
                pause()
                return
            }
            PlayerState.Loading -> return
            else -> Unit
        }
        if (queue.isEmpty()) return
        if (currentTrack == null) {
            load(0, 0L)
            return
        }
        if (isPrepared) {
            player.play()
            startPositionTimer()
            setState(PlayerState.Playing)
            return
        }
        // Nothing prepared (error, network drop, stop): reload and resume where we were.
        load(currentIndex, lastPositionMs)
    }

    fun pause() {
        if (playerState != PlayerState.Playing) return
        player.pause()
        lastPositionMs = safePosition()
        stopPositionTimer()
        setState(PlayerState.Paused)
        _positionMs.value = lastPositionMs
    }

    fun next() {
        val next = getNextIndex()
        if (next >= 0) load(next, 0L)
    }

    fun previous() {
        if (currentTrack == null) return
        val atStart = currentIndex == 0 && repeat != RepeatMode.All
        if (atStart || position > RESTART_THRESHOLD_MS) {
            seek(0L)
            return
        }
        val previous = if (currentIndex > 0) currentIndex - 1 else queue.size - 1
        load(previous, 0L)
    }

    fun seek(positionMs: Long) {
        val max = if (durationMs > 0) durationMs else Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, max)
        if (isPrepared) player.seekTo(target)
        lastPositionMs = target
        _positionMs.value = target
    }

    fun setSpeed(value: Double) {
        speed = value.coerceIn(0.5, 2.0)
        player.setPlaybackSpeed(speed.toFloat())
        publish()
    }

    fun setRepeat(mode: RepeatMode) {
        repeat = mode
        publish()
    }

    fun setShuffle(enabled: Boolean) {
        if (shuffle == enabled) return
        shuffle = enabled
        if (enabled) {
            originalOrder.clear()
            originalOrder.addAll(queue)
            shuffleRange(currentIndex + 1)
        } else {
            restoreOriginalOrder()
        }
        publish()
    }

    // ---------------------------------------------------------------- queue editing

    fun playNext(track: Track) {
        if (queue.isEmpty()) {
            play(track)
            return
        }
        queue.add(currentIndex + 1, track)
        val current = currentTrack
        val originalIndex = if (current == null) -1 else originalOrder.indexOfFirst { it === current }
        originalOrder.add((originalIndex + 1).coerceIn(0, originalOrder.size), track)
        publish()
    }

    fun addToQueue(track: Track) {
        if (queue.isEmpty()) {
            play(track)
            return
        }
        queue.add(track)
        originalOrder.add(track)
        publish()
    }

    fun removeFromQueue(index: Int) {
        if (index < 0 || index >= queue.size || index == currentIndex) return
        val removed = queue.removeAt(index)
        val originalIndex = originalOrder.indexOfFirst { it === removed }
        if (originalIndex >= 0) originalOrder.removeAt(originalIndex)
        if (index < currentIndex) currentIndex--
        publish()
    }

    fun moveInQueue(fromIndex: Int, toIndex: Int) {
        if (fromIndex < 0 || fromIndex >= queue.size || toIndex < 0 || toIndex >= queue.size || fromIndex == toIndex) {
            return
        }
        val item = queue.removeAt(fromIndex)
        queue.add(toIndex, item)
        when {
            currentIndex == fromIndex -> currentIndex = toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex--
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex++
        }
        if (!shuffle) {
            originalOrder.clear()
            originalOrder.addAll(queue)
        }
        publish()
    }

    fun clearUpcoming() {
        while (queue.size > currentIndex + 1) {
            val last = queue.removeAt(queue.size - 1)
            val originalIndex = originalOrder.indexOfFirst { it === last }
            if (originalIndex >= 0) originalOrder.removeAt(originalIndex)
        }
        publish()
    }

    // ---------------------------------------------------------------- remote (notification / headset) commands

    override fun onRemotePlay() {
        if (playerState != PlayerState.Playing) togglePlayPause()
    }

    override fun onRemotePause() = pause()

    override fun onRemoteNext() = next()

    override fun onRemotePrevious() = previous()

    override fun onRemoteSeek(positionMs: Long) = seek(positionMs)

    override fun onRemoteStop() {
        pause()
        player.stop()
        isPrepared = false // the next play reloads from the last position
    }

    // ---------------------------------------------------------------- loading

    private fun load(index: Int, startAtMs: Long): Job? {
        if (index !in queue.indices) return null
        ensureServiceConnected()
        loadJob?.cancel()
        currentIndex = index
        val track = queue[index]
        durationMs = track.durationMs
        lastPositionMs = startAtMs
        isPrepared = false
        stopPositionTimer()
        _positionMs.value = startAtMs
        setState(PlayerState.Loading)

        val job = scope.launch {
            try {
                player.pause() // stop the previous track immediately instead of after the network round-trip
                prepareTrack(track)
                isPrepared = true
                val nativeDuration = player.duration
                if (nativeDuration > 0) durationMs = nativeDuration
                player.setPlaybackSpeed(speed.toFloat())
                if (startAtMs > 0) player.seekTo(startAtMs)
                player.play()
                consecutiveFailures = 0
                startPositionTimer()
                setState(PlayerState.Playing)
                if (startAtMs == 0L) recordHistory(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleLoadFailure(e)
            }
        }
        loadJob = job
        return job
    }

    private suspend fun prepareTrack(track: Track) = coroutineScope {
        if (track.isLocal) {
            val artwork = Uri.parse("android.resource://${context.packageName}/${com.killa.music.R.drawable.bird_blue}")
            player.setMediaItem(buildMediaItem(track, Uri.parse(track.sourceUri!!), artwork))
            player.prepare()
            awaitReady()
            return@coroutineScope
        }
        val artwork = async { artworkUri(track) }

        downloads.initialize()
        val localPath = downloads.getLocalPath(track.id)
        if (localPath != null) {
            try {
                val item = buildMediaItem(track, Uri.fromFile(File(localPath)), artwork.await())
                player.setMediaItem(item)
                player.prepare()
                awaitReady()
                return@coroutineScope
            } catch (e: MusicAppException) {
                // Damaged local file: stream instead, unless we are offline.
                if (!connectivity.isOnline) throw e
            }
        }

        if (!connectivity.isOnline) {
            throw MusicAppException(
                "You're offline. Only downloaded tracks can be played without a connection.",
                MusicErrorKind.Network,
            )
        }
        val descriptor = youTube.getAudioStream(track.id, settings.streamingQuality)
        val stream = descriptor.stream
        val item = buildMediaItem(track, Uri.parse(stream.audioUrl), artwork.await())
        val source = ProgressiveMediaSource.Factory(createStreamDataSourceFactory(httpClient, stream))
            .createMediaSource(item)
        player.setMediaSource(source)
        player.prepare()
        awaitReady()
    }

    private suspend fun artworkUri(track: Track): Uri {
        val path = try {
            images.getImagePath(track.artworkUrl, track.artworkFallbackUrl)
        } catch (e: IOException) {
            null
        }
        return if (path != null) Uri.fromFile(File(path)) else Uri.parse(track.thumbnailUrl)
    }

    private fun buildMediaItem(track: Track, uri: Uri, artwork: Uri): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.author)
                    .setArtworkUri(artwork)
                    .build(),
            )
            .build()

    /** Suspends until the prepared media is ready to play; throws [MusicAppException] if preparing fails. */
    private suspend fun awaitReady() = suspendCancellableCoroutine<Unit> { continuation ->
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    player.removeListener(this)
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                player.removeListener(this)
                if (continuation.isActive) continuation.resumeWithException(toAppException(error))
            }
        }
        player.addListener(listener)
        continuation.invokeOnCancellation { player.removeListener(listener) }
        if (player.playbackState == Player.STATE_READY) {
            player.removeListener(listener)
            continuation.resume(Unit)
        }
    }

    private fun toAppException(error: PlaybackException): MusicAppException {
        val network = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        return if (network) {
            MusicAppException(
                "Network problem while loading the audio. Check your connection and try again.",
                MusicErrorKind.Network,
                error,
            )
        } else {
            MusicAppException(
                "Couldn't play this audio (${error.errorCodeName}).",
                MusicErrorKind.Playback,
                error,
            )
        }
    }

    private fun handleLoadFailure(error: Exception) {
        val app = error as? MusicAppException
        val message = app?.message ?: "${error::class.simpleName}: ${error.message}"
        consecutiveFailures++
        isPrepared = false
        stopPositionTimer()
        setState(PlayerState.Paused)
        _errors.tryEmit(message)
        // Skip dead tracks automatically, but never loop forever and never skip on network problems.
        if (app?.kind == MusicErrorKind.Unavailable && consecutiveFailures < MAX_CONSECUTIVE_SKIPS) {
            val next = getNextIndex()
            if (next >= 0 && next != currentIndex) load(next, 0L)
        }
    }

    private fun recordHistory(track: Track) {
        scope.launch {
            try {
                library.addToHistory(track)
            } catch (e: IOException) {
                // History is best-effort.
            } catch (e: MusicAppException) {
                // History is best-effort.
            }
        }
    }

    private fun ensureServiceConnected() {
        if (controllerFuture != null) return
        try {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            controllerFuture = MediaController.Builder(context, token).buildAsync()
        } catch (e: RuntimeException) {
            // Without the service the music still plays, just without a notification.
        }
    }

    // ---------------------------------------------------------------- player events

    private fun syncWithPlayer(playWhenReady: Boolean) {
        if (!isPrepared) return
        if (!playWhenReady && playerState == PlayerState.Playing) {
            // Paused from outside (audio focus loss, headset unplugged).
            lastPositionMs = safePosition()
            stopPositionTimer()
            setState(PlayerState.Paused)
            _positionMs.value = lastPositionMs
        } else if (playWhenReady && playerState == PlayerState.Paused) {
            // Resumed from outside (audio focus regained).
            startPositionTimer()
            setState(PlayerState.Playing)
        }
    }

    private fun onPlayerEnded() {
        if (playerState != PlayerState.Playing || !isPrepared) return
        if (sleepTimer.consumeEndOfTrack()) {
            finishAtStart()
            return
        }
        if (repeat == RepeatMode.One) {
            player.seekTo(0L)
            player.play()
            lastPositionMs = 0L
            return
        }
        val next = getNextIndex()
        if (next >= 0) load(next, 0L) else finishAtStart()
    }

    private fun onPlayerFailure() {
        if ((playerState != PlayerState.Playing && playerState != PlayerState.Paused) || currentTrack == null) return
        val wasPlaying = playerState == PlayerState.Playing
        isPrepared = false
        stopPositionTimer()

        // One automatic retry (fresh stream URL, same position) unless it keeps failing.
        val now = SystemClock.elapsedRealtime()
        val canRecover = wasPlaying && !isRecovering && connectivity.isOnline &&
            now - lastRecoveryAt > MIN_RECOVERY_INTERVAL_MS
        if (canRecover) {
            isRecovering = true
            lastRecoveryAt = now
            val job = load(currentIndex, lastPositionMs)
            if (job == null) isRecovering = false else job.invokeOnCompletion { isRecovering = false }
            return
        }
        setState(PlayerState.Paused)
        _errors.tryEmit(
            if (connectivity.isOnline) {
                "Playback stopped unexpectedly. Tap play to retry."
            } else {
                "Connection lost. Tap play to resume once you're back online."
            },
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun getNextIndex(): Int {
        if (queue.isEmpty()) return -1
        if (currentIndex + 1 < queue.size) return currentIndex + 1
        return if (repeat == RepeatMode.All) 0 else -1
    }

    private fun finishAtStart() {
        stopPositionTimer()
        lastPositionMs = 0L
        player.seekTo(0L)
        player.pause()
        setState(PlayerState.Paused)
        _positionMs.value = 0L
    }

    private val position: Long
        get() = if (isPrepared && (playerState == PlayerState.Playing || playerState == PlayerState.Paused)) {
            safePosition()
        } else {
            lastPositionMs
        }

    private fun safePosition(): Long = player.currentPosition.coerceAtLeast(0L)

    private fun setState(state: PlayerState) {
        playerState = state
        publish()
    }

    private fun publish() {
        _state.value = PlaybackState(
            queue = queue.toList(),
            currentIndex = currentIndex,
            state = playerState,
            shuffle = shuffle,
            repeat = repeat,
            speed = speed,
            durationMs = durationMs,
        )
    }

    private fun startPositionTimer() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                delay(POSITION_TICK_MS)
                if (playerState == PlayerState.Playing && isPrepared) {
                    lastPositionMs = safePosition()
                    _positionMs.value = lastPositionMs
                }
            }
        }
    }

    private fun stopPositionTimer() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun shuffleAroundCurrent() {
        if (currentIndex < 0 || queue.size < 2) return
        if (currentIndex != 0) {
            val current = queue.removeAt(currentIndex)
            queue.add(0, current)
            currentIndex = 0
        }
        shuffleRange(1)
    }

    private fun shuffleRange(start: Int) {
        for (i in queue.size - 1 downTo start + 1) {
            val j = Random.nextInt(start, i + 1)
            if (i != j) {
                val tmp = queue[i]
                queue[i] = queue[j]
                queue[j] = tmp
            }
        }
    }

    private fun restoreOriginalOrder() {
        val current = currentTrack
        val remaining = queue.toMutableList()
        val ordered = ArrayList<Track>(remaining.size)
        for (track in originalOrder) {
            val found = remaining.indexOfFirst { it === track }
            if (found >= 0) {
                ordered.add(track)
                remaining.removeAt(found)
            }
        }
        ordered.addAll(remaining) // anything added while shuffled that the snapshot didn't know about
        queue.clear()
        queue.addAll(ordered)
        currentIndex = if (current == null) -1 else maxOf(0, queue.indexOfFirst { it === current })
        originalOrder.clear()
        originalOrder.addAll(queue)
    }

    private companion object {
        const val MAX_CONSECUTIVE_SKIPS = 5
        const val RESTART_THRESHOLD_MS = 3_000L
        const val MIN_RECOVERY_INTERVAL_MS = 15_000L
        const val POSITION_TICK_MS = 500L
    }
}
