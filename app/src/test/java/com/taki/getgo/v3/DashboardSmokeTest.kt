package com.taki.getgo.v3

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.ui.dashboard.DashboardScreen
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.theme.GetGoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 8: the one UI test that runs on the JVM — the dashboard
 * renders. Compose needs native graphics under Robolectric, and
 * the real resources (stringResource) need isIncludeAndroidResources
 * (set in app/build.gradle). No emulator in this environment, so
 * this smoke test is the render check; the state the screen shows
 * is pinned separately in DashboardUiStateTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// SDK 34: Robolectric 4.13 has no android-all jar for 35 in this
// environment ("API level 35 is not available"); 34 renders the
// same Compose UI.
// Beta3: phone qualifiers (his OnePlus Ace 3: 365x803dp). Without
// them Robolectric's default 320x470 window is shorter than the
// fixed header + 240dp Download orb, so the library list (and the
// "Recent downloads" header inside it) gets zero height and is
// not displayed — a test-window artefact, not an app bug.
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class DashboardSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardShowsPasteFieldAndDownloadButton() {
        composeRule.setContent {
            GetGoTheme(dark = false, amoled = false, glass = false) {
                DashboardScreen(
                    // Beta4: one finished download, so the Home
                    // library section (and its "Recent downloads"
                    // header) renders — with an empty library the
                    // idle branch shows the orb + hint only, and
                    // the header legitimately does not exist.
                    state = DashboardUiState(
                        libraryItems = listOf(
                            LibraryItem(
                                name = "clip.mp4",
                                sizeBytes = 10_000_000,
                                uri = "content://test/video",
                                timeMillis = 0L,
                                isAudio = false
                            )
                        )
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
                    onDismissFormatSheet = {}
                )
            }
        }
        // Beta4: wait for the first frame to settle before
        // asserting — the screen runs an entry animation and the
        // theme animates the accent palette on first composition,
        // so an immediate assert can catch the layout mid-flight
        // under Robolectric NATIVE graphics.
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Paste link here").assertIsDisplayed()
        composeRule.onNodeWithText("Download").assertIsDisplayed()
        // Beta3: the "Recent downloads" header exists (it was
        // missing entirely in beta2 — the user's clipped header
        // came from an older build).
        composeRule.onNodeWithText("Recent downloads").assertIsDisplayed()
    }
}
