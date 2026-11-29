package com.taki.getgo.v3.data.engine

import com.taki.getgo.v3.domain.model.MediaFormat

/**
 * Tiny codec for the metadata cache: one format per line,
 * fields separated by '|'. No JSON library is pulled in for this —
 * the cache only needs a faithful round-trip of the format list,
 * and every field here is a plain number or a short token.
 *
 * A corrupt line is skipped, never fatal: the worst case is a
 * cache miss and a fresh fetch.
 */
object FormatCodec {

    fun encode(formats: List<MediaFormat>): String =
        formats.joinToString("\n") { f ->
            listOf(
                sanitize(f.formatId),
                sanitize(f.ext),
                f.width.toString(),
                f.height.toString(),
                f.fps.toString(),
                f.fileSize.toString(),
                f.approximateFileSize.toString(),
                sanitize(f.vcodec),
                sanitize(f.acodec),
                f.audioBitrateKbps.toString()
            ).joinToString("|")
        }

    fun decode(text: String): List<MediaFormat> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<MediaFormat>()
        for (line in text.split("\n")) {
            val parts = line.split("|")
            if (parts.size != 10) continue
            try {
                out.add(
                    MediaFormat(
                        formatId = parts[0],
                        ext = parts[1],
                        width = parts[2].toInt(),
                        height = parts[3].toInt(),
                        fps = parts[4].toInt(),
                        fileSize = parts[5].toLong(),
                        approximateFileSize = parts[6].toLong(),
                        vcodec = parts[7],
                        acodec = parts[8],
                        audioBitrateKbps = parts[9].toInt()
                    )
                )
            } catch (e: NumberFormatException) {
                // Skip the corrupt line, keep the rest.
            }
        }
        return out
    }

    private fun sanitize(value: String): String =
        value.replace("|", "_").replace("\n", "_").replace("\r", "_")
}
