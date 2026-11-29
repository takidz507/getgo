package com.taki.getgo.v3.domain.repository

import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.model.LibraryItem
import kotlinx.coroutines.flow.Flow

/**
 * The download queue and history. One implementation, Room-backed,
 * used by the ViewModel and by the foreground service alike, so
 * both always see the same queue.
 */
interface DownloadRepository {

    /** All jobs, active first, newest first. Drives the dashboard. */
    fun observeDownloads(): Flow<List<Download>>

    /** Jobs that are downloading or queued right now. */
    fun observeActive(): Flow<List<Download>>

    /** Number of queued jobs (shown on the progress card). */
    fun observeQueuedCount(): Flow<Int>

    suspend fun getByUrl(url: String): Download?

    /** The next queued job, or null when the queue is empty. */
    suspend fun nextQueued(): Download?

    /** Enqueue a new job (or re-enqueue an existing one). */
    suspend fun enqueue(download: Download)

    suspend fun updateStatus(url: String, status: DownloadStatus, progress: Int)

    suspend fun updateProgress(
        url: String,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSecond: Long,
        etaSeconds: Long
    )

    suspend fun markCompleted(url: String, fileName: String, fileUri: String?)

    suspend fun markFailed(url: String, error: String?, retries: Int)

    suspend fun delete(url: String)

    /** Remove the history row for a saved file (Library delete). */
    suspend fun deleteByFileUri(fileUri: String)

    /**
     * Library files on the device: Room COMPLETED jobs merged with
     * the legacy v2 index (files downloaded by GetGo v2.4.0), newest
     * first, de-duplicated by URI.
     */
    suspend fun libraryItems(): List<LibraryItem>

    /**
     * Phase 4: rename a saved file (MediaStore + index + Room row).
     * The extension is kept when the new name has none.
     */
    suspend fun renameItem(uri: String, newName: String): Boolean

    /**
     * Phase 4: MediaScanner-style sync — prune index entries whose
     * file is gone, discover files in Download/GetGo that the index
     * never saw, then return the fresh Library list.
     */
    suspend fun syncLibrary(): List<LibraryItem>
}
