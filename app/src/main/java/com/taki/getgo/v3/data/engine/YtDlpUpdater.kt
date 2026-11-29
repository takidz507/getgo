package com.taki.getgo.v3.data.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.taki.getgo.v3.ui.settings.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 7: the in-app yt-dlp nightly updater.
 *
 * What it is: a visible, user-facing layer over the engine's
 * once-per-process update (DownloadEngine still updates before
 * the first site download — that safety net stays). This one:
 *  - checks at most once every 24h on its own (or on demand
 *    from the Settings "Check now" button),
 *  - remembers the installed version and the last check time,
 *    so Settings can show them honestly,
 *  - never blocks a download and never fails loudly: a failed
 *    update keeps the bundled binary and says so plainly.
 *
 * NIGHTLY, not STABLE, because YouTube/SABR fixes land there
 * weeks earlier (same choice as v2.1). No account, no server of
 * our own: the check goes to the public yt-dlp nightly builds,
 * exactly like the legacy engine did.
 */
@Singleton
class YtDlpUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsStore
) {
    sealed interface Outcome {
        data class Updated(val version: String) : Outcome
        data class AlreadyLatest(val version: String) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    /** One automatic check per 24h unless [force] ("Check now"). */
    suspend fun checkAndUpdate(force: Boolean = false): Outcome = withContext(Dispatchers.IO) {
        val ready = YtDlpEngine.ensureReady(context)
        if (ready.isFailure) {
            return@withContext Outcome.Failed(
                ready.exceptionOrNull()?.message ?: "engine could not start"
            )
        }
        val before = runCatching { YoutubeDL.getInstance().version(context)?.trim() }.getOrNull()
        val lastCheck = settings.ytdlpLastCheck.value
        val stale = System.currentTimeMillis() - lastCheck > CHECK_INTERVAL_MS
        if (!force && !stale && before != null) {
            return@withContext Outcome.AlreadyLatest(before)
        }
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context, YoutubeDL.UpdateChannel.NIGHTLY
            )
            val after = runCatching { YoutubeDL.getInstance().version(context)?.trim() }
                .getOrNull().orEmpty()
            settings.setYtdlpVersion(after)
            settings.setYtdlpLastCheck(System.currentTimeMillis())
            val shown = after.ifBlank { before ?: "" }
            if (status == YoutubeDL.UpdateStatus.DONE) {
                Outcome.Updated(shown)
            } else {
                Outcome.AlreadyLatest(shown)
            }
        } catch (e: Exception) {
            // A failed update is NOT fatal: the bundled binary
            // stays in place and downloads still work.
            Outcome.Failed(e.message ?: "update failed")
        }
    }

    companion object {
        const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    }
}
