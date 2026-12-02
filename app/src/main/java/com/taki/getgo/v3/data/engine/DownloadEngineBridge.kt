package com.taki.getgo.v3.data.engine

import android.content.Context
import com.taki.getgo.DownloadEngine
import com.taki.getgo.v3.domain.model.DownloadOptions

/**
 * Kotlin bridge over the proven legacy [DownloadEngine] (v2.4.0).
 *
 * The engine itself is NOT rewritten in Phase 1: its pause/resume
 * (yt-dlp `--continue` keeping partials, HTTP Range for direct
 * links), its MediaStore save path and its honest failure messages
 * are all proven on Taqi's phone. This bridge only translates the
 * Java Listener into a Kotlin Flow-friendly callback and exposes
 * the engine's state in one place.
 *
 * One bridge = one download at a time (the engine's own limit).
 * Concurrency (3-5 parallel downloads) is a later phase: it needs
 * one engine + one extractor process per slot.
 */
class DownloadEngineBridge(context: Context) {

    interface Callback {
        fun onStatus(text: String)
        /** Beta3: an extractor line with no progress value (the extraction phase). */
        fun onPhase(line: String)
        fun onProgress(percent: Int, downloadedBytes: Long, totalBytes: Long, speedBytesPerSecond: Long, etaSeconds: Long)
        fun onSaved(fileName: String, quality: String)
        fun onPaused(percent: Int)
        fun onFinished()
    }

    private val appContext = context.applicationContext
    private var engine: DownloadEngine? = null

    val isRunning: Boolean
        get() = engine?.isRunning == true

    fun start(
        link: String,
        audioOnly: Boolean,
        quality: String,
        options: DownloadOptions = DownloadOptions.defaults(),
        callback: Callback
    ) {
        val eng = DownloadEngine(appContext, object : DownloadEngine.Listener {
            override fun onStatus(text: String) = callback.onStatus(text)
            override fun onPhase(line: String) = callback.onPhase(line)
            override fun onProgress(percent: Int, text: String) {
                val parsed = ProgressTextParser.parse(text, percent)
                callback.onProgress(
                    percent,
                    parsed.downloadedBytes,
                    parsed.totalBytes,
                    parsed.speedBytesPerSecond,
                    parsed.etaSeconds
                )
            }

            override fun onSaved(fileName: String, quality: String) = callback.onSaved(fileName, quality)
            override fun onPaused(percent: Int) = callback.onPaused(percent)
            override fun onFinished() = callback.onFinished()
        })
        engine = eng
        eng.start(link, audioOnly, quality, options)
    }

    /** Resume the job saved in Prefs by a previous pause. False when there is none. */
    fun resumePaused(callback: Callback): Boolean {
        val eng = DownloadEngine(appContext, object : DownloadEngine.Listener {
            override fun onStatus(text: String) = callback.onStatus(text)
            override fun onPhase(line: String) = callback.onPhase(line)
            override fun onProgress(percent: Int, text: String) {
                val parsed = ProgressTextParser.parse(text, percent)
                callback.onProgress(
                    percent,
                    parsed.downloadedBytes,
                    parsed.totalBytes,
                    parsed.speedBytesPerSecond,
                    parsed.etaSeconds
                )
            }

            override fun onSaved(fileName: String, quality: String) = callback.onSaved(fileName, quality)
            override fun onPaused(percent: Int) = callback.onPaused(percent)
            override fun onFinished() = callback.onFinished()
        })
        engine = eng
        return eng.resumePaused()
    }

    /**
     * Phase 3: resume a job from the Room row, without Prefs.
     * The engine re-opens the job's own temp dir (per-job
     * isolation): yt-dlp --continue for site links, HTTP Range
     * from the partial's real length for direct links.
     */
    fun resumeJob(
        link: String,
        audioOnly: Boolean,
        quality: String,
        options: DownloadOptions,
        downloadedBytes: Long,
        callback: Callback
    ) {
        val eng = DownloadEngine(appContext, object : DownloadEngine.Listener {
            override fun onStatus(text: String) = callback.onStatus(text)
            override fun onPhase(line: String) = callback.onPhase(line)
            override fun onProgress(percent: Int, text: String) {
                val parsed = ProgressTextParser.parse(text, percent)
                callback.onProgress(
                    percent,
                    parsed.downloadedBytes,
                    parsed.totalBytes,
                    parsed.speedBytesPerSecond,
                    parsed.etaSeconds
                )
            }

            override fun onSaved(fileName: String, quality: String) = callback.onSaved(fileName, quality)
            override fun onPaused(percent: Int) = callback.onPaused(percent)
            override fun onFinished() = callback.onFinished()
        })
        engine = eng
        eng.resumeJob(link, audioOnly, quality, options, downloadedBytes)
    }

    fun pause() = engine?.pause() ?: Unit

    /** Phase 3: cancel a PAUSED job (no live thread) — delete only its partials. */
    fun cancelPaused(link: String) {
        val eng = DownloadEngine(appContext, object : DownloadEngine.Listener {
            override fun onStatus(text: String) = Unit
            override fun onProgress(percent: Int, text: String) = Unit
            override fun onSaved(fileName: String, quality: String) = Unit
            override fun onPaused(percent: Int) = Unit
            override fun onFinished() = Unit
        })
        eng.cancelPausedJob(link)
    }

    fun cancel() = engine?.cancel() ?: Unit
}

/**
 * Best-effort parser for the engine's progress text. Two shapes occur:
 * - yt-dlp site lines: "[download] 45.2% of 72.8MiB at 3.10MiB/s ETA 00:08"
 * - direct lines: "45.2 MB / 72.8 MB"
 * Anything unparseable yields -1 sizes and 0 speed/ETA — the UI then
 * shows percent only, never a fabricated number.
 */
object ProgressTextParser {

    data class Parsed(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSecond: Long,
        val etaSeconds: Long
    )

    private val ytdlpRegex =
        Regex("""(\d+(?:\.\d+)?)% of\s+(\d+(?:\.\d+)?)([KMGT]?i?B)(?:\s+at\s+(\d+(?:\.\d+)?)([KMGT]?i?B)/s)?(?:\s+ETA\s+(\d+):(\d+))?""")
    private val directRegex =
        Regex("""(\d+(?:\.\d+)?)\s*([KMGT]?B)\s*/\s*(\d+(?:\.\d+)?)\s*([KMGT]?B)""")
    private val etaOnlyRegex = Regex("""ETA\s+(\d+):(\d+)""")

    fun parse(text: String, percent: Int): Parsed {
        ytdlpRegex.find(text)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: percent.toDouble()
            val total = sizeToBytes(m.groupValues[2], m.groupValues[3])
            val downloaded = if (total > 0) (total * pct / 100.0).toLong() else -1L
            val speed = if (m.groupValues[4].isNotEmpty()) {
                sizeToBytes(m.groupValues[4], m.groupValues[5])
            } else {
                0L
            }
            val eta = if (m.groupValues[6].isNotEmpty()) {
                (m.groupValues[6].toLongOrNull() ?: 0L) * 60 +
                    (m.groupValues[7].toLongOrNull() ?: 0L)
            } else {
                0L
            }
            return Parsed(downloaded, total, speed, eta)
        }
        directRegex.find(text)?.let { m ->
            val downloaded = sizeToBytes(m.groupValues[1], m.groupValues[2])
            val total = sizeToBytes(m.groupValues[3], m.groupValues[4])
            val eta = etaOnlyRegex.find(text)?.let { e ->
                (e.groupValues[1].toLongOrNull() ?: 0L) * 60 +
                    (e.groupValues[2].toLongOrNull() ?: 0L)
            } ?: 0L
            return Parsed(downloaded, total, 0L, eta)
        }
        return Parsed(-1L, -1L, 0L, 0L)
    }

    /** "72.8" + "MiB" -> bytes. Unknown units -> -1. */
    fun sizeToBytes(number: String, unit: String): Long {
        val value = number.toDoubleOrNull() ?: return -1L
        val mult = when (unit.uppercase()) {
            "B" -> 1L
            "KB", "KIB" -> 1024L
            "MB", "MIB" -> 1024L * 1024L
            "GB", "GIB" -> 1024L * 1024L * 1024L
            "TB", "TIB" -> 1024L * 1024L * 1024L * 1024L
            else -> return -1L
        }
        return (value * mult).toLong()
    }
}
