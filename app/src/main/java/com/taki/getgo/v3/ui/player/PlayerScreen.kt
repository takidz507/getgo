package com.taki.getgo.v3.ui.player

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.compose.ui.res.stringResource
import com.taki.getgo.R

/**
 * In-app player (Media3 / ExoPlayer), Phase 4.
 *
 * The player itself lives in [PlayerController] (owned by the
 * dashboard ViewModel), so this screen only borrows it: leaving
 * the screen keeps playback alive for the mini-player, and
 * entering picture-in-picture keeps the video visible. The
 * PlayerView is detached on dispose — the player is NOT released
 * here (the ViewModel owns that).
 *
 * Beta3: the speed control moved from the always-visible chips
 * row (0.5x–2x) into a ⋮ menu (YouTube-style list); the chips
 * row is gone — it was clipped at the right edge in portrait.
 * The file name moved into the top bar with an ellipsis (it
 * used to draw OVER the video in landscape, with no scrim, and
 * overlap the picture). The whole overlay (back / PiP / speed /
 * title) now hides and shows together with the PlayerView
 * controller, via its visibility listener — it no longer floats
 * over the video after the controls fade.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    controller: PlayerController,
    inPip: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by controller.state.collectAsState()
    // Synced with the PlayerView controller: the overlay is
    // visible exactly when the controller is.
    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { /* player stays alive for the mini-player */ }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = controller.player
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == View.VISIBLE
                        }
                    )
                }
            },
            update = { view -> view.player = controller.player },
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize()
        )
        if (!inPip && controlsVisible) {
            // Top bar: back, title (ellipsis, never over the
            // picture), PiP, speed menu. Hides with the controls.
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.v3_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    state.name,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEnterPip) {
                    Icon(
                        Icons.Filled.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.v3_pip),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Box {
                    IconButton(onClick = { speedMenuOpen = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.v3_speed),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false }
                    ) {
                        Text(
                            stringResource(R.string.v3_player_speed_title),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        PlayerController.SPEEDS.forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${speed}x") },
                                trailingIcon = {
                                    if (state.speed == speed) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null
                                        )
                                    }
                                },
                                onClick = {
                                    controller.setSpeed(speed)
                                    speedMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
            if (state.errorMessage != null) {
                Text(
                    state.errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp)
                )
            }
        }
    }
}
