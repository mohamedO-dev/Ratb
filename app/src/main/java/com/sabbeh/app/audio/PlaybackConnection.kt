package com.sabbeh.app.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sabbeh.domain.audio.RepeatAction
import com.sabbeh.domain.audio.RepeatController
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackError {
    CONNECTION_FAILED,
    PLAYBACK_FAILED
}

data class PlaybackRequest(
    val zekrId: String,
    val uri: Uri,
    val title: String,
    val artist: String,
    val targetRepeats: Int,
    val speed: Float
)

data class PlaybackState(
    val isConnected: Boolean = false,
    val isPreparing: Boolean = false,
    val isPlaying: Boolean = false,
    val currentZekrId: String? = null,
    val completedRepeats: Int = 0,
    val targetRepeats: Int = 1,
    val error: PlaybackError? = null
) {
    val isComplete: Boolean
        get() = currentZekrId != null && completedRepeats >= targetRepeats
}

/**
 * Owns the app's single media controller and repeat state.
 *
 * Repeating is done on the current media item (the media session queue remains
 * one item per zekr). The player uses REPEAT_MODE_OFF; on completion we seek to
 * zero and restart until the requested count is reached. This keeps next/previous
 * media controls meaningful for the queue that M8 will build on.
 */
@Singleton
class PlaybackConnection
@Inject
constructor(
    @param:ApplicationContext private val context: Context
) {
    private val repeatController = RepeatController()
    private val controllerReady = CompletableDeferred<MediaController>()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_IDLE -> _state.update {
                    it.copy(isPreparing = false, isPlaying = false)
                }
                Player.STATE_BUFFERING -> _state.update { it.copy(isPreparing = true) }
                Player.STATE_READY -> _state.update { it.copy(isPreparing = false) }
                Player.STATE_ENDED -> handlePlaybackCompleted()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPreparing = false,
                    isPlaying = false,
                    error = PlaybackError.PLAYBACK_FAILED
                )
            }
        }
    }

    init {
        connect()
    }

    suspend fun play(request: PlaybackRequest) {
        val mediaController = try {
            controllerReady.await()
        } catch (_: Exception) {
            _state.update { it.copy(error = PlaybackError.CONNECTION_FAILED) }
            return
        }

        repeatController.reset(request.targetRepeats)
        _state.value = PlaybackState(
            isConnected = true,
            isPreparing = true,
            currentZekrId = request.zekrId,
            completedRepeats = 0,
            targetRepeats = repeatController.targetRepeats
        )

        val mediaItem = MediaItem.Builder()
            .setUri(request.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(request.title)
                    .setArtist(request.artist)
                    .build()
            )
            .build()

        mediaController.setMediaItem(mediaItem)
        mediaController.setPlaybackSpeed(request.speed)
        mediaController.prepare()
        mediaController.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun resume() {
        val mediaController = controller ?: return
        if (_state.value.currentZekrId == null) return
        if (repeatController.isComplete) {
            repeatController.reset()
            _state.update {
                it.copy(completedRepeats = 0, targetRepeats = repeatController.targetRepeats)
            }
            mediaController.seekTo(0)
        } else if (mediaController.playbackState == Player.STATE_ENDED) {
            mediaController.seekTo(0)
        }
        mediaController.play()
    }

    fun stop() {
        controller?.run {
            pause()
            stop()
            clearMediaItems()
        }
        repeatController.reset()
        _state.value = PlaybackState(
            isConnected = _state.value.isConnected,
            targetRepeats = repeatController.targetRepeats
        )
    }

    fun setTargetRepeats(targetRepeats: Int) {
        repeatController.updateTarget(targetRepeats)
        _state.update { it.copy(targetRepeats = repeatController.targetRepeats) }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
    }

    private fun handlePlaybackCompleted() {
        val mediaController = controller ?: return
        if (_state.value.currentZekrId == null) return

        val action = repeatController.onPlaybackCompleted()
        _state.update {
            it.copy(
                completedRepeats = repeatController.completedRepeats,
                targetRepeats = repeatController.targetRepeats,
                isPlaying = action == RepeatAction.REPLAY
            )
        }

        if (action == RepeatAction.REPLAY) {
            mediaController.seekTo(0)
            mediaController.play()
        } else {
            mediaController.pause()
        }
    }

    private fun connect() {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    controller = mediaController
                    mediaController.addListener(listener)
                    controllerReady.complete(mediaController)
                    _state.update { it.copy(isConnected = true) }
                }.onFailure { error ->
                    controllerReady.completeExceptionally(error)
                    _state.update {
                        it.copy(error = PlaybackError.CONNECTION_FAILED)
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }
}
