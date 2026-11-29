package com.taki.getgo.v3.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One download job, stored in Room. The URL is the primary key: a
 * link identifies its job, and re-downloading the same link updates
 * the same row instead of creating a duplicate.
 *
 * Status values are the names of [com.taki.getgo.v3.domain.model.DownloadStatus].
 * Sizes are bytes; -1 means unknown. Speed/ETA are the last observed
 * values, kept so the UI can show them after a process restart.
 */
@Entity(tableName = "downloads")
data class DownloadItemEntity(
    @PrimaryKey val url: String,
    val title: String,
    val fileName: String,
    val status: String,
    val progress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSecond: Long,
    val etaSeconds: Long,
    val audioOnly: Boolean,
    val quality: String,
    val format: String,
    // Phase 2: the format options of this job, so a paused row
    // resumes with the same options it started with.
    val audioFormat: String = "mp3",
    val audioBitrate: String = "0",
    val videoFormatId: String? = null,
    val subtitleLangs: String = "",
    val subtitleFormat: String = "srt",
    val embedSubtitles: Boolean = false,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val playlistId: String?,
    val fileUri: String?,
    val errorMessage: String?,
    val retryCount: Int,
    val createdAt: Long,
    val completedAt: Long?
)

/**
 * A playlist (beta). One row per playlist; its entries live in
 * [PlaylistItemEntity]. `downloadedCount` is denormalised here so
 * the list screen never has to count rows.
 */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val itemCount: Int,
    val downloadedCount: Int,
    val createdAt: Long
)

/**
 * One entry of a playlist. (playlistId, url) is the key: the same
 * video cannot appear twice in one playlist. `selected` is the
 * user's per-item choice — a playlist can be downloaded in full
 * or only the items the user ticked.
 */
@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "url"]
)
data class PlaylistItemEntity(
    val playlistId: String,
    val url: String,
    val title: String,
    val position: Int,
    val selected: Boolean,
    val downloaded: Boolean
)

/**
 * Cached metadata for a link (title, thumbnail, formats). The
 * formats are stored as the raw JSON yt-dlp returned, so the
 * quality picker can be built from cache without re-running the
 * extractor. Entries older than 24h are treated as stale by the
 * repository and refreshed on next use.
 */
@Entity(tableName = "metadata_cache")
data class MetadataEntity(
    @PrimaryKey val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationMs: Long?,
    val formatsJson: String,
    val fetchedAt: Long
)
