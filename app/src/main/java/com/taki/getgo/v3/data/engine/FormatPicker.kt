package com.taki.getgo.v3.data.engine

import com.taki.getgo.v3.domain.model.MediaFormat

/**
 * Which formats the picker shows. Shared by the live fetcher and
 * the cache reader, so a cached entry and a fresh fetch rank
 * formats identically.
 */
object FormatPicker {

    /**
     * Video streams, de-duplicated by (height, fps): keep the best
     * of each bucket (combined audio+video first, then largest
     * file), sorted best first, capped so the sheet stays readable.
     */
    fun pickVideo(formats: List<MediaFormat>): List<MediaFormat> =
        formats.filter { it.isVideo }
            .groupBy { it.height to it.fps }
            .values.map { bucket ->
                bucket.sortedWith(
                    compareByDescending<MediaFormat> { it.isCombined }
                        .thenByDescending { it.bestSize }
                ).first()
            }
            .sortedWith(
                compareByDescending<MediaFormat> { it.height }
                    .thenByDescending { it.fps }
            )
            .take(12)

    /** Audio-only streams, de-duplicated by bitrate, best first. */
    fun pickAudio(formats: List<MediaFormat>): List<MediaFormat> =
        formats.filter { it.isAudioOnly }
            .groupBy { it.audioBitrateKbps }
            .values.map { bucket ->
                bucket.maxByOrNull { it.bestSize } ?: bucket.first()
            }
            .sortedByDescending { it.audioBitrateKbps }
            .take(8)
}
