package com.taki.getgo.v3.ui.theme

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.taki.getgo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Beta6: UI sounds + press depth.
 *
 * Taqi: button taps feel dead — add a subtle press animation and
 * a soft click sound, "بسيط جدا" (very subtle), giving a depth
 * feel. The toggle lives in Settings (default ON).
 *
 * Sound: SoundPool with USAGE_ASSISTANCE_SONIFICATION, so the
 * click follows the system sound-effects stream and stays silent
 * in silent / vibrate mode. Quiet volume (0.2). The player reads
 * the toggle live from SettingsStore, so flipping the switch
 * takes effect immediately.
 */
interface UiSounds {
    fun click()

    /** No-op for previews and tests (no SoundPool there). */
    object Silent : UiSounds {
        override fun click() {}
    }
}

class SoundPoolUiSounds(
    context: Context,
    private val enabled: StateFlow<Boolean>,
    private val volume: StateFlow<Float> = MutableStateFlow(VOLUME)
) : UiSounds {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val soundId: Int = pool.load(context.applicationContext, R.raw.click_soft, 1)

    override fun click() {
        if (!enabled.value) return
        val vol = volume.value.coerceIn(0f, 1f)
        if (vol <= 0f) return
        runCatching { pool.play(soundId, vol, vol, 1, 0, 1f) }
    }

    fun release() {
        runCatching { pool.release() }
    }

    companion object {
        private const val VOLUME = 0.2f
    }
}

val LocalUiSounds = compositionLocalOf<UiSounds> { UiSounds.Silent }

/**
 * Subtle press feedback for the main buttons: while held, the
 * button presses inward (scale ~0.97) and its shadow drops, as
 * if sinking into the glass; on release the soft click plays.
 * Replaces plain clickable on the glass widgets — the scale IS
 * the feedback, so indication is null (a ripple would fight it
 * on glass). Keep it very subtle: this is a depth feel, not a
 * bounce.
 *
 * Beta6.1: `shadow = false` for the tab bar. beta6 put this
 * feedback (with its 4dp shadow) on the tab items, and the
 * shadow rendered as a small dark square inside the selected
 * tab — the tab's own fill is translucent, so the shadow showed
 * through as a hard-edged rectangle under the icon. Tabs get
 * the scale + click only, no shadow.
 *
 * Glass build: `interactionSource` lets a caller share the
 * pressed state — the press-glow halo (see pressGlow in
 * GlassWidgets.kt) reads the same source, so the halo and the
 * scale agree about when the finger is down. Null (default)
 * keeps the old behaviour: an internal source.
 */
@Composable
fun Modifier.feedbackClickable(
    shape: Shape = RoundedCornerShape(50),
    enabled: Boolean = true,
    shadow: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier {
    val sounds = LocalUiSounds.current
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioMediumBouncy
        ),
        label = "press-scale"
    )
    return this
        .then(if (shadow) Modifier.shadow(if (pressed && enabled) 1.dp else 4.dp, shape) else Modifier)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            sounds.click()
            onClick()
        }
}
