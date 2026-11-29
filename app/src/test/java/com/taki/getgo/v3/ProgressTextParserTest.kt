package com.taki.getgo.v3

import com.taki.getgo.v3.data.engine.ProgressTextParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Phase 8: the progress parser is what turns the engine's text
 * into the numbers the notification and the progress cards show.
 * A wrong number here is a lie on screen, so the parser is
 * pinned by exact values — including the float edge where
 * 72.8 MiB is 76,336,332 bytes, not 76,336,660.
 */
class ProgressTextParserTest {

    @Test
    fun ytdlpLineFull() {
        val parsed = ProgressTextParser.parse(
            "[download] 45.2% of 72.8MiB at 3.10MiB/s ETA 00:08", 45
        )
        assertEquals(34_504_022L, parsed.downloadedBytes)
        assertEquals(76_336_332L, parsed.totalBytes)
        assertEquals(3_250_585L, parsed.speedBytesPerSecond)
        assertEquals(8L, parsed.etaSeconds)
    }

    @Test
    fun ytdlpLineComplete() {
        val parsed = ProgressTextParser.parse(
            "[download] 100.0% of 12.34MiB at 1.23MiB/s ETA 00:00", 100
        )
        assertEquals(12_939_427L, parsed.totalBytes)
        assertEquals(12_939_427L, parsed.downloadedBytes)
        assertEquals(0L, parsed.etaSeconds)
    }

    @Test
    fun ytdlpLineWithoutSpeedOrEta() {
        val parsed = ProgressTextParser.parse("[download] 10.0% of 5.0MiB", 10)
        assertEquals(5_242_880L, parsed.totalBytes)
        assertEquals(524_288L, parsed.downloadedBytes)
        assertEquals(0L, parsed.speedBytesPerSecond)
        assertEquals(0L, parsed.etaSeconds)
    }

    @Test
    fun ytdlpLineMinutesEta() {
        val parsed = ProgressTextParser.parse(
            "[download] 80.0% of 10.0MiB at 1.00MiB/s ETA 01:05", 80
        )
        assertEquals(65L, parsed.etaSeconds)
    }

    @Test
    fun directLine() {
        val parsed = ProgressTextParser.parse("45.2 MB / 72.8 MB", 62)
        assertEquals(47_395_635L, parsed.downloadedBytes)
        assertEquals(76_336_332L, parsed.totalBytes)
        assertEquals(0L, parsed.speedBytesPerSecond)
    }

    @Test
    fun unparseableYieldsUnknownSizes() {
        val parsed = ProgressTextParser.parse("Downloading… please wait", 0)
        assertEquals(-1L, parsed.downloadedBytes)
        assertEquals(-1L, parsed.totalBytes)
        assertEquals(0L, parsed.speedBytesPerSecond)
        assertEquals(0L, parsed.etaSeconds)
    }

    @Test
    fun sizeToBytesUnits() {
        assertEquals(1L, ProgressTextParser.sizeToBytes("1", "B"))
        assertEquals(1024L, ProgressTextParser.sizeToBytes("1", "KB"))
        assertEquals(1536L, ProgressTextParser.sizeToBytes("1.5", "KiB"))
        assertEquals(2_097_152L, ProgressTextParser.sizeToBytes("2", "MB"))
        assertEquals(76_336_332L, ProgressTextParser.sizeToBytes("72.8", "MiB"))
        assertEquals(1_073_741_824L, ProgressTextParser.sizeToBytes("1", "GB"))
        assertEquals(1_099_511_627_776L, ProgressTextParser.sizeToBytes("1", "TB"))
    }

    @Test
    fun sizeToBytesUnknownIsMinusOne() {
        assertEquals(-1L, ProgressTextParser.sizeToBytes("1", "XB"))
        assertEquals(-1L, ProgressTextParser.sizeToBytes("abc", "MB"))
        assertEquals(-1L, ProgressTextParser.sizeToBytes("", "MB"))
    }
}
