package com.taki.getgo.v3.domain.model

/**
 * v3 domain model for one download job. This is the UI-facing shape;
 * the Room entity ([DownloadItemEntity]) is the stored shape and the
 * repository maps between the two, so the UI never depends on the
 * database layout.
 */
data class Download(
    val url: String,
    val title: String,
    val fileName: String,
    val status: DownloadStatus,
    val progress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSecond: Long,
    val etaSeconds: Long,
    val audioOnly: Boolean,
    val quality: String,
    val format: String,
    // Phase 2: the format options of this job (default = legacy
    // behaviour: best video, MP3 best quality, no subtitles,
    // metadata + cover embedded).
    val options: DownloadOptions = DownloadOptions.defaults(),
    val playlistId: String?,
    val fileUri: String?,
    val errorMessage: String?,
    val retryCount: Int,
    val createdAt: Long,
    val completedAt: Long?,
    // Beta3: the live extraction phase ("Getting playlist
    // info…", "Extracting video 3 of 55"). Transient, in-memory
    // only — never stored in Room, never written by the
    // repository; the dashboard ViewModel merges it in from
    // DownloadPhaseStore. Shown only while progress is 0 and no
    // bytes have arrived yet.
    val phase: String? = null
) {
    /** 0..1 fraction, or null when the total size is unknown. */
    val fraction: Float?
        get() = if (totalBytes > 0) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val isActive: Boolean
        get() = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

/** One downloaded media file as shown in the Library tabs. */
data class LibraryItem(
    val name: String,
    val sizeBytes: Long,
    val uri: String,
    val timeMillis: Long,
    val isAudio: Boolean
)

/** A playlist the user asked GetGo to download (beta feature). */
data class Playlist(
    val id: String,
    val title: String,
    val url: String,
    val itemCount: Int,
    val downloadedCount: Int,
    val createdAt: Long
)

/** Cached metadata for a link, so a second paste is instant. */
data class MediaMetadata(
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationMs: Long?,
    val formatsJson: String,
    val fetchedAt: Long
)
