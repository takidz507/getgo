package com.taki.getgo.v3.util

import com.taki.getgo.R

/**
 * Beta6.2: human-readable errors. yt-dlp's raw log (WARNING lines,
 * "[Errno 7] No address associated with hostname", retry counts)
 * must NEVER reach the main screen — Taqi's playlist test showed
 * a wall of it. The classifier below maps the raw text to one
 * specific, short message; the raw log stays available only
 * behind a "Details" tap.
 *
 * Pure function, no Android calls — unit-tested in Beta62Test.
 */
enum class EngineError {
    NO_CONNECTION,
    VIDEO_UNAVAILABLE,
    PLAYLIST_UNAVAILABLE,
    LOGIN_REQUIRED,
    TIMEOUT,
    UNKNOWN
}

fun classifyEngineError(raw: String?): EngineError {
    val text = raw?.lowercase() ?: return EngineError.UNKNOWN
    return when {
        "no address associated with hostname" in text ||
            "name or service not known" in text ||
            "temporary failure in name resolution" in text ||
            "network is unreachable" in text ||
            "connection refused" in text ||
            "could not resolve host" in text ||
            "failed to resolve" in text ||
            "errno 7" in text ||
            "errno -2" in text ||
            "no internet" in text -> EngineError.NO_CONNECTION
        "sign in" in text ||
            "login required" in text ||
            "log in to" in text ||
            "requires authentication" in text ||
            "confirm your age" in text -> EngineError.LOGIN_REQUIRED
        "private video" in text ||
            "video unavailable" in text ||
            "no longer available" in text ||
            "has been removed" in text ||
            "this video is not available" in text ||
            "unavailable video" in text -> EngineError.VIDEO_UNAVAILABLE
        "playlist" in text && (
            "empty" in text ||
                "private" in text ||
                "unavailable" in text ||
                "does not exist" in text ||
                "no videos" in text ||
                "no entries" in text
            ) -> EngineError.PLAYLIST_UNAVAILABLE
        "timed out" in text ||
            "timeout" in text -> EngineError.TIMEOUT
        else -> EngineError.UNKNOWN
    }
}

/** Localised one-line message for a classified engine error. */
fun friendlyErrorMessageRes(error: EngineError): Int = when (error) {
    EngineError.NO_CONNECTION -> R.string.v3_err_no_connection
    EngineError.VIDEO_UNAVAILABLE -> R.string.v3_err_video_unavailable
    EngineError.PLAYLIST_UNAVAILABLE -> R.string.v3_err_playlist_unavailable
    EngineError.LOGIN_REQUIRED -> R.string.v3_err_login_required
    EngineError.TIMEOUT -> R.string.v3_err_timeout
    EngineError.UNKNOWN -> R.string.v3_err_unknown
}
