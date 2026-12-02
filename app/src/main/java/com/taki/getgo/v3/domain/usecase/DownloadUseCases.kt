package com.taki.getgo.v3.domain.usecase

import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadOptions
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.repository.DownloadRepository
import javax.inject.Inject

/**
 * Enqueue a link for download. Validation is honest and local:
 * only http(s) links are accepted, torrents/magnets are refused
 * with a clear message (never silently), and an already-queued or
 * running link is not duplicated.
 */
class EnqueueDownloadUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    sealed class Result {
        data class Enqueued(val download: Download) : Result()
        data class Rejected(val reason: String) : Result()
        data class AlreadyQueued(val download: Download) : Result()
    }

    suspend operator fun invoke(
        rawLink: String,
        audioOnly: Boolean,
        quality: String,
        options: DownloadOptions = DownloadOptions.defaults(),
        // v1.0: playlist downloads tag their rows with the
        // playlist id, so a playlist's items stay grouped.
        // Beta3: without it the playlist's "12/55 downloaded"
        // counter can never move — the service marks the item
        // downloaded on completion using this id.
        playlistId: String? = null
    ): Result {
        val link = rawLink.trim()
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            return Result.Rejected("That link does not look like a web link. It must start with http:// or https://")
        }
        if (link.startsWith("magnet:")) {
            return Result.Rejected("Torrents and magnets are not in GetGo.")
        }
        val existing = repository.getByUrl(link)
        if (existing != null && (existing.status == DownloadStatus.QUEUED || existing.status == DownloadStatus.DOWNLOADING)) {
            return Result.AlreadyQueued(existing)
        }
        val download = Download(
            url = link,
            title = link,
            fileName = "",
            status = DownloadStatus.QUEUED,
            progress = 0,
            downloadedBytes = 0,
            totalBytes = -1,
            speedBytesPerSecond = 0,
            etaSeconds = 0,
            audioOnly = audioOnly,
            quality = quality,
            format = "",
            options = options,
            playlistId = playlistId,
            fileUri = null,
            errorMessage = null,
            retryCount = 0,
            createdAt = System.currentTimeMillis(),
            completedAt = null
        )
        repository.enqueue(download)
        return Result.Enqueued(download)
    }
}

class PauseDownloadUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(url: String) {
        repository.updateStatus(url, DownloadStatus.PAUSED, repository.getByUrl(url)?.progress ?: 0)
    }
}

class CancelDownloadUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(url: String) {
        repository.updateStatus(url, DownloadStatus.CANCELLED, 0)
    }
}

class DeleteDownloadUseCase @Inject constructor(
    private val repository: DownloadRepository
) {
    suspend operator fun invoke(url: String) {
        repository.delete(url)
    }
}
