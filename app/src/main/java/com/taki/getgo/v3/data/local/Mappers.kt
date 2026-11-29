package com.taki.getgo.v3.data.local

import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadOptions
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.model.MediaMetadata
import com.taki.getgo.v3.domain.model.Playlist

/** Entity <-> domain mapping. Kept in one place so the UI never sees a Room type. */

fun DownloadItemEntity.toDomain(): Download = Download(
    url = url,
    title = title,
    fileName = fileName,
    status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED),
    progress = progress,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    speedBytesPerSecond = speedBytesPerSecond,
    etaSeconds = etaSeconds,
    audioOnly = audioOnly,
    quality = quality,
    format = format,
    options = DownloadOptions(
        videoFormatId = videoFormatId,
        audioFormat = audioFormat,
        audioBitrate = audioBitrate,
        subtitleLangs = subtitleLangs,
        subtitleFormat = subtitleFormat,
        embedSubtitles = embedSubtitles,
        embedMetadata = embedMetadata,
        embedThumbnail = embedThumbnail
    ),
    playlistId = playlistId,
    fileUri = fileUri,
    errorMessage = errorMessage,
    retryCount = retryCount,
    createdAt = createdAt,
    completedAt = completedAt
)

fun Download.toEntity(): DownloadItemEntity = DownloadItemEntity(
    url = url,
    title = title,
    fileName = fileName,
    status = status.name,
    progress = progress,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    speedBytesPerSecond = speedBytesPerSecond,
    etaSeconds = etaSeconds,
    audioOnly = audioOnly,
    quality = quality,
    format = format,
    audioFormat = options.audioFormat,
    audioBitrate = options.audioBitrate,
    videoFormatId = options.videoFormatId,
    subtitleLangs = options.subtitleLangs,
    subtitleFormat = options.subtitleFormat,
    embedSubtitles = options.embedSubtitles,
    embedMetadata = options.embedMetadata,
    embedThumbnail = options.embedThumbnail,
    playlistId = playlistId,
    fileUri = fileUri,
    errorMessage = errorMessage,
    retryCount = retryCount,
    createdAt = createdAt,
    completedAt = completedAt
)

fun PlaylistEntity.toDomain(): Playlist = Playlist(
    id = id,
    title = title,
    url = url,
    itemCount = itemCount,
    downloadedCount = downloadedCount,
    createdAt = createdAt
)

fun Playlist.toEntity(): PlaylistEntity = PlaylistEntity(
    id = id,
    title = title,
    url = url,
    itemCount = itemCount,
    downloadedCount = downloadedCount,
    createdAt = createdAt
)

fun MetadataEntity.toDomain(): MediaMetadata = MediaMetadata(
    url = url,
    title = title,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
    formatsJson = formatsJson,
    fetchedAt = fetchedAt
)

fun MediaMetadata.toEntity(): MetadataEntity = MetadataEntity(
    url = url,
    title = title,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
    formatsJson = formatsJson,
    fetchedAt = fetchedAt
)
