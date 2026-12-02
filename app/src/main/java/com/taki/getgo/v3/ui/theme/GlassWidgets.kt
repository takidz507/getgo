package com.taki.getgo.v3.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import kotlin.math.roundToInt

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
        listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.15f))
    )

/** Accent glass fill (the mockup's selected chip / Paste button). Beta3: reads the palette, so the glass follows the accent hue. */
@Composable
fun blueGlassBrush(): Brush {
    val palette = LocalAccent.current
    return Brush.verticalGradient(
        listOf(
            palette.skyLight.copy(alpha = 0.78f),
            palette.main.copy(alpha = 0.68f),
            palette.deep.copy(alpha = 0.66f)
        )
    )
}

/** Neutral glass fill (unselected chips, cards, tab bar). */
@Composable
fun neutralGlassBrush(): Brush {
    val colors = MaterialTheme.colorScheme
    return Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.22f),
            colors.surface.copy(alpha = 0.62f)
        )
    )
}

/**
 * THE shared frosted-glass fill for the big surfaces — the tab
 * bar pill, the glass cards (link field, progress cards,
 * Settings sections, mini-player, recent rows) — so the whole
 * app reads as one design language, not scattered effects: the
 * surface colour at ~80% alpha, brighter at the top, so content
 * shows faintly behind it and it never washes out. The thin
 * border + top highlight come from [glassBorderBrush] (cards
 * add their own specular line). `strength` scales the alphas
 * for the subtle variant (the top app bar frost runs at 0.55).
 * Small controls (pills, chips, circle buttons) keep their
 * lighter neutral glass — same language, lighter fill.
 */
@Composable
fun frostedGlassBrush(strength: Float = 1f): Brush {
    val colors = MaterialTheme.colorScheme
    return Brush.verticalGradient(
        listOf(
            colors.surface.copy(alpha = (0.86f * strength).coerceIn(0f, 1f)),
            colors.surface.copy(alpha = (0.74f * strength).coerceIn(0f, 1f))
        )
    )
}

/**
 * Press glow ("bloom"): a soft radial halo in [color] drawn
 * BEHIND the element carrying this modifier, while [interactionSource]
 * reports pressed. The halo spills OUTSIDE the element's bounds —
 * apply this to a wrapper OUTSIDE any .clip() in the chain, or
 * the clip eats the halo. Cheap on purpose: one radial gradient,
 * no blur pass, no per-frame work — only the alpha animates.
 * The colour always comes from the caller's accent, never a
 * hardcoded hue.
 */
@Composable
fun Modifier.pressGlow(
    interactionSource: MutableInteractionSource,
    color: Color,
    enabled: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = tween(150),
        label = "press-glow-alpha"
    )
    return this.drawBehind {
        if (alpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = 0.65f * alpha),
                        color.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = size.maxDimension * 1.05f
                )
            )
        }
    }
}

/**
 * A fully-rounded glass pill. Selected = blue glass (the mockup's
 * "Video" chip / "Paste" button); unselected = neutral glass.
 *
 * Glass build: pressing the pill also lights a soft accent halo
 * around it (pressGlow) — the halo lives on a wrapper outside
 * the clip, driven by the same interaction source as the click,
 * so halo and press scale agree about the finger.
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
    val interactionSource = remember { MutableInteractionSource() }
    val glowColor = LocalAccent.current.main
    Box(
        modifier = modifier.pressGlow(interactionSource, glowColor, enabled = enabled)
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(fill)
                .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), shape) else Modifier)
                .feedbackClickable(enabled = enabled, interactionSource = interactionSource, onClick = onClick)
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
 * The floating glass pill tab bar — GetGo's own code, built
 * from the reference LOOK only (a floating frosted pill with a
 * sliding glass disc and a finger-following glow):
 *
 * - A fully rounded pill floating above the content: 16dp side
 *   margins, 12dp bottom margin, a frosted fill (surface colour
 *   at ~70% alpha, so it never washes out), a thin border with a
 *   lighter top edge. Content shows faintly behind it.
 * - Selection is a separate glass "lens" that MORPHS by
 *   position (the reference's behaviour, as the user
 *   described it): it is the SAME SIZE on every tab (~88 dp
 *   wide x ~72 dp tall, fitting the bar) — the middle tabs
 *   used to be a smaller square and the inconsistency read
 *   as a bug. What morphs is the corner radius: soft 14 dp
 *   in the middle, and at the first or last tab the outer
 *   side CONFORMS to the bar's rounded end — its outer
 *   corners take the bar's end-cap radius — so it matches
 *   the edge instead of poking past it. The shape is driven
 *   by the lens centre position (spring-animated), so the
 *   transition is continuous, never a jump. Its fill is
 *   NEARLY CLEAR — in the reference's spirit its tint is
 *   only a whisper of white (~6% there) plus a light accent
 *   wash here, so the bar beneath shows through it and it
 *   never reads as a solid coloured shape — with a bright
 *   rim and a top sheen doing the glass work. It glides
 *   from tab to tab on a quick spring (stiffness 1000,
 *   damping 0.82 — the reference's numbers, ~1% overshoot)
 *   and, like the reference, stretches with its real speed
 *   while it travels (up to +26% wide, a third of that
 *   flatter) and MAGNIFIES subtly as it moves (the liquid-
 *   glass zoom, ~1.08x), then settles back on arrival —
 *   that stretch + zoom is what makes the glide read as
 *   moving glass. The static tab pill is gone: only the
 *   lens marks the selection. The icon inside the lens is
 *   white; the selected label is white too (the reference
 *   lights the lit tab's icon and name in the glow's colour
 *   — blue-on-blue was unreadable on device).
 * - A soft accent "bloom" (radial halo) rests behind the
 *   lens: a tight 30 dp ellipse, flattened 0.8 so it stays
 *   inside the bar, heart at ~55% of the accent, dimming to
 *   75% size mid-glide and full at rest; it follows the
 *   finger while scrubbing.
 * - Drag along the bar scrubs the selection: lens + bloom follow
 *   the finger; releasing over a tab selects it. The tab under
 *   the finger pops to ~1.3x with an overshoot spring; the whole
 *   bar breathes to ~1.06x on a spring while dragging; a light
 *   haptic ticks on select and when the finger passes a tab.
 *
 * Cheap on purpose: no backdrop blur, no per-frame re-blur —
 * layered translucency + one radial gradient, over mostly static
 * content. When glass is OFF the pill is a solid surface and the
 * lens is the accent at full strength (still translucent enough
 * to read as glass, never a flat sticker).
 *
 * Beta5 note (kept): `selected` is nullable — null on the Home
 * destination (no tab is "current" there). `selectedHome` marks
 * the first tab (house icon, "All") when the Home dashboard is
 * showing — tapping it goes Home, not to the All library list.
 */

// The lens glide spring (the reference's numbers: stiffness
// 1000, damping 0.82 — a quick glide with only ~1% overshoot
// as it lands). Shared as a constant so the behaviour test
// verifies the EXACT spec wired into the bar, not a copy of it.
val LensGlideSpring = spring<Offset>(
    stiffness = 1000f,
    dampingRatio = 0.82f
)

@Composable
fun GlassTabBar(
    selectedHome: Boolean,
    selected: LibraryTab?,
    onTabChange: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    val palette = LocalAccent.current
    val haptics = LocalHapticFeedback.current
    val sounds = LocalUiSounds.current
    val density = LocalDensity.current

    // The four tabs in strip order. ALL is index 0 (Home).
    val tabDefs = listOf(
        Triple(LibraryTab.ALL, "All", Icons.Filled.Home),
        Triple(LibraryTab.VIDEOS, "Videos", Icons.Filled.Movie),
        Triple(LibraryTab.AUDIO, "Audio", Icons.Filled.Audiotrack),
        Triple(LibraryTab.PLAYLISTS, "Playlists", Icons.Filled.PlaylistPlay)
    )
    val selectedIndex = when {
        selectedHome -> 0
        selected == LibraryTab.VIDEOS -> 1
        selected == LibraryTab.AUDIO -> 2
        selected == LibraryTab.PLAYLISTS -> 3
        else -> 0
    }

    // Bar size in px, measured from the bar itself. The lens is
    // positioned from the bar's own geometry (arithmetic tab
    // centres), never from window coordinates — measured icon
    // centres went stale across destinations and once parked
    // the lens past the bar's right edge (Playlists screenshot:
    // a half-disc clipped at the edge).
    //
    // MORPH: the lens is NOT one fixed shape. At rest on a
    // middle tab it is the SAME SIZE as at the ends
    // (~88 dp wide x ~72 dp tall, fitting the bar);
    // as it slides to the first or last tab its outer side
    // CONFORMS to the bar's rounded end — it widens to the
    // bar's edge and its outer corners take the bar's end-cap
    // radius — so it matches the edge instead of poking past
    // it. The shape is driven by the lens centre position
    // (spring-animated), so the transition is continuous,
    // never a jump. (A fixed circle was tried twice — vc 37
    // too small, vc 38's 1.3x a giant opaque blob on device —
    // and a fixed pill was superseded by this morph.)
    var barWidthPx by remember { mutableStateOf(0f) }
    var barHeightPx by remember { mutableStateOf(0f) }

    // Tab geometry, derived from the bar's own width: the row
    // is 8dp padding + 4 equal weighted tabs + 4dp gaps, so the
    // centres are arithmetic — no measured positions to go
    // stale. The tab CELL centre (not the icon centre) is the
    // lens target.
    fun tabWidthPx(): Float {
        if (barWidthPx <= 0f) return 0f
        val pad = with(density) { 8.dp.toPx() }
        val gap = with(density) { 4.dp.toPx() }
        return (barWidthPx - 2 * pad - 3 * gap) / tabDefs.size
    }

    fun tabCenterX(index: Int): Float {
        val pad = with(density) { 8.dp.toPx() }
        val gap = with(density) { 4.dp.toPx() }
        val tabW = tabWidthPx()
        return pad + index * (tabW + gap) + tabW / 2f
    }

    fun indexForX(x: Float): Int {
        if (barWidthPx <= 0f) return selectedIndex
        val pad = with(density) { 8.dp.toPx() }
        val gap = with(density) { 4.dp.toPx() }
        val tabW = tabWidthPx()
        return (((x - pad) / (tabW + gap)).toInt()).coerceIn(0, tabDefs.size - 1)
    }

    // Morph factor for a centre x: 1 at the end-tab centres,
    // 0 at/beyond the second tab's centre — a smooth ramp
    // between the two, so the shape morphs continuously as
    // the lens travels.
    fun endFactorFor(x: Float): Float {
        if (barWidthPx <= 0f) return 0f
        val endDist = tabCenterX(0)
        val midDist = tabCenterX(1)
        val dEnd = minOf(x, barWidthPx - x)
        return ((midDist - dEnd) / (midDist - endDist)).coerceIn(0f, 1f)
    }

    // The lens size: the SAME on every tab — the edge-tab
    // size (~88 dp wide x ~72 dp tall, fitting the bar).
    // The middle tabs used to be a smaller square and the
    // inconsistency read as a bug, so size no longer morphs;
    // only the corner radius morphs (soft 14 dp in the
    // middle, fully round outer side at the ends). `factor`
    // is kept so the call sites stay unchanged.
    fun lensWidthFor(factor: Float): Float {
        return 2f * (tabCenterX(0) - with(density) { 2.dp.toPx() })
    }

    fun lensHeightFor(factor: Float): Float {
        return if (barHeightPx > 0f) barHeightPx - with(density) { 4.dp.toPx() } else with(density) { 68.dp.toPx() }
    }

    // Scrub-drag state: the finger's x (pill-local px) while
    // dragging, and the tab under it. Null when not dragging.
    var dragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableStateOf<Float?>(null) }
    var hoveredIndex by remember { mutableStateOf<Int?>(null) }

    // The lens follows the hovered tab while scrubbing and the
    // selected tab otherwise. While dragging, the target is the
    // finger itself (clamped to the pill), so the lens trails
    // the finger and snaps onto the tab on release. The raw
    // target comes first (unclamped): the clamp bound depends
    // on the morph AT the target — the bound is the tightest
    // correct one for the destination — so the lens can never
    // be asked to sit past either end. Its vertical centre is
    // the pill's vertical centre — the tab cell centre. The
    // centre is rounded to whole pixels for the offset, with
    // 1 physical px of headroom, so rounding alone can never
    // push the lens edge 1 px past the pill.
    val activeIndex = hoveredIndex ?: selectedIndex
    val lensCenterY = if (barHeightPx > 0f) barHeightPx / 2f else with(density) { 35.dp.toPx() }
    val rawTargetX = if (dragging && dragX != null) dragX!! else tabCenterX(activeIndex)
    val targetHalfW = lensWidthFor(endFactorFor(rawTargetX)) / 2f
    val lensMinX = targetHalfW + 1f
    val lensMaxX = (barWidthPx - targetHalfW - 1f).coerceAtLeast(lensMinX)
    val lensTarget = Offset(rawTargetX.coerceIn(lensMinX, lensMaxX), lensCenterY)
    val lensCenterRaw by animateOffsetAsState(
        targetValue = lensTarget,
        // The reference's glide spring: stiffness 1000,
        // damping 0.82 — a quick glide with only ~1% overshoot
        // as it lands. (The old MediumLow/LowBouncy spring was
        // slow and wobbly, and its overshoot got chopped by the
        // clamp, so the glide read as a jump, not a glide.)
        animationSpec = LensGlideSpring,
        label = "lens-center"
    )
    // Clamp the ANIMATED value too: a bouncy spring overshoots
    // its target, and that overshoot once parked the lens past
    // the bar's right edge. The lens can never render outside
    // the pill horizontally, mid-flight or at rest.
    val lensCenter = Offset(
        lensCenterRaw.x.coerceIn(lensMinX, lensMaxX),
        lensCenterRaw.y
    )

    // The SHAPE, driven by the ANIMATED centre — so it morphs
    // continuously through the glide (spring-smoothed), never
    // jumping when the target changes. At rest in the middle
    // the lens is the small square; at the ends it is wide and
    // tall with its outer side fully round, hugging the bar's
    // end cap. Which side is "outer" flips at the bar's
    // midpoint, where the factor is 0 and both sides are the
    // same soft radius — so the flip is invisible.
    val morph = endFactorFor(lensCenterRaw.x)
    val atLeftEnd = lensCenterRaw.x < barWidthPx / 2f
    val lensW = lensWidthFor(morph)
    val lensH = lensHeightFor(morph)
    val outerR = lensH / 2f
    val innerR = with(density) { 14.dp.toPx() }
    val leftR = if (atLeftEnd) innerR + (outerR - innerR) * morph else innerR
    val rightR = if (!atLeftEnd) innerR + (outerR - innerR) * morph else innerR
    val lensShape = RoundedCornerShape(
        topStart = with(density) { leftR.toDp() },
        topEnd = with(density) { rightR.toDp() },
        bottomEnd = with(density) { rightR.toDp() },
        bottomStart = with(density) { leftR.toDp() }
    )

    // Glide stretch + MAGNIFICATION (the reference: the lens
    // stretches with its real speed — up to +26% wider, a
    // third of that flatter — and magnifies ~1.12x in flight,
    // the liquid-glass zoom). While the lens is still
    // travelling (>3 px from its target) it swells over
    // ~90–120 ms (the grow) and relaxes over ~140 ms once it
    // lands (the settle). Both are capped by the room at the
    // destination, so the stretched, magnified lens can never
    // poke past the bar's ends — the reference notes the same
    // poke and caps its stretch by the distance covered.
    // Together, stretch + zoom are what make the glide read
    // as moving GLASS; without them the lens is just a sticker
    // sliding along the bar.
    val gliding = kotlin.math.abs(lensCenterRaw.x - lensTarget.x) > 3f
    val roomCap = (minOf(lensTarget.x, barWidthPx - lensTarget.x) / (lensW / 2f).coerceAtLeast(1f)).coerceAtLeast(1f)
    val magnifyTarget = if (gliding) minOf(1.08f, roomCap) else 1f
    val lensMagnify by animateFloatAsState(
        targetValue = magnifyTarget,
        animationSpec = tween(if (gliding) 90 else 140),
        label = "lens-magnify"
    )
    val stretchCap = ((roomCap / magnifyTarget) - 1f).coerceIn(0f, 0.26f)
    val lensStretch by animateFloatAsState(
        targetValue = if (gliding) stretchCap else 0f,
        animationSpec = tween(if (gliding) 120 else 140),
        label = "lens-stretch"
    )

    // Bloom (the reference's glow): a tight halo behind the
    // lens — 30 dp radius (not the old 88 dp wash), flattened
    // to 0.8 so the ellipse stays inside the bar, heart at
    // ~55% of the accent. It dims to 75% size mid-glide and
    // is full at rest, and it follows the finger while
    // scrubbing (the draw below reads lensCenter, which is
    // the animated, finger-following position).
    val bloomSwell by animateFloatAsState(
        targetValue = if (dragging || gliding) 0.75f else 1f,
        animationSpec = tween(200),
        label = "bloom-swell"
    )

    // The whole bar breathes slightly while scrubbing.
    val barScale by animateFloatAsState(
        targetValue = if (dragging) 1.06f else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioMediumBouncy
        ),
        label = "bar-breath"
    )

    // Frosted pill fill: the ONE shared frost (see
    // frostedGlassBrush) — surface at ~70% alpha, so the bar
    // reads as frosted glass over the content and never washes
    // out. Solid surface when glass is off.
    val barFill: Brush = if (glass) frostedGlassBrush() else {
        Brush.verticalGradient(listOf(colors.surface, colors.surface))
    }
    // The lens fill: NEARLY CLEAR, in the reference's spirit
    // (its tint is white at ~6% — the glass read comes from
    // the rim, the sheen and the refraction, not from colour).
    // A whisper of white plus a light accent wash, so the bar
    // beneath shows through the disc and it never reads as a
    // solid coloured circle. The old 0.72–0.80 accent gradient
    // was the blue blob on device. Slightly stronger when
    // glass is off so the selection still reads on a solid bar.
    val lensFill: Brush = if (glass) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                palette.main.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                palette.skyLight.copy(alpha = 0.55f),
                palette.main.copy(alpha = 0.55f),
                palette.deep.copy(alpha = 0.55f)
            )
        )
    }
    val pillShape = RoundedCornerShape(50)

    // Outer wrapper: the floating margins (16dp sides, 12dp
    // bottom). The caller's modifier (navigationBarsPadding from
    // the activity) applies here, outside the margins.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
    ) {
        // The bar itself. NOTE: nothing here is clipped except
        // the pill BACKGROUND (the first child). The lens is a
        // sibling of the background, not a child of a clipped
        // box — the disc must stay a perfect circle, and a
        // clipped parent would slice it. Draw order:
        // background, lens, tabs.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bottom-tab-bar")
                // The bloom is drawn on the unclipped bar, so
                // the halo spills outside the pill freely. A
                // tight 30 dp ellipse (flattened 0.8), heart at
                // ~55% of the accent, dimmed mid-glide — the
                // reference's numbers.
                .drawBehind {
                    val r = 30.dp.toPx() * bloomSwell
                    val heart = 0.55f * bloomSwell
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.main.copy(alpha = heart),
                                palette.main.copy(alpha = heart * 0.55f),
                                palette.main.copy(alpha = 0f)
                            ),
                            center = lensCenter,
                            radius = r
                        ),
                        topLeft = Offset(lensCenter.x - r, lensCenter.y - r * 0.8f),
                        size = Size(2 * r, 2 * r * 0.8f)
                    )
                }
                .graphicsLayer {
                    scaleX = barScale
                    scaleY = barScale
                }
                .onSizeChanged {
                    barWidthPx = it.width.toFloat()
                    barHeightPx = it.height.toFloat()
                }
                .pointerInput(tabDefs, barWidthPx, selectedIndex) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragX = offset.x
                            hoveredIndex = indexForX(offset.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            dragX = change.position.x
                            val idx = indexForX(change.position.x)
                            if (idx != hoveredIndex) {
                                hoveredIndex = idx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val idx = hoveredIndex
                            dragging = false
                            dragX = null
                            hoveredIndex = null
                            if (idx != null && idx != selectedIndex) {
                                sounds.click()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTabChange(tabDefs[idx].first)
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            dragX = null
                            hoveredIndex = null
                        }
                    )
                }
        ) {
            // Pill background: the ONLY clipped layer — the
            // frosted fill + border. matchParentSize (not
            // fillMaxSize): the bar is wrap-content, so a
            // fillMaxSize child would blow it up to the full
            // window height; matchParentSize takes the size the
            // tab row gives the bar instead.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(pillShape)
                    .background(barFill)
                    .then(if (glass) Modifier.border(1.dp, glassBorderBrush(), pillShape) else Modifier)
            )
            // The lens: a separate glass layer behind the tabs,
            // gliding on its spring. It never intercepts touches
            // — the tab row above it owns the taps. It lives in
            // a zero-size anchor so its size does not stretch
            // the bar; its offset is pill-local. Its size and
            // corner radii morph with its position (see the
            // MORPH block above); the zoom + stretch scale it
            // about its own centre.
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        // The offset IS the lens centre: the
                        // zero-size anchor centres its oversized
                        // child, so the lens centre lands on
                        // this point (verified: with the old
                        // "- discPx/2" the lens sat half a
                        // radius too far left/up, boundsInRoot
                        // (201,0,300,39) for a (283.6,38) centre).
                        .offset {
                            IntOffset(
                                lensCenter.x.roundToInt(),
                                lensCenter.y.roundToInt()
                            )
                        }
                        // requiredSize (not size): the anchor is
                        // 0dp, and size() would coerce the lens
                        // down to the anchor's 0 constraints —
                        // requiredSize ignores them.
                        .requiredSize(
                            width = with(density) { lensW.toDp() },
                            height = with(density) { lensH.toDp() }
                        )
                        .graphicsLayer {
                            scaleX = lensMagnify * (1f + lensStretch)
                            scaleY = lensMagnify * (1f - lensStretch / 3f)
                        }
                        .testTag("selected-pill")
                        .clip(lensShape)
                        .background(lensFill)
                        // Top sheen: a soft white glow fading
                        // down from the top of the lens, so it
                        // reads as glass, not a flat tinted
                        // shape. Drawn after the fill, so it
                        // sits on top of it. The sheen + the
                        // bright rim carry the glass read, since
                        // the fill itself is nearly clear (the
                        // reference's tint is ~6%).
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.5f),
                                        Color.White.copy(alpha = 0f)
                                    ),
                                    center = Offset(size.width / 2f, size.height * 0.16f),
                                    radius = size.width * 0.62f
                                )
                            )
                        }
                        .border(1.5.dp, Color.White.copy(alpha = 0.75f), lensShape)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabDefs.forEachIndexed { index, (tab, label, icon) ->
                    GlassTabItem(
                        active = index == activeIndex,
                        onClick = {
                            // The click sound comes from
                            // feedbackClickable itself; only the
                            // haptic is added here.
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTabChange(tab)
                        },
                        label = label,
                        icon = icon,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassTabItem(
    active: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // Pop: the icon grows to ~1.3x under the finger (press or
    // scrub hover) with an overshoot spring, back to 1x on
    // release. The label stays put — only the icon pops, so
    // nothing overflows the tab.
    val popping = pressed || active
    val iconScale by animateFloatAsState(
        targetValue = if (popping) 1.3f else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioMediumBouncy
        ),
        label = "tab-icon-pop"
    )
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier.pressGlow(interactionSource, palette.main)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                // Beta6.1: NO shadow on tab items. beta6's press
                // shadow rendered as a small dark square inside the
                // selected tab (translucent fill + shadow = hard-edged
                // rectangle under the icon). Scale + click only.
                // Glass build: no static selected fill any more —
                // the sliding lens is the only selection mark.
                .feedbackClickable(shape = shape, shadow = false, interactionSource = interactionSource, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (active) Color.White else colors.onSurface
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                // Beta5: tab labels grow with the rest of the
                // dashboard text (13sp was small on device).
                // The selected label is WHITE, not the theme
                // primary: the reference lights the lit tab's
                // icon and name in the glow's colour, and
                // blue-on-blue was unreadable on device.
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = if (active) Color.White else colors.onSurface
            )
        }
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
