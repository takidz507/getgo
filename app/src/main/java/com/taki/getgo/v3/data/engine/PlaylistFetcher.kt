package com.taki.getgo.v3.data.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject

/**
 * Beta6.2: playlist resolving, the Seal way — but implemented in
 * GetGo's own code, not copied. Seal (JunkFood02/Seal, the
 * open-source yt-dlp Android downloader GetGo's engine is modelled
 * on) resolves a playlist with a FLAT fetch: `--flat-playlist`
 * returns only each entry's id/title/url/thumbnail, no per-video
 * format resolution, so even a huge playlist resolves in seconds
 * instead of hanging. The entries are then shown as a list and
 * each video downloads as its own job.
 *
 * Options mirror Seal's `getPlaylistOrVideoInfo`: `--flat-playlist`
 * + `--dump-single-json` + `-R 1` (one retry) + `--socket-timeout
 * 5` (a dead site fails fast instead of hanging). The ViewModel
 * adds its own 60s coroutine timeout on top.
 *
 * Parsing is org.json (built into Android, no new dependency).
 * `parsePlaylistJson` is pure and unit-tested in Beta62Test.
 */
data class PlaylistEntryInfo(
    val id: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long? = null
)

data class PlaylistInfo(
    val title: String,
    val url: String,
    val entries: List<PlaylistEntryInfo>
)

class PlaylistFetcher @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun fetch(url: String): Result<PlaylistInfo> = withContext(Dispatchers.IO) {
        val ready = YtDlpEngine.ensureReady(context)
        if (ready.isFailure) {
            return@withContext Result.failure(
                IllegalStateException(
                    "yt-dlp engine failed to start: ${ready.exceptionOrNull()?.message}"
                )
            )
        }
        try {
            val request = YoutubeDLRequest(url)
            request.addOption("--flat-playlist")
            request.addOption("--dump-single-json")
            request.addOption("-R", "1")
            request.addOption("--socket-timeout", "5")
            val out = YoutubeDL.getInstance().execute(request, null, null).out
            val info = parsePlaylistJson(out)
                ?: return@withContext Result.failure(
                    IllegalStateException("Could not read this playlist")
                )
            Result.success(info.copy(url = url))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        /**
         * Parse yt-dlp `--dump-single-json` output for a flat
         * playlist. Returns null when the JSON is not a playlist
         * (a single video, an error page) or has no usable entries.
         */
        fun parsePlaylistJson(json: String): PlaylistInfo? {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
            if (root.optString("_type") != "playlist") return null
            val title = root.optString("title").takeIf { it.isNotBlank() }
                ?: root.optString("webpage_url").takeIf { it.isNotBlank() }
                ?: return null
            val isYoutube = root.optString("extractor_key")
                .contains("youtube", ignoreCase = true)
            val entriesJson = root.optJSONArray("entries") ?: return null
            val entries = ArrayList<PlaylistEntryInfo>(entriesJson.length())
            for (i in 0 until entriesJson.length()) {
                val entry = entriesJson.optJSONObject(i) ?: continue
                val id = entry.optString("id").takeIf { it.isNotBlank() } ?: continue
                val entryTitle = entry.optString("title").takeIf { it.isNotBlank() }
                    ?: "Video $id"
                val webpageUrl = entry.optString("webpage_url").takeIf { it.isNotBlank() }
                val rawUrl = entry.optString("url").takeIf { it.isNotBlank() }
                val videoUrl = webpageUrl
                    ?: rawUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?: if (isYoutube) "https://www.youtube.com/watch?v=$id" else null
                    ?: continue
                var thumb = entry.optString("thumbnail").takeIf { it.isNotBlank() }
                if (thumb == null) {
                    val thumbs = entry.optJSONArray("thumbnails")
                    if (thumbs != null) {
                        for (j in 0 until thumbs.length()) {
                            val t = thumbs.optJSONObject(j)?.optString("url")
                                .takeIf { !it.isNullOrBlank() }
                            if (t != null) {
                                thumb = t
                                break
                            }
                        }
                    }
                }
                val duration = if (entry.has("duration") && !entry.isNull("duration")) {
                    entry.optLong("duration").takeIf { it > 0 }
                } else {
                    null
                }
                entries += PlaylistEntryInfo(
                    id = id,
                    title = entryTitle,
                    url = videoUrl,
                    thumbnailUrl = thumb,
                    durationSeconds = duration
                )
            }
            if (entries.isEmpty()) return null
            return PlaylistInfo(title = title, url = "", entries = entries)
        }
    }
}
