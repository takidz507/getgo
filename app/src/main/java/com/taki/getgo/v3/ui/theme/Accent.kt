package com.taki.getgo.v3.ui.theme

import androidx.compose.ui.graphics.Color
import com.taki.getgo.R

/**
 * Beta3: the app accent — a HUE SWAP ONLY.
 *
 * The four accents share the same lightness structure: the same
 * glass, the same gradients, the same shadows, the same
 * animation. Only the hue changes. Blue is the original
 * (#368ECD); green, pink and red are its hue-swapped twins, so
 * the design keeps exactly the same quality and effect in every
 * colour (Taqi's 2026-11-29 01:58 clarification).
 *
 * One palette carries every stop the UI paints with, so no blue
 * leaks through anywhere: the logo orb, the Download orb, the
 * glass brushes, the progress bars, the selected chips/tabs and
 * the Material colour scheme all read from it.
 */
enum class Accent(val key: String) {
    BLUE("blue"),
    GREEN("green"),
    PINK("pink"),
    RED("red");

    companion object {
        fun fromKey(key: String?): Accent =
            entries.firstOrNull { it.key == key } ?: BLUE
    }

    /**
     * The REAL launcher-icon variant drawable for this accent —
     * the same vector artwork as the launcher icon, in this
     * accent's colour. Render it with tint = Color.Unspecified:
     * never re-tint the drawable (a whole-drawable tint would
     * recolour the white arrow too). NOTE: the blue variant's
     * disc is #3A9AD9 while the blue palette main is #368ECD —
     * a deliberate shade difference, the drawable keeps its own
     * original colour; green/pink/red match their palette mains
     * exactly (#2FA36B / #D65A9E / #D64545).
     */
    fun iconRes(): Int = when (this) {
        BLUE -> R.drawable.ic_launcher
        GREEN -> R.drawable.ic_launcher_green
        PINK -> R.drawable.ic_launcher_pink
        RED -> R.drawable.ic_launcher_red
    }
}

data class AccentPalette(
    /** Orb top / specular light. */
    val light: Color,
    /** Glass brush top (blue glass fill). */
    val skyLight: Color,
    /** Secondary / lighter accent. */
    val sky: Color,
    /** Primary accent. */
    val main: Color,
    /** Orb bottom / glass brush bottom. */
    val deep: Color,
    /** Orb rim / darkest stop. */
    val deeper: Color,
    /** Light scheme primaryContainer (selected-chip tint). */
    val container: Color,
    /** Dark scheme primaryContainer. */
    val containerDark: Color,
    /** The real launcher-icon variant drawable for this palette
     * (same value as [Accent.iconRes] for the accent that built
     * this palette) — render with tint = Color.Unspecified. */
    val iconRes: Int
)

fun Accent.palette(): AccentPalette = when (this) {
    Accent.BLUE -> AccentPalette(
        light = Color(0xFF8EC9F7),
        skyLight = Color(0xFF5EA9E8),
        sky = Color(0xFF459ED8),
        main = Color(0xFF368ECD),
        deep = Color(0xFF1E6FB8),
        deeper = Color(0xFF175A96),
        container = Color(0xFFD6EAF8),
        containerDark = Color(0xFF123A56),
        iconRes = iconRes()
    )
    Accent.GREEN -> AccentPalette(
        light = Color(0xFF8ED8B4),
        skyLight = Color(0xFF5ECB96),
        sky = Color(0xFF43B581),
        main = Color(0xFF2FA36B),
        deep = Color(0xFF1E7A4E),
        deeper = Color(0xFF155C3B),
        container = Color(0xFFD2EBDD),
        containerDark = Color(0xFF0F3D2A),
        iconRes = iconRes()
    )
    Accent.PINK -> AccentPalette(
        light = Color(0xFFF7A8D0),
        skyLight = Color(0xFFEE8CBE),
        sky = Color(0xFFE57BB5),
        main = Color(0xFFD65A9E),
        deep = Color(0xFFA93B7C),
        deeper = Color(0xFF7E2A5C),
        container = Color(0xFFF8D6E8),
        containerDark = Color(0xFF4A1233),
        iconRes = iconRes()
    )
    Accent.RED -> AccentPalette(
        light = Color(0xFFF7A8A8),
        skyLight = Color(0xFFEE8C8C),
        sky = Color(0xFFE06868),
        main = Color(0xFFD64545),
        deep = Color(0xFFA92E2E),
        deeper = Color(0xFF7E2222),
        container = Color(0xFFF8D6D6),
        containerDark = Color(0xFF4A1212),
        iconRes = iconRes()
    )
}
