package com.taki.getgo.v3

import com.taki.getgo.v3.util.FormatUtils
import com.taki.getgo.v3.util.LinkParser
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Phase 8: link extraction and the size/speed/ETA/duration formatting the UI shows. */
class LinkParserTest {

    @Test
    fun extractLinkFindsUrlInText() {
        assertEquals(
            "https://youtu.be/abc123",
            LinkParser.extractLink("check this https://youtu.be/abc123 out")
        )
        assertEquals(
            "http://example.com/v.mp4",
            LinkParser.extractLink("http://example.com/v.mp4")
        )
    }

    @Test
    fun extractLinkStripsTrailingPunctuation() {
        assertEquals(
            "https://example.com/v.mp4",
            LinkParser.extractLink("watch https://example.com/v.mp4.")
        )
        assertEquals(
            "https://example.com/v.mp4",
            LinkParser.extractLink("(https://example.com/v.mp4)")
        )
    }

    @Test
    fun extractLinkReturnsNullWithoutUrl() {
        assertNull(LinkParser.extractLink("no link here"))
        assertNull(LinkParser.extractLink(""))
        assertNull(LinkParser.extractLink(null))
        assertNull(LinkParser.extractLink("ftp://example.com/file"))
    }

    @Test
    fun isHttpLink() {
        assertTrue(LinkParser.isHttpLink("https://example.com"))
        assertTrue(LinkParser.isHttpLink("  http://example.com  "))
        assertFalse(LinkParser.isHttpLink("example.com"))
        assertFalse(LinkParser.isHttpLink(null))
    }

    @Test
    fun fileNameKindDetection() {
        assertTrue(LinkParser.isAudioFileName("Song.MP3"))
        assertTrue(LinkParser.isAudioFileName("track.flac"))
        assertFalse(LinkParser.isAudioFileName("clip.mp4"))
        assertTrue(LinkParser.isVideoFileName("clip.MKV"))
        assertTrue(LinkParser.isVideoFileName("movie.webm"))
        assertFalse(LinkParser.isVideoFileName("track.mp3"))
    }
}

class FormatUtilsTest {

    // Formatting uses the default locale ("%.1f"), so pin it:
    // the assertions below are locale-US strings.
    private val previousLocale = Locale.getDefault()

    @Before
    fun pinLocale() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun formatSizeBoundaries() {
        assertEquals("512 B", FormatUtils.formatSize(512))
        assertEquals("1.0 KB", FormatUtils.formatSize(1024))
        assertEquals("1.5 KB", FormatUtils.formatSize(1536))
        assertEquals("1.0 MB", FormatUtils.formatSize(1024 * 1024))
        assertEquals("2.00 GB", FormatUtils.formatSize(2L * 1024 * 1024 * 1024))
        assertEquals("—", FormatUtils.formatSize(-1))
    }

    @Test
    fun formatSpeed() {
        assertEquals("—", FormatUtils.formatSpeed(0))
        assertEquals("—", FormatUtils.formatSpeed(-5))
        assertEquals("1.5 KB/s", FormatUtils.formatSpeed(1536))
    }

    @Test
    fun formatEta() {
        assertEquals("—", FormatUtils.formatEta(0))
        assertEquals("—", FormatUtils.formatEta(-1))
        assertEquals("45s remaining", FormatUtils.formatEta(45))
        assertEquals("1m 30s remaining", FormatUtils.formatEta(90))
        assertEquals("1h 1m remaining", FormatUtils.formatEta(3661))
    }

    @Test
    fun formatProgress() {
        assertEquals("512 B / 1.0 KB", FormatUtils.formatProgress(512, 1024))
        assertEquals("512 B", FormatUtils.formatProgress(512, -1))
    }

    @Test
    fun formatDuration() {
        assertEquals("—", FormatUtils.formatDuration(0))
        assertEquals("4:32", FormatUtils.formatDuration(272))
        assertEquals("1:02:03", FormatUtils.formatDuration(3723))
    }
}
