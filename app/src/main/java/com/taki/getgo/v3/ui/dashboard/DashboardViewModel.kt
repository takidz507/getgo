package com.taki.getgo.v3.ui.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.taki.getgo.R
import com.taki.getgo.v3.data.engine.PlaylistFetcher
import com.taki.getgo.v3.data.engine.PlaylistInfo
import com.taki.getgo.v3.data.engine.DownloadPhaseStore
import com.taki.getgo.v3.data.engine.YtDlpUpdater
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadOptions
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.model.LibraryItem
import com.taki.getgo.v3.domain.model.MediaInfo
import com.taki.getgo.v3.domain.model.Playlist
import com.taki.getgo.v3.domain.repository.DownloadRepository
import com.taki.getgo.v3.domain.repository.PlaylistItem
import com.taki.getgo.v3.domain.repository.PlaylistRepository
import com.taki.getgo.v3.domain.usecase.EnqueueDownloadUseCase
import com.taki.getgo.v3.domain.usecase.FetchMetadataUseCase
import com.taki.getgo.v3.service.GetGoDownloadService
import com.taki.getgo.v3.ui.player.PlayerController
import com.taki.getgo.v3.ui.player.PlayerState
import com.taki.getgo.v3.ui.settings.SettingsStore
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.AccentIconSwitcher
import com.taki.getgo.v3.util.LinkParser
import com.taki.getgo.v3.util.classifyEngineError
import com.taki.getgo.v3.util.friendlyErrorMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

enum class LibraryTab { ALL, VIDEOS, AUDIO, PLAYLISTS }

data class DashboardUiState(
    val link: String = "",
    val audioOnly: Boolean = false,
    val quality: String = "Best",
    val downloads: List<Download> = emptyList(),
    val queuedCount: Int = 0,
    val libraryItems: List<LibraryItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val tab: LibraryTab = LibraryTab.ALL,
    val statusMessage: String = "",
    val dark: Boolean = false,
    val amoled: Boolean = false,
    val glass: Boolean = false,
    val maxConcurrent: Int = 3,
    // Phase 6: language + the translated "Best" label (the
    // quality picker shows it; the engine treats any unknown
    // quality value as best, so translating it is safe).
    val language: String = "system",
    val qualityBestLabel: String = "Best",
    // Phase 2: format engine state.
    val mediaInfo: MediaInfo? = null,
    val fetchingFormats: Boolean = false,
    // v1.0: the SHOWN error is always the short friendly line
    // (classifyEngineError); the raw yt-dlp log lives only in
    // formatErrorDetail, behind a Details tap — never on screen.
    val formatError: String? = null,
    val formatErrorDetail: String? = null,
    val selectedVideoFormatId: String? = null,
    val audioFormat: String = "mp3",
    val audioBitrate: String = "0",
    val subtitleLangs: String = "",
    val embedSubtitles: Boolean = false,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val showFormatSheet: Boolean = false,
    // Phase 4: player + playlists.
    val inPip: Boolean = false,
    val expandedPlaylistId: String? = null,
    val expandedItems: List<com.taki.getgo.v3.domain.repository.PlaylistItem> = emptyList(),
    // Beta3: the expanded playlist's multi-select (long-press).
    // Holds the selected items' URLs; empty = no selection mode.
    val selectedPlaylistItems: Set<String> = emptySet(),
    // Phase 7: yt-dlp engine updater.
    val ytdlpVersion: String = "",
    val ytdlpLastCheck: Long = 0L,
    val ytdlpAutoUpdate: Boolean = true,
    val checkingEngine: Boolean = false,
    // Beta6: UI sounds (default ON) + notification-permission
    // asked-once flag, both from SettingsStore.
    val uiSounds: Boolean = true,
    // v1.0: UI-sounds volume (0..1, default 0.2) from SettingsStore.
    val uiSoundsVolume: Float = 0.2f,
    val notifAsked: Boolean = false,
    // v1.0: playlist draft — the Seal-style flat fetch result for
    // the pasted playlist link. Shown as a pick-your-videos sheet;
    // nothing downloads until the user confirms.
    val playlistDraft: PlaylistInfo? = null,
    val fetchingPlaylist: Boolean = false,
    val playlistSelected: Set<String> = emptySet(),
    val showPlaylistSheet: Boolean = false,
    // Beta6.1: site thumbnails by download URL (from the metadata
    // cache, filled when a link's formats are fetched). The
    // in-progress cards show the cover while downloading.
    val thumbnails: Map<String, String> = emptyMap(),
    // Beta3 (beta4): the saved accent (blue by default).
    val accent: Accent = Accent.BLUE
) {
    val qualityOptions: List<String>
        get() = if (audioOnly) {
            listOf(qualityBestLabel, "128k", "96k")
        } else {
            listOf(qualityBestLabel, "1080p", "720p", "480p", "360p")
        }

    /** Phase 3: every live job gets its own progress card. */
    val activeDownloads: List<Download>
        get() = downloads.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PAUSED
        }

    val visibleLibrary: List<LibraryItem>
        get() = when (tab) {
            LibraryTab.ALL -> libraryItems
            LibraryTab.VIDEOS -> libraryItems.filter { !it.isAudio }
            LibraryTab.AUDIO -> libraryItems.filter { it.isAudio }
            LibraryTab.PLAYLISTS -> libraryItems // playlists shown in their own section below
        }

    /** The options the engine gets for the current download. */
    val downloadOptions: DownloadOptions
        get() = DownloadOptions(
            videoFormatId = if (audioOnly) null else selectedVideoFormatId,
            audioFormat = audioFormat,
            audioBitrate = audioBitrate,
            subtitleLangs = subtitleLangs.trim(),
            subtitleFormat = "srt",
            embedSubtitles = embedSubtitles,
            embedMetadata = embedMetadata,
            embedThumbnail = embedThumbnail
        )

    /** Short label for the Formats button: "1080p60", "MP3 192k", "Best". */
    val formatSummary: String
        get() = when {
            // Audio first: the audio choice (remembered in
            // Settings) does not depend on fetched formats, so it
            // must show even before any fetch. (Was: mediaInfo ==
            // null returned "Best" first, hiding the audio choice
            // until a fetch finished — caught by Phase 8 tests.)
            audioOnly -> "${audioFormat.uppercase()} ${if (audioBitrate == "0") "Best" else audioBitrate}"
            mediaInfo == null -> "Best"
            selectedVideoFormatId != null ->
                mediaInfo.videoFormats.firstOrNull { it.formatId == selectedVideoFormatId }?.label ?: quality
            else -> quality
        }
}

/**
 * Dashboard state. One StateFlow, fed by the Room repositories, so
 * the UI, the notification and the service can never disagree about
 * what is downloading.
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
    private val playlistRepository: PlaylistRepository,
    private val enqueueDownload: EnqueueDownloadUseCase,
    private val fetchMetadata: FetchMetadataUseCase,
    private val playlistFetcher: PlaylistFetcher,
    private val ytdlpUpdater: YtDlpUpdater,
    private val settings: SettingsStore,
    private val phaseStore: DownloadPhaseStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val bestLabel: String = context.getString(R.string.v3_quality_best)

    private val _state = MutableStateFlow(
        DashboardUiState(quality = bestLabel, qualityBestLabel = bestLabel)
    )
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    /** Beta6: live UI-sounds toggle, consumed by the SoundPool
     *  player the activity provides through LocalUiSounds. */
    val uiSoundsEnabled: StateFlow<Boolean> = settings.uiSounds

    /** v1.0: live UI-sounds volume (0..1), same player. */
    val uiSoundsVolume: StateFlow<Float> = settings.uiSoundsVolume

    /** Phase 4: the one in-app player (mini-player + full screen share it). */
    val playerController = PlayerController(context)
    val playerState: StateFlow<PlayerState> = playerController.state

    private var fetchJob: Job? = null
    private var formatsJob: Job? = null
    private var playlistJob: Job? = null
    private var playlistItemsJob: Job? = null

    /**
     * v1.0: generation guard for format/playlist fetches. The
     * yt-dlp calls are blocking JNI — a coroutine timeout cannot
     * interrupt the native call, so a late result must be
     * discarded by generation instead of applied to the UI.
     */
    private var fetchGeneration = 0

    // Beta3: the latest live phases, so the downloads collector
    // can re-apply them after every Room update.
    private var latestPhases: Map<String, String> = emptyMap()

    /** Merge the live phases into the Room rows (phase is in-memory only). */
    private fun withPhases(list: List<Download>, phases: Map<String, String>): List<Download> =
        list.map { download -> download.copy(phase = phases[download.url]) }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }

    init {
        // One collector per flow (instead of a 6-way combine, whose
        // overload resolution is fragile): each update is independent
        // and the state stays consistent either way.
        viewModelScope.launch {
            downloadRepository.observeDownloads().collect { list ->
                _state.update { it.copy(downloads = withPhases(list, latestPhases)) }
            }
        }
        // Beta3: the live extraction phases (transient, in-memory).
        viewModelScope.launch {
            phaseStore.phases.collect { phases ->
                latestPhases = phases
                _state.update { it.copy(downloads = withPhases(it.downloads, phases)) }
            }
        }
        // Beta3: the saved accent.
        viewModelScope.launch {
            settings.accent.collect { accent ->
                _state.update { it.copy(accent = accent) }
            }
        }
        viewModelScope.launch {
            downloadRepository.observeQueuedCount().collect { count ->
                _state.update { it.copy(queuedCount = count) }
            }
        }
        viewModelScope.launch {
            playlistRepository.observePlaylists().collect { playlists ->
                _state.update { it.copy(playlists = playlists) }
            }
        }
        viewModelScope.launch {
            settings.dark.collect { dark -> _state.update { it.copy(dark = dark) } }
        }
        viewModelScope.launch {
            settings.amoled.collect { amoled -> _state.update { it.copy(amoled = amoled) } }
        }
        viewModelScope.launch {
            settings.glass.collect { glass -> _state.update { it.copy(glass = glass) } }
        }
        // Phase 2: remembered format defaults.
        viewModelScope.launch {
            settings.audioFormat.collect { v -> _state.update { it.copy(audioFormat = v) } }
        }
        viewModelScope.launch {
            settings.audioBitrate.collect { v -> _state.update { it.copy(audioBitrate = v) } }
        }
        viewModelScope.launch {
            settings.subtitleLangs.collect { v -> _state.update { it.copy(subtitleLangs = v) } }
        }
        viewModelScope.launch {
            settings.embedMetadata.collect { v -> _state.update { it.copy(embedMetadata = v) } }
        }
        viewModelScope.launch {
            settings.embedThumbnail.collect { v -> _state.update { it.copy(embedThumbnail = v) } }
        }
        viewModelScope.launch {
            settings.maxConcurrent.collect { v -> _state.update { it.copy(maxConcurrent = v) } }
        }
        viewModelScope.launch {
            settings.language.collect { v -> _state.update { it.copy(language = v) } }
        }
        // Phase 7: yt-dlp engine updater state.
        viewModelScope.launch {
            settings.ytdlpVersion.collect { v -> _state.update { it.copy(ytdlpVersion = v) } }
        }
        viewModelScope.launch {
            settings.ytdlpLastCheck.collect { v -> _state.update { it.copy(ytdlpLastCheck = v) } }
        }
        viewModelScope.launch {
            settings.ytdlpAutoUpdate.collect { v -> _state.update { it.copy(ytdlpAutoUpdate = v) } }
        }
        // Beta6: UI sounds toggle + notification-permission
        // asked-once flag.
        viewModelScope.launch {
            settings.uiSounds.collect { v -> _state.update { it.copy(uiSounds = v) } }
        }
        viewModelScope.launch {
            settings.uiSoundsVolume.collect { v -> _state.update { it.copy(uiSoundsVolume = v) } }
        }
        viewModelScope.launch {
            settings.notifAsked.collect { v -> _state.update { it.copy(notifAsked = v) } }
        }
        // Phase 7: automatic nightly check — at most once a day,
        // a couple of seconds after the app opens so it never
        // competes with the first frame. Silent unless it actually
        // updates something; the manual "Check now" always reports.
        viewModelScope.launch {
            delay(2000)
            if (settings.ytdlpAutoUpdate.value) checkEngineUpdate(force = false)
        }
        // Clipboard auto-detect (study recommendation #5): a copied
        // link is waiting in the field when the app opens. The user
        // still taps Download — nothing starts by itself.
        viewModelScope.launch {
            val clip = clipboardLink()
            if (clip != null && _state.value.link.isBlank()) {
                onLinkChange(clip)
                _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_link_pasted)) }
            }
        }
        refreshLibrary()
    }

    fun onLinkChange(text: String) {
        val previous = _state.value.mediaInfo?.url
        _state.update { it.copy(link = text, statusMessage = "") }
        val link = LinkParser.extractLink(text)
        if (link == null) {
            // Not a link (or the field was cleared): drop the
            // old formats instead of showing them for the new text.
            fetchJob?.cancel()
            formatsJob?.cancel()
            playlistJob?.cancel()
            fetchGeneration++
            _state.update {
                it.copy(
                    mediaInfo = null,
                    selectedVideoFormatId = null,
                    formatError = null,
                    formatErrorDetail = null,
                    showFormatSheet = false,
                    fetchingFormats = false,
                    playlistDraft = null,
                    playlistSelected = emptySet(),
                    showPlaylistSheet = false,
                    fetchingPlaylist = false
                )
            }
            return
        }
        // A new link invalidates the old formats.
        if (previous != null && previous != link) {
            _state.update {
                it.copy(
                    mediaInfo = null,
                    selectedVideoFormatId = null,
                    formatError = null,
                    formatErrorDetail = null,
                    showFormatSheet = false,
                    playlistDraft = null,
                    playlistSelected = emptySet(),
                    showPlaylistSheet = false
                )
            }
        }
        if (link == previous) return
        // Debounced fetch: wait for the user to finish pasting.
        // A cached entry returns instantly; a live fetch can take
        // seconds, and the user can still tap Download meanwhile
        // (the simple quality picker is the fallback).
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            delay(900)
            fetchFormats(link)
        }
    }

    /**
     * v1.0: fetch the link's formats — or, for a playlist link,
     * the playlist's entries, the Seal way (flat fetch, list the
     * videos, download the chosen ones as their own jobs).
     *
     * Timeout: a format check that never answers must fail with a
     * clear error, never hang on "Checking formats..." forever
     * (Taqi's playlist test). The yt-dlp call itself is blocking
     * JNI, so the timeout only abandons the wait — the generation
     * guard discards any late result instead of applying it.
     *
     * Errors are friendly: the shown line is the short classified
     * message; the raw yt-dlp log is kept only as
     * formatErrorDetail, behind a Details tap.
     */
    fun fetchFormats(link: String) {
        val current = _state.value
        if (current.fetchingFormats || current.fetchingPlaylist) return
        fetchGeneration++
        val generation = fetchGeneration
        if (LinkParser.isPlaylistUrl(link)) {
            _state.update {
                it.copy(fetchingPlaylist = true, formatError = null, formatErrorDetail = null)
            }
            playlistJob = viewModelScope.launch {
                // Timeout only: a parent cancellation (the
                // long-press cancel) must still cancel this job
                // normally, so only TimeoutCancellationException
                // becomes a failure result.
                val result = try {
                    withTimeout(PLAYLIST_TIMEOUT_MS) { playlistFetcher.fetch(link) }
                } catch (e: TimeoutCancellationException) {
                    Result.failure(e)
                }
                if (generation != fetchGeneration) return@launch
                result.onSuccess { info ->
                    _state.update {
                        it.copy(
                            fetchingPlaylist = false,
                            playlistDraft = info,
                            playlistSelected = info.entries.map { e -> e.id }.toSet(),
                            showPlaylistSheet = true,
                            statusMessage = context.getString(
                                R.string.v3_msg_playlist_loaded, info.entries.size
                            )
                        )
                    }
                }.onFailure { e ->
                    val (friendly, raw) = friendlyError(e)
                    _state.update {
                        it.copy(
                            fetchingPlaylist = false,
                            formatError = friendly,
                            formatErrorDetail = raw
                        )
                    }
                }
            }
            return
        }
        _state.update {
            it.copy(fetchingFormats = true, formatError = null, formatErrorDetail = null)
        }
        formatsJob = viewModelScope.launch {
            val result = try {
                withTimeout(FORMAT_TIMEOUT_MS) { fetchMetadata(link) }
            } catch (e: TimeoutCancellationException) {
                Result.failure(e)
            }
            if (generation != fetchGeneration) return@launch
            if (_state.value.link.let { LinkParser.extractLink(it) } != link) return@launch
            result.onSuccess { info ->
                _state.update {
                    it.copy(
                        mediaInfo = info,
                        fetchingFormats = false,
                        selectedVideoFormatId = if (it.audioOnly) null
                        else info.videoFormats.firstOrNull()?.formatId,
                        showFormatSheet = info.hasVideo || info.hasAudio,
                        // Beta6.1: remember the site thumbnail for
                        // this URL so the in-progress card can show
                        // the cover while the file downloads.
                        thumbnails = info.thumbnailUrl?.let { thumb ->
                            it.thumbnails + (link to thumb)
                        } ?: it.thumbnails
                    )
                }
            }.onFailure { e ->
                val (friendly, raw) = friendlyError(e)
                _state.update {
                    it.copy(
                        fetchingFormats = false,
                        formatError = friendly,
                        formatErrorDetail = raw
                    )
                }
            }
        }
    }

    /** Map a raw engine failure to (short friendly line, raw log). */
    private fun friendlyError(e: Throwable): Pair<String, String?> {
        val raw = e.message?.takeIf { it.isNotBlank() } ?: e.toString()
        val kind = classifyEngineError(raw)
        return context.getString(friendlyErrorMessageRes(kind)) to raw
    }

    /**
     * v1.0: the long-press cancel (Taqi's design). Holding the big
     * Download orb for 3 seconds cancels the current command:
     * aborts an in-progress format/playlist check AND stops every
     * live download through the service — which marks each row
     * CANCELLED, so the same link can be retried instead of
     * staying stuck on "already downloading". The orb resets to
     * idle; nothing is merely hidden.
     */
    fun cancelCurrentCommand() {
        fetchGeneration++
        fetchJob?.cancel()
        formatsJob?.cancel()
        playlistJob?.cancel()
        _state.value.activeDownloads.forEach { download ->
            GetGoDownloadService.cancel(context, download.url)
        }
        _state.update {
            it.copy(
                fetchingFormats = false,
                fetchingPlaylist = false,
                formatError = null,
                formatErrorDetail = null,
                showFormatSheet = false,
                showPlaylistSheet = false,
                playlistDraft = null,
                playlistSelected = emptySet(),
                statusMessage = context.getString(R.string.v3_msg_cancelled)
            )
        }
    }

    fun dismissPlaylistSheet() {
        _state.update { it.copy(showPlaylistSheet = false) }
    }

    fun togglePlaylistDraftItem(entryId: String) {
        _state.update {
            val selected = it.playlistSelected
            it.copy(
                playlistSelected = if (entryId in selected) selected - entryId
                else selected + entryId
            )
        }
    }

    fun selectAllPlaylistDraft(selectAll: Boolean) {
        _state.update {
            it.copy(
                playlistSelected = if (selectAll) {
                    it.playlistDraft?.entries?.map { e -> e.id }?.toSet() ?: emptySet()
                } else {
                    emptySet()
                }
            )
        }
    }

    /**
     * v1.0: download the playlist draft's selected videos, each
     * as its own job (Seal model). The playlist itself is saved
     * first, so the Playlists tab can track it; rows are tagged
     * with the playlist id.
     */
    fun downloadPlaylistDraft() {
        val draft = _state.value.playlistDraft ?: return
        val selected = _state.value.playlistSelected
        val items = draft.entries.filter { it.id in selected }
        if (items.isEmpty()) {
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_playlist_empty)) }
            return
        }
        val playlistId = "pl_${draft.url.hashCode()}"
        val state = _state.value
        viewModelScope.launch {
            playlistRepository.savePlaylist(
                Playlist(
                    id = playlistId,
                    title = draft.title,
                    url = draft.url,
                    itemCount = draft.entries.size,
                    downloadedCount = 0,
                    createdAt = System.currentTimeMillis()
                ),
                items.mapIndexed { index, entry ->
                    PlaylistItem(
                        playlistId = playlistId,
                        url = entry.url,
                        title = entry.title,
                        position = index,
                        selected = true,
                        downloaded = false
                    )
                }
            )
            var queued = 0
            items.forEach { entry ->
                if (enqueueDownload(
                        entry.url,
                        state.audioOnly,
                        state.quality,
                        state.downloadOptions,
                        playlistId = playlistId
                    ) is EnqueueDownloadUseCase.Result.Enqueued
                ) {
                    queued++
                }
            }
            _state.update {
                it.copy(
                    showPlaylistSheet = false,
                    statusMessage = context.getString(R.string.v3_msg_items_queued, queued)
                )
            }
            if (queued > 0) GetGoDownloadService.startQueue(context)
        }
    }

    fun dismissFormatSheet() {
        _state.update { it.copy(showFormatSheet = false) }
    }

    fun openFormatSheet() {
        val info = _state.value.mediaInfo
        if (info == null) {
            _state.value.link.trim().takeIf { it.isNotBlank() }?.let { fetchFormats(it) }
            return
        }
        _state.update { it.copy(showFormatSheet = true) }
    }

    fun onVideoFormatSelected(formatId: String?) {
        _state.update { it.copy(selectedVideoFormatId = formatId) }
    }

    fun onAudioFormatChange(value: String) {
        _state.update { it.copy(audioFormat = value) }
        settings.setAudioFormat(value)
    }

    fun onAudioBitrateChange(value: String) {
        _state.update { it.copy(audioBitrate = value) }
        settings.setAudioBitrate(value)
    }

    fun onSubtitleLangsChange(value: String) {
        _state.update { it.copy(subtitleLangs = value) }
        settings.setSubtitleLangs(value)
    }

    fun onEmbedSubtitlesChange(value: Boolean) {
        _state.update { it.copy(embedSubtitles = value) }
    }

    fun onEmbedMetadataChange(value: Boolean) {
        _state.update { it.copy(embedMetadata = value) }
        settings.setEmbedMetadata(value)
    }

    fun onEmbedThumbnailChange(value: Boolean) {
        _state.update { it.copy(embedThumbnail = value) }
        settings.setEmbedThumbnail(value)
    }

    /** One-line status line under the Download button (update checks, etc.). */
    fun showMessage(text: String) {
        _state.update { it.copy(statusMessage = text) }
    }

    fun onAudioOnlyChange(audioOnly: Boolean) {
        _state.update {
            it.copy(
                audioOnly = audioOnly,
                quality = bestLabel,
                selectedVideoFormatId = if (audioOnly) null
                else it.mediaInfo?.videoFormats?.firstOrNull()?.formatId
            )
        }
    }

    fun onQualityChange(quality: String) {
        _state.update { it.copy(quality = quality) }
    }

    fun onTabChange(tab: LibraryTab) {
        // v1.0: error state is scoped to Home / the job that
        // produced it. Navigating clears it (friendly line and
        // raw log alike) and closes any open sheet, so a failed
        // format check can never leak onto another screen.
        _state.update {
            it.copy(
                tab = tab,
                formatError = null,
                formatErrorDetail = null,
                showFormatSheet = false,
                showPlaylistSheet = false
            )
        }
        if (tab != LibraryTab.PLAYLISTS) refreshLibrary()
    }

    fun pasteFromClipboard() {
        val clip = clipboardLink()
        if (clip != null) {
            onLinkChange(clip)
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_link_pasted)) }
        } else {
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_nothing_to_paste)) }
        }
    }

    fun download() {
        val link = _state.value.link.trim()
        if (link.isBlank()) {
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_paste_first)) }
            return
        }
        // v1.0: a playlist link is never enqueued as one download
        // — the playlist URL itself is not a video. Open the
        // entry list instead (fetching it first if needed).
        if (LinkParser.isPlaylistUrl(link)) {
            val state = _state.value
            when {
                state.playlistDraft != null ->
                    _state.update { it.copy(showPlaylistSheet = true) }
                !state.fetchingPlaylist -> fetchFormats(link)
            }
            return
        }
        val state = _state.value
        viewModelScope.launch {
            when (val result = enqueueDownload(
                link,
                state.audioOnly,
                state.quality,
                state.downloadOptions
            )) {
                is EnqueueDownloadUseCase.Result.Enqueued -> {
                    _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_queued)) }
                    GetGoDownloadService.startQueue(context)
                }
                is EnqueueDownloadUseCase.Result.AlreadyQueued ->
                    _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_already_downloading)) }
                is EnqueueDownloadUseCase.Result.Rejected ->
                    _state.update { it.copy(statusMessage = result.reason) }
            }
        }
    }

    /** Phase 3: each progress card controls its own job. */
    fun pauseDownload(url: String) {
        GetGoDownloadService.pause(context, url)
    }

    fun resumeDownload(url: String) {
        GetGoDownloadService.resume(context, url)
    }

    fun cancelDownload(url: String) {
        GetGoDownloadService.cancel(context, url)
    }

    fun setMaxConcurrent(value: Int) = settings.setMaxConcurrent(value)

    fun setLanguage(value: String) = settings.setLanguage(value)

    /**
     * Phase 7: check the yt-dlp engine for updates (NIGHTLY).
     * [force] is the Settings "Check now" button — it always
     * reports the outcome. The automatic daily check (force =
     * false) stays silent unless it actually updates something,
     * so an offline morning does not nag the user.
     */
    fun checkEngineUpdate(force: Boolean = false) {
        if (_state.value.checkingEngine) return
        _state.update { it.copy(checkingEngine = true) }
        if (force) {
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_ytdlp_checking)) }
        }
        viewModelScope.launch {
            when (val outcome = ytdlpUpdater.checkAndUpdate(force)) {
                is YtDlpUpdater.Outcome.Updated -> _state.update {
                    it.copy(
                        checkingEngine = false,
                        statusMessage = context.getString(R.string.v3_ytdlp_updated, outcome.version)
                    )
                }
                is YtDlpUpdater.Outcome.AlreadyLatest -> _state.update {
                    it.copy(
                        checkingEngine = false,
                        statusMessage = if (force) {
                            context.getString(R.string.v3_ytdlp_latest, outcome.version)
                        } else {
                            it.statusMessage
                        }
                    )
                }
                is YtDlpUpdater.Outcome.Failed -> _state.update {
                    it.copy(
                        checkingEngine = false,
                        statusMessage = if (force) {
                            context.getString(R.string.v3_ytdlp_failed)
                        } else {
                            it.statusMessage
                        }
                    )
                }
            }
        }
    }

    fun setYtdlpAutoUpdate(value: Boolean) = settings.setYtdlpAutoUpdate(value)

    /** Beta6: UI sounds toggle (default ON, quiet volume). */
    fun setUiSounds(value: Boolean) = settings.setUiSounds(value)

    /** v1.0: UI-sounds volume (0..1) + reset to defaults. */
    fun setUiSoundsVolume(value: Float) = settings.setUiSoundsVolume(value)

    fun resetUiSounds() {
        settings.resetUiSounds()
        _state.update { it.copy(statusMessage = context.getString(R.string.v3_ui_sounds_reset_done)) }
    }

    /** Beta6: notification permission asked once, on first entry. */
    fun setNotifAsked() = settings.setNotifAsked()

    fun refreshLibrary() {
        viewModelScope.launch {
            // Phase 4: sync first — prune files deleted outside
            // GetGo, discover files added to Download/GetGo by
            // other means — then read the fresh list.
            val items = runCatching { downloadRepository.syncLibrary() }
                .getOrDefault(emptyList())
            _state.update { it.copy(libraryItems = items) }
        }
    }

    fun shareItem(item: LibraryItem) {
        val uri = Uri.parse(item.uri)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (item.isAudio) "audio/*" else "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.v3_share))
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun deleteItem(item: LibraryItem) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.delete(Uri.parse(item.uri), null, null)
            }
            downloadRepository.deleteByFileUri(item.uri)
            refreshLibrary()
        }
    }

    fun setDark(value: Boolean) = settings.setDark(value)
    fun setAmoled(value: Boolean) = settings.setAmoled(value)
    fun setGlass(value: Boolean) = settings.setGlass(value)

    /**
     * Beta3: change the accent. The colour is saved first (so a
     * restart opens in the new colour), then the launcher icon
     * follows it (AccentIconSwitcher enables the matching
     * activity-alias). The in-app logo is one flat disc whose
     * colour follows the accent — the logo itself never swaps.
     */
    fun setAccent(value: Accent) {
        settings.setAccent(value)
        AccentIconSwitcher.apply(context, value)
    }

    /** Beta3: restart a job from zero (delete the partial, start at 0%). Behind a confirmation dialog in the UI. */
    fun restartDownload(url: String) {
        GetGoDownloadService.restart(context, url)
    }

    // ---- Phase 4: player, playlists, rename ----

    fun playItem(item: LibraryItem) {
        playerController.play(Uri.parse(item.uri), item.name)
    }

    fun setInPip(value: Boolean) {
        playerController.setInPip(value)
        _state.update { it.copy(inPip = value) }
    }

    fun togglePlaylist(playlistId: String) {
        if (_state.value.expandedPlaylistId == playlistId) {
            playlistItemsJob?.cancel()
            _state.update { it.copy(expandedPlaylistId = null, expandedItems = emptyList()) }
            return
        }
        playlistItemsJob?.cancel()
        playlistItemsJob = viewModelScope.launch {
            playlistRepository.observeItems(playlistId).collect { items ->
                _state.update { it.copy(expandedPlaylistId = playlistId, expandedItems = items) }
            }
        }
    }

    fun downloadPlaylistItem(item: PlaylistItem) {
        viewModelScope.launch {
            when (enqueueDownload(item.url, false, "Best", playlistId = item.playlistId)) {
                is EnqueueDownloadUseCase.Result.Enqueued -> {
                    _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_queued)) }
                    GetGoDownloadService.startQueue(context)
                }
                is EnqueueDownloadUseCase.Result.AlreadyQueued ->
                    _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_already_downloading)) }
                is EnqueueDownloadUseCase.Result.Rejected ->
                    _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_cannot_download)) }
            }
        }
    }

    fun downloadPlaylist(playlistId: String) {
        viewModelScope.launch {
            val pending = playlistRepository.nextPendingItems(playlistId)
            if (pending.isEmpty()) {
                _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_playlist_empty)) }
                return@launch
            }
            var queued = 0
            pending.forEach { item ->
                if (enqueueDownload(item.url, false, "Best", playlistId = playlistId)
                    is EnqueueDownloadUseCase.Result.Enqueued
                ) {
                    queued++
                }
            }
            _state.update { it.copy(statusMessage = context.getString(R.string.v3_msg_items_queued, queued)) }
            if (queued > 0) GetGoDownloadService.startQueue(context)
        }
    }

    // ---- Beta3: playlist multi-select, delete, download selected ----

    /** Long-press on an item toggles it in the selection; a tap in selection mode does the same. */
    fun togglePlaylistItemSelection(item: PlaylistItem) {
        _state.update { state ->
            val selected = state.selectedPlaylistItems
            state.copy(
                selectedPlaylistItems = if (selected.contains(item.url)) {
                    selected - item.url
                } else {
                    selected + item.url
                }
            )
        }
    }

    fun clearPlaylistSelection() {
        _state.update { it.copy(selectedPlaylistItems = emptySet()) }
    }

    /** Download only the selected items (the multi-select companion to "Download all pending"). */
    fun downloadSelectedPlaylistItems() {
        val playlistId = _state.value.expandedPlaylistId ?: return
        val selected = _state.value.selectedPlaylistItems
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val pending = playlistRepository.nextPendingItems(playlistId)
                .filter { selected.contains(it.url) }
            var queued = 0
            pending.forEach { item ->
                if (enqueueDownload(item.url, false, "Best", playlistId = playlistId)
                    is EnqueueDownloadUseCase.Result.Enqueued
                ) {
                    queued++
                }
            }
            _state.update {
                it.copy(
                    selectedPlaylistItems = emptySet(),
                    statusMessage = context.getString(R.string.v3_msg_items_queued, queued)
                )
            }
            if (queued > 0) GetGoDownloadService.startQueue(context)
        }
    }

    /**
     * Delete the selected playlist items. [deleteFiles] is the
     * confirmation dialog's answer: true also deletes the
     * downloaded file from the phone, false removes the items
     * from the list only.
     */
    fun deleteSelectedPlaylistItems(deleteFiles: Boolean) {
        val playlistId = _state.value.expandedPlaylistId ?: return
        val urls = _state.value.selectedPlaylistItems.toList()
        if (urls.isEmpty()) return
        viewModelScope.launch {
            if (deleteFiles) deleteDownloadedFiles(urls)
            playlistRepository.deletePlaylistItems(playlistId, urls)
            _state.update {
                it.copy(
                    selectedPlaylistItems = emptySet(),
                    statusMessage = context.getString(R.string.v3_msg_items_deleted, urls.size)
                )
            }
            refreshLibrary()
        }
    }

    /**
     * Delete a whole playlist. [deleteFiles] is the confirmation
     * dialog's answer: true also deletes every downloaded file
     * of the playlist from the phone.
     */
    fun deletePlaylist(playlistId: String, deleteFiles: Boolean) {
        viewModelScope.launch {
            val items = playlistRepository.observeItems(playlistId).first()
            if (deleteFiles) {
                deleteDownloadedFiles(items.filter { it.downloaded }.map { it.url })
            }
            playlistRepository.deletePlaylist(playlistId)
            _state.update {
                it.copy(
                    expandedPlaylistId = null,
                    expandedItems = emptyList(),
                    selectedPlaylistItems = emptySet(),
                    statusMessage = context.getString(R.string.v3_msg_playlist_deleted)
                )
            }
            refreshLibrary()
        }
    }

    /** Delete the saved files of the given video URLs (download rows + MediaStore files). */
    private suspend fun deleteDownloadedFiles(urls: List<String>) {
        urls.forEach { url ->
            val row = downloadRepository.getByUrl(url) ?: return@forEach
            val fileUri = row.fileUri ?: return@forEach
            runCatching {
                context.contentResolver.delete(Uri.parse(fileUri), null, null)
            }
            downloadRepository.deleteByFileUri(fileUri)
        }
    }

    /**
     * Rename a library file. The extension is kept when the user
     * types a name without one, so the file never loses its type.
     */
    fun renameItem(item: LibraryItem, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank() || trimmed == item.name) return
        viewModelScope.launch {
            val ok = runCatching { downloadRepository.renameItem(item.uri, trimmed) }
                .getOrDefault(false)
            _state.update {
                it.copy(
                    statusMessage = if (ok) context.getString(R.string.v3_msg_renamed, trimmed) else context.getString(R.string.v3_msg_rename_failed)
                )
            }
            refreshLibrary()
        }
    }

    private fun clipboardLink(): String? {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val clip: ClipData = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return null
        return LinkParser.extractLink(text)
    }

    companion object {
        // v1.0: a format/playlist check that never answers fails
        // instead of hanging. Single-video getInfo resolves in
        // seconds on a live connection; a flat playlist fetch is
        // cheap by design (no per-video formats). The coroutine
        // timeout abandons the wait; the generation guard discards
        // any late result (the blocking JNI call cannot be
        // interrupted mid-flight).
        private const val FORMAT_TIMEOUT_MS = 45_000L
        private const val PLAYLIST_TIMEOUT_MS = 60_000L
    }
}
