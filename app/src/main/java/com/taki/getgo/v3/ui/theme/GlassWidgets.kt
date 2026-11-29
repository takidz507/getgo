package com.taki.getgo.v3.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.v3.ui.dashboard.LibraryTab

/**
 * Phase 5 — Liquid Glass 2.0 widgets, built from the v3.0 mockup.
 *
 * The mockup's glass is: a translucent fill, a 1px light border
 * that is brighter at the top, a soft shadow, and a specular
 * highlight. When glass is OFF these fall back to plain solid
 * Material surfaces, so the toggle still means something.
 *
 * (Android lookalike: no real backdrop blur — layered
 * translucency + highlight, never a claim of Apple Liquid Glass.)
 */

/** The mockup's glass border: bright at the top, fading down. */
@Composable
fun glassBorderBrush(): Brush =
    Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.08f))
    )

/** Blue glass fill (the mockup's selected chip / Paste button). */
@Composable
fun blueGlassBrush(): Brush =
    Brush.verticalGradient(
        listOf(
            Color(0xFF5EA9E8).copy(alpha = 0.55f),
            GetGoBlue.copy(alpha = 0.5f),
            Color(0xFF1E6FB8).copy(alpha = 0.5f)
        )
    )

/** Neutral glass fill (unselected chips, cards, tab bar). */
@Composable
fun neutralGlassBrush(): Brush {
    val colors = MaterialTheme.colorScheme
    return Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.13f),
            colors.surface.copy(alpha = 0.5f)
        )
    )
}

/**
 * A fully-rounded glass pill. Selected = blue glass (the mockup's
 * "Video" chip / "Paste" button); unselected = neutral glass.
 */
@Composable
fun GlassPill(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val fill: Brush = when {
        !glass && selected -> Brush.verticalGradient(
            listOf(GetGoBlue.copy(alpha = 0.3f), GetGoBlue.copy(alpha = 0.3f))
        )
        !glass -> Brush.verticalGradient(listOf(colors.surface, colors.surface))
        selected -> blueGlassBrush()
        else -> neutralGlassBrush()
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), shape) else Modifier)
            .feedbackClickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * A NON-clickable glass chip for status text (e.g. "Queue: 2
 * pending"). Beta4: beta2 rendered the queue count as a GlassPill
 * with an empty onClick = {} — a button that did nothing when
 * tapped. A status indicator must not look like a button, so it
 * gets no clickable modifier at all.
 */
@Composable
fun GlassChip(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (glass) neutralGlassBrush() else Brush.verticalGradient(listOf(colors.surface, colors.surface)))
            .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/** Circular glass icon button (the mockup's pause / cancel). */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(shape)
            .background(if (glass) neutralGlassBrush() else Brush.verticalGradient(listOf(colors.surface, colors.surface)))
            .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), shape) else Modifier)
            .feedbackClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * The mockup's floating tab bar: one glass pill holding all four
 * tabs, the selected one a blue glass pill. Replaces the
 * full-width Material NavigationBar.
 *
 * Beta2: each tab takes an equal weight(1f) share of the bar and
 * stacks its icon above its label. beta1 used SpaceEvenly with
 * fixed-width horizontal items (~410dp of tabs in a 325dp bar):
 * SpaceEvenly clamps its negative spacing to 0, the items ran
 * contiguously, and the 4th (Playlists) overflowed and was clipped
 * away — while its wrapped label stretched the bar ~223dp tall
 * and squeezed the footer off the screen. Weights + vertical
 * items make all four tabs fit at any phone width.
 *
 * Beta5: the bar is hoisted to the activity and pinned to the
 * VERY bottom edge (full width, rounded top corners only, flat
 * bottom), so it is a real bottom bar, not a floating pill with
 * a footer under it. `selected` is nullable: null on the Home
 * destination (no tab is "current" there — Home is its own
 * screen, not the All list).
 *
 * Beta6: `selectedHome` marks the first tab (house icon, "All")
 * when the Home dashboard is showing — tapping it goes Home,
 * not to the All library list (that was beta5's trap: an empty
 * All list with no way back except the system Back button).
 */
@Composable
fun GlassTabBar(
    selectedHome: Boolean,
    selected: LibraryTab?,
    onTabChange: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom-tab-bar")
            .clip(shape)
            .background(if (glass) neutralGlassBrush() else Brush.verticalGradient(listOf(colors.surface, colors.surface)))
            .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), shape) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassTabItem(
            selected = selectedHome,
            onClick = { onTabChange(LibraryTab.ALL) },
            label = "All",
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            modifier = Modifier.weight(1f)
        )
        GlassTabItem(
            selected = selected == LibraryTab.VIDEOS,
            onClick = { onTabChange(LibraryTab.VIDEOS) },
            label = "Videos",
            icon = { Icon(Icons.Filled.Movie, contentDescription = null) },
            modifier = Modifier.weight(1f)
        )
        GlassTabItem(
            selected = selected == LibraryTab.AUDIO,
            onClick = { onTabChange(LibraryTab.AUDIO) },
            label = "Audio",
            icon = { Icon(Icons.Filled.Audiotrack, contentDescription = null) },
            modifier = Modifier.weight(1f)
        )
        GlassTabItem(
            selected = selected == LibraryTab.PLAYLISTS,
            onClick = { onTabChange(LibraryTab.PLAYLISTS) },
            label = "Playlists",
            icon = { Icon(Icons.Filled.PlaylistPlay, contentDescription = null) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GlassTabItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(
                        if (glass) blueGlassBrush()
                        else Brush.verticalGradient(
                            listOf(GetGoBlue.copy(alpha = 0.3f), GetGoBlue.copy(alpha = 0.3f))
                        )
                    )
                } else {
                    Modifier
                }
            )
            // Beta6.1: NO shadow on tab items. beta6's press
            // shadow rendered as a small dark square inside the
            // selected tab (translucent fill + shadow = hard-edged
            // rectangle under the icon). Scale + click only.
            .feedbackClickable(shape = RoundedCornerShape(20.dp), shadow = false, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon()
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            // Beta5: tab labels grow with the rest of the
            // dashboard text (13sp was small on device).
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = if (selected) Color.White else colors.onSurface
        )
    }
}

/**
 * Beta5: engraved (carved) lettering for the developer credit —
 * a light edge offset just below the main text, like letters cut
 * into glass. Used for the "Designed by Taki" credit in
 * Settings, where the dashboard footer moved in beta5.
 */
@Composable
fun EngravedText(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text,
            fontSize = fontSize,
            color = Color.White.copy(alpha = 0.22f),
            modifier = Modifier.offset(y = 1.dp)
        )
        Text(
            text,
            fontSize = fontSize,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}
