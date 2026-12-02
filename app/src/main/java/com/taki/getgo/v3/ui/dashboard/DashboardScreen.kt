package com.taki.getgo.v3.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.R
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.ui.player.PlayerState
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.GetGoBlue
import com.taki.getgo.v3.ui.theme.GetGoSky
import com.taki.getgo.v3.ui.theme.palette
import com.taki.getgo.v3.ui.theme.GlassCard
import com.taki.getgo.v3.ui.theme.GlassChip
import com.taki.getgo.v3.ui.theme.GlassCircleButton
import com.taki.getgo.v3.ui.theme.GlassPill
import com.taki.getgo.v3.ui.theme.LocalUiSounds
import com.taki.getgo.v3.ui.theme.MediaCover
import com.taki.getgo.v3.ui.theme.LocalAccent
import com.taki.getgo.v3.ui.theme.blueGlassBrush
import com.taki.getgo.v3.ui.theme.feedbackClickable
import com.taki.getgo.v3.ui.theme.frostedGlassBrush
import com.taki.getgo.v3.ui.theme.glassBorderBrush
import com.taki.getgo.v3.ui.theme.isAudioPath
import com.taki.getgo.v3.ui.theme.neutralGlassBrush
import com.taki.getgo.v3.util.FormatUtils
import com.taki.getgo.v3.util.classifyEngineError
import com.taki.getgo.v3.util.friendlyErrorMessageRes
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * v3 dashboard — Design 1 One-Tap Hero, Liquid Glass 2.0 direction
 * (see the v3.0 mockup): paste field on top, Video / Audio Only
 * chips, quality picker, one big circular Download button, and
 * live progress cards while downloading.
 *
 * Beta5: this screen is the HOME destination only. The library
 * list moved to its own screens (LibraryScreen, one per tab) with
 * real navigation; the footer credit moved to Settings; the tab
 * bar is hoisted to the activity and pinned to the very bottom.
 * The header is smaller and the texts are bigger, per Taqi's
 * beta4 on-device report (logo too big, texts too small).
 *
 * Regular font weights only — no heavy bold type, per Taqi's taste.
 */
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onLinkChange: (String) -> Unit,
    onPaste: () -> Unit,
    onAudioOnlyChange: (Boolean) -> Unit,
    onQualityChange: (String) -> Unit,
    onDownload: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    // Beta3: restart from zero (behind a confirmation dialog).
    onRestart: (String) -> Unit,
    // Beta3: accent colour (changed from Settings only now —
    // the logo long-press picker is gone).
    onAccentChange: (Accent) -> Unit,
    onOpenSettings: () -> Unit,
    onCheckUpdate: () -> Unit,
    // Beta4: opens the system Downloads screen (the "Save to"
    // pill in a live progress card). Was a dead button.
    onOpenDownloads: () -> Unit,
    onOpenFormatSheet: () -> Unit,
    onVideoFormatSelected: (String?) -> Unit,
    onAudioFormatChange: (String) -> Unit,
    onAudioBitrateChange: (String) -> Unit,
    onSubtitleLangsChange: (String) -> Unit,
    onEmbedSubtitlesChange: (Boolean) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onEmbedThumbnailChange: (Boolean) -> Unit,
    onDismissFormatSheet: () -> Unit,
    // Beta6: opened from a download notification — the screen
    // plays a one-time liquid-glass entry animation, then the
    // flag is cleared (see onEntranceFinished).
    notificationEntry: Boolean = false,
    onEntranceFinished: () -> Unit = {},
    // Beta6: play a finished download straight from Home's
    // recent list.
    onPlayRecent: (LibraryItem) -> Unit = {},
    // v1.0: long-press the orb to cancel the current command;
    // playlist draft sheet actions.
    onLongPressCancel: () -> Unit = {},
    onDismissPlaylistSheet: () -> Unit = {},
    onTogglePlaylistDraftItem: (String) -> Unit = {},
    onSelectAllPlaylistDraft: (Boolean) -> Unit = {},
    onDownloadPlaylistDraft: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showErrorDetails by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current

    // Beta6: notification entry — the whole screen fades/scales in
    // once (liquid-glass arrival), then never again.
    val entryAlpha = remember { Animatable(if (notificationEntry) 0f else 1f) }
    val entryScale = remember { Animatable(if (notificationEntry) 0.96f else 1f) }
    LaunchedEffect(notificationEntry) {
        if (notificationEntry) {
            // Clear first: the flag means "this entry came from a
            // notification", and once the animation has started it
            // has served its purpose — navigating away mid-flight
            // must not replay it on the way back.
            onEntranceFinished()
            launch { entryAlpha.animateTo(1f, tween(350)) }
            entryScale.animateTo(1f, spring(stiffness = Spring.StiffnessLow))
        }
    }

    // Playlist delete confirmations. The delete dialogs carry a
    // checkbox for "also delete the downloaded files" — the
    // choice is made inside the dialog, before anything is
    // deleted.
    // (The accent picker dialog is gone: the logo long-press
    // that opened it was removed — the accent changes from
    // Settings only now. onAccentChange stays as a parameter
    // for that Settings path.)
    var restartTarget by remember { mutableStateOf<Download?>(null) }

    if (state.showFormatSheet) {
        FormatPickerSheet(
            state = state,
            onVideoFormatSelected = onVideoFormatSelected,
            onAudioFormatChange = onAudioFormatChange,
            onAudioBitrateChange = onAudioBitrateChange,
            onSubtitleLangsChange = onSubtitleLangsChange,
            onEmbedSubtitlesChange = onEmbedSubtitlesChange,
            onEmbedMetadataChange = onEmbedMetadataChange,
            onEmbedThumbnailChange = onEmbedThumbnailChange,
            onDismiss = onDismissFormatSheet
        )
    }

    if (state.showPlaylistSheet) {
        PlaylistPickerSheet(
            state = state,
            onToggleItem = onTogglePlaylistDraftItem,
            onSelectAll = onSelectAllPlaylistDraft,
            onDownload = onDownloadPlaylistDraft,
            onDismiss = onDismissPlaylistSheet
        )
    }

    // Overall download progress (0..1) for the orb's ring and
    // liquid fill; null when nothing is downloading.
    val overallProgress: Float? = remember(state.activeDownloads) {
        state.activeDownloads.takeIf { it.isNotEmpty() }?.let { list ->
            list.sumOf { it.progress }.toFloat() / (list.size * 100f)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .graphicsLayer {
                alpha = entryAlpha.value
                scaleX = entryScale.value
                scaleY = entryScale.value
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header: the logo is the REAL launcher icon artwork —
        // the ic_launcher variant drawable matching the current
        // accent (painterResource, tint Unspecified), 36dp. ONE
        // logo only; the accent swaps the variant, never a
        // redrawn shape. It is not a button: no tap, no
        // long-press, it does nothing.
        // Glass build: the header is a subtle frosted band now —
        // the shared frost at half strength, same border as the
        // bar. Layout unchanged: same row, same children.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(frostedGlassBrush(0.55f))
                .border(1.dp, glassBorderBrush(), RoundedCornerShape(24.dp))
                .padding(top = 8.dp, bottom = 8.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(LocalAccent.current.iconRes),
                contentDescription = "GetGo",
                tint = Color.Unspecified,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "GetGo",
                fontSize = 24.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.width(8.dp))
            // v1.0: the header is clean — no version pill. Taqi:
            // this is the first public version, the badge adds
            // nothing up here; the version lives in Settings.
            Spacer(Modifier.weight(1f))
            Box {
                // Beta5: the ⋮ button is 40dp — beta4's 48x56dp
                // pill looked oversized, per Taqi.
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(neutralGlassBrush())
                        .border(1.dp, glassBorderBrush(), RoundedCornerShape(20.dp))
                        .feedbackClickable(shape = RoundedCornerShape(20.dp)) { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.v3_menu),
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.v3_settings)) }, onClick = {
                        sounds.click()
                        menuOpen = false
                        onOpenSettings()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.v3_check_updates)) }, onClick = {
                        sounds.click()
                        menuOpen = false
                        onCheckUpdate()
                    })
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Paste pill: one continuous glass pill, field + blue Paste
        // pill inside on the right (the mockup's layout). Texts are
        // 18sp in beta5 (were 16/17sp — too small, per Taqi).
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 50.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = state.link,
                    onValueChange = onLinkChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 18.sp
                    ),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (state.link.isEmpty()) {
                                Text(
                                    stringResource(R.string.v3_paste_link_hint),
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        }
                    }
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(blueGlassBrush())
                        .border(1.dp, glassBorderBrush(), RoundedCornerShape(50))
                        .feedbackClickable(onClick = onPaste)
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.v3_paste), fontSize = 18.sp, color = Color.White)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Video / Audio Only glass pills, centred (19sp in beta5).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassPill(selected = !state.audioOnly, onClick = { onAudioOnlyChange(false) }) {
                    Text(stringResource(R.string.v3_video), fontSize = 19.sp, color = if (!state.audioOnly) Color.White else MaterialTheme.colorScheme.onSurface)
                }
                GlassPill(selected = state.audioOnly, onClick = { onAudioOnlyChange(true) }) {
                    Text(stringResource(R.string.v3_audio_only), fontSize = 19.sp, color = if (state.audioOnly) Color.White else MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Quality + Formats pills, centred (17sp in beta5). The
        // quality dropdown stays as the simple fallback; Formats
        // opens the real stream list once it arrives.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QualityPill(
                label = stringResource(R.string.v3_quality_label, state.quality),
                options = state.qualityOptions,
                onSelect = onQualityChange
            )
            Spacer(Modifier.width(10.dp))
            GlassPill(selected = false, onClick = onOpenFormatSheet) {
                Text(
                    when {
                        state.fetchingFormats || state.fetchingPlaylist -> stringResource(R.string.v3_checking_formats)
                        state.mediaInfo != null -> stringResource(R.string.v3_formats_summary, state.formatSummary)
                        else -> stringResource(R.string.v3_formats)
                    },
                    fontSize = 17.sp
                )
            }
        }
        // v1.0: the shown error is ALWAYS the short friendly
        // line — raw yt-dlp logs never reach this screen. The
        // full log is only behind the Details tap.
        if (state.formatError != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.formatError!!,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                if (state.formatErrorDetail != null) {
                    TextButton(onClick = { showErrorDetails = true }) {
                        Text(stringResource(R.string.v3_details), fontSize = 13.sp)
                    }
                }
            }
            if (showErrorDetails && state.formatErrorDetail != null) {
                RawLogDialog(
                    raw = state.formatErrorDetail!!,
                    onDismiss = { showErrorDetails = false }
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Hero zone: fills the rest of the screen, so the layout
        // reads as full, not half-empty (beta5 screen-fill).
        if (state.activeDownloads.isEmpty()) {
            if (state.libraryItems.isEmpty()) {
                // Idle: the orb sits centred in the free space, with
                // the status/hint line under it.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BigDownloadButton(onClick = onDownload, progress = null, notificationEntry = notificationEntry, onLongPressCancel = onLongPressCancel, cancellable = state.fetchingFormats || state.fetchingPlaylist || state.activeDownloads.isNotEmpty())
                    Spacer(Modifier.height(16.dp))
                    Text(
                        state.statusMessage.ifBlank { stringResource(R.string.v3_msg_paste_first) },
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Beta6: Home still surfaces the finished downloads
                // below the orb — the "All" tab no longer shows
                // them (it IS Home now), so nothing is lost.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(8.dp))
                    BigDownloadButton(onClick = onDownload, progress = null, notificationEntry = notificationEntry, onLongPressCancel = onLongPressCancel, cancellable = state.fetchingFormats || state.fetchingPlaylist || state.activeDownloads.isNotEmpty())
                    Spacer(Modifier.height(16.dp))
                    Text(
                        state.statusMessage.ifBlank { stringResource(R.string.v3_msg_paste_first) },
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.v3_recent_downloads),
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${state.libraryItems.size}",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.libraryItems, key = { it.uri }) { item ->
                            RecentDownloadRow(item = item, onPlay = { onPlayRecent(item) })
                        }
                    }
                }
            }
        } else {
            // Downloading: orb + status on top, progress cards
            // scroll in the space below — the list, not the orb,
            // takes the slack, so nothing is squeezed off screen.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(6.dp))
                BigDownloadButton(onClick = onDownload, progress = overallProgress, notificationEntry = notificationEntry, onLongPressCancel = onLongPressCancel, cancellable = state.fetchingFormats || state.fetchingPlaylist || state.activeDownloads.isNotEmpty())
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.v3_download_in_progress),
                    fontSize = 16.sp,
                    color = GetGoSky,
                    textAlign = TextAlign.Center
                )
                if (state.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.statusMessage,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.activeDownloads, key = { it.url }) { download ->
                        ProgressCard(
                            download = download,
                            queuedCount = state.queuedCount,
                            onPause = { onPause(download.url) },
                            onResume = { onResume(download.url) },
                            onCancel = { onCancel(download.url) },
                            onOpenDownloads = onOpenDownloads,
                            // Beta6.1: site thumbnail for the
                            // in-progress cover.
                            thumbnailUrl = state.thumbnails[download.url],
                            onRestart = { restartTarget = download }
                        )
                    }
                }
            }
        }
    }

    // Beta3: restart from zero — confirmed, because it wipes the
    // progress the user already downloaded.
    restartTarget?.let { download ->
        AlertDialog(
            onDismissRequest = { restartTarget = null },
            title = { Text(stringResource(R.string.v3_restart_confirm_title)) },
            text = { Text(stringResource(R.string.v3_restart_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    onRestart(download.url)
                    restartTarget = null
                }) { Text(stringResource(R.string.v3_restart)) }
            },
            dismissButton = {
                TextButton(onClick = { restartTarget = null }) {
                    Text(stringResource(R.string.v3_cancel))
                }
            }
        )
    }
}

@Composable
private fun QualityPill(
    label: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    Box {
        GlassPill(selected = false, onClick = { expanded = true }) {
            Text(label, fontSize = 17.sp)
            Text("▾", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        sounds.click()
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * The mockup's signature: a large glossy blue orb, text only,
 * with a bright rim at the bottom.
 *
 * Beta4: the liquid specular highlight (a white pill across the
 * top of the orb) is GONE — on device it read as a separate
 * square sitting on the button, and Taqi asked for it removed.
 *
 * Beta5: the orb is alive. Press it and it dips (scale) with a
 * glass ring rippling outwards; while a download runs, a progress
 * ring circles the orb, liquid rises inside it with a wave top,
 * and the percent shows under the label.
 *
 * v1.0: long-press to cancel (Taqi's design). While a command is
 * running (format check or download), holding the orb for 3
 * seconds cancels it: a red ring fills around the orb and the
 * text "Release to cancel" appears on it. Releasing early does
 * nothing; the full 3 seconds fires onLongPressCancel and the
 * tap that would follow is suppressed.
 */
@Composable
private fun BigDownloadButton(
    onClick: () -> Unit,
    progress: Float?,
    notificationEntry: Boolean = false,
    onLongPressCancel: () -> Unit = {},
    cancellable: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val sounds = LocalUiSounds.current
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "orb-press-scale"
    )
    // Glass build: the orb is a frosted-glass surface now, not
    // a solid glossy ball — its gradient is translucent at the
    // rim (most opaque in the middle, where the white label
    // sits), its border is brighter at the top, and a soft top
    // sheen replaces beta4's removed specular pill. Pressing it
    // lights an accent halo around it (the same press glow as
    // the pills and the tab bar).
    val palette = LocalAccent.current
    val orbGlowAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(180),
        label = "orb-glow"
    )
    // v1.0: long-press cancel progress (0..1 over 3 seconds).
    // Driven by a LaunchedEffect on the press state, not by a
    // job inside the gesture detector: while the orb is held and
    // a command is cancellable, the ring fills; completing the
    // full 3 seconds fires the cancel and arms the tap
    // suppression, so the release does not also tap Download.
    // Releasing early cancels the effect and resets the ring.
    val cancelProgress = remember { Animatable(0f) }
    var cancelArmed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, cancellable) {
        if (pressed && cancellable) {
            cancelProgress.animateTo(1f, tween(3000))
            cancelArmed = true
            onLongPressCancel()
            cancelProgress.snapTo(0f)
        } else {
            cancelProgress.snapTo(0f)
        }
    }
    // Tap ripple: a ring that expands past the orb and fades.
    val rippleScale = remember { Animatable(1f) }
    val rippleAlpha = remember { Animatable(0f) }
    // Beta6: notification entry — the orb grows in with one
    // ripple ring, so opening from a notification feels like
    // arriving at the download, not just opening the app.
    val entryScale = remember { Animatable(if (notificationEntry) 0.8f else 1f) }
    LaunchedEffect(notificationEntry) {
        if (notificationEntry) {
            entryScale.animateTo(1f, spring(stiffness = Spring.StiffnessLow))
            rippleScale.snapTo(1f)
            rippleAlpha.snapTo(0.45f)
            launch {
                rippleScale.animateTo(1.5f, tween(650, easing = FastOutSlowInEasing))
            }
            rippleAlpha.animateTo(0f, tween(650))
        }
    }

    // Outer container: room for the expanding ripple and the
    // progress ring around the orb — and for the press-glow halo,
    // which spills outside the orb.
    Box(
        modifier = Modifier
            .size(300.dp)
            .drawBehind {
                if (orbGlowAlpha > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.main.copy(alpha = 0.6f * orbGlowAlpha),
                                palette.main.copy(alpha = 0f)
                            ),
                            center = center,
                            radius = 185.dp.toPx()
                        )
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(240.dp)
                .graphicsLayer {
                    scaleX = rippleScale.value
                    scaleY = rippleScale.value
                    alpha = rippleAlpha.value
                }
                .border(2.dp, GetGoSky, CircleShape)
        )
        // Progress ring (only while downloading): a faint track
        // plus the filled arc for the overall progress. The two
        // accent colours are read here (composable scope) because
        // GetGoSky/GetGoBlue are @Composable getters and cannot
        // be read inside the Canvas draw scope below.
        val ringSky = GetGoSky
        val ringBlue = GetGoBlue
        if (progress != null) {
            Canvas(modifier = Modifier.size(256.dp)) {
                val stroke = 6.dp.toPx()
                val inset = Offset(stroke / 2f, stroke / 2f)
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = Color.White.copy(alpha = 0.15f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = inset,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.linearGradient(listOf(ringSky, ringBlue)),
                    startAngle = -90f,
                    sweepAngle = (progress * 360f).coerceIn(0f, 360f),
                    useCenter = false,
                    topLeft = inset,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        // v1.0: long-press cancel ring — red, filling over the
        // 3-second hold, so the user sees the cancel coming.
        if (cancelProgress.value > 0f) {
            Canvas(modifier = Modifier.size(256.dp)) {
                val stroke = 6.dp.toPx()
                val inset = Offset(stroke / 2f, stroke / 2f)
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = Color(0xFFE53935),
                    startAngle = -90f,
                    sweepAngle = (cancelProgress.value * 360f).coerceIn(0f, 360f),
                    useCenter = false,
                    topLeft = inset,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        // The orb itself. The whole gradient reads the accent
        // palette — the old mix had hardcoded blue stops, which
        // left the orb mostly blue with only a small accent
        // patch at the top-left. Glass build: the stops are
        // translucent (most opaque in the middle, where the
        // white label sits, frosted toward the rim) and the
        // border is brighter at the top — the same frosted-glass
        // treatment as the tab bar.
        Box(
            modifier = Modifier
                .size(240.dp)
                .graphicsLayer {
                    scaleX = pressScale * entryScale.value
                    scaleY = pressScale * entryScale.value
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.light.copy(alpha = 0.95f),
                            palette.sky.copy(alpha = 0.85f),
                            palette.main.copy(alpha = 0.75f),
                            palette.deep.copy(alpha = 0.6f),
                            palette.deeper.copy(alpha = 0.45f)
                        ),
                        center = androidx.compose.ui.geometry.Offset(110f, 80f),
                        radius = 340f
                    )
                )
                .border(
                    1.5.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.7f),
                            Color.White.copy(alpha = 0.25f)
                        )
                    ),
                    CircleShape
                )
                .pointerInput(cancellable) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = {
                            if (cancelArmed) {
                                cancelArmed = false
                                return@detectTapGestures
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            sounds.click()
                            scope.launch {
                                rippleScale.snapTo(1f)
                                rippleAlpha.snapTo(0.45f)
                                launch {
                                    rippleScale.animateTo(
                                        1.5f,
                                        tween(650, easing = FastOutSlowInEasing)
                                    )
                                }
                                rippleAlpha.animateTo(0f, tween(650))
                            }
                            onClick()
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Liquid rising inside the orb with a wave top.
            if (progress != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = progress.coerceIn(0f, 1f)
                    val fillHeight = size.height * p
                    val top = size.height - fillHeight
                    val path = Path().apply {
                        moveTo(0f, top)
                        val amplitude = 9f
                        val waves = 2.0
                        var x = 0f
                        while (x <= size.width) {
                            val y = top + amplitude * sin((x / size.width) * waves * PI).toFloat()
                            lineTo(x, y)
                            x += 6f
                        }
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path, Color.White.copy(alpha = 0.16f))
                }
            }
            // Glass build: soft top sheen — a radial white glow
            // fading down from the top of the orb. No hard edges
            // (beta4's specular pill read as a separate square;
            // this is a gradient, not a shape).
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.32f),
                            Color.White.copy(alpha = 0f)
                        ),
                        center = Offset(size.width / 2f, size.height * 0.12f),
                        radius = size.width * 0.55f
                    )
                )
            }
            // v1.0: red wash rising with the long-press hold.
            if (cancelProgress.value > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFE53935).copy(alpha = cancelProgress.value * 0.35f))
                )
            }
            // Rim light along the bottom edge.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .padding(horizontal = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.v3_download),
                    color = Color.White,
                    fontSize = 26.sp
                )
                if (progress != null) {
                    Text(
                        "${(progress * 100).toInt()}%",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 16.sp
                    )
                }
                // v1.0: while the cancel hold is running, the orb
                // says so in English (Taqi's wording).
                if (cancelProgress.value > 0f) {
                    Text(
                        stringResource(R.string.v3_release_to_cancel),
                        color = Color(0xFFFFCDD2),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/**
 * Beta5: the mini-player is hoisted to the activity so it stays
 * visible on Home AND the library screens while something plays.
 * Tap the bar (cover or name) to reopen the full player.
 *
 * Beta6.1: the left side is the video/audio COVER (a real
 * thumbnail from the file), not a bare play triangle.
 *
 * Beta6.2: the right side is a CLOSE (X) button that hides the
 * bar — Taqi X'd the play triangle twice ("he wants it gone").
 * Playback is NOT lost: tapping the bar reopens the full player,
 * and the bar comes back when the user plays something new or a
 * new download starts (the activity resets the dismissed flag).
 *
 * v1.0: the X is a SIBLING of the bar's tap area, not nested
 * inside it. Nested clickables collapse in semantics merging, so
 * a tap on the X was delivered to the bar (reopening the player)
 * instead of dismissing it — the close button must be its own
 * clickable, beside the tappable cover+name area.
 */
@Composable
fun MiniPlayerCard(
    playerState: PlayerState,
    onDismiss: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sounds = LocalUiSounds.current
    GlassCard(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .feedbackClickable(onClick = onOpenPlayer),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaCover(
                        localUri = playerState.uri,
                        remoteUrl = null,
                        isAudio = isAudioPath(playerState.uri),
                        size = 40.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        playerState.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                IconButton(onClick = { sounds.click(); onDismiss() }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.v3_dismiss)
                    )
                }
            }
            playerState.fraction?.let { fraction ->
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Beta6: a compact row for a finished download on Home, under the
 * orb — tapping it (or its play button) plays the file, same as
 * the library row.
 *
 * Beta6.1: the left side is the video cover / audio art, not a
 * bare Movie icon.
 */
@Composable
private fun RecentDownloadRow(item: LibraryItem, onPlay: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .feedbackClickable(shape = RoundedCornerShape(16.dp), onClick = onPlay)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaCover(
                localUri = item.uri,
                remoteUrl = null,
                isAudio = item.isAudio,
                size = 44.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name.ifBlank { item.uri },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 15.sp
                )
                Text(
                    FormatUtils.formatSize(item.sizeBytes),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.v3_play))
            }
        }
    }
}

/**
 * Beta3: the professional progress card — the in-app expanded
 * card of the Live Update. A curved (arc) progress ring with the
 * percent in the middle, the thick linear bar beneath it, the
 * live phase line while the job is still extracting at 0%
 * (with an animated indicator — the job is working, not stuck),
 * and Pause / Resume + Cancel + Restart-from-zero. The glass
 * touch is the same GlassCard everywhere; nothing here looks
 * cheap: no bare text row pretending to be a card.
 */
@Composable
private fun ProgressCard(
    download: Download,
    queuedCount: Int,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    // Beta4: opens the system Downloads screen. beta2 had this
    // pill wired to an empty onClick = {} — a dead button.
    onOpenDownloads: () -> Unit,
    // Beta6.1: the site thumbnail (yt-dlp metadata) for this
    // download — the card shows the cover while downloading, not
    // just after it finishes.
    thumbnailUrl: String? = null,
    // Beta3 (beta4): restart from zero — confirmed on
    // the screen, because it wipes downloaded progress.
    onRestart: () -> Unit
) {
    var showErrorDetails by remember { mutableStateOf(false) }
    val paused = download.status.name == "PAUSED"
    val targetProgress = (download.progress / 100f).coerceIn(0f, 1f)
    // The ring and the bar glide to each new percent instead of
    // jumping — one animated value drives both.
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(400),
        label = "progress"
    )
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MediaCover(
                    localUri = download.fileUri,
                    remoteUrl = thumbnailUrl,
                    isAudio = download.audioOnly,
                    size = 52.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (paused) stringResource(R.string.v3_paused) else stringResource(R.string.v3_downloading),
                        fontSize = 20.sp
                    )
                    Text(
                        download.title.ifBlank { download.url },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlassCircleButton(onClick = { if (paused) onResume() else onPause() }) {
                    Icon(
                        if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = if (paused) stringResource(R.string.v3_resume) else stringResource(R.string.v3_pause)
                    )
                }
                Spacer(Modifier.width(10.dp))
                GlassCircleButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.v3_cancel))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The arc: a 270° ring with the percent inside.
                ArcProgress(
                    progress = animatedProgress,
                    modifier = Modifier.size(96.dp)
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    // The real phase while nothing has downloaded
                    // yet ("Getting playlist info…",
                    // "Extracting video 3 of 55…") — with an
                    // animated spinner so the 0% stall reads as
                    // work in progress, never as a freeze. Once
                    // bytes flow, the percent + speed + ETA take
                    // over.
                    if (download.phase != null && download.progress == 0 && download.downloadedBytes <= 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = GetGoSky
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                download.phase!!,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp,
                                color = GetGoSky
                            )
                        }
                    } else {
                        val detail = buildString {
                            append(FormatUtils.formatProgress(download.downloadedBytes, download.totalBytes))
                            if (download.speedBytesPerSecond > 0) {
                                append(" • ")
                                append(FormatUtils.formatSpeed(download.speedBytesPerSecond))
                            }
                            if (download.etaSeconds > 0) {
                                append(" • ")
                                append(FormatUtils.formatEta(download.etaSeconds))
                            }
                        }
                        Text(detail, fontSize = 15.sp, color = GetGoSky)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // Thick rounded bar (the mockup's), not the thin Material one.
            ThickProgressBar(progress = animatedProgress)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Beta4: the queue count is a status chip, NOT a
                // button — beta2 made it a GlassPill with an empty
                // onClick = {}, a button that did nothing.
                GlassChip {
                    Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.v3_queue_pending, queuedCount), fontSize = 13.sp)
                }
                GlassPill(selected = false, onClick = onOpenDownloads) {
                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.v3_save_to_downloads), fontSize = 13.sp)
                }
                // Restart from zero (expanded card only — never
                // the capsule): deletes the partial and starts at
                // 0%. The confirmation dialog lives on the screen
                // (restartTarget); the card only asks for it.
                GlassPill(selected = false, onClick = onRestart) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.v3_restart), fontSize = 13.sp)
                }
            }
            // v1.0: a failed job shows the SHORT friendly line,
            // never the raw engine log (slot.failedMessage is the
            // raw yt-dlp text). Details holds the full log.
            if (!download.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            friendlyErrorMessageRes(
                                classifyEngineError(download.errorMessage)
                            )
                        ),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showErrorDetails = true }) {
                        Text(stringResource(R.string.v3_details), fontSize = 13.sp)
                    }
                }
                if (showErrorDetails) {
                    RawLogDialog(
                        raw = download.errorMessage!!,
                        onDismiss = { showErrorDetails = false }
                    )
                }
            }
        }
    }
}

/**
 * Beta3: the curved progress line — a 270° arc ring (gap at the
 * bottom) with the percent in the middle. Track is translucent,
 * the fill is the accent; round caps, no square ends.
 */
@Composable
private fun ArcProgress(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val palette = LocalAccent.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.12f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    color = palette.main,
                    startAngle = 135f,
                    sweepAngle = 270f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            "${(progress * 100).toInt()}%",
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Thick rounded progress bar: translucent track, blue gradient fill. */
@Composable
private fun ThickProgressBar(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(listOf(GetGoSky, GetGoBlue))
                )
        )
    }
}

@Composable
private fun LibraryRow(
    item: LibraryItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (item.isAudio) Icons.Filled.Audiotrack else Icons.Filled.Movie,
                contentDescription = null,
                tint = GetGoSky
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                Text(
                    FormatUtils.formatSize(item.sizeBytes),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.v3_play))
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.v3_share))
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.v3_rename))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.v3_delete))
            }
        }
    }
}

/**
 * (The Beta3 accent picker dialog lived here — opened by
 * long-pressing the logo. Removed: the logo is a plain display
 * now, and the accent changes from Settings only.)
 */
