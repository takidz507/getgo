package com.taki.getgo.v3.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.R
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.domain.model.Playlist
import com.taki.getgo.v3.domain.repository.PlaylistItem
import com.taki.getgo.v3.ui.theme.GetGoBlue
import com.taki.getgo.v3.ui.theme.GlassCard
import com.taki.getgo.v3.ui.theme.LocalUiSounds
import com.taki.getgo.v3.ui.theme.MediaCover
import com.taki.getgo.v3.ui.theme.feedbackClickable
import com.taki.getgo.v3.util.FormatUtils
import kotlinx.coroutines.launch

/**
 * Beta5: one library screen per tab (All / Videos / Audio /
 * Playlists). Before beta5 the tabs only changed a filter on the
 * SAME dashboard screen — the list showed at the bottom and Taqi
 * rightly said a tab must take him to its own screen. Each tab
 * is now a separate [Destination.Library], reached with a
 * liquid-glass transition (fade + scale + a short slide) from
 * DashboardActivity. The header names the section and the list
 * fills the screen; the tab bar stays pinned at the very bottom
 * (hoisted to the activity).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    tab: LibraryTab,
    state: DashboardUiState,
    onPlayItem: (LibraryItem) -> Unit,
    onShareItem: (LibraryItem) -> Unit,
    onDeleteItem: (LibraryItem) -> Unit,
    onRenameItem: (LibraryItem, String) -> Unit,
    onTogglePlaylist: (String) -> Unit,
    onDownloadPlaylistItem: (PlaylistItem) -> Unit,
    onDownloadPlaylist: (String) -> Unit,
    // Beta3 (beta4): playlist delete + multi-select. Defaults keep
    // the beta5 navigation test compiling without the new wiring.
    onDeletePlaylist: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteSelectedPlaylistItems: (Boolean) -> Unit = {},
    onDownloadSelectedPlaylistItems: () -> Unit = {},
    onTogglePlaylistItemSelection: (PlaylistItem) -> Unit = {},
    onClearPlaylistSelection: () -> Unit = {},
    // Beta6: opened from a "download finished" notification —
    // the list plays the same one-time liquid-glass entry as Home.
    notificationEntry: Boolean = false,
    onEntranceFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var renameTarget by remember { mutableStateOf<LibraryItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    // Beta3 (beta4): playlist delete confirmations. The delete
    // dialogs carry a checkbox for "also delete the downloaded
    // files" — the choice is made inside the dialog, before
    // anything is deleted.
    var deletePlaylistTarget by remember { mutableStateOf<Playlist?>(null) }
    var deletePlaylistFiles by remember { mutableStateOf(false) }
    var deleteItemsConfirm by remember { mutableStateOf(false) }
    var deleteItemsFiles by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current

    // Beta6: notification entry — fade + slight scale, once.
    val entryAlpha = remember { Animatable(if (notificationEntry) 0f else 1f) }
    val entryScale = remember { Animatable(if (notificationEntry) 0.97f else 1f) }
    LaunchedEffect(notificationEntry) {
        if (notificationEntry) {
            // Clear first (see DashboardScreen): once the
            // animation has started, the flag has served its
            // purpose — no replay on the way back.
            onEntranceFinished()
            launch { entryAlpha.animateTo(1f, tween(350)) }
            entryScale.animateTo(1f, spring(stiffness = Spring.StiffnessLow))
        }
    }

    val title = when (tab) {
        LibraryTab.ALL -> "All"
        LibraryTab.VIDEOS -> "Videos"
        LibraryTab.AUDIO -> "Audio"
        LibraryTab.PLAYLISTS -> "Playlists"
    }
    val count = when (tab) {
        LibraryTab.PLAYLISTS -> state.playlists.size
        else -> state.visibleLibrary.size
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
            }
    ) {
        // Section header: title + item count.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.weight(1f))
            Text(
                "$count",
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            if (tab == LibraryTab.PLAYLISTS) {
                items(state.playlists, key = { it.id }) { playlist ->
                    val expanded = state.expandedPlaylistId == playlist.id
                    val pendingCount = (playlist.itemCount - playlist.downloadedCount).coerceAtLeast(0)
                    val selectionMode = state.selectedPlaylistItems.isNotEmpty()
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .feedbackClickable(shape = RoundedCornerShape(14.dp)) { onTogglePlaylist(playlist.id) }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Beta6.1: playlist cover — the
                                // playlist URL's site thumbnail, else
                                // the first item's thumbnail.
                                MediaCover(
                                    localUri = null,
                                    remoteUrl = state.thumbnails[playlist.url]
                                        ?: state.expandedItems.firstOrNull()?.let { state.thumbnails[it.url] },
                                    isAudio = false,
                                    size = 40.dp,
                                    fallbackIcon = Icons.Filled.PlaylistPlay
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (playlist.itemCount > 0 && playlist.downloadedCount >= playlist.itemCount) {
                                            stringResource(R.string.v3_playlist_completed)
                                        } else {
                                            stringResource(
                                                R.string.v3_playlist_count,
                                                playlist.downloadedCount,
                                                playlist.itemCount
                                            )
                                        },
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                // Beta3 (beta4): one-tap resume on
                                // the card itself — continues the
                                // pending videos only, no
                                // re-selecting, no re-downloading
                                // what is done.
                                if (pendingCount > 0) {
                                    TextButton(
                                        onClick = { sounds.click(); onDownloadPlaylist(playlist.id) }
                                    ) {
                                        Text(stringResource(R.string.v3_download))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        sounds.click()
                                        deletePlaylistFiles = false
                                        deletePlaylistTarget = playlist
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.v3_playlist_delete)
                                    )
                                }
                                Text(if (expanded) "▲" else "▼", fontSize = 13.sp)
                            }
                            if (expanded) {
                                TextButton(
                                    onClick = { sounds.click(); onDownloadPlaylist(playlist.id) },
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Text(stringResource(R.string.v3_download_all_pending))
                                }
                                // Beta3 (beta4): multi-select action
                                // bar (long-press an item to start
                                // selecting). Same mode serves
                                // "Download selected" and "Delete
                                // selected".
                                if (selectionMode) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.v3_selected_count,
                                                state.selectedPlaylistItems.size
                                            ),
                                            fontSize = 14.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onDownloadSelectedPlaylistItems) {
                                            Text(
                                                stringResource(
                                                    R.string.v3_download_selected,
                                                    state.selectedPlaylistItems.size
                                                )
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                deleteItemsFiles = false
                                                deleteItemsConfirm = true
                                            }
                                        ) {
                                            Text(stringResource(R.string.v3_delete_selected))
                                        }
                                        TextButton(onClick = onClearPlaylistSelection) {
                                            Text(stringResource(R.string.v3_cancel))
                                        }
                                    }
                                }
                                state.expandedItems.forEach { item ->
                                    val selected = state.selectedPlaylistItems.contains(item.url)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectionMode) {
                                                        onTogglePlaylistItemSelection(item)
                                                    }
                                                },
                                                onLongClick = {
                                                    onTogglePlaylistItemSelection(item)
                                                }
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Selection tick (long-press
                                        // to select, tap to toggle
                                        // while selecting).
                                        if (selectionMode || selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) GetGoBlue
                                                        else Color.Transparent
                                                    )
                                                    .border(
                                                        1.5.dp,
                                                        if (selected) GetGoBlue
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                item.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontSize = 15.sp
                                            )
                                            Text(
                                                if (item.downloaded) stringResource(R.string.v3_downloaded) else stringResource(R.string.v3_not_downloaded),
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!item.downloaded && !selectionMode) {
                                            TextButton(
                                                onClick = { sounds.click(); onDownloadPlaylistItem(item) }
                                            ) {
                                                Text(stringResource(R.string.v3_download))
                                            }
                                        }
                                    }
                                }
                                if (state.expandedItems.isEmpty()) {
                                    Text(
                                        stringResource(R.string.v3_playlist_no_items),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (state.playlists.isEmpty()) {
                    item {
                        EmptyListMessage(
                            text = stringResource(R.string.v3_no_playlists),
                            centered = true
                        )
                    }
                }
            } else {
                items(state.visibleLibrary, key = { it.uri }) { item ->
                    LibraryRow(
                        item = item,
                        onPlay = { onPlayItem(item) },
                        onShare = { onShareItem(item) },
                        onDelete = { onDeleteItem(item) },
                        onRename = {
                            renameTarget = item
                            renameText = item.name
                        }
                    )
                }
                if (state.visibleLibrary.isEmpty()) {
                    item {
                        EmptyListMessage(
                            text = stringResource(R.string.v3_no_downloads),
                            centered = true
                        )
                    }
                }
            }
        }
    }

    // Rename dialog (moved here from the dashboard with the list).
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.v3_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    sounds.click()
                    onRenameItem(target, renameText)
                    renameTarget = null
                }) { Text(stringResource(R.string.v3_rename)) }
            },
            dismissButton = {
                TextButton(onClick = { sounds.click(); renameTarget = null }) { Text(stringResource(R.string.v3_cancel)) }
            }
        )
    }

    // Beta3 (beta4): delete a whole playlist — always confirmed,
    // with the "list only vs also delete the downloaded files"
    // choice (nothing is deleted before this dialog).
    deletePlaylistTarget?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deletePlaylistTarget = null },
            title = { Text(stringResource(R.string.v3_delete_playlist_title)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.v3_delete_playlist_text,
                            playlist.title,
                            playlist.itemCount
                        )
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = deletePlaylistFiles,
                            onCheckedChange = { deletePlaylistFiles = it }
                        )
                        Text(stringResource(R.string.v3_delete_files_too), fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    sounds.click()
                    onDeletePlaylist(playlist.id, deletePlaylistFiles)
                    deletePlaylistTarget = null
                }) { Text(stringResource(R.string.v3_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { sounds.click(); deletePlaylistTarget = null }) { Text(stringResource(R.string.v3_cancel)) }
            }
        )
    }

    // Beta3 (beta4): delete the selected playlist items — same choice.
    if (deleteItemsConfirm) {
        AlertDialog(
            onDismissRequest = { deleteItemsConfirm = false },
            title = {
                Text(
                    stringResource(
                        R.string.v3_delete_items_title,
                        state.selectedPlaylistItems.size
                    )
                )
            },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = deleteItemsFiles,
                            onCheckedChange = { deleteItemsFiles = it }
                        )
                        Text(stringResource(R.string.v3_delete_files_too), fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    sounds.click()
                    onDeleteSelectedPlaylistItems(deleteItemsFiles)
                    deleteItemsConfirm = false
                }) { Text(stringResource(R.string.v3_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { sounds.click(); deleteItemsConfirm = false }) { Text(stringResource(R.string.v3_cancel)) }
            }
        )
    }
}

/**
 * Empty-list message. When the list is the only content, the
 * message sits centred in the free space (the list fills the
 * screen) instead of hugging the top with void below it.
 */
@Composable
internal fun LazyItemScope.EmptyListMessage(text: String, centered: Boolean) {
    if (centered) {
        Box(
            modifier = Modifier.fillParentMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    } else {
        Text(
            text,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp)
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
    val sounds = LocalUiSounds.current
    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Beta6.1: the left side is the video cover / audio
            // art, not a bare Movie icon.
            MediaCover(
                localUri = item.uri,
                remoteUrl = null,
                isAudio = item.isAudio,
                size = 44.dp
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
            IconButton(onClick = { sounds.click(); onPlay() }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.v3_play))
            }
            IconButton(onClick = { sounds.click(); onShare() }) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.v3_share))
            }
            IconButton(onClick = { sounds.click(); onRename() }) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.v3_rename))
            }
            IconButton(onClick = { sounds.click(); onDelete() }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.v3_delete))
            }
        }
    }
}
