package com.taki.getgo.v3.util

/** Small pure helpers shared by the UI and the share receiver. */
object LinkParser {

    /** First http(s) URL in shared text, or null. Strips trailing punctuation the share text may add. */
    fun extractLink(text: String?): String? {
        if (text.isNullOrBlank()) return null
        for (raw in text.split("\\s+".toRegex())) {
            var token = raw.trim()
            // Shared text often wraps a link in parentheses:
            // "(https://example.com/v.mp4)". Strip the leading
            // "(" so the link is still found (the trailing ")"
            // is stripped by the loop below).
            while (token.isNotEmpty() && token.first() == '(') {
                token = token.drop(1)
            }
            if (token.startsWith("http://") || token.startsWith("https://")) {
                while (token.isNotEmpty() && ".,)".contains(token.last())) {
                    token = token.dropLast(1)
                }
                if (token.isNotEmpty()) return token
            }
        }
        return null
    }

    fun isHttpLink(text: String?): Boolean {
        val t = text?.trim() ?: return false
        return t.startsWith("http://") || t.startsWith("https://")
    }

    /**
     * Beta6.2: is this a playlist URL? YouTube (youtube.com,
     * music.youtube.com, youtu.be) with a `list=` query parameter.
     * A `watch?v=…&list=…` link counts as a playlist — yt-dlp and
     * Seal treat it that way too. Pure function, unit-tested.
     */
    fun isPlaylistUrl(url: String?): Boolean {
        val t = url?.trim() ?: return false
        if (!isHttpLink(t)) return false
        val uri = runCatching { java.net.URI(t) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val isYoutube = host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtu.be" || host.endsWith(".youtu.be") ||
            host == "music.youtube.com" || host.endsWith(".music.youtube.com")
        if (!isYoutube) return false
        val query = uri.rawQuery ?: return false
        return query.split("&").any { it == "list" || it.startsWith("list=") }
    }

    fun isAudioFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".opus") || lower.endsWith(".flac") ||
            lower.endsWith(".aac") || lower.endsWith(".wav")
    }

    fun isVideoFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") ||
            lower.endsWith(".webm") || lower.endsWith(".mov") ||
            lower.endsWith(".avi")
    }
}

object FormatUtils {

    fun formatSize(bytes: Long): String = when {
        bytes < 0 -> "—"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun formatSpeed(bytesPerSecond: Long): String =
        if (bytesPerSecond <= 0) "—" else "${formatSize(bytesPerSecond)}/s"

    fun formatEta(seconds: Long): String = when {
        seconds <= 0 -> "—"
        seconds < 60 -> "${seconds}s remaining"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s remaining"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m remaining"
    }

    fun formatProgress(downloaded: Long, total: Long): String =
        if (total > 0) "${formatSize(downloaded)} / ${formatSize(total)}" else formatSize(downloaded)

    /** Seconds -> "4:32" or "1:02:03". */
    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return "—"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
