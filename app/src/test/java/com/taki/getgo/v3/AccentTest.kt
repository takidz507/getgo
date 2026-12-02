package com.taki.getgo.v3

import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.palette
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Beta3: the accent model. Blue is the original; an unknown
 * stored key falls back to it. Every accent must be a real hue
 * swap — same structure, a different main colour — so the
 * design keeps the same quality in every colour.
 */
class AccentTest {

    @Test
    fun fromKey_roundTripsEveryAccent() {
        Accent.entries.forEach { accent ->
            assertEquals(accent, Accent.fromKey(accent.key))
        }
    }

    @Test
    fun fromKey_unknownFallsBackToBlue() {
        assertEquals(Accent.BLUE, Accent.fromKey(null))
        assertEquals(Accent.BLUE, Accent.fromKey(""))
        assertEquals(Accent.BLUE, Accent.fromKey("purple"))
    }

    @Test
    fun everyAccentHasADistinctMainColour() {
        val mains = Accent.entries.map { it.palette().main }
        assertEquals(mains.size, mains.toSet().size)
    }

    @Test
    fun blueIsTheOriginalBrandColour() {
        val blue = Accent.BLUE.palette()
        assertEquals(Color(0xFF368ECD), blue.main)
        assertEquals(Color(0xFF459ED8), blue.sky)
    }

    @Test
    fun everyPaletteHasAllStops() {
        // A palette with a missing stop would leak the old blue
        // somewhere (orb, glass, chip, bar). All eight stops
        // must be present and opaque.
        Accent.entries.forEach { accent ->
            val p = accent.palette()
            listOf(
                p.light, p.skyLight, p.sky, p.main,
                p.deep, p.deeper, p.container, p.containerDark
            ).forEach { colour ->
                assertTrue("$accent has a transparent stop", colour.alpha == 1f)
            }
        }
    }

    @Test
    fun accentKeysAreStable() {
        assertEquals("blue", Accent.BLUE.key)
        assertEquals("green", Accent.GREEN.key)
        assertEquals("pink", Accent.PINK.key)
        assertEquals("red", Accent.RED.key)
    }
}
