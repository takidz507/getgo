package com.taki.getgo.v3

import com.taki.getgo.v3.data.engine.FormatCodec
import com.taki.getgo.v3.data.engine.FormatPicker
import com.taki.getgo.v3.domain.model.MediaFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 8: format ranking, de-duplication and the cache codec. */
class FormatPickerTest {

    private fun video(
        id: String, height: Int, fps: Int, combined: Boolean, size: Long
    ) = MediaFormat(
        formatId = id, ext = "mp4", width = 1920, height = height, fps = fps,
        fileSize = size, approximateFileSize = -1,
        vcodec = "avc1", acodec = if (combined) "mp4a" else "none",
        audioBitrateKbps = 0
    )

    private fun audio(id: String, bitrate: Int, size: Long) = MediaFormat(
        formatId = id, ext = "m4a", width = 0, height = 0, fps = 0,
        fileSize = size, approximateFileSize = -1,
        vcodec = "none", acodec = "mp4a", audioBitrateKbps = bitrate
    )

    @Test
    fun pickVideoDedupsByHeightAndFpsKeepingCombined() {
        val formats = listOf(
            video("137", 1080, 30, combined = false, size = 200),
            video("22", 1080, 30, combined = true, size = 100),
            video("299", 1080, 60, combined = false, size = 50),
            video("136", 720, 30, combined = false, size = 80)
        )
        val picked = FormatPicker.pickVideo(formats)
        assertEquals(listOf("299", "22", "136"), picked.map { it.formatId })
    }

    @Test
    fun pickVideoSortsBestFirst() {
        val formats = listOf(
            video("a", 360, 30, combined = false, size = 10),
            video("b", 2160, 30, combined = false, size = 10),
            video("c", 720, 60, combined = false, size = 10),
            video("d", 720, 30, combined = false, size = 10)
        )
        val picked = FormatPicker.pickVideo(formats)
        assertEquals(listOf("b", "c", "d", "a"), picked.map { it.formatId })
    }

    @Test
    fun pickVideoCapsAtTwelve() {
        val formats = (1..13).map { h ->
            video("v$h", h * 100, 30, combined = false, size = 10)
        }
        assertEquals(12, FormatPicker.pickVideo(formats).size)
    }

    @Test
    fun pickAudioDedupsByBitrateKeepingLargest() {
        val formats = listOf(
            audio("140", 128, size = 100),
            audio("140b", 128, size = 300),
            audio("251", 160, size = 50)
        )
        val picked = FormatPicker.pickAudio(formats)
        assertEquals(listOf("251", "140b"), picked.map { it.formatId })
    }

    @Test
    fun pickAudioCapsAtEight() {
        val formats = (1..9).map { b -> audio("a$b", b * 32, size = 10) }
        assertEquals(8, FormatPicker.pickAudio(formats).size)
    }

    @Test
    fun pickersIgnoreTheOtherKind() {
        val formats = listOf(video("v", 1080, 30, combined = true, size = 10), audio("a", 128, 10))
        assertEquals(listOf("v"), FormatPicker.pickVideo(formats).map { it.formatId })
        assertEquals(listOf("a"), FormatPicker.pickAudio(formats).map { it.formatId })
        assertTrue(FormatPicker.pickVideo(emptyList()).isEmpty())
        assertTrue(FormatPicker.pickAudio(emptyList()).isEmpty())
    }
}

class FormatCodecTest {

    private val sample = MediaFormat(
        formatId = "22", ext = "mp4", width = 1280, height = 720, fps = 30,
        fileSize = 123456L, approximateFileSize = -1,
        vcodec = "avc1", acodec = "mp4a", audioBitrateKbps = 0
    )
    private val audio = MediaFormat(
        formatId = "140", ext = "m4a", width = 0, height = 0, fps = 0,
        fileSize = -1, approximateFileSize = 654321L,
        vcodec = "none", acodec = "mp4a", audioBitrateKbps = 128
    )

    @Test
    fun roundTripPreservesEveryField() {
        val decoded = FormatCodec.decode(FormatCodec.encode(listOf(sample, audio)))
        assertEquals(listOf(sample, audio), decoded)
    }

    @Test
    fun blankDecodesToEmpty() {
        assertTrue(FormatCodec.decode("").isEmpty())
        assertTrue(FormatCodec.decode("   ").isEmpty())
        assertEquals("", FormatCodec.encode(emptyList()))
    }

    @Test
    fun corruptLineIsSkippedNotFatal() {
        val text = FormatCodec.encode(listOf(sample)) + "\nbroken|line\n" +
            "x|y|notanumber|0|0|0|0|v|a|0"
        val decoded = FormatCodec.decode(text)
        assertEquals(listOf(sample), decoded)
    }

    @Test
    fun pipeInFormatIdIsSanitizedAndRoundTrips() {
        val tricky = sample.copy(formatId = "a|b")
        val decoded = FormatCodec.decode(FormatCodec.encode(listOf(tricky)))
        assertEquals(1, decoded.size)
        assertEquals("a_b", decoded[0].formatId)
    }
}
