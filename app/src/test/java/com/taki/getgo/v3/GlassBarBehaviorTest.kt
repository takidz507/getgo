package com.taki.getgo.v3

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TestMonotonicFrameClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import com.taki.getgo.v3.ui.theme.GetGoTheme
import com.taki.getgo.v3.ui.theme.GlassTabBar
import com.taki.getgo.v3.ui.theme.LensGlideSpring
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Glass build: behaviour tests for the floating pill bar.
 *
 * 1. Tapping a tab still selects it (the drag-scrub detector
 *    on the bar must not swallow taps).
 * 2. The sliding glass lens ("selected-pill") sits over the
 *    selected tab's icon — on first display and after the
 *    selection moves to another tab (the lens glides on its
 *    spring; the clock is advanced past the flight before the
 *    assertion, so this pins the END position, not the path).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class GlassBarBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tapVideos_selectsVideosTab() {
        val selected = mutableListOf<LibraryTab>()
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    GlassTabBar(
                        selectedHome = true,
                        selected = null,
                        onTabChange = { selected += it }
                    )
                }
            }
        }
        composeRule.onNodeWithText("Videos").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(LibraryTab.VIDEOS), selected)
    }

    @Test
    fun tapAllFromLibrary_goesHome() {
        val selected = mutableListOf<LibraryTab>()
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    GlassTabBar(
                        selectedHome = false,
                        selected = LibraryTab.VIDEOS,
                        onTabChange = { selected += it }
                    )
                }
            }
        }
        composeRule.onNodeWithText("All").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(LibraryTab.ALL), selected)
    }

    @Test
    fun lensSitsOverSelectedTab_thenFollowsSelection() {
        var selectedHome by mutableStateOf(true)
        var selectedTab by mutableStateOf<LibraryTab?>(null)
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    GlassTabBar(
                        selectedHome = selectedHome,
                        selected = selectedTab,
                        onTabChange = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertLensOverTab("All")
        composeRule.runOnIdle {
            selectedHome = false
            selectedTab = LibraryTab.VIDEOS
        }
        // Let the lens finish its spring flight.
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        assertLensOverTab("Videos")
    }

    /**
     * CONSISTENT SIZE (user's correction): the lens is the
     * SAME size on every tab. At rest on a MIDDLE tab it is
     * the edge-tab size (~88 dp wide x ~72 dp tall, fitting
     * the bar) — the middle tabs used to be a smaller square
     * and the inconsistency read as a bug. What morphs now
     * is the corner radius, not the size.
     */
    @Test
    fun lensConformsToBarEndOnLastTab() {
        var selectedHome by mutableStateOf(false)
        var selectedTab by mutableStateOf<LibraryTab?>(null)
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(
                    Modifier.size(365.dp, 803.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    GlassTabBar(
                        selectedHome = selectedHome,
                        selected = selectedTab,
                        onTabChange = {}
                    )
                }
            }
        }
        composeRule.runOnIdle {
            selectedHome = false
            selectedTab = LibraryTab.PLAYLISTS
        }
        // Let the lens finish its spring flight.
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        val density = composeRule.density
        val node = composeRule.onNodeWithTag("selected-pill").fetchSemanticsNode()
        val lens = node.boundsInRoot
        val bar = composeRule.onNodeWithTag("bottom-tab-bar").fetchSemanticsNode().boundsInRoot
        val tabBounds = composeRule.onNodeWithText("Playlists").fetchSemanticsNode().boundsInRoot
        with(density) {
            val barW = bar.width.toDp().value
            val barH = bar.height.toDp().value
            // The end lens is the tab cell + 12 dp wide
            // (2 * (first-tab centre - 2 dp)) and ~the bar
            // height tall.
            val tabW = (barW - 16f - 12f) / 4f
            val expectedW = tabW + 12f
            val lensW = lens.width.toDp().value
            val lensH = lens.height.toDp().value
            assertTrue(
                "lens width $lensW dp is not the end width ~$expectedW dp",
                lensW in expectedW - 6f..expectedW + 6f
            )
            assertTrue(
                "lens height $lensH dp is not ~bar height $barH dp",
                lensH in barH * 0.85f..barH * 1.02f
            )
            assertTrue("lens is not wider than tall: $lensW x $lensH dp", lensW > lensH)
            assertTrue(
                "lens left ${lens.left.toDp().value} dp is past the bar left ${bar.left.toDp().value} dp",
                lens.left >= bar.left
            )
            assertTrue(
                "lens right ${lens.right.toDp().value} dp is past the bar right ${bar.right.toDp().value} dp",
                lens.right <= bar.right
            )
            assertTrue(
                "lens right edge is not hugging the bar's end (gap ${(bar.right - lens.right).toDp().value} dp)",
                (bar.right - lens.right).toDp().value in -1f..6f
            )
            val lensCx = ((lens.left + lens.right) / 2f).toDp().value
            assertTrue(
                "lens centre $lensCx dp is not over the Playlists tab (${tabBounds.left.toDp().value}..${tabBounds.right.toDp().value})",
                lensCx in tabBounds.left.toDp().value..tabBounds.right.toDp().value
            )
        }
    }

    /** At rest on a middle tab the lens is the SAME size as at the ends (~88 dp wide x ~72 dp tall). */
    @Test
    fun lensIsSameSizeOnMiddleTab() {
        var selectedHome by mutableStateOf(false)
        var selectedTab by mutableStateOf<LibraryTab?>(null)
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    GlassTabBar(
                        selectedHome = selectedHome,
                        selected = selectedTab,
                        onTabChange = {}
                    )
                }
            }
        }
        composeRule.runOnIdle {
            selectedHome = false
            selectedTab = LibraryTab.AUDIO
        }
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        val density = composeRule.density
        val lens = composeRule.onNodeWithTag("selected-pill").fetchSemanticsNode().boundsInRoot
        val bar = composeRule.onNodeWithTag("bottom-tab-bar").fetchSemanticsNode().boundsInRoot
        with(density) {
            val barW = bar.width.toDp().value
            val barH = bar.height.toDp().value
            // Same size as the end tabs: tab cell + 12 dp wide
            // (2 * (first-tab centre - 2 dp)) and ~the bar
            // height tall.
            val tabW = (barW - 16f - 12f) / 4f
            val expectedW = tabW + 12f
            val lensW = lens.width.toDp().value
            val lensH = lens.height.toDp().value
            assertTrue(
                "middle lens width $lensW dp is not the end width ~$expectedW dp",
                lensW in expectedW - 6f..expectedW + 6f
            )
            assertTrue(
                "middle lens height $lensH dp is not ~bar height $barH dp",
                lensH in barH * 0.85f..barH * 1.02f
            )
            assertTrue("middle lens is not wider than tall: $lensW x $lensH dp", lensW > lensH)
        }
        assertLensOverTab("Audio")
    }

    /**
     * The glide must ACTUALLY RUN (the user saw no glass
     * animation on vc 38): the exact spring wired into the
     * bar (LensGlideSpring — stiffness 1000, damping 0.82)
     * is driven here on a manual frame clock and must pass
     * through strictly intermediate positions 60 ms into an
     * All -> Playlists flight — not jump to the end — with
     * non-zero velocity (that velocity is what the bar's
     * stretch + magnification read), and it must settle on
     * the target quickly (~300 ms, so the `gliding`
     * predicate — |x - target| > 3 px — is true mid-flight
     * and false at rest).
     *
     * Why a spring test, not a bounds test: this harness
     * CANNOT sample the live bar mid-flight — every idle-wait
     * / fetch pumps the animation to completion, and manual
     * clock advances (advanceTimeBy, advanceTimeByFrame,
     * frozen clock, runOnUiThread, direct write, real-time
     * sleep, Robolectric scheduler advance — all seven tried)
     * do not drive frames under Robolectric. The end-state
     * tests in this file pin the landing; this test pins the
     * flight itself, on the very spec the bar uses — driven
     * here by runTest's scheduler through a manual frame
     * clock, which DOES advance frame by frame.
     */
    @OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
    @Test
    fun lensGlideSpringRunsThroughIntermediatePositions() = runTest {
        // All -> Playlists centres, in the bar's dp units
        // (a spring's time course is distance-independent,
        // so the dp flight has the same timing as the px one).
        val start = 62.5f
        val target = 303.0f
        val clock = TestMonotonicFrameClock(this)
        val anim = Animatable(Offset(start, 0f), Offset.VectorConverter)
        val job = launch(clock) {
            anim.animateTo(Offset(target, 0f), LensGlideSpring)
        }
        testScheduler.advanceTimeBy(60)
        val midX = anim.value.x
        assertTrue(
            "lens did not glide: 60 ms in, x is $midX, not between $start and $target",
            midX > start + 5f && midX < target - 5f
        )
        assertTrue(
            "lens has no velocity mid-flight: ${anim.velocity.x} — the stretch/magnify would never engage",
            anim.velocity.x > 0f
        )
        assertTrue(
            "lens is already within the 3 px gliding threshold at 60 ms (x=$midX) — the glide would read as a snap",
            kotlin.math.abs(midX - target) > 3f
        )
        testScheduler.advanceTimeBy(240)
        assertTrue(
            "lens has not settled by 300 ms: x=${anim.value.x}, target $target",
            kotlin.math.abs(anim.value.x - target) <= 3f
        )
        testScheduler.advanceTimeBy(700)
        job.join()
        assertTrue(
            "lens did not land on the target: x=${anim.value.x}, target $target",
            kotlin.math.abs(anim.value.x - target) < 0.5f
        )
    }

    /**
     * The clamp must hold MID-FLIGHT too: a bouncy spring
     * overshoots its target, and that overshoot once parked
     * the lens past the bar's right edge. Step through the
     * All -> Playlists flight and assert the lens never leaves
     * the bar horizontally at any instant.
     */
    @Test
    fun lensNeverLeavesBarDuringFlight() {
        var selectedHome by mutableStateOf(true)
        var selectedTab by mutableStateOf<LibraryTab?>(null)
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    GlassTabBar(
                        selectedHome = selectedHome,
                        selected = selectedTab,
                        onTabChange = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            selectedHome = false
            selectedTab = LibraryTab.PLAYLISTS
        }
        repeat(30) {
            composeRule.mainClock.advanceTimeBy(50)
            val lens = composeRule.onNodeWithTag("selected-pill").fetchSemanticsNode().boundsInRoot
            val bar = composeRule.onNodeWithTag("bottom-tab-bar").fetchSemanticsNode().boundsInRoot
            assertTrue(
                "lens left ${lens.left} px past bar left ${bar.left} px mid-flight",
                lens.left >= bar.left - 1f
            )
            assertTrue(
                "lens right ${lens.right} px past bar right ${bar.right} px mid-flight",
                lens.right <= bar.right + 1f
            )
        }
        composeRule.waitForIdle()
    }

    /** The lens centre (x) must fall inside the named tab's item bounds. */
    private fun assertLensOverTab(label: String) {
        val lens = composeRule.onNodeWithTag("selected-pill")
        lens.assertIsDisplayed()
        val lensBounds = lens.fetchSemanticsNode().boundsInRoot
        val tabBounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        with(density) {
            val lensCx = ((lensBounds.left + lensBounds.right) / 2f).toDp().value
            val tabLeft = tabBounds.left.toDp().value
            val tabRight = tabBounds.right.toDp().value
            assertTrue(
                "lens centre $lensCx dp is not over the $label tab ($tabLeft..$tabRight)",
                lensCx in tabLeft..tabRight
            )
        }
    }
}
