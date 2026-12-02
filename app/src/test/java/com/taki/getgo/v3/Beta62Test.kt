package com.taki.getgo.v3

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.taki.getgo.BuildConfig
import com.taki.getgo.R
import com.taki.getgo.v3.data.engine.PlaylistFetcher
import com.taki.getgo.v3.data.engine.PlaylistInfo
import com.taki.getgo.v3.ui.dashboard.DashboardScreen
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.dashboard.MiniPlayerCard
import com.taki.getgo.v3.ui.player.PlayerState
import com.taki.getgo.v3.ui.settings.SettingsStore
import com.taki.getgo.v3.ui.theme.GetGoTheme
import com.taki.getgo.v3.util.EngineError
import com.taki.getgo.v3.util.LinkParser
import com.taki.getgo.v3.util.classifyEngineError
import com.taki.getgo.v3.util.friendlyErrorMessageRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.0 pins (Taqi's 6.1 on-device report, screenshot 2026-11-06,
 * 17:34 — ⋮ menu open, mini-player with a real cover; plus his
 * playlist test 17:42–17:51 and the v1.0 call 17:53):
 *
 * 1. The "Classic interface (v2)" ⋮ menu entry is DELETED — Taqi:
 *    useless, bloats the app, old version. The v2 activities,
 *    service and layouts are gone from the tree with it; only the
 *    shared engine pieces stay (DownloadEngine / DownloadIndex /
 *    Prefs, which v3 still uses).
 * 2. The mini-player's right-side play triangle is REPLACED by a
 *    close (X) button that dismisses the bar — Taqi X'd that
 *    triangle twice. Tapping the bar still opens the full player,
 *    so playback control is not lost.
 * 3. v1.0: this is the FIRST public version — versionName "1.0",
 *    versionCode 35, tag v1.0. The header version pill is GONE
 *    (no badge at the top); the version lives in Settings.
 * 4. Playlist links resolve the Seal way (flat fetch, entry list,
 *    each video its own job) with a timeout — never an infinite
 *    "Checking formats...".
 * 5. Raw yt-dlp logs never reach the screen: errors are short,
 *    specific, human-readable lines; the raw log is Details-only.
 * 6. UI sounds have full Settings controls: off, volume, reset.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class Beta62Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun versionName_isBeta4() {
        assertEquals("3.0.0-beta4", BuildConfig.VERSION_NAME)
    }

    @Test
    fun versionCode_is40() {
        assertEquals(40, BuildConfig.VERSION_CODE)
    }

    private fun setDashboardContent() {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    DashboardScreen(
                        state = DashboardUiState(),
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
            }
        }
    }

    @Test
    fun overflowMenu_hasNoClassicEntry() {
        setDashboardContent()
        composeRule.onNodeWithContentDescription("Menu")
            .assertIsDisplayed()
            .performClick()
        // The deleted entry must be gone from the menu entirely…
        composeRule.onAllNodesWithText("Classic interface (v2)").assertCountEquals(0)
        // …while the remaining entries are still there.
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Check for updates").assertIsDisplayed()
    }

    private fun playingState() = PlayerState(
        uri = "file:///no/such/video.mp4",
        name = "video.mp4",
        isPlaying = true,
        positionMs = 30_000L,
        durationMs = 120_000L
    )

    private fun setMiniPlayerContent(
        onDismiss: () -> Unit = {},
        onOpenPlayer: () -> Unit = {}
    ) {
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                MiniPlayerCard(
                    playerState = playingState(),
                    onDismiss = onDismiss,
                    onOpenPlayer = onOpenPlayer
                )
            }
        }
    }

    @Test
    fun miniPlayer_closeButton_callsOnDismiss() {
        var dismissed = false
        setMiniPlayerContent(onDismiss = { dismissed = true })
        composeRule.onNodeWithContentDescription("Dismiss")
            .assertIsDisplayed()
            .performClick()
        assertTrue("Close (X) button did not dismiss the mini-player", dismissed)
    }

    @Test
    fun miniPlayer_hasNoPlayToggle() {
        setMiniPlayerContent()
        // Beta6.1 left exactly one play control on the right; 6.2
        // replaces it with the close button — no Play/Pause toggle
        // may remain anywhere in the bar.
        composeRule.onAllNodesWithContentDescription("Play").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Pause").assertCountEquals(0)
    }

    @Test
    fun miniPlayer_tappingBar_stillOpensPlayer() {
        var opened = false
        setMiniPlayerContent(onOpenPlayer = { opened = true })
        composeRule.onNodeWithText("video.mp4").performClick()
        assertTrue("Tapping the mini-player bar no longer opens the player", opened)
    }

    // ---- v1.0: no version pill in the header ----

    @Test
    fun header_hasNoVersionPill() {
        setDashboardContent()
        composeRule.onAllNodesWithText("v6.2").assertCountEquals(0)
        composeRule.onAllNodesWithText("v1.0").assertCountEquals(0)
        composeRule.onAllNodesWithText("v3.0").assertCountEquals(0)
        // The brand is still there — only the badge is gone.
        composeRule.onNodeWithText("GetGo").assertIsDisplayed()
    }

    // ---- v1.0: playlist URL detection (pure) ----

    @Test
    fun playlistUrl_detected() {
        assertTrue(LinkParser.isPlaylistUrl("https://www.youtube.com/playlist?list=PL1234567890abcdef"))
        assertTrue(LinkParser.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef"))
        assertTrue(LinkParser.isPlaylistUrl("https://music.youtube.com/playlist?list=PL1234567890abcdef"))
        assertTrue(LinkParser.isPlaylistUrl("https://youtu.be/dQw4w9WgXcQ?list=PL1234567890abcdef"))
    }

    @Test
    fun playlistUrl_notDetectedForSingleVideos() {
        assertFalse(LinkParser.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(LinkParser.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"))
        assertFalse(LinkParser.isPlaylistUrl("https://example.com/page?list=PL123"))
        assertFalse(LinkParser.isPlaylistUrl(null))
        assertFalse(LinkParser.isPlaylistUrl("not a link"))
    }

    // ---- v1.0: flat-playlist JSON parsing (pure, Seal model) ----

    @Test
    fun parsePlaylistJson_parsesEntries() {
        val json = """
            {
              "_type": "playlist",
              "title": "My Playlist",
              "extractor_key": "YoutubePlaylist",
              "entries": [
                {"id": "aaa111", "title": "First video", "webpage_url": "https://www.youtube.com/watch?v=aaa111", "thumbnail": "https://i.ytimg.com/vi/aaa111/hq.jpg", "duration": 125},
                {"id": "bbb222", "title": "Second video", "url": "https://www.youtube.com/watch?v=bbb222", "duration": 300}
              ]
            }
        """.trimIndent()
        val info = PlaylistFetcher.parsePlaylistJson(json)
        assertNotNull("Flat-playlist JSON did not parse as a playlist", info)
        info!!
        assertEquals("My Playlist", info.title)
        assertEquals(2, info.entries.size)
        assertEquals("First video", info.entries[0].title)
        assertEquals("https://www.youtube.com/watch?v=aaa111", info.entries[0].url)
        assertEquals("https://i.ytimg.com/vi/aaa111/hq.jpg", info.entries[0].thumbnailUrl)
        assertEquals(125L, info.entries[0].durationSeconds)
        assertEquals("Second video", info.entries[1].title)
    }

    @Test
    fun parsePlaylistJson_rejectsSingleVideoAndEmpty() {
        val single = """{"_type": "video", "id": "aaa111", "title": "A video"}"""
        assertNull(PlaylistFetcher.parsePlaylistJson(single))
        val empty = """{"_type": "playlist", "title": "Empty", "entries": []}"""
        assertNull(PlaylistFetcher.parsePlaylistJson(empty))
        assertNull(PlaylistFetcher.parsePlaylistJson("not json at all"))
    }

    // ---- v1.0: human-readable errors (pure classifier) ----
    // Taqi's screenshot: "[Errno 7] No address associated with
    // hostname" must become the no-connection line, never a log dump.

    @Test
    fun classifyEngineError_mapsDnsFailureToNoConnection() {
        val raw = "Formats unavailable: WARNING: [youtube] [Errno 7] No address " +
            "associated with hostname. Retrying (1/3)... Giving up after 3 retries"
        assertEquals(EngineError.NO_CONNECTION, classifyEngineError(raw))
        assertEquals(EngineError.NO_CONNECTION, classifyEngineError("Name or service not known"))
        assertEquals(EngineError.NO_CONNECTION, classifyEngineError("Connection refused"))
    }

    @Test
    fun classifyEngineError_mapsOtherFailures() {
        assertEquals(EngineError.VIDEO_UNAVAILABLE, classifyEngineError("ERROR: Video unavailable"))
        assertEquals(EngineError.VIDEO_UNAVAILABLE, classifyEngineError("This video has been removed"))
        assertEquals(EngineError.PLAYLIST_UNAVAILABLE, classifyEngineError("ERROR: Playlist is private or empty"))
        assertEquals(EngineError.LOGIN_REQUIRED, classifyEngineError("Sign in to confirm your age"))
        assertEquals(EngineError.LOGIN_REQUIRED, classifyEngineError("ERROR: Login required"))
        assertEquals(EngineError.TIMEOUT, classifyEngineError("Timed out waiting for 45000 ms"))
        assertEquals(EngineError.UNKNOWN, classifyEngineError("Some unexpected engine output"))
        assertEquals(EngineError.UNKNOWN, classifyEngineError(null))
    }

    @Test
    fun friendlyErrorMessageRes_mapsEachKind() {
        assertEquals(R.string.v3_err_no_connection, friendlyErrorMessageRes(EngineError.NO_CONNECTION))
        assertEquals(R.string.v3_err_video_unavailable, friendlyErrorMessageRes(EngineError.VIDEO_UNAVAILABLE))
        assertEquals(R.string.v3_err_playlist_unavailable, friendlyErrorMessageRes(EngineError.PLAYLIST_UNAVAILABLE))
        assertEquals(R.string.v3_err_login_required, friendlyErrorMessageRes(EngineError.LOGIN_REQUIRED))
        assertEquals(R.string.v3_err_timeout, friendlyErrorMessageRes(EngineError.TIMEOUT))
        assertEquals(R.string.v3_err_unknown, friendlyErrorMessageRes(EngineError.UNKNOWN))
    }

    // ---- v1.0: playlist sheet shows the draft's videos ----

    @Test
    fun playlistSheet_listsEntriesAndDownloadAll() {
        var downloaded = false
        composeRule.setContent {
            GetGoTheme(dark = true, amoled = false, glass = true) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    DashboardScreen(
                        state = DashboardUiState(
                            playlistDraft = PlaylistInfo(
                                title = "My Playlist",
                                url = "https://www.youtube.com/playlist?list=PL123",
                                entries = listOf(
                                    com.taki.getgo.v3.data.engine.PlaylistEntryInfo(
                                        id = "aaa111", title = "First video",
                                        url = "https://www.youtube.com/watch?v=aaa111",
                                        thumbnailUrl = null, durationSeconds = 125L
                                    ),
                                    com.taki.getgo.v3.data.engine.PlaylistEntryInfo(
                                        id = "bbb222", title = "Second video",
                                        url = "https://www.youtube.com/watch?v=bbb222",
                                        thumbnailUrl = null
                                    )
                                )
                            ),
                            playlistSelected = setOf("aaa111", "bbb222"),
                            showPlaylistSheet = true
                        ),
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
                        onDismissFormatSheet = {},
                        onDownloadPlaylistDraft = { downloaded = true }
                    )
                }
            }
        }
        composeRule.onNodeWithText("My Playlist").assertIsDisplayed()
        composeRule.onNodeWithText("First video").assertIsDisplayed()
        composeRule.onNodeWithText("Second video").assertIsDisplayed()
        composeRule.onNodeWithText("Download all").assertIsDisplayed().performClick()
        assertTrue("Playlist sheet Download button did not fire", downloaded)
    }

    // ---- v1.0: UI-sounds volume + reset persist ----

    @Test
    fun soundsSettings_defaultsVolumeAndReset() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = SettingsStore(context)
        assertTrue("UI sounds must default ON", store.uiSounds.value)
        assertEquals("UI sounds volume must default to 0.2", 0.2f, store.uiSoundsVolume.value, 0.001f)
        store.setUiSoundsVolume(0.5f)
        assertEquals(0.5f, store.uiSoundsVolume.value, 0.001f)
        // A fresh instance reads the persisted value back.
        val reloaded = SettingsStore(context)
        assertEquals(0.5f, reloaded.uiSoundsVolume.value, 0.001f)
        // Reset restores the defaults.
        store.setUiSounds(false)
        store.resetUiSounds()
        assertTrue(store.uiSounds.value)
        assertEquals(0.2f, store.uiSoundsVolume.value, 0.001f)
    }
}
