package com.taki.getgo.v3.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.taki.getgo.DownloadIndex
import com.taki.getgo.v3.data.local.DownloadDao
import com.taki.getgo.v3.data.local.toDomain
import com.taki.getgo.v3.data.local.toEntity
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.domain.repository.DownloadRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed downloads. The legacy v2 [DownloadIndex] text file is
 * read only for the Library merge — v3 writes everything to Room,
 * and the index stays as a read-only bridge so files downloaded by
 * GetGo v2.4.0 keep showing up in the v3 Library.
 */
@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val dao: DownloadDao,
    @ApplicationContext private val context: Context
) : DownloadRepository {

    override fun observeDownloads(): Flow<List<Download>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActive(): Flow<List<Download>> =
        dao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeQueuedCount(): Flow<Int> = dao.observeQueuedCount()

    override suspend fun getByUrl(url: String): Download? =
        dao.getByUrl(url)?.toDomain()

    override suspend fun nextQueued(): Download? =
        dao.nextQueued()?.toDomain()

    override suspend fun enqueue(download: Download) {
        dao.upsert(download.toEntity())
    }

    override suspend fun updateStatus(url: String, status: DownloadStatus, progress: Int) {
        dao.updateStatus(url, status.name, progress)
    }

    override suspend fun updateProgress(
        url: String,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSecond: Long,
        etaSeconds: Long
    ) {
        dao.updateProgress(url, progress, downloadedBytes, totalBytes, speedBytesPerSecond, etaSeconds)
    }

    override suspend fun markCompleted(url: String, fileName: String, fileUri: String?) {
        dao.markCompleted(url, DownloadStatus.COMPLETED.name, fileName, fileUri, System.currentTimeMillis())
    }

    override suspend fun markFailed(url: String, error: String?, retries: Int) {
        dao.markFailed(url, DownloadStatus.FAILED.name, error, retries)
    }

    override suspend fun delete(url: String) {
        dao.deleteByUrl(url)
    }

    override suspend fun deleteByFileUri(fileUri: String) {
        dao.deleteByFileUri(fileUri)
    }

    override suspend fun libraryItems(): List<LibraryItem> {
        val fromRoom = dao.getCompleted()
            .filter { it.fileUri != null }
            .map { e ->
                LibraryItem(
                    name = e.fileName,
                    sizeBytes = e.totalBytes,
                    uri = e.fileUri!!,
                    timeMillis = e.completedAt ?: e.createdAt,
                    isAudio = e.audioOnly || isAudioName(e.fileName)
                )
            }
        // Legacy v2 files (text index), de-duplicated by URI.
        val seen = fromRoom.map { it.uri }.toSet()
        val legacy = DownloadIndex.read(context)
            .filter { it.uri !in seen }
            .map { e ->
                LibraryItem(
                    name = e.name,
                    sizeBytes = e.sizeBytes,
                    uri = e.uri,
                    timeMillis = e.timeMillis,
                    isAudio = isAudioName(e.name)
                )
            }
        return (fromRoom + legacy).sortedByDescending { it.timeMillis }
    }

    override suspend fun renameItem(uri: String, newName: String): Boolean {
        val oldEntry = DownloadIndex.read(context).firstOrNull { it.uri == uri }
        val oldName = oldEntry?.name
            ?: dao.getCompleted().firstOrNull { it.fileUri == uri }?.fileName
            ?: return false
        val finalName = ensureExtension(newName.trim(), oldName)
        if (finalName == oldName) return true
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalName)
        }
        val updated = runCatching {
            context.contentResolver.update(Uri.parse(uri), values, null, null)
        }.getOrDefault(0)
        if (updated <= 0) return false
        oldEntry?.let { e ->
            DownloadIndex.remove(context, e)
            DownloadIndex.append(
                context,
                DownloadIndex.Entry(finalName, e.sizeBytes, e.uri, e.timeMillis)
            )
        }
        dao.updateFileNameByUri(uri, finalName)
        return true
    }

    override suspend fun syncLibrary(): List<LibraryItem> {
        // 1. Prune index entries whose file is gone (deleted from
        //    the Files app, an SD-card swap, ...). A URI that no
        //    longer opens is a dead row, not a download.
        DownloadIndex.read(context).forEach { entry ->
            val resolves = runCatching {
                context.contentResolver.openInputStream(Uri.parse(entry.uri))?.close()
                true
            }.getOrDefault(false)
            if (!resolves) DownloadIndex.remove(context, entry)
        }
        // 2. Discover files in Download/GetGo that the index never
        //    saw (saved by another means). MediaStore already
        //    knows them; the index just needs to catch up.
        val knownUris = (
            dao.getCompleted().mapNotNull { it.fileUri } +
                DownloadIndex.read(context).map { it.uri }
            ).toSet()
        queryGetGoFolder().filter { it.uri !in knownUris }.forEach { found ->
            DownloadIndex.append(
                context,
                DownloadIndex.Entry(found.name, found.sizeBytes, found.uri, found.timeMillis)
            )
        }
        return libraryItems()
    }

    /** Files in the Download/GetGo folder, straight from MediaStore. */
    private fun queryGetGoFolder(): List<LibraryItem> {
        val out = ArrayList<LibraryItem>()
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_MODIFIED
        )
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ?"
        val args = arrayOf("Download/GetGo/")
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection, selection, args, null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    val date = cursor.getLong(dateCol) * 1000
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, id
                    ).toString()
                    out.add(LibraryItem(name, size, uri, date, isAudioName(name)))
                }
            }
        }
        return out
    }

    /** Keep the old extension when the new name has none, so a
     * renamed video stays a video and a renamed song stays a song. */
    private fun ensureExtension(newName: String, oldName: String): String {
        if (newName.contains('.')) return newName
        val dot = oldName.lastIndexOf('.')
        if (dot <= 0) return newName
        return newName + oldName.substring(dot)
    }

    private fun isAudioName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".opus") || lower.endsWith(".flac") ||
            lower.endsWith(".aac") || lower.endsWith(".wav")
    }
}
