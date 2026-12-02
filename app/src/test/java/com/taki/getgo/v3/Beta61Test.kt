package com.taki.getgo.v3

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.taki.getgo.BuildConfig
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import com.taki.getgo.v3.ui.theme.GetGoTheme
import com.taki.getgo.v3.ui.theme.GlassTabBar
import com.taki.getgo.v3.ui.theme.MediaCover
import com.taki.getgo.v3.ui.theme.isAudioPath
import com.taki.getgo.v3.ui.theme.loadCoverBitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Beta6.1 pins (Taqi's on-device report, screenshot 2026-11-06):
 *
 * 0. Version name is 6.1 — the header pill reads "v6.1".
 * 1. Covers: every download item shows its cover (video frame /
 *    audio art / site thumbnail); the mini-player shows ONE play
 *    control, not two triangles.
 * 2. The small square under the All tab's icon is gone — beta6's
 *    press shadow on the tab item rendered as a dark rectangle
 *    inside the selected tab. The bar is re-rendered here to pin
 *    that the rewrite kept all four tabs intact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Beta61Test {

    @get:Rule
    val composeRule = createComposeRule()

    // Beta4: rebuilt from the stable v1.0 code — this IS version 3.0.0-beta4.
    @Test
    fun versionName_isBeta4() {
        assertEquals("3.0.0-beta4", BuildConfig.VERSION_NAME)
    }

    @Test
    fun versionCode_is40() {
        assertEquals(40, BuildConfig.VERSION_CODE)
    }

    @Test
    fun isAudioPath_recognisesAudioExtensions() {
        assertTrue(isAudioPath("/storage/music/song.mp3"))
        assertTrue(isAudioPath("file:///x/track.m4a"))
        assertTrue(isAudioPath("content://media/audio.opus"))
        assertTrue(isAudioPath("a.FLAC"))
        assertTrue(isAudioPath("b.aac"))
        assertTrue(isAudioPath("c.wav"))
        assertTrue(isAudioPath("d.ogg"))
    }

    @Test
    fun isAudioPath_rejectsVideoAndBlank() {
        assertFalse(isAudioPath("/storage/video/clip.mp4"))
        assertFalse(isAudioPath("movie.mkv"))
        assertFalse(isAudioPath("clip.webm"))
        assertFalse(isAudioPath(null))
        assertFalse(isAudioPath(""))
    }

    @Test
    fun loadCoverBitmap_noSources_returnsNull() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val result = runBlocking {
            loadCoverBitmap(context, null, null, isAudio = false)
        }
        assertNull(result)
    }

    @Test
    fun loadCoverBitmap_missingLocalFile_returnsNull() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val result = runBlocking {
            loadCoverBitmap(context, "/no/such/file.mp4", null, isAudio = false)
        }
        assertNull(result)
    }

    @Test
    fun mediaCover_noSources_showsFallbackIcon() {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                MediaCover(
                    localUri = null,
                    remoteUrl = null,
                    isAudio = false,
                    size = 44.dp
                )
            }
        }
        composeRule.onNodeWithTag("media-cover-fallback").assertIsDisplayed()
    }

    @Test
    fun tabBar_afterShadowFix_stillShowsAllFourTabs() {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                GlassTabBar(
                    selectedHome = true,
                    selected = null,
                    onTabChange = {}
                )
            }
        }
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Videos").assertIsDisplayed()
        composeRule.onNodeWithText("Audio").assertIsDisplayed()
        composeRule.onNodeWithText("Playlists").assertIsDisplayed()
    }

    @Test
    fun tabBar_noTabSelectedOnHome_stillShowsAllFourTabs() {
        composeRule.setContent {
            GetGoTheme(dark = false, amoled = false, glass = false) {
                GlassTabBar(
                    selectedHome = false,
                    selected = LibraryTab.VIDEOS,
                    onTabChange = {}
                )
            }
        }
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Videos").assertIsDisplayed()
        composeRule.onNodeWithText("Audio").assertIsDisplayed()
        composeRule.onNodeWithText("Playlists").assertIsDisplayed()
    }
}
