package com.taki.getgo.v3.data.engine

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL

/**
 * One shared yt-dlp engine init for the whole v3 app. Both the
 * metadata fetcher and the download engine call this; the binaries
 * are extracted exactly once per process, no matter which runs
 * first. (The legacy DownloadEngine used its own static flag for
 * the same job — Phase 2 unifies both on this object.)
 */
object YtDlpEngine {

    @Volatile
    private var ready = false

    /**
     * Extract + init yt-dlp and FFmpeg. Returns false with the
     * exception as the result when the engine cannot start (the
     * caller must say so honestly instead of pretending).
     */
    @Synchronized
    fun ensureReady(context: Context): Result<Unit> {
        if (ready) return Result.success(Unit)
        return try {
            YoutubeDL.getInstance().init(context)
            FFmpeg.getInstance().init(context)
            ready = true
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Java-friendly twin: null on success, the error message on
     * failure. (kotlin.Result is awkward to consume from Java.)
     */
    @JvmStatic
    fun ensureReadyError(context: Context): String? {
        val result = ensureReady(context)
        return result.exceptionOrNull()?.message
    }

    fun isReady(): Boolean = ready
}
