package com.taki.getgo.v3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.ui.dashboard.DashboardScreen
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.theme.GetGoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Beta4 regression tests for the beta2 on-device report
 * (screenshot 2026-11-06, 11:22):
 *
 * 1. Dead buttons — the two pills in a live progress card were
 *    GlassPill(onClick = {}): tapping them did nothing. Fixed:
 *    "Save to: Downloads" now opens the system Downloads screen,
 *    and the queue count is a non-clickable status chip.
 * 2. Screen fill / scroll safety — the progress cards were fixed
 *    rows above the list, so tall content could squeeze the tab
 *    bar and footer off the screen (beta2's residual note). Fixed:
 *    the cards live inside the scrolling list and the tab bar +
 *    footer stay pinned at the bottom.
 *
 * Beta5: the dashboard is the Home destination only — the tab
 * bar is hoisted to the activity and the footer credit moved to
 * Settings. The third test now pins the new contract: no footer
 * on Home, even with a live download.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w365dp-h803dp")
class DashboardButtonsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun activeDownload() = Download(
        url = "https://example.com/video",
        title = "Test video",
        fileName = "test.mp4",
        status = DownloadStatus.DOWNLOADING,
        progress = 40,
        downloadedBytes = 40_000_000,
        totalBytes = 100_000_000,
        speedBytesPerSecond = 1_000_000,
        etaSeconds = 60,
        audioOnly = false,
        quality = "Best",
        format = "mp4",
        playlistId = null,
        fileUri = null,
        errorMessage = null,
        retryCount = 0,
        createdAt = 0L,
        completedAt = null
    )

    private fun setContent(
        state: DashboardUiState,
        onOpenDownloads: () -> Unit = {}
    ) {
        composeRule.setContent {
            GetGoTheme(dark = false, amoled = false, glass = false) {
                Box(Modifier.size(365.dp, 803.dp)) {
                    DashboardScreen(
                        state = state,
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
                        onOpenDownloads = onOpenDownloads,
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
    fun saveToDownloadsPill_opensDownloads() {
        var opened = false
        setContent(
            DashboardUiState(downloads = listOf(activeDownload())),
            onOpenDownloads = { opened = true }
        )
        composeRule.onNodeWithText("Save to: Downloads")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue("Save to: Downloads pill did nothing when tapped", opened)
    }

    @Test
    fun queueChip_isNotAButton() {
        setContent(DashboardUiState(downloads = listOf(activeDownload())))
        // A status indicator must not look or act like a button:
        // it carries no click action at all (beta2 wired it to an
        // empty onClick = {} instead).
        composeRule.onNodeWithText("Queue:", substring = true)
            .performScrollTo()
            .assertHasNoClickAction()
    }

    @Test
    fun homeHasNoFooter_withActiveDownload() {
        setContent(DashboardUiState(downloads = listOf(activeDownload())))
        // Beta5: the footer credit moved to Settings — the
        // dashboard must not show it, even with a live download.
        composeRule.onAllNodesWithText("Designed by Taki", substring = true)
            .assertCountEquals(0)
        // The Download orb is still there (the screen is Home).
        composeRule.onNodeWithText("Download").assertIsDisplayed()
    }
}
