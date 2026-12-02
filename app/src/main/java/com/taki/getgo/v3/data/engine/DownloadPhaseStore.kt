package com.taki.getgo.v3.data.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Beta3: the live extraction phase of each running job
 * ("Preparing yt-dlp engine…", "Getting playlist info…",
 * "Extracting video 3 of 55"), kept in memory only.
 *
 * It is NOT a Room column: the phase is transient — it only
 * matters while a job is actively extracting, and it changes
 * several times a second. The service writes it (from the
 * engine's status + extractor lines); the dashboard ViewModel
 * merges it into the Download rows it shows. Only changed
 * values are emitted, so a chatty extractor cannot spam the UI.
 */
@Singleton
class DownloadPhaseStore @Inject constructor() {
    private val _phases = MutableStateFlow<Map<String, String>>(emptyMap())
    val phases: StateFlow<Map<String, String>> = _phases.asStateFlow()

    fun setPhase(url: String, phase: String) {
        val current = _phases.value
        if (current[url] == phase) return
        _phases.value = current + (url to phase)
    }

    fun clearPhase(url: String) {
        val current = _phases.value
        if (!current.containsKey(url)) return
        _phases.value = current - url
    }
}
