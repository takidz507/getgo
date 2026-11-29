package com.taki.getgo.v3.data.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.taki.getgo.v3.domain.model.MediaFormat
import com.taki.getgo.v3.domain.model.MediaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fetches a link's metadata (title, thumbnail, duration, formats)
 * through yt-dlp's `getInfo`. Runs on IO — it shells out to the
 * Python runtime and can take seconds on a slow connection.
 *
 * Uses the library's compile-time API (VideoInfo/VideoFormat).
 * That pins us to youtubedl-android 0.18.1, which is the pinned
 * version in the build — a library upgrade must re-check these
 * fields. The legacy code avoided pinning (reflection for the
 * title only); the format picker cannot work without the real
 * format list, so the pin is deliberate and documented.
 *
 * Failure is honest: a link yt-dlp cannot read (login-only, DRM,
 * dead link) returns a failure, and the UI falls back to the
 * simple quality picker instead of showing fake formats.
 */
class MetadataFetcher(private val context: Context) {

    suspend fun fetch(url: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        val ready = YtDlpEngine.ensureReady(context)
        if (ready.isFailure) {
            return@withContext Result.failure(
                IllegalStateException(
                    "yt-dlp engine failed to start: ${ready.exceptionOrNull()?.message}"
                )
            )
        }
        try {
            val info = YoutubeDL.getInstance().getInfo(url)
            val formats = info.formats?.map { f ->
                MediaFormat(
                    formatId = f.formatId ?: "",
                    ext = f.ext ?: "",
                    width = f.width,
                    height = f.height,
                    fps = f.fps,
                    fileSize = f.fileSize,
                    approximateFileSize = f.fileSizeApproximate,
                    vcodec = f.vcodec ?: "none",
                    acodec = f.acodec ?: "none",
                    audioBitrateKbps = f.abr
                )
            } ?: emptyList()
            Result.success(
                MediaInfo(
                    url = url,
                    title = info.title?.takeIf { it.isNotBlank() } ?: url,
                    thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                    durationSeconds = info.duration,
                    videoFormats = FormatPicker.pickVideo(formats),
                    audioFormats = FormatPicker.pickAudio(formats)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
