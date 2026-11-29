package com.taki.getgo.v3.data.repository

import com.taki.getgo.v3.data.engine.FormatCodec
import com.taki.getgo.v3.data.engine.FormatPicker
import com.taki.getgo.v3.data.local.MetadataDao
import com.taki.getgo.v3.data.local.toDomain
import com.taki.getgo.v3.data.local.toEntity
import com.taki.getgo.v3.domain.model.MediaInfo
import com.taki.getgo.v3.domain.model.MediaMetadata
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Metadata cache with a 24h TTL. A cached entry makes a second
 * paste of the same link instant (title + formats without running
 * the extractor again). Stale entries are refreshed by the caller.
 */
@Singleton
class MetadataRepository @Inject constructor(
    private val dao: MetadataDao
) {
    companion object {
        const val TTL_MILLIS: Long = 24 * 60 * 60 * 1000L
    }

    suspend fun getFresh(url: String, now: Long = System.currentTimeMillis()): MediaMetadata? {
        val entry = dao.getByUrl(url) ?: return null
        if (now - entry.fetchedAt > TTL_MILLIS) return null
        return entry.toDomain()
    }

    suspend fun save(metadata: MediaMetadata) {
        dao.upsert(metadata.toEntity())
    }

    /** Full picker data from cache, or null (miss / stale). */
    suspend fun getMediaInfo(url: String, now: Long = System.currentTimeMillis()): MediaInfo? {
        val entry = dao.getByUrl(url) ?: return null
        if (now - entry.fetchedAt > TTL_MILLIS) return null
        val formats = FormatCodec.decode(entry.formatsJson)
        return MediaInfo(
            url = url,
            title = entry.title,
            thumbnailUrl = entry.thumbnailUrl,
            durationSeconds = ((entry.durationMs ?: 0L) / 1000).toInt(),
            videoFormats = FormatPicker.pickVideo(formats),
            audioFormats = FormatPicker.pickAudio(formats)
        )
    }

    suspend fun saveMediaInfo(info: MediaInfo) {
        val all = info.videoFormats + info.audioFormats
        dao.upsert(
            MediaMetadata(
                url = info.url,
                title = info.title,
                thumbnailUrl = info.thumbnailUrl,
                durationMs = info.durationSeconds.toLong() * 1000,
                formatsJson = FormatCodec.encode(all),
                fetchedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun prune(now: Long = System.currentTimeMillis()) {
        dao.deleteOlderThan(now - TTL_MILLIS)
    }
}
