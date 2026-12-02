package com.taki.getgo.v3.ui.dashboard

import android.Manifest
import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.taki.getgo.R
import com.taki.getgo.v3.data.BetaUpdateChecker
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.ui.player.PlayerScreen
import com.taki.getgo.v3.ui.settings.SettingsScreen
import com.taki.getgo.v3.ui.theme.GetGoTheme
import com.taki.getgo.v3.ui.theme.GlassTabBar
import com.taki.getgo.v3.ui.theme.LocalUiSounds
import com.taki.getgo.v3.ui.theme.SoundPoolUiSounds
import com.taki.getgo.v3.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v3 entry point (Jetpack Compose).
 *
 * Beta6.2: the legacy v2 interface is GONE — the "Classic
 * interface (v2)" ⋮ menu entry is deleted (Taqi: useless, bloats
 * the app, old version) and the v2 activities/service are removed
 * from the tree. Only the shared engine pieces stay (the v2
 * DownloadEngine / DownloadIndex / Prefs, which v3 still uses).
 *
 * Beta5: real navigation. The bottom tabs are separate
 * destinations (Home / All / Videos / Audio / Playlists), reached
 * with a liquid-glass transition (fade + a slight scale morph +
 * a short directional slide). The tab bar and the mini-player are
 * hoisted here so they stay visible on Home and the library
 * screens, with the tab bar pinned to the very bottom edge.
 * Settings and Player are full screens of their own.
 */
@AndroidEntryPoint
class DashboardActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()

    // Phase 6: apply the persisted app language before anything
    // inflates, so every string (and RTL) comes from the right
    // locale from the first frame.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase, LocaleHelper.persistedLanguage(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A link handed in by the notification tap or another
        // GetGo screen pre-fills the field; nothing auto-starts.
        val incomingLink = intent?.getStringExtra(EXTRA_LINK)
        if (!incomingLink.isNullOrBlank()) {
            viewModel.onLinkChange(incomingLink)
        }
        // Beta6: a tap on a download notification deep-links here.
        // "Done"/"failed" opens the All library list; a live or
        // paused download opens Home, where its progress card is.
        val fromNotification =
            intent?.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false) == true
        val notifKind = intent?.getStringExtra(EXTRA_NOTIFICATION_KIND) ?: KIND_PROGRESS
        val initialDestination: Destination = if (fromNotification) {
            when (notifKind) {
                KIND_DONE, KIND_FAILED -> Destination.Library(LibraryTab.ALL)
                else -> Destination.Home
            }
        } else {
            Destination.Home
        }
        setContent {
            val state by viewModel.state.collectAsState()
            val playerState by viewModel.playerState.collectAsState()
            var destination by remember { mutableStateOf(initialDestination) }
            var notificationEntry by remember { mutableStateOf(fromNotification) }
            // Beta6.2: the mini-player's X hides the bar; it comes
            // back when the user plays something or a new download
            // starts (a URL appears that was not there before).
            var miniPlayerDismissed by remember { mutableStateOf(false) }
            var seenDownloadUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(state.downloads) {
                val urls = state.downloads.map { it.url }.toSet()
                if (urls.any { it !in seenDownloadUrls }) miniPlayerDismissed = false
                seenDownloadUrls = urls
            }
            // Beta6: the UI-sounds player, shared through
            // LocalUiSounds (the toggle lives in SettingsStore).
            // v1.0: the volume comes from SettingsStore too.
            val uiSounds = remember { SoundPoolUiSounds(applicationContext, viewModel.uiSoundsEnabled, viewModel.uiSoundsVolume) }
            DisposableEffect(Unit) { onDispose { uiSounds.release() } }
            // Beta6: notification permission, restored from v2.4.0.
            var notificationsEnabled by remember { mutableStateOf(isNotifGranted()) }
            var showNotifPrompt by remember { mutableStateOf(false) }
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { notificationsEnabled = isNotifGranted() }
            // Ask once, on first v3 entry: a glass prompt first,
            // then the system dialog — never nag on every launch.
            LaunchedEffect(state.notifAsked) {
                if (Build.VERSION.SDK_INT >= 33 && !state.notifAsked && !isNotifGranted()) {
                    delay(600)
                    showNotifPrompt = true
                }
            }
            // Beta5: system back from a library section or
            // Settings returns to Home instead of leaving the app.
            BackHandler(
                enabled = destination is Destination.Library || destination == Destination.Settings
            ) {
                destination = Destination.Home
            }
            GetGoTheme(dark = state.dark, amoled = state.amoled, glass = state.glass, accent = state.accent) {
                CompositionLocalProvider(LocalUiSounds provides uiSounds) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = {
                            liquidGlassTransition(initialState, targetState)
                        },
                        label = "getgo-destination",
                        modifier = Modifier.weight(1f)
                    ) { dest ->
                        when (dest) {
                            Destination.Home -> DashboardScreen(
                                state = state,
                                onLinkChange = viewModel::onLinkChange,
                                onPaste = viewModel::pasteFromClipboard,
                                onAudioOnlyChange = viewModel::onAudioOnlyChange,
                                onQualityChange = viewModel::onQualityChange,
                                onDownload = viewModel::download,
                                onPause = viewModel::pauseDownload,
                                onResume = viewModel::resumeDownload,
                                onCancel = viewModel::cancelDownload,
                                onRestart = viewModel::restartDownload,
                                onAccentChange = viewModel::setAccent,
                                onOpenSettings = { destination = Destination.Settings },
                                onCheckUpdate = { checkForUpdate() },
                                onOpenDownloads = { openDownloads() },
                                onOpenFormatSheet = viewModel::openFormatSheet,
                                onVideoFormatSelected = viewModel::onVideoFormatSelected,
                                onAudioFormatChange = viewModel::onAudioFormatChange,
                                onAudioBitrateChange = viewModel::onAudioBitrateChange,
                                onSubtitleLangsChange = viewModel::onSubtitleLangsChange,
                                onEmbedSubtitlesChange = viewModel::onEmbedSubtitlesChange,
                                onEmbedMetadataChange = viewModel::onEmbedMetadataChange,
                                onEmbedThumbnailChange = viewModel::onEmbedThumbnailChange,
                                onDismissFormatSheet = viewModel::dismissFormatSheet,
                                notificationEntry = notificationEntry,
                                onEntranceFinished = { notificationEntry = false },
                                onLongPressCancel = viewModel::cancelCurrentCommand,
                                onDismissPlaylistSheet = viewModel::dismissPlaylistSheet,
                                onTogglePlaylistDraftItem = viewModel::togglePlaylistDraftItem,
                                onSelectAllPlaylistDraft = viewModel::selectAllPlaylistDraft,
                                onDownloadPlaylistDraft = viewModel::downloadPlaylistDraft,
                                onPlayRecent = { item ->
                                    miniPlayerDismissed = false
                                    viewModel.playItem(item)
                                    destination = Destination.Player
                                }
                            )
                            is Destination.Library -> LibraryScreen(
                                tab = dest.tab,
                                state = state,
                                onPlayItem = { item: LibraryItem ->
                                    miniPlayerDismissed = false
                                    viewModel.playItem(item)
                                    destination = Destination.Player
                                },
                                onShareItem = viewModel::shareItem,
                                onDeleteItem = viewModel::deleteItem,
                                onRenameItem = viewModel::renameItem,
                                onTogglePlaylist = viewModel::togglePlaylist,
                                onDownloadPlaylistItem = viewModel::downloadPlaylistItem,
                                onDownloadPlaylist = viewModel::downloadPlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onDeleteSelectedPlaylistItems = viewModel::deleteSelectedPlaylistItems,
                                onDownloadSelectedPlaylistItems = viewModel::downloadSelectedPlaylistItems,
                                onTogglePlaylistItemSelection = viewModel::togglePlaylistItemSelection,
                                onClearPlaylistSelection = viewModel::clearPlaylistSelection,
                                notificationEntry = notificationEntry,
                                onEntranceFinished = { notificationEntry = false }
                            )
                            Destination.Settings -> SettingsScreen(
                                dark = state.dark,
                                amoled = state.amoled,
                                glass = state.glass,
                                accent = state.accent,
                                maxConcurrent = state.maxConcurrent,
                                language = state.language,
                                versionLabel = "GetGo v3.0.0-beta4 — site downloads via yt-dlp, updated nightly",
                                ytdlpVersion = state.ytdlpVersion,
                                ytdlpLastCheck = state.ytdlpLastCheck,
                                ytdlpAutoUpdate = state.ytdlpAutoUpdate,
                                checkingEngine = state.checkingEngine,
                                uiSounds = state.uiSounds,
                                uiSoundsVolume = state.uiSoundsVolume,
                                onUiSoundsVolumeChange = viewModel::setUiSoundsVolume,
                                onResetUiSounds = viewModel::resetUiSounds,
                                notificationsEnabled = notificationsEnabled,
                                onUiSoundsChange = viewModel::setUiSounds,
                                onOpenNotificationSettings = { openNotificationSettings() },
                                onYtdlpAutoUpdateChange = viewModel::setYtdlpAutoUpdate,
                                onCheckEngineNow = { viewModel.checkEngineUpdate(force = true) },
                                onDarkChange = viewModel::setDark,
                                onAmoledChange = viewModel::setAmoled,
                                onGlassChange = viewModel::setGlass,
                                onAccentChange = viewModel::setAccent,
                                onMaxConcurrentChange = viewModel::setMaxConcurrent,
                                onLanguageChange = { lang ->
                                    viewModel.setLanguage(lang)
                                    recreate()
                                },
                                onBack = { destination = Destination.Home }
                            )
                            Destination.Player -> PlayerScreen(
                                controller = viewModel.playerController,
                                inPip = state.inPip,
                                onBack = {
                                    destination = Destination.Home
                                    viewModel.refreshLibrary()
                                },
                                onEnterPip = { enterPip() }
                            )
                        }
                    }
                    // Beta5: mini-player + tab bar live here, above
                    // the very bottom edge, on Home and the library
                    // screens (not on Settings / Player).
                    val showChrome =
                        destination is Destination.Home || destination is Destination.Library
                    if (showChrome && playerState.hasPlayer && !state.inPip && !miniPlayerDismissed) {
                        MiniPlayerCard(
                            playerState = playerState,
                            onDismiss = { miniPlayerDismissed = true },
                            onOpenPlayer = { destination = Destination.Player },
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 8.dp)
                        )
                    }
                    if (showChrome) {
                        GlassTabBar(
                            selectedHome = destination is Destination.Home,
                            selected = (destination as? Destination.Library)?.tab,
                            onTabChange = { tab ->
                                viewModel.onTabChange(tab)
                                destination = destinationForTab(tab)
                            },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }
                }
                // Beta6: notification permission, asked once on
                // first entry (glass prompt first, then the
                // system dialog).
                if (showNotifPrompt) {
                    NotificationPermissionPrompt(
                        onAllow = {
                            viewModel.setNotifAsked()
                            showNotifPrompt = false
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onDismiss = {
                            viewModel.setNotifAsked()
                            showNotifPrompt = false
                        }
                    )
                }
                }
            }
        }
    }

    /** Beta6: POST_NOTIFICATIONS is granted on Android 13+ only
     *  after the user allows it; below 13 it is always on. */
    private fun isNotifGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Beta6: deep link into the app's own notification settings
     *  (the Settings row offers this when permission was denied). */
    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        runCatching { startActivity(intent) }
    }

    /** Phase 4: picture-in-picture for the in-app player (16:9). */
    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        enterPictureInPictureMode(params)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setInPip(isInPictureInPictureMode)
    }

    /** Beta update check: opens the release page in the browser.
     * Compared by versionCode — every 6.2 beta shares the
     * versionName "6.2", so a tag comparison cannot tell beta6.2
     * from a later 6.2.x. */
    private fun checkForUpdate() {
        lifecycleScope.launch {
            val currentCode = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0).versionCode
                }
            }.getOrDefault(0)
            when (val result = BetaUpdateChecker.check(currentCode)) {
                is BetaUpdateChecker.Result.Available -> {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.url)))
                }
                is BetaUpdateChecker.Result.UpToDate ->
                    viewModel.showMessage(getString(R.string.v3_msg_latest))
                is BetaUpdateChecker.Result.Failed ->
                    viewModel.showMessage(getString(R.string.v3_msg_update_check_failed))
            }
        }
    }

    /** Beta4: the "Save to: Downloads" pill opens the system
     * Downloads screen. Falls back to a status message if no app
     * handles the intent. */
    private fun openDownloads() {
        try {
            startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (e: Exception) {
            viewModel.showMessage(getString(R.string.v3_msg_open_downloads_failed))
        }
    }

    companion object {
        const val EXTRA_LINK = "link"

        /** Beta6: notification deep link — the service marks the
         *  tap so the app opens the right screen with the
         *  liquid-glass entry animation. */
        const val EXTRA_FROM_NOTIFICATION = "com.taki.getgo.v3.FROM_NOTIFICATION"
        const val EXTRA_NOTIFICATION_KIND = "com.taki.getgo.v3.NOTIFICATION_KIND"
        const val EXTRA_DOWNLOAD_URL = "com.taki.getgo.v3.DOWNLOAD_URL"
        const val KIND_PROGRESS = "progress"
        const val KIND_PAUSED = "paused"
        const val KIND_DONE = "done"
        const val KIND_FAILED = "failed"
    }
}

/**
 * Beta5: the liquid-glass destination transition — a fade, a
 * slight scale morph (the incoming screen grows out of the glass)
 * and a short directional slide along the tab strip (forward
 * slides left, backward slides right; Settings / Player fade +
 * scale with no slide).
 */
private fun liquidGlassTransition(from: Destination, to: Destination): ContentTransform {
    val dir = slideDirection(from, to)
    val enter = fadeIn(animationSpec = tween(320)) +
        scaleIn(initialScale = 0.96f, animationSpec = tween(320)) +
        slideInHorizontally(animationSpec = tween(320)) { w -> dir * w / 4 }
    val exit = fadeOut(animationSpec = tween(260)) +
        scaleOut(targetScale = 0.96f, animationSpec = tween(260)) +
        slideOutHorizontally(animationSpec = tween(260)) { w -> -dir * w / 4 }
    return enter togetherWith exit
}
