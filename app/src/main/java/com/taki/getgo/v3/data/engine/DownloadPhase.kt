package com.taki.getgo.v3.data.engine

/**
 * Beta3: translate a raw yt-dlp extractor line into the friendly
 * phase the UI shows while a job sits at 0% / 0 B.
 *
 * The engine forwards every extractor line that carries no
 * progress value (see DownloadEngine.Listener.onPhase — the
 * library delivers each line with progress -1 when it has
 * none). Most lines are noise ([info], [debug]); this parser
 * keeps only the ones that tell the user what is actually
 * happening, and returns the structure — the service formats it
 * with the right language (Arabic/English), so no raw yt-dlp
 * text ever reaches the screen.
 *
 * Order matters: "Downloading item 3 of 55" is the most
 * specific and wins over the generic "[youtube:tab]" check.
 */
object DownloadPhase {

    sealed interface Phase {
        /** Fetching the playlist's own info (its items, titles). */
        data object PlaylistInfo : Phase
        /** Fetching one video's info (webpage, formats). */
        data object VideoInfo : Phase
        /** Extracting video [index] of [total] from a playlist. */
        data class ExtractingItem(val index: Int, val total: Int) : Phase
        /** FFmpeg is merging the video + audio streams. */
        data object Merging : Phase
    }

    private val itemRegex = Regex("""Downloading item\s+(\d+)\s+of\s+(\d+)""")

    fun parse(line: String): Phase? {
        val lower = line.lowercase()
        itemRegex.find(line)?.let { m ->
            val index = m.groupValues[1].toIntOrNull() ?: return@let
            val total = m.groupValues[2].toIntOrNull() ?: return@let
            return Phase.ExtractingItem(index, total)
        }
        // Any line from the tab extractor is playlist work.
        if (":tab]" in lower) return Phase.PlaylistInfo
        if ("merging formats" in lower) return Phase.Merging
        if ("extracting url" in lower || "downloading webpage" in lower) {
            return Phase.VideoInfo
        }
        return null
    }
}
