package com.taki.getgo.v3.ui.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The one in-app player for v3, owned by the dashboard ViewModel
 * (created there, released in onCleared). Hoisting it out of the
 * PlayerScreen is what makes the mini-player possible: the same
 * player keeps playing while the user is back on the dashboard,
 * and the PlayerScreen only borrows it through its PlayerView.
 *
 * No background audio service: playback stops when the dashboard
 * leaves (process death or explicit stop). Picture-in-picture
 * keeps the video visible; audio-only files keep playing in PiP
 * while the window is on screen.
 */
class PlayerController(context: Context) {

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update { it.copy(durationMs = player.duration.coerceAtLeast(0L)) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update {
                    it.copy(isPlaying = false, errorMessage = error.message ?: "Could not play this file.")
                }
            }
        })
        // Position ticker: 500ms while playing, so the mini-player
        // progress bar moves without waking the UI constantly.
        scope.launch {
            while (true) {
                delay(500)
                val s = _state.value
                if (s.isPlaying && s.uri != null) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.coerceAtLeast(0L)
                        )
                    }
                }
            }
        }
    }

    fun play(uri: Uri, name: String) {
        val current = _state.value
        if (current.uri == uri.toString()) {
            player.play()
            return
        }
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        _state.update {
            it.copy(uri = uri.toString(), name = name, errorMessage = null, positionMs = 0L)
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        player.setPlaybackSpeed(clamped)
        _state.update { it.copy(speed = clamped) }
    }

    fun stop() {
        player.stop()
        _state.update { PlayerState(inPip = _state.value.inPip) }
    }

    fun setInPip(value: Boolean) {
        _state.update { it.copy(inPip = value) }
    }

    fun release() {
        scope.cancel()
        player.release()
    }

    companion object {
        val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}

data class PlayerState(
    val uri: String? = null,
    val name: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val inPip: Boolean = false,
    val errorMessage: String? = null
) {
    val hasPlayer: Boolean get() = uri != null

    /** 0..1 fraction, or null when the duration is unknown. */
    val fraction: Float?
        get() = if (durationMs > 0) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}
