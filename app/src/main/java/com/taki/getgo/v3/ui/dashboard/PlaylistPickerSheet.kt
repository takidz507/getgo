package com.taki.getgo.v3.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.R
import com.taki.getgo.v3.util.FormatUtils

/**
 * v1.0: the playlist entry list, the Seal way — but in GetGo's
 * own UI. A pasted playlist link resolves (flat fetch, no
 * per-video formats) into this sheet: the playlist title, the
 * video count, every video with a checkbox (all selected by
 * default), and one button that downloads the selection, each
 * video as its own job. Nothing downloads until the user
 * confirms here — the playlist URL itself is never enqueued.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    state: DashboardUiState,
    onToggleItem: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val draft = state.playlistDraft ?: return
    val selectedCount = state.playlistSelected.size
    val allSelected = selectedCount == draft.entries.size && draft.entries.isNotEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                draft.title,
                fontSize = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.v3_playlist_videos, draft.entries.size),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { onSelectAll(!allSelected) }) {
                    Text(
                        stringResource(
                            if (allSelected) R.string.v3_deselect_all
                            else R.string.v3_select_all
                        ),
                        fontSize = 14.sp
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(draft.entries, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = entry.id in state.playlistSelected,
                            onCheckedChange = { onToggleItem(entry.id) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.title,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            entry.durationSeconds?.let { seconds ->
                                Text(
                                    FormatUtils.formatDuration(seconds.toInt()),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onDownload,
                enabled = selectedCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (allSelected) R.string.v3_download_all
                        else R.string.v3_download_selected, selectedCount
                    ),
                    fontSize = 16.sp
                )
            }
        }
    }
}

/**
 * v1.0: the raw engine log, shown ONLY behind a Details tap.
 * The main screen never shows this text — the short friendly
 * line is what the user sees everywhere else.
 */
@Composable
fun RawLogDialog(raw: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.v3_dismiss))
            }
        },
        text = {
            Text(raw, fontSize = 12.sp)
        }
    )
}
