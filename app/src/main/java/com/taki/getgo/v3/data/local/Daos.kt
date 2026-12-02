package com.taki.getgo.v3.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    /** Active work first (downloading, then queued, then paused), newest first. */
    @Query(
        "SELECT * FROM downloads ORDER BY " +
            "CASE status WHEN 'DOWNLOADING' THEN 0 WHEN 'QUEUED' THEN 1 " +
            "WHEN 'PAUSED' THEN 2 ELSE 3 END, createdAt DESC"
    )
    fun observeAll(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('DOWNLOADING', 'QUEUED') ORDER BY createdAt ASC")
    fun observeActive(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): DownloadItemEntity?

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT 1")
    suspend fun nextQueued(): DownloadItemEntity?

    /** One-shot read of completed jobs, for the Library merge. */
    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY completedAt DESC")
    suspend fun getCompleted(): List<DownloadItemEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'QUEUED'")
    fun observeQueuedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadItemEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress WHERE url = :url")
    suspend fun updateStatus(url: String, status: String, progress: Int)

    @Query(
        "UPDATE downloads SET progress = :progress, downloadedBytes = :downloaded, " +
            "totalBytes = :total, speedBytesPerSecond = :speed, etaSeconds = :eta WHERE url = :url"
    )
    suspend fun updateProgress(
        url: String,
        progress: Int,
        downloaded: Long,
        total: Long,
        speed: Long,
        eta: Long
    )

    @Query(
        "UPDATE downloads SET status = :status, fileName = :fileName, fileUri = :fileUri, " +
            "completedAt = :completedAt, progress = 100 WHERE url = :url"
    )
    suspend fun markCompleted(
        url: String,
        status: String,
        fileName: String,
        fileUri: String?,
        completedAt: Long
    )

    @Query("UPDATE downloads SET status = :status, errorMessage = :error, retryCount = :retries WHERE url = :url")
    suspend fun markFailed(url: String, status: String, error: String?, retries: Int)

    @Query("DELETE FROM downloads WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    /** Library delete: remove the history row for a saved file. */
    @Query("DELETE FROM downloads WHERE fileUri = :fileUri")
    suspend fun deleteByFileUri(fileUri: String)

    /** Phase 4: Library rename — keep the history row's name in sync. */
    @Query("UPDATE downloads SET fileName = :fileName WHERE fileUri = :fileUri")
    suspend fun updateFileNameByUri(fileUri: String, fileName: String)

    /** History cleanup: keep the Library (completed files) but drop old failed/cancelled rows. */
    @Query("DELETE FROM downloads WHERE status IN ('FAILED', 'CANCELLED') AND createdAt < :before")
    suspend fun deleteOldFailed(before: Long)
}

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PlaylistItemEntity>)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeItems(playlistId: String): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId AND selected = 1 AND downloaded = 0 ORDER BY position ASC")
    suspend fun nextPendingItems(playlistId: String): List<PlaylistItemEntity>

    @Query("UPDATE playlist_items SET downloaded = 1 WHERE playlistId = :playlistId AND url = :url")
    suspend fun markItemDownloaded(playlistId: String, url: String)

    @Query("UPDATE playlist_items SET selected = :selected WHERE playlistId = :playlistId AND url = :url")
    suspend fun setItemSelected(playlistId: String, url: String, selected: Boolean)

    @Query("UPDATE playlists SET downloadedCount = downloadedCount + 1 WHERE id = :playlistId")
    suspend fun incrementDownloaded(playlistId: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun deleteItems(playlistId: String)

    /** Beta3: delete specific items (single or multi-select). */
    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND url IN (:urls)")
    suspend fun deleteItemsByUrls(playlistId: String, urls: List<String>)

    /**
     * Beta3: drop the downloaded counter for deleted items that
     * were downloaded. Runs BEFORE the delete (the subquery
     * counts the items being deleted); clamped at zero.
     */
    @Query(
        "UPDATE playlists SET downloadedCount = MAX(0, downloadedCount - " +
            "(SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId " +
            "AND url IN (:urls) AND downloaded = 1)) WHERE id = :playlistId"
    )
    suspend fun decrementDownloadedForDeleted(playlistId: String, urls: List<String>)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
}

@Dao
interface MetadataDao {

    @Query("SELECT * FROM metadata_cache WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): MetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: MetadataEntity)

    /** Prune entries older than the given timestamp (repository calls this on start). */
    @Query("DELETE FROM metadata_cache WHERE fetchedAt < :before")
    suspend fun deleteOlderThan(before: Long)
}
