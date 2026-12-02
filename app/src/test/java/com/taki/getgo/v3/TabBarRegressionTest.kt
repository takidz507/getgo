package com.taki.getgo.v3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.taki.getgo.v3.ui.dashboard.DashboardScreen
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.theme.GetGoTheme
import com.taki.getgo.v3.ui.theme.GlassTabBar
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Beta2 regression tests for the on-device beta1 report
 * (screenshot 2026-11-06, OnePlus Ace 3, 365dp wide).
 *
 * The plain assertIsDisplayed checks are NOT enough here: in
 * beta1 the "Playlists" tab passed assertIsDisplayed while being
 * invisible on screen — its node had degenerate 31x223dp bounds
 * (clipped sliver, label wrapped into one-character lines).
 * So every assertion below is geometric: real width/height in dp
 * and fully inside the 365x803 phone window.
 *
 * Root causes pinned by these tests:
 * 1. Tab overflow — 4 horizontal tab items (~410dp) in a 325dp
 *    bar; SpaceEvenly clamped to zero spacing and the 4th tab
 *    was clipped away. Fixed with weight(1f) + vertical items.
 * 2. Tall tab bar + missing footer — the squeezed Playlists
 *    label wrapped to ~223dp tall, stretching the bar and
 *    squeezing the footer to zero height. Fixed by (1): the bar
 *    returns to ~70dp and the footer gets its space back.
 * 3. Theme/background mismatch — no background under the dark
 *    scheme, so near-white text sat on the light window
 *    background. Fixed with a Surface in GetGoTheme painting
 *    colorScheme.background; pinned here by asserting the
 *    background node covers the whole phone window.
 *
 * Beta5: the tab bar is hoisted to the activity and pinned to
 * the VERY bottom edge (full width, flat bottom), and the footer
 * credit moved to Settings. The scaffold below mirrors the
 * activity layout: dashboard content on top (weight 1f), tab bar
 * at the bottom. The footer assertions are now absence
 * assertions — the dashboard must not show the credit at all.
 *
 * Glass build: the bar is a FLOATING pill again — 16dp side
 * margins, 12dp bottom margin, fully rounded — not pinned to
 * the edges. The assertions below pin the new geometry: the
 * pill floats inside the window, all four tabs stay visible.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// SDK 34: Robolectric 4.13 has no android-all jar for 35 in this
// environment; 34 renders the same Compose UI.
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class TabBarRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** His phone: 365dp wide, 803dp tall (from the screenshot). */
    private fun setContent(dark: Boolean) {
        composeRule.setContent {
            GetGoTheme(dark = dark, amoled = false, glass = false) {
                Column(Modifier.size(365.dp, 803.dp)) {
                    Box(Modifier.weight(1f)) {
                        DashboardScreen(
                            state = DashboardUiState(dark = dark),
                            onLinkChange = {},
                            onPaste = {},
                            onAudioOnlyChange = {},
                            onQualityChange = {},
                            onDownload = {},
                            onPause = {},
                            onResume = {},
                            onCancel = {},
                            onRestart = {},
                            onAccentChange = {},
                            onOpenSettings = {},
                            onCheckUpdate = {},
                            onOpenDownloads = {},
                            onOpenFormatSheet = {},
                            onVideoFormatSelected = {},
                            onAudioFormatChange = {},
                            onAudioBitrateChange = {},
                            onSubtitleLangsChange = {},
                            onEmbedSubtitlesChange = {},
                            onEmbedMetadataChange = {},
                            onEmbedThumbnailChange = {},
                            onDismissFormatSheet = {}
                        )
                    }
                    // Beta5: the bar is hoisted here, pinned to the
                    // very bottom; on Home the first tab ("All") is
                    // selected (beta6: it goes Home, not to a list).
                    GlassTabBar(selectedHome = true, selected = null, onTabChange = {})
                }
            }
        }
    }

    /** Bounds of a text node, in dp. */
    private fun boundsDp(label: String): Rect {
        val px = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        with(density) {
            return Rect(
                left = px.left.toDp().value,
                top = px.top.toDp().value,
                right = px.right.toDp().value,
                bottom = px.bottom.toDp().value
            )
        }
    }

    /**
     * A tab item must be a readable single-line tab: an equal
     * share of the bar (~87dp wide at full width), ~64dp tall
     * (icon above one label line), and fully inside the phone
     * window. beta1's broken Playlists item was a 31dp-wide,
     * 223dp-tall sliver (its label wrapped into one-character
     * lines) — the height cap below is what catches that.
     *
     * Note: onNodeWithText returns the merged clickable item
     * (icon + label), not the bare label text, so these bounds
     * are the whole tab item's.
     */
    private fun assertTabLabel(label: String) {
        composeRule.onNodeWithText(label).assertIsDisplayed()
        val b = boundsDp(label)
        val w = b.width
        val h = b.height
        assertTrue("$label width $w dp: tab is squeezed/clipped", w in 50f..110f)
        assertTrue("$label height $h dp: tab stretched (label wrapped)", h in 30f..90f)
        assertTrue("$label left ${b.left}: off the left edge", b.left >= 0f)
        assertTrue("$label right ${b.right}: off the right edge", b.right <= 365f)
        assertTrue("$label top ${b.top}: off the top", b.top >= 0f)
        assertTrue("$label bottom ${b.bottom}: off the bottom", b.bottom <= 803f)
    }

    private fun assertAllTabs() {
        assertTabLabel("All")
        assertTabLabel("Videos")
        assertTabLabel("Audio")
        assertTabLabel("Playlists")
    }

    /** Glass build: the tab bar is a FLOATING pill — 16dp side
     * margins, 12dp bottom margin. Its bounds are the pill
     * itself (left 16, right 349, bottom 791 on this 365x803
     * window), NOT the screen edges. */
    private fun assertTabBarFloating() {
        val node = composeRule.onNodeWithTag("bottom-tab-bar")
        node.assertIsDisplayed()
        val px = node.fetchSemanticsNode().boundsInRoot
        with(composeRule.density) {
            val bottom = px.bottom.toDp().value
            val left = px.left.toDp().value
            val right = px.right.toDp().value
            assertTrue("tab bar bottom $bottom: not floating 12dp above the screen bottom", bottom in 789f..793f)
            assertTrue("tab bar left $left: no 16dp side margin", left in 14f..18f)
            assertTrue("tab bar right $right: no 16dp side margin", right in 347f..351f)
        }
    }

    private fun assertNoFooter() {
        // Beta5: the credit moved to Settings — the dashboard
        // must not contain it at all.
        composeRule.onAllNodesWithText("Designed by Taki", substring = true)
            .assertCountEquals(0)
    }

    /** The scheme background must cover the whole phone window. */
    private fun assertBackgroundCoversScreen() {
        val node = composeRule.onNodeWithTag("app-background")
        node.assertIsDisplayed()
        val px = node.fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        with(density) {
            assertTrue("background width ${px.width.toDp()} != 365dp", px.width.toDp().value == 365f)
            assertTrue("background height ${px.height.toDp()} != 803dp", px.height.toDp().value == 803f)
        }
    }

    @Test
    fun allFourTabsVisible_lightPhoneWidth() {
        setContent(dark = false)
        assertAllTabs()
    }

    @Test
    fun allFourTabsVisible_darkPhoneWidth() {
        setContent(dark = true)
        assertAllTabs()
    }

    @Test
    fun tabBarFloating_lightPhoneWidth() {
        setContent(dark = false)
        assertTabBarFloating()
    }

    @Test
    fun tabBarFloating_darkPhoneWidth() {
        setContent(dark = true)
        assertTabBarFloating()
    }

    @Test
    fun footerAbsentFromDashboard_lightPhoneWidth() {
        setContent(dark = false)
        assertNoFooter()
    }

    @Test
    fun footerAbsentFromDashboard_darkPhoneWidth() {
        setContent(dark = true)
        assertNoFooter()
    }

    @Test
    fun backgroundCoversScreen_light() {
        setContent(dark = false)
        assertBackgroundCoversScreen()
    }

    @Test
    fun backgroundCoversScreen_dark() {
        setContent(dark = true)
        assertBackgroundCoversScreen()
    }
}
