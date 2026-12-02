package com.taki.getgo.v3

import com.taki.getgo.v3.data.engine.DownloadPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Beta3: the extractor-line -> friendly phase parser. The UI
 * shows these phases while a job sits at 0% / 0 B, so the
 * mapping must be exact — and the noise lines must map to
 * nothing, so no raw yt-dlp text ever reaches the screen.
 */
class DownloadPhaseTest {

    @Test
    fun playlistItemLine_extractsIndexAndTotal() {
        assertEquals(
            DownloadPhase.Phase.ExtractingItem(3, 55),
            DownloadPhase.parse("[youtube:tab] Downloading item 3 of 55")
        )
        assertEquals(
            DownloadPhase.Phase.ExtractingItem(1, 55),
            DownloadPhase.parse("[download] Downloading item 1 of 55")
        )
    }

    @Test
    fun tabExtractorLines_arePlaylistInfo() {
        assertEquals(
            DownloadPhase.Phase.PlaylistInfo,
            DownloadPhase.parse("[youtube:tab] Extracting URL: https://www.youtube.com/playlist?list=PLx")
        )
        assertEquals(
            DownloadPhase.Phase.PlaylistInfo,
            DownloadPhase.parse("[youtube:tab] Downloading playlist: Chimie 01")
        )
    }

    @Test
    fun singleVideoLines_areVideoInfo() {
        assertEquals(
            DownloadPhase.Phase.VideoInfo,
            DownloadPhase.parse("[youtube] Extracting URL: https://www.youtube.com/watch?v=abc")
        )
        assertEquals(
            DownloadPhase.Phase.VideoInfo,
            DownloadPhase.parse("[youtube] Downloading webpage")
        )
    }

    @Test
    fun mergingLine_isMerging() {
        assertEquals(
            DownloadPhase.Phase.Merging,
            DownloadPhase.parse("[ffmpeg] Merging formats into \"video.mp4\"")
        )
    }

    @Test
    fun noiseLines_mapToNothing() {
        assertNull(DownloadPhase.parse("[info] Available formats for abc123"))
        assertNull(DownloadPhase.parse("[download] 45.2% of 72.8MiB at 3.10MiB/s ETA 00:08"))
        assertNull(DownloadPhase.parse(""))
        assertNull(DownloadPhase.parse("[debug] Loading cookie file"))
    }

    @Test
    fun itemLineWinsOverTabLine() {
        // "[youtube:tab] Downloading item 3 of 55" is both a tab
        // line and an item line — the specific one must win.
        assertEquals(
            DownloadPhase.Phase.ExtractingItem(3, 55),
            DownloadPhase.parse("[youtube:tab] Downloading item 3 of 55")
        )
    }
}
