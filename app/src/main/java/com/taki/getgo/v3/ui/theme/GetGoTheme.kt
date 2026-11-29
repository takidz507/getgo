package com.taki.getgo.v3.ui.theme

import android.app.Activity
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat

/**
 * GetGo v3 theme — Liquid Glass 2.0 direction (see the v3.0 mockup):
 * AMOLED true-black dark, warm-paper light, one blue accent sampled
 * from the brand (#368ECD / sky #459ED8). Glass is an OPT-IN toggle,
 * default OFF: when on, cards turn translucent with a soft top
 * highlight; when off, cards are solid. No heavy bold type anywhere
 * (regular weights only, per Taqi's standing taste rule).
 */
val GetGoBlue = Color(0xFF368ECD)
val GetGoSky = Color(0xFF459ED8)
val GetGoInk = Color(0xFF1B1B1B)
val GetGoWarmPaper = Color(0xFFFBF9FF)
val GetGoCharcoal = Color(0xFF252525)

private val LightColors = lightColorScheme(
    primary = GetGoBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EAF8),
    secondary = GetGoSky,
    background = GetGoWarmPaper,
    onBackground = GetGoInk,
    surface = Color.White,
    onSurface = GetGoInk,
    surfaceVariant = Color(0xFFF0EBE3),
    onSurfaceVariant = Color(0xFF5A5348)
)

private val DarkColors = darkColorScheme(
    primary = GetGoSky,
    onPrimary = Color(0xFF082A44),
    primaryContainer = Color(0xFF123A56),
    secondary = GetGoBlue,
    // Phase 5: the mockup's dark is near-black with a blue hint,
    // not charcoal — the orb and the glass pop against it.
    background = Color(0xFF0A0A10),
    onBackground = Color(0xFFF2EFE9),
    surface = Color(0xFF17171E),
    onSurface = Color(0xFFF2EFE9),
    surfaceVariant = Color(0xFF23232C),
    onSurfaceVariant = Color(0xFFB8B2A8)
)

private val AmoledColors = darkColorScheme(
    primary = GetGoSky,
    onPrimary = Color(0xFF082A44),
    primaryContainer = Color(0xFF123A56),
    secondary = GetGoBlue,
    background = Color.Black,
    onBackground = Color(0xFFF2EFE9),
    surface = Color(0xFF101010),
    onSurface = Color(0xFFF2EFE9),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFB8B2A8)
)

/** True when the user turned Liquid Glass on (default OFF). */
val LocalGlassEnabled = staticCompositionLocalOf { false }

@Composable
fun GetGoTheme(
    dark: Boolean = isSystemInDarkTheme(),
    amoled: Boolean = false,
    glass: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors: ColorScheme = when {
        amoled -> AmoledColors
        dark -> DarkColors
        else -> LightColors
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
    CompositionLocalProvider(LocalGlassEnabled provides glass) {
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
