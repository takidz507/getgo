package com.taki.getgo.v3

import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.domain.model.MediaFormat
import com.taki.getgo.v3.domain.model.MediaInfo
import com.taki.getgo.v3.ui.dashboard.DashboardUiState
import com.taki.getgo.v3.ui.dashboard.LibraryTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 8: ViewModel states — the derived values the Compose UI
 * renders from. The ViewModel itself needs Hilt + Room + a device,
 * but every decision it shows on screen lives in these pure
 * derivations, so they are pinned here instead.
 */
class DashboardUiStateTest {

    private fun download(status: DownloadStatus, progress: Int = 0) = Download(
        url = "https://example.com/${status.name}",
        title = "t", fileName = "f.mp4", status = status, progress = progress,
        downloadedBytes = 0, totalBytes = 0, speedBytesPerSecond = 0,
        etaSeconds = 0, audioOnly = false, quality = "Best", format = "mp4",
        playlistId = null, fileUri = null, errorMessage = null,
        retryCount = 0, createdAt = 0, completedAt = null
    )

    private fun libraryItem(name: String, isAudio: Boolean) =
        LibraryItem(name, 1000, "content://x/$name", 0, isAudio)

    private fun videoFormat(id: String, height: Int, fps: Int) = MediaFormat(
        formatId = id, ext = "mp4", width = 1920, height = height, fps = fps,
        fileSize = 100, approximateFileSize = -1,
        vcodec = "avc1", acodec = "none", audioBitrateKbps = 0
    )

    @Test
    fun qualityOptionsDependOnMode() {
        assertEquals(
            listOf("Best", "1080p", "720p", "480p", "360p"),
            DashboardUiState().qualityOptions
        )
        assertEquals(
            listOf("Best", "128k", "96k"),
            DashboardUiState(audioOnly = true).qualityOptions
        )
    }

    @Test
    fun activeDownloadsAreDownloadingAndPausedOnly() {
        val state = DashboardUiState(
            downloads = listOf(
                download(DownloadStatus.DOWNLOADING),
                download(DownloadStatus.PAUSED),
                download(DownloadStatus.QUEUED),
                download(DownloadStatus.COMPLETED),
                download(DownloadStatus.FAILED)
            )
        )
        assertEquals(
            listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED),
            state.activeDownloads.map { it.status }
        )
    }

    @Test
    fun visibleLibraryFiltersByTab() {
        val items = listOf(
            libraryItem("a.mp4", isAudio = false),
            libraryItem("b.mp3", isAudio = true)
        )
        assertEquals(2, DashboardUiState(libraryItems = items, tab = LibraryTab.ALL).visibleLibrary.size)
        assertEquals(
            listOf("a.mp4"),
            DashboardUiState(libraryItems = items, tab = LibraryTab.VIDEOS).visibleLibrary.map { it.name }
        )
        assertEquals(
            listOf("b.mp3"),
            DashboardUiState(libraryItems = items, tab = LibraryTab.AUDIO).visibleLibrary.map { it.name }
        )
    }

    @Test
    fun downloadOptionsNullsVideoFormatForAudioOnly() {
        val state = DashboardUiState(
            audioOnly = true, selectedVideoFormatId = "137",
            audioFormat = "flac", audioBitrate = "320k",
            subtitleLangs = " en, ar ", embedSubtitles = true
        )
        val options = state.downloadOptions
        assertNull(options.videoFormatId)
        assertEquals("flac", options.audioFormat)
        assertEquals("320k", options.audioBitrate)
        assertEquals("en, ar", options.subtitleLangs)
        assertTrue(options.wantsSubtitles)
    }

    @Test
    fun downloadOptionsKeepsVideoFormatForVideo() {
        val state = DashboardUiState(selectedVideoFormatId = "137")
        assertEquals("137", state.downloadOptions.videoFormatId)
    }

    @Test
    fun formatSummaryWithoutMediaInfoIsBest() {
        assertEquals("Best", DashboardUiState().formatSummary)
    }

    @Test
    fun formatSummaryForAudio() {
        assertEquals(
            "MP3 192k",
            DashboardUiState(audioOnly = true, audioFormat = "mp3", audioBitrate = "192k").formatSummary
        )
        assertEquals(
            "MP3 Best",
            DashboardUiState(audioOnly = true, audioFormat = "mp3", audioBitrate = "0").formatSummary
        )
    }

    @Test
    fun formatSummaryForSelectedVideoFormat() {
        val info = MediaInfo(
            url = "https://example.com/v", title = "t", thumbnailUrl = null,
            durationSeconds = 60,
            videoFormats = listOf(videoFormat("299", 1080, 60), videoFormat("136", 720, 30)),
            audioFormats = emptyList()
        )
        val state = DashboardUiState(mediaInfo = info, selectedVideoFormatId = "299")
        assertEquals("1080p60", state.formatSummary)
    }

    @Test
    fun downloadFractionAndActive() {
        val d = download(DownloadStatus.DOWNLOADING).copy(
            downloadedBytes = 50, totalBytes = 100
        )
        assertEquals(0.5f, d.fraction)
        assertTrue(d.isActive)
        assertNull(download(DownloadStatus.COMPLETED).copy(totalBytes = 0).fraction)
        assertFalse(download(DownloadStatus.COMPLETED).isActive)
        assertTrue(download(DownloadStatus.QUEUED).isActive)
    }

    @Test
    fun mediaFormatLabelsAndBestSize() {
        val v = videoFormat("299", 1080, 60)
        assertEquals("1080p60", v.label)
        assertEquals("720p", videoFormat("136", 720, 30).label)
        assertTrue(v.isVideo)
        assertFalse(v.isAudioOnly)
        assertEquals(100L, v.bestSize)
        val approxOnly = v.copy(fileSize = -1, approximateFileSize = 55)
        assertEquals(55L, approxOnly.bestSize)
        val unknown = v.copy(fileSize = -1, approximateFileSize = -1)
        assertEquals(-1L, unknown.bestSize)
        val audio = MediaFormat(
            formatId = "140", ext = "m4a", width = 0, height = 0, fps = 0,
            fileSize = -1, approximateFileSize = -1,
            vcodec = "none", acodec = "mp4a", audioBitrateKbps = 128
        )
        assertEquals("Audio 128k", audio.label)
        assertTrue(audio.isAudioOnly)
        assertFalse(audio.isVideo)
    }
}
