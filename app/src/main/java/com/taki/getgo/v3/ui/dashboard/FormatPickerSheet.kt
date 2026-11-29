package com.taki.getgo.v3.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.v3.domain.model.AudioBitrate
import com.taki.getgo.v3.domain.model.AudioFormat
import com.taki.getgo.v3.domain.model.MediaInfo
import com.taki.getgo.v3.ui.theme.GetGoBlue
import com.taki.getgo.v3.util.FormatUtils
import androidx.compose.ui.res.stringResource
import com.taki.getgo.R

/**
 * Phase 2 format picker. Opens automatically when a pasted link's
 * formats arrive (best stream pre-selected), or from the Formats
 * button. Sizes are yt-dlp's own numbers — "~" means approximate
 * (the site did not give an exact size), never a guess presented
 * as exact. When a site offers no format list at all, this sheet
 * never opens and the simple quality picker is the fallback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatPickerSheet(
    state: DashboardUiState,
    onVideoFormatSelected: (String?) -> Unit,
    onAudioFormatChange: (String) -> Unit,
    onAudioBitrateChange: (String) -> Unit,
    onSubtitleLangsChange: (String) -> Unit,
    onEmbedSubtitlesChange: (Boolean) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onEmbedThumbnailChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val info: MediaInfo = state.mediaInfo ?: return
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Text(
                    info.title,
                    fontSize = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (info.durationSeconds > 0) {
                    Text(
                        FormatUtils.formatDuration(info.durationSeconds),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (!state.audioOnly && info.hasVideo) {
                item { SectionTitle(stringResource(R.string.v3_video_quality)) }
                item {
                    // "Best" = the legacy quality selector (auto).
                    FormatRow(
                        label = stringResource(R.string.v3_best_auto),
                        detail = stringResource(R.string.v3_best_auto_detail),
                        selected = state.selectedVideoFormatId == null,
                        onClick = { onVideoFormatSelected(null) }
                    )
                }
                items(info.videoFormats, key = { it.formatId }) { format ->
                    val size = if (format.bestSize > 0) {
                        (if (format.fileSize <= 0) "~" else "") +
                            FormatUtils.formatSize(format.bestSize)
                    } else {
                        stringResource(R.string.v3_size_unknown)
                    }
                    FormatRow(
                        label = format.label,
                        detail = "${format.ext.uppercase()} • $size",
                        selected = state.selectedVideoFormatId == format.formatId,
                        onClick = { onVideoFormatSelected(format.formatId) }
                    )
                }
            }

            if (state.audioOnly) {
                item { SectionTitle(stringResource(R.string.v3_audio_format)) }
                item {
                    ChipRow(
                        options = AudioFormat.ALL.map { it.uppercase() to it },
                        selected = state.audioFormat,
                        onSelect = onAudioFormatChange
                    )
                }
                item { SectionTitle(stringResource(R.string.v3_audio_bitrate)) }
                item {
                    ChipRow(
                        options = AudioBitrate.ALL.map { (if (it == AudioBitrate.BEST) stringResource(R.string.v3_bitrate_best) else AudioBitrate.label(it)) to it },
                        selected = state.audioBitrate,
                        onSelect = onAudioBitrateChange
                    )
                }
            }

            if (!state.audioOnly) {
                item { SectionTitle(stringResource(R.string.v3_subtitles)) }
                item {
                    OutlinedTextField(
                        value = state.subtitleLangs,
                        onValueChange = onSubtitleLangsChange,
                        placeholder = { Text(stringResource(R.string.v3_subtitles_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    ToggleRow(
                        label = stringResource(R.string.v3_embed_subtitles),
                        checked = state.embedSubtitles,
                        onChange = onEmbedSubtitlesChange
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.v3_file_details)) }
            item {
                ToggleRow(
                    label = stringResource(R.string.v3_embed_metadata),
                    checked = state.embedMetadata,
                    onChange = onEmbedMetadataChange
                )
            }
            item {
                ToggleRow(
                    label = stringResource(R.string.v3_embed_thumbnail),
                    checked = state.embedThumbnail,
                    onChange = onEmbedThumbnailChange
                )
            }

            item {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.v3_done)) }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 15.sp,
        color = GetGoBlue,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun FormatRow(
    label: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 8.dp)) {
            Text(label, fontSize = 16.sp)
            Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        options.forEach { (label, value) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GetGoBlue.copy(alpha = 0.35f)
                )
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
