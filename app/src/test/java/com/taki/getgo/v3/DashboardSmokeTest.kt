package com.taki.getgo.v3

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
@Config(sdk = [34])
class DashboardSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardShowsPasteFieldAndDownloadButton() {
        composeRule.setContent {
            GetGoTheme(dark = false, amoled = false, glass = false) {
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
        composeRule.onNodeWithText("Paste link here").assertIsDisplayed()
        composeRule.onNodeWithText("Download").assertIsDisplayed()
    }
}
