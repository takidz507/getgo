package com.taki.getgo.v3.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat

/**
 * GetGo v3 theme — Liquid Glass 2.0 direction (see the v3.0 mockup):
 * AMOLED true-black dark, warm-paper light, one accent sampled
 * from the brand (#368ECD / sky #459ED8). Glass is a toggle,
 * default ON since beta4: when on, cards turn translucent with a soft top
 * highlight; when off, cards are solid. No heavy bold type anywhere
 * (regular weights only, per Taqi's standing taste rule).
 *
 * Beta3: the accent is no longer hardcoded. [GetGoBlue] and
 * [GetGoSky] read the animated palette from [LocalAccent], so
 * every call site (logo orb, Download orb, glass brushes, bars,
 * selected chips) follows the saved accent with no code change
 * there — and [GetGoTheme] animates the palette, so a colour
 * change glides from the current saved colour to the new one
 * (animateColorAsState on every stop) instead of cutting.
 */
val GetGoBlue: Color
    @Composable get() = LocalAccent.current.main
val GetGoSky: Color
    @Composable get() = LocalAccent.current.sky
val GetGoInk = Color(0xFF1B1B1B)
val GetGoWarmPaper = Color(0xFFFBF9FF)
val GetGoCharcoal = Color(0xFF252525)

/** The animated accent palette in force (blue by default). */
val LocalAccent = staticCompositionLocalOf { Accent.BLUE.palette() }

private fun lightColors(palette: AccentPalette): ColorScheme = lightColorScheme(
    primary = palette.main,
    onPrimary = Color.White,
    primaryContainer = palette.container,
    secondary = palette.sky,
    background = GetGoWarmPaper,
    onBackground = GetGoInk,
    surface = Color.White,
    onSurface = GetGoInk,
    surfaceVariant = Color(0xFFF0EBE3),
    onSurfaceVariant = Color(0xFF5A5348)
)

private fun darkColors(palette: AccentPalette): ColorScheme = darkColorScheme(
    primary = palette.sky,
    onPrimary = Color(0xFF082A44),
    primaryContainer = palette.containerDark,
    secondary = palette.main,
    // Phase 5: the mockup's dark is near-black with an accent hint,
    // not charcoal — the orb and the glass pop against it.
    background = Color(0xFF0A0A10),
    onBackground = Color(0xFFF2EFE9),
    surface = Color(0xFF17171E),
    onSurface = Color(0xFFF2EFE9),
    surfaceVariant = Color(0xFF23232C),
    onSurfaceVariant = Color(0xFFB8B2A8)
)

private fun amoledColors(palette: AccentPalette): ColorScheme = darkColorScheme(
    primary = palette.sky,
    onPrimary = Color(0xFF082A44),
    primaryContainer = palette.containerDark,
    secondary = palette.main,
    background = Color.Black,
    onBackground = Color(0xFFF2EFE9),
    surface = Color(0xFF101010),
    onSurface = Color(0xFFF2EFE9),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFB8B2A8)
)

/** True when the user turned Liquid Glass on (default ON since beta4). */
val LocalGlassEnabled = staticCompositionLocalOf { false }

@Composable
fun GetGoTheme(
    dark: Boolean = isSystemInDarkTheme(),
    amoled: Boolean = false,
    glass: Boolean = false,
    accent: Accent = Accent.BLUE,
    content: @Composable () -> Unit
) {
    // Beta3 accent transition: the saved colour arrives here as
    // `accent` (already the current colour on first composition,
    // so the app opens in the saved colour, no flash). On a
    // change, every stop glides to the new hue over ~450ms with
    // the same ease — the logo, the Download orb, the bars and
    // the selected chips all move together; no hard cut anywhere.
    val target = accent.palette()
    val animated = AccentPalette(
        light = animateColorAsState(target.light, tween(450, easing = FastOutSlowInEasing), label = "accent-light").value,
        skyLight = animateColorAsState(target.skyLight, tween(450, easing = FastOutSlowInEasing), label = "accent-skylight").value,
        sky = animateColorAsState(target.sky, tween(450, easing = FastOutSlowInEasing), label = "accent-sky").value,
        main = animateColorAsState(target.main, tween(450, easing = FastOutSlowInEasing), label = "accent-main").value,
        deep = animateColorAsState(target.deep, tween(450, easing = FastOutSlowInEasing), label = "accent-deep").value,
        deeper = animateColorAsState(target.deeper, tween(450, easing = FastOutSlowInEasing), label = "accent-deeper").value,
        container = animateColorAsState(target.container, tween(450, easing = FastOutSlowInEasing), label = "accent-container").value,
        containerDark = animateColorAsState(target.containerDark, tween(450, easing = FastOutSlowInEasing), label = "accent-container-dark").value,
        // Not a colour: the icon drawable swaps with the accent
        // (no glide — the real variant drawable, instantly).
        iconRes = target.iconRes
    )
    val colors: ColorScheme = when {
        amoled -> amoledColors(animated)
        dark -> darkColors(animated)
        else -> lightColors(animated)
    }
    // Beta6: the status-bar (and navigation-bar) icons must follow
    // the APP theme, not the system one. enableEdgeToEdge() keys
    // them off the system night mode, so with the app in light mode
    // the icons stayed white-on-white and unreadable — exactly
    // what Taqi's beta5 screenshots showed. Dark icons in light
    // mode, light icons in dark/AMOLED mode.
    val view = LocalView.current
    val isDarkTheme = amoled || dark
    if (!view.isInEditMode) {
        SideEffect {
            runCatching {
                val window = (view.context as Activity).window
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDarkTheme
                    isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
        }
    }
    CompositionLocalProvider(
        LocalAccent provides animated,
        LocalGlassEnabled provides glass
    ) {
        MaterialTheme(colorScheme = colors) {
            // Beta2: paint the background from the active scheme.
            // beta1 had no background here, so the light window
            // background showed through while the (persisted) dark
            // scheme rendered near-white text on it — title, hint,
            // chips and tabs all unreadable. The Surface also sets
            // the content colour, so texts/icons without an explicit
            // colour inherit onBackground and stay readable in
            // light, dark and AMOLED.
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("app-background"),
                color = colors.background,
                contentColor = colors.onBackground,
                content = content
            )
        }
    }
}
