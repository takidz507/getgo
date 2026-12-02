package com.taki.getgo.v3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.dashboard.Destination
import com.taki.getgo.v3.ui.dashboard.LibraryScreen
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import com.taki.getgo.v3.ui.dashboard.slideDirection
import com.taki.getgo.v3.ui.settings.SettingsScreen
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.GetGoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Beta5 regression tests for Taqi's beta4 on-device report
 * (screenshot 2026-11-06, 13:26):
 *
 * 1. Tabs did not navigate — tapping a tab only changed a filter
 *    on the SAME dashboard screen. Fixed: each tab is its own
 *    [Destination.Library] screen (real navigation, liquid-glass
 *    transition). Pinned here by rendering each library screen
 *    separately and asserting its own title + filtered content.
 * 2. The footer credit moved to Settings as an engraved card.
 *    Pinned here by asserting the credit is present (two text
 *    layers = the engraved effect) in Settings.
 * 3. The slide direction is a pure function — pinned without
 *    Compose: forward along the tabs slides one way, backward
 *    the other, Settings/Player do not slide at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class Beta5NavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val videoItem = LibraryItem(
        name = "clip.mp4",
        sizeBytes = 10_000_000,
        uri = "content://test/video",
        timeMillis = 0L,
        isAudio = false
    )
    private val audioItem = LibraryItem(
        name = "song.mp3",
        sizeBytes = 5_000_000,
        uri = "content://test/audio",
        timeMillis = 0L,
        isAudio = true
    )

    private fun setLibraryContent(tab: LibraryTab, state: DashboardUiState) {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = false) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    LibraryScreen(
                        tab = tab,
                        state = state,
                        onPlayItem = {},
                        onShareItem = {},
                        onDeleteItem = {},
                        onRenameItem = { _, _ -> },
                        onTogglePlaylist = {},
                        onDownloadPlaylistItem = {},
                        onDownloadPlaylist = {}
                    )
                }
            }
        }
    }

    // ---- 1. Each tab is its own screen, with its own content ----

    @Test
    fun videosScreen_showsOnlyVideos() {
        val state = DashboardUiState(
            tab = LibraryTab.VIDEOS,
            libraryItems = listOf(videoItem, audioItem)
        )
        setLibraryContent(LibraryTab.VIDEOS, state)
        composeRule.onNodeWithText("Videos").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("song.mp3").assertIsNotDisplayed()
    }

    @Test
    fun audioScreen_showsOnlyAudio() {
        val state = DashboardUiState(
            tab = LibraryTab.AUDIO,
            libraryItems = listOf(videoItem, audioItem)
        )
        setLibraryContent(LibraryTab.AUDIO, state)
        composeRule.onNodeWithText("Audio").assertIsDisplayed()
        composeRule.onNodeWithText("song.mp3").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsNotDisplayed()
    }

    @Test
    fun allScreen_showsEverything() {
        val state = DashboardUiState(
            tab = LibraryTab.ALL,
            libraryItems = listOf(videoItem, audioItem)
        )
        setLibraryContent(LibraryTab.ALL, state)
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("song.mp3").assertIsDisplayed()
    }

    @Test
    fun playlistsScreen_showsItsOwnTitle() {
        val state = DashboardUiState(tab = LibraryTab.PLAYLISTS)
        setLibraryContent(LibraryTab.PLAYLISTS, state)
        composeRule.onNodeWithText("Playlists").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsNotDisplayed()
        composeRule.onNodeWithText("song.mp3").assertIsNotDisplayed()
    }

    // ---- 2. The credit lives in Settings, engraved ----

    @Test
    fun settingsShowsEngravedCredit() {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = false) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    SettingsScreen(
                        dark = true,
                        amoled = false,
                        glass = false,
                        accent = Accent.BLUE,
                        maxConcurrent = 3,
                        language = "system",
                        versionLabel = "GetGo v3.0.0-beta5",
                        ytdlpVersion = "",
                        ytdlpLastCheck = 0L,
                        ytdlpAutoUpdate = true,
                        checkingEngine = false,
                        onYtdlpAutoUpdateChange = {},
                        onCheckEngineNow = {},
                        onDarkChange = {},
                        onAmoledChange = {},
                        onGlassChange = {},
                        onAccentChange = {},
                        onMaxConcurrentChange = {},
                        onLanguageChange = {},
                        onBack = {}
                    )
                }
            }
        }
        // Engraved lettering = the credit rendered twice (light
        // edge offset below the main text), so exactly two nodes
        // carry the credit string. Asserted by presence, not
        // visibility: the card sits at the bottom of the
        // scrollable Settings column, below the fold in the test
        // viewport, and Robolectric's scroll-to is unreliable
        // there — what matters is the credit IS in Settings.
        val credit = composeRule.onAllNodesWithText("Designed by Taki")
        credit.assertCountEquals(2)
        // The legal note moved with it.
        composeRule.onAllNodesWithText(
            "Download only content you have the right to save",
            substring = true
        ).assertCountEquals(1)
    }

    // ---- 3. Slide direction is pure and correct ----

    @Test
    fun slideDirection_forwardAlongTabs() {
        assertEquals(1, slideDirection(Destination.Home, Destination.Library(LibraryTab.VIDEOS)))
        assertEquals(1, slideDirection(Destination.Library(LibraryTab.ALL), Destination.Library(LibraryTab.AUDIO)))
        assertEquals(1, slideDirection(Destination.Library(LibraryTab.VIDEOS), Destination.Library(LibraryTab.PLAYLISTS)))
    }

    @Test
    fun slideDirection_backwardAlongTabs() {
        assertEquals(-1, slideDirection(Destination.Library(LibraryTab.PLAYLISTS), Destination.Library(LibraryTab.VIDEOS)))
        assertEquals(-1, slideDirection(Destination.Library(LibraryTab.AUDIO), Destination.Home))
        assertEquals(-1, slideDirection(Destination.Library(LibraryTab.VIDEOS), Destination.Library(LibraryTab.ALL)))
    }

    @Test
    fun slideDirection_sameDestinationIsZero() {
        assertEquals(0, slideDirection(Destination.Home, Destination.Home))
        assertEquals(0, slideDirection(Destination.Library(LibraryTab.AUDIO), Destination.Library(LibraryTab.AUDIO)))
    }

    @Test
    fun slideDirection_settingsAndPlayerDoNotSlide() {
        assertEquals(0, slideDirection(Destination.Home, Destination.Settings))
        assertEquals(0, slideDirection(Destination.Library(LibraryTab.ALL), Destination.Settings))
        assertEquals(0, slideDirection(Destination.Settings, Destination.Home))
        assertEquals(0, slideDirection(Destination.Home, Destination.Player))
        assertEquals(0, slideDirection(Destination.Library(LibraryTab.VIDEOS), Destination.Player))
    }
}
