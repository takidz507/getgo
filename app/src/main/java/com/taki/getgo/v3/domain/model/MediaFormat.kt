package com.taki.getgo.v3.domain.model

/**
 * One downloadable stream, from yt-dlp's format list.
 * `fileSize` is -1 when yt-dlp reports no size (common for DASH
 * streams); the UI shows "~" then, never a fabricated number.
 */
data class MediaFormat(
    val formatId: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val fileSize: Long,
    val approximateFileSize: Long,
    val vcodec: String,
    val acodec: String,
    val audioBitrateKbps: Int
) {
    val isVideo: Boolean get() = vcodec != "none" && width > 0
    val isAudioOnly: Boolean get() = vcodec == "none" && acodec != "none"
    val isCombined: Boolean get() = vcodec != "none" && acodec != "none"

    /** Best known size, or -1. */
    val bestSize: Long
        get() = when {
            fileSize > 0 -> fileSize
            approximateFileSize > 0 -> approximateFileSize
            else -> -1L
        }

    /** "1080p60", "720p", "Audio 128k" — what the picker shows. */
    val label: String
        get() = when {
            isVideo -> "${height}p" + if (fps > 30) fps.toString() else ""
            isAudioOnly -> "Audio ${audioBitrateKbps}k"
            else -> "${height}p"
        }
}

/** Everything the format picker needs for one link. */
data class MediaInfo(
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    /** Video streams, de-duplicated by (height, fps), best first. */
    val videoFormats: List<MediaFormat>,
    /** Audio-only streams, de-duplicated by bitrate, best first. */
    val audioFormats: List<MediaFormat>
) {
    val hasVideo: Boolean get() = videoFormats.isNotEmpty()
    val hasAudio: Boolean get() = audioFormats.isNotEmpty()
}

/**
 * Everything the engine needs for one download, beyond link/mode.
 * Stored on the Room row too, so a paused job resumes with the
 * SAME options it started with (FLAC stays FLAC).
 */
data class DownloadOptions(
    val videoFormatId: String? = null,
    val audioFormat: String = AudioFormat.MP3,
    val audioBitrate: String = AudioBitrate.BEST,
    val subtitleLangs: String = "",
    val subtitleFormat: String = "srt",
    val embedSubtitles: Boolean = false,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true
) {
    val wantsSubtitles: Boolean get() = subtitleLangs.isNotBlank()

    companion object {
        @JvmStatic
        fun defaults() = DownloadOptions()
    }
}

object AudioFormat {
    const val MP3 = "mp3"
    const val M4A = "m4a"
    const val FLAC = "flac"
    const val OPUS = "opus"
    val ALL = listOf(MP3, M4A, FLAC, OPUS)
}

/** yt-dlp --audio-quality values. "0" = best VBR. */
object AudioBitrate {
    const val BEST = "0"
    const val K128 = "128K"
    const val K192 = "192K"
    const val K320 = "320K"
    val ALL = listOf(BEST, K128, K192, K320)

    fun label(value: String): String = when (value) {
        BEST -> "Best"
        K128 -> "128k"
        K192 -> "192k"
        K320 -> "320k"
        else -> value
    }
}
