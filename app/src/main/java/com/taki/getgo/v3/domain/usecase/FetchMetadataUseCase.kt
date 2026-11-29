package com.taki.getgo.v3.domain.usecase

import com.taki.getgo.v3.data.engine.MetadataFetcher
import com.taki.getgo.v3.data.repository.MetadataRepository
import com.taki.getgo.v3.domain.model.MediaInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import javax.inject.Inject

/**
 * Fetch a link's formats: cache first (24h TTL), live yt-dlp
 * `getInfo` on a miss. A failure is returned as a failure — the
 * caller falls back to the simple quality picker, never to fake
 * formats.
 */
class FetchMetadataUseCase @Inject constructor(
    private val repository: MetadataRepository,
    @ApplicationContext private val context: Context
) {
    suspend operator fun invoke(url: String): Result<MediaInfo> {
        repository.getMediaInfo(url)?.let { return Result.success(it) }
        val fetcher = MetadataFetcher(context)
        val result = fetcher.fetch(url)
        result.onSuccess { repository.saveMediaInfo(it) }
        return result
    }
}
