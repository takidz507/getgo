package com.taki.getgo.v3.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.compose.ui.graphics.toArgb
import com.taki.getgo.R
import com.taki.getgo.v3.data.engine.DownloadEngineBridge
import com.taki.getgo.v3.data.engine.DownloadPhase
import com.taki.getgo.v3.data.engine.DownloadPhaseStore
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.repository.DownloadRepository
import com.taki.getgo.v3.domain.repository.PlaylistRepository
import com.taki.getgo.v3.ui.dashboard.DashboardActivity
import com.taki.getgo.v3.ui.settings.SettingsStore
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.palette
import com.taki.getgo.v3.util.FormatUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * GetGo v3 foreground download service (Kotlin) — Phase 3 slot manager.
 *
 * - Up to N downloads run at once (Settings: 1–5, default 3).
 *   Each slot owns its own [DownloadEngineBridge] (its own
 *   extractor process id and its own temp dir — the engine's
 *   per-job isolation, Phase 3), so jobs never mix files or kill
 *   each other's processes.
 * - The Room queue is the source of truth: every state change is
 *   persisted, so the dashboard, the notifications and a restarted
 *   process always agree. Pause state lives in Room too — the
 *   legacy Prefs paused job (one slot) is NOT used by v3 resume.
 * - Retries a failed job up to 3 times with backoff (5s / 15s /
 *   45s) — for unstable networks, not for content failures: a job
 *   that fails with a site/DRM/login error is marked failed at
 *   once with the engine's honest message.
 * - One notification per active job: percent, speed, ETA;
 *   Pause / Cancel while running, Resume / Cancel while paused,
 *   a "done" notice when finished. Actions carry the job's URL,
 *   so pausing one download never touches another.
 *
 * The legacy Java DownloadService stays in the tree but nothing in
 * v3 starts it; v3 share intents and the v3 dashboard talk only
 * to this service.
 */
@AndroidEntryPoint
class GetGoDownloadService : Service() {

    companion object {
        const val ACTION_START_QUEUE = "com.taki.getgo.v3.START_QUEUE"
        const val ACTION_PAUSE = "com.taki.getgo.v3.PAUSE"
        const val ACTION_RESUME = "com.taki.getgo.v3.RESUME"
        const val ACTION_CANCEL = "com.taki.getgo.v3.CANCEL"
        // Beta3: restart from zero — delete the partial file and
        // start the job again at 0% (different from resume, which
        // keeps the partial). Always behind a confirmation dialog
        // in the UI; the service just does it.
        const val ACTION_RESTART = "com.taki.getgo.v3.RESTART"
        const val EXTRA_URL = "com.taki.getgo.v3.URL"

        private const val CHANNEL_ID = "getgo_downloads"
        private const val MAX_RETRIES = 3
        private val RETRY_DELAYS_MS = longArrayOf(5_000L, 15_000L, 45_000L)

        fun startQueue(context: Context) {
            startServiceCompat(context, Intent(context, GetGoDownloadService::class.java).apply {
                action = ACTION_START_QUEUE
            })
        }

        fun pause(context: Context, url: String) {
            context.startService(Intent(context, GetGoDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_URL, url)
            })
        }

        fun resume(context: Context, url: String) {
            startServiceCompat(context, Intent(context, GetGoDownloadService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_URL, url)
            })
        }

        fun cancel(context: Context, url: String) {
            context.startService(Intent(context, GetGoDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_URL, url)
            })
        }

        fun restart(context: Context, url: String) {
            startServiceCompat(context, Intent(context, GetGoDownloadService::class.java).apply {
                action = ACTION_RESTART
                putExtra(EXTRA_URL, url)
            })
        }

        private fun startServiceCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    /** One running job: its own bridge, its own state. */
    private class Slot(
        val bridge: DownloadEngineBridge,
        val job: Download,
        var paused: Boolean = false,
        var cancelled: Boolean = false,
        var failedMessage: String? = null,
        var fileName: String? = null,
        var lastProgress: Int = 0,
        var lastNotifUpdate: Long = 0L,
        var watcher: Job? = null,
        // Beta3: a restart was requested while this slot was
        // running — onFinished must not mark it cancelled, the
        // restart flow owns the reset (see restartJob).
        var restartRequested: Boolean = false,
        // Last observed values, so a rebuilt notification (e.g.
        // when another slot finishes) shows the real numbers.
        var lastDownloadedBytes: Long = 0L,
        var lastTotalBytes: Long = -1L,
        var lastSpeed: Long = 0L,
        var lastEta: Long = 0L
    )

    @Inject
    lateinit var repository: DownloadRepository

    @Inject
    lateinit var playlistRepository: PlaylistRepository

    @Inject
    lateinit var settings: SettingsStore

    @Inject
    lateinit var phaseStore: DownloadPhaseStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var notificationManager: NotificationManager

    private val slots = mutableMapOf<String, Slot>()
    private val superviseMutex = Mutex()
    private var maxConcurrent = SettingsStore.DEFAULT_MAX_CONCURRENT

    /**
     * Which slot's notification the service is foregrounded with
     * (the first slot's — startSlot foregrounds only the first).
     * A foreground service's notification cannot be removed with
     * NotificationManager.cancel() alone: the system keeps it
     * while the service is foregrounded with it, and the old
     * STOP_FOREGROUND_DETACH in supervise() then preserved it
     * too. That is why cancelled, failed and finished capsules
     * stayed stuck. dismissSlotNotification() uses
     * STOP_FOREGROUND_REMOVE for exactly this slot.
     */
    private var foregroundUrl: String? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }
        // Live limit: changing it in Settings takes effect without
        // restarting the service (lowering it never kills a job
        // already running, it only stops new ones starting).
        scope.launch {
            settings.maxConcurrent.collect { maxConcurrent = it }
        }
        // A crash can leave rows stuck in DOWNLOADING. Those jobs
        // did not finish: re-queue them instead of showing a
        // download that will never move. (Their partial files sit
        // in their own temp dirs; a fresh start resumes them.)
        // Beta3: supervise after the re-queue, so a service the
        // system restarted (START_STICKY, see onStartCommand)
        // resumes the queue instead of sitting idle.
        scope.launch {
            runCatching {
                repository.observeDownloads().first()
                    .filter { it.status == DownloadStatus.DOWNLOADING }
                    .forEach { repository.updateStatus(it.url, DownloadStatus.QUEUED, it.progress) }
            }
            supervise()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        when (intent?.action) {
            ACTION_PAUSE -> scope.launch { url?.let { pauseJob(it) } }
            ACTION_RESUME -> scope.launch { resumeJob(url) }
            ACTION_CANCEL -> scope.launch { url?.let { cancelJob(it) } }
            ACTION_RESTART -> scope.launch { url?.let { restartJob(it) } }
            ACTION_START_QUEUE -> scope.launch { supervise() }
            else -> Unit
        }
        // Beta3 (playlist-exit fix): START_STICKY, not
        // START_NOT_STICKY. A long playlist download runs heavy
        // extractor processes; if the system kills the service
        // under memory pressure, NOT_STICKY meant the downloads
        // died with it and the user found the app closed. With
        // STICKY the system restarts the service, onCreate
        // re-queues the stuck rows and supervise() resumes them.
        // An explicit stopSelf() (queue empty) still stops it
        // for good — STICKY only restarts after a system kill.
        return START_STICKY
    }

    // ---- Supervisor ----

    /**
     * Start queued jobs while a slot is free. Called on every
     * trigger (new download, job finished, retry timer, setting
     * change) and guarded by a mutex, so two triggers can never
     * over-fill the slots.
     */
    private suspend fun supervise() {
        superviseMutex.withLock {
            while (slots.size < maxConcurrent) {
                val next = repository.nextQueued() ?: break
                if (slots.containsKey(next.url)) continue
                startSlot(next, resume = false)
            }
            if (slots.isEmpty()) {
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun startSlot(job: Download, resume: Boolean) {
        val slot = Slot(bridge = DownloadEngineBridge(applicationContext), job = job)
        slots[job.url] = slot
        scope.launch {
            repository.updateStatus(job.url, DownloadStatus.DOWNLOADING, job.progress)
            val notif = buildProgressNotification(job, job.progress, 0L, 0L)
            if (slots.size == 1) {
                startForeground(notifId(job.url), notif)
                foregroundUrl = job.url
            } else {
                notificationManager.notify(notifId(job.url), notif)
            }
            if (resume) {
                slot.bridge.resumeJob(
                    job.url, job.audioOnly, job.quality, job.options,
                    job.downloadedBytes, engineCallback(slot)
                )
            } else {
                slot.bridge.start(
                    job.url, job.audioOnly, job.quality, job.options, engineCallback(slot)
                )
            }
            slot.watcher = scope.launch { watchSlot(slot) }
        }
    }

    /**
     * Safety net: the engine always calls onFinished (finally
     * block), but if its thread ever dies without a callback the
     * slot must not spin forever. The watcher ends the slot with
     * an honest failure when the bridge is gone but the row still
     * says DOWNLOADING.
     */
    private suspend fun watchSlot(slot: Slot) {
        while (true) {
            delay(500)
            val current = repository.getByUrl(slot.job.url) ?: break
            if (current.status != DownloadStatus.DOWNLOADING &&
                current.status != DownloadStatus.QUEUED
            ) {
                break
            }
            if (slot.cancelled) {
                // Ended on purpose (cancel / restart): never
                // fail it, never retry it — just end the slot.
                finishSlot(slot, keepNotification = false)
                break
            }
            if (!slot.bridge.isRunning && !slot.paused) {
                failSlot(slot, slot.failedMessage ?: "Download failed.", current.retryCount)
                break
            }
        }
    }

    /**
     * One failure path, shared by the engine callback and the
     * watcher. A retryable failure waits out its backoff BEFORE
     * re-queueing — re-queueing first would let the supervisor
     * pick the job up immediately and the backoff would mean
     * nothing. During the wait the row honestly says FAILED
     * with "Retrying in Xs".
     */
    private suspend fun failSlot(slot: Slot, message: String, retryCount: Int) {
        // A cancelled (or restarting) job is never a failure and
        // never retries: the user ended it on purpose. Without
        // this, the watcher fired failSlot for a cancelled slot
        // whose engine thread had died, the retry re-queued the
        // job, and supervise() restarted it — the cancelled
        // download came back from the dead with a fresh capsule.
        if (slot.cancelled) {
            finishSlot(slot, keepNotification = false)
            return
        }
        phaseStore.clearPhase(slot.job.url)
        if (!isPermanentFailure(message) && retryCount < MAX_RETRIES) {
            val waitMs = RETRY_DELAYS_MS[retryCount.coerceIn(0, RETRY_DELAYS_MS.lastIndex)]
            repository.markFailed(
                slot.job.url,
                "Retrying in ${waitMs / 1000}s — $message",
                retryCount
            )
            finishSlot(slot, keepNotification = false)
            delay(waitMs)
            repository.enqueue(
                slot.job.copy(
                    status = DownloadStatus.QUEUED,
                    retryCount = retryCount + 1,
                    errorMessage = null
                )
            )
            supervise()
        } else {
            repository.markFailed(slot.job.url, message, retryCount)
            notificationManager.notify(
                notifId(slot.job.url),
                buildFailedNotification(slot.job.url, slot.job.title.ifBlank { slot.job.url }, message)
            )
            // Keep the failed notice: it replaces the progress
            // notification (same id), so the capsule ends with
            // it, and the user can read + tap away the failure
            // in the shade. The old keepNotification = false
            // cancelled it in the same breath it was posted.
            finishSlot(slot, keepNotification = true)
        }
    }

    /** Content failures (login-only, DRM, unsupported site) are
     * permanent: retrying them burns data and time. The engine
     * already says so in its message; trust it. "Log in" needs
     * its own entry: the TikTok restricted-video error says
     * "Log in for access" — with a space, so "login" never
     * matched it and the job retried 3 times, re-posting a 0%
     * capsule on every attempt. */
    private fun isPermanentFailure(message: String): Boolean =
        message.contains("login", ignoreCase = true) ||
            message.contains("log in", ignoreCase = true) ||
            message.contains("sign in", ignoreCase = true) ||
            message.contains("DRM", ignoreCase = true) ||
            message.contains("private", ignoreCase = true) ||
            message.contains("unsupported", ignoreCase = true) ||
            message.contains("copyright", ignoreCase = true) ||
            message.contains("restricted", ignoreCase = true)

    /**
     * Beta3: the engine's early status texts, as the phase. Only
     * these three — anything else onStatus carries (an error, a
     * "Saved:" line) is not a phase and must never be shown as
     * one. The texts are the engine's own localised strings.
     */
    private fun phaseFromStatus(text: String): String? = when {
        text.startsWith(getString(R.string.status_preparing_engine)) -> text
        text.startsWith(getString(R.string.status_updating_ytdlp)) -> text
        text.startsWith(getString(R.string.status_found)) -> text
        else -> null
    }

    /** Beta3: a parsed extractor phase, formatted in the app language. */
    private fun formatPhase(phase: DownloadPhase.Phase): String = when (phase) {
        DownloadPhase.Phase.PlaylistInfo -> getString(R.string.v3_phase_playlist_info)
        DownloadPhase.Phase.VideoInfo -> getString(R.string.v3_phase_video_info)
        is DownloadPhase.Phase.ExtractingItem ->
            getString(R.string.v3_phase_extracting_item, phase.index, phase.total)
        DownloadPhase.Phase.Merging -> getString(R.string.v3_phase_merging)
    }

    /**
     * Remove a finished slot; keep the service alive while work remains.
     *
     * Beta3: this no longer calls stopSelf() itself. The old code
     * stopped the service here and THEN called supervise() — if a
     * job was queued in between, supervise() started a slot in a
     * service that was already stopping, and the new job died
     * with it (one more way a playlist download could make the
     * app exit). Now supervise() is the single place that decides
     * to stop, after starting everything startable, under the
     * mutex: stop only when no slot runs AND nothing is queued.
     * The re-foreground stays: the service was foregrounded with
     * the finished job's notification, and a foreground service
     * with no notification gets killed by the system.
     */
    private fun finishSlot(slot: Slot, keepNotification: Boolean) {
        // Idempotent: cancelJob ends the slot synchronously, and
        // a late engine callback (onFinished after a cancel, a
        // watcher firing twice) must not run the end sequence
        // again — it would re-cancel or re-post a notification
        // for a job that is already gone.
        if (slots.remove(slot.job.url) == null) return
        slot.watcher?.cancel()
        if (!keepNotification) {
            dismissSlotNotification(slot)
        }
        if (slots.isNotEmpty()) {
            val remaining = slots.values.first()
            val notif = buildProgressNotification(
                remaining.job, remaining.lastProgress,
                remaining.lastSpeed, remaining.lastEta
            )
            notificationManager.notify(notifId(remaining.job.url), notif)
            startForeground(notifId(remaining.job.url), notif)
            foregroundUrl = remaining.job.url
        } else {
            foregroundUrl = null
        }
        scope.launch { supervise() }
    }

    /**
     * Remove one slot's notification for real. A plain
     * NotificationManager.cancel() does not remove a foreground
     * service's notification — the system keeps it while the
     * service is foregrounded with it. STOP_FOREGROUND_REMOVE
     * removes the foreground notification itself.
     */
    private fun dismissSlotNotification(slot: Slot) {
        notificationManager.cancel(notifId(slot.job.url))
        if (foregroundUrl == slot.job.url) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundUrl = null
        }
    }

    // ---- Job control (from intents / dashboard) ----

    private fun pauseJob(url: String) {
        slots[url]?.bridge?.pause()
        // The engine's onPaused callback does the rest (Room +
        // paused notification). No live slot = already paused.
    }

    private suspend fun resumeJob(url: String?) {
        val paused = if (url != null) {
            repository.getByUrl(url)?.takeIf { it.status == DownloadStatus.PAUSED }
        } else {
            repository.observeDownloads().first()
                .firstOrNull { it.status == DownloadStatus.PAUSED }
        } ?: return
        if (slots.containsKey(paused.url)) return
        if (slots.size >= maxConcurrent) {
            // All slots busy: queue it — the supervisor starts it
            // when one frees, with its partial intact.
            repository.updateStatus(paused.url, DownloadStatus.QUEUED, paused.progress)
            return
        }
        superviseMutex.withLock { startSlot(paused, resume = true) }
    }

    private suspend fun cancelJob(url: String) {
        val slot = slots[url]
        if (slot != null) {
            slot.cancelled = true
            slot.paused = false
            slot.bridge.cancel()
            phaseStore.clearPhase(url)
            // The capsule must go away NOW — never wait for the
            // engine thread to unwind. A cancelled extractor
            // process can take seconds to die (or never call
            // back), and until now the notification removal
            // depended entirely on its onFinished. Mark the row
            // cancelled too, so a service restart (START_STICKY
            // re-queue of DOWNLOADING rows) cannot bring the job
            // back. finishSlot is idempotent, so a late onFinished
            // for this slot is a harmless no-op.
            repository.updateStatus(url, DownloadStatus.CANCELLED, 0)
            finishSlot(slot, keepNotification = false)
            return
        }
        // No live slot: a paused or queued job. A paused job's
        // partials are deleted by its own engine instance; a
        // queued job is just a row.
        val row = repository.getByUrl(url) ?: return
        when (row.status) {
            DownloadStatus.PAUSED -> {
                DownloadEngineBridge(applicationContext).cancelPaused(url)
                repository.updateStatus(url, DownloadStatus.CANCELLED, 0)
            }
            DownloadStatus.QUEUED -> repository.updateStatus(url, DownloadStatus.CANCELLED, 0)
            // v1.0: a DOWNLOADING row with no live slot is dead —
            // its worker died (or never started) and the row sits
            // at 0% forever, blocking any retry with "already
            // downloading". Free it so the same link can be
            // retried. No live slot owns it, so nothing is
            // interrupted by marking it cancelled.
            DownloadStatus.DOWNLOADING -> repository.updateStatus(url, DownloadStatus.CANCELLED, 0)
            else -> Unit
        }
        // A paused job's notice (or a stale notice for a dead
        // DOWNLOADING row) must go away with the job — the old
        // code marked the row cancelled and left the notice
        // posted.
        notificationManager.cancel(notifId(url))
        phaseStore.clearPhase(url)
    }

    /**
     * Beta3: restart from zero — delete the partial file and
     * start the job again at 0% (NOT a resume: the partial is
     * gone). The UI puts this behind a confirmation dialog, so
     * a tap cannot wipe progress by accident.
     *
     * A live slot is stopped first and the reset waits for the
     * engine thread to unwind (onFinished removes the slot); if
     * it never unwinds, the slot is dropped forcefully after 5s
     * so the restart cannot stall. A paused job's partials are
     * deleted by its own engine instance; a queued job is just
     * a row reset to 0%.
     */
    private suspend fun restartJob(url: String) {
        val slot = slots[url]
        if (slot != null) {
            slot.restartRequested = true
            slot.cancelled = true
            slot.paused = false
            slot.bridge.cancel()
            var waited = 0
            while (slots.containsKey(url) && waited < 50) {
                delay(100)
                waited++
            }
            if (slots.containsKey(url)) {
                finishSlot(slot, keepNotification = false)
            }
            resetForRestart(slot.job)
            supervise()
            return
        }
        val row = repository.getByUrl(url) ?: return
        if (row.status == DownloadStatus.PAUSED) {
            DownloadEngineBridge(applicationContext).cancelPaused(url)
        }
        resetForRestart(row)
        supervise()
    }

    /** Delete the partial file (if any) and re-queue the job at 0%. */
    private suspend fun resetForRestart(job: Download) {
        phaseStore.clearPhase(job.url)
        repository.updateProgress(job.url, 0, 0, -1, 0, 0)
        repository.updateStatus(job.url, DownloadStatus.QUEUED, 0)
    }

    // ---- Engine callbacks (per slot) ----

    private fun engineCallback(slot: Slot): DownloadEngineBridge.Callback =
        object : DownloadEngineBridge.Callback {
            override fun onStatus(text: String) {
                slot.failedMessage = text
                scope.launch {
                    val current = repository.getByUrl(slot.job.url) ?: return@launch
                    if (current.status == DownloadStatus.DOWNLOADING) {
                        // Beta3: the engine's early statuses ARE the
                        // phase (preparing the engine, updating
                        // yt-dlp, found the title) — the 0% stall
                        // finally says what it is doing. Errors are
                        // not phases: only the three early statuses
                        // are shown, and only while nothing has
                        // downloaded yet.
                        phaseFromStatus(text)?.let { phase ->
                            if (slot.lastProgress == 0 && current.downloadedBytes <= 0) {
                                phaseStore.setPhase(slot.job.url, phase)
                            }
                        }
                        updateNotification(slot, current.progress, current.speedBytesPerSecond, current.etaSeconds)
                    }
                }
            }

            override fun onPhase(line: String) {
                // Beta3: a raw extractor line ("[youtube:tab]
                // Downloading item 3 of 55"). Shown only while
                // the job is still at 0% / 0 B — once bytes flow,
                // the percent speaks for itself.
                scope.launch {
                    val current = repository.getByUrl(slot.job.url) ?: return@launch
                    if (current.status != DownloadStatus.DOWNLOADING) return@launch
                    if (slot.lastProgress > 0 || current.downloadedBytes > 0) return@launch
                    val phase = DownloadPhase.parse(line) ?: return@launch
                    phaseStore.setPhase(slot.job.url, formatPhase(phase))
                    updateNotification(slot, current.progress, current.speedBytesPerSecond, current.etaSeconds)
                }
            }

            override fun onProgress(
                percent: Int,
                downloadedBytes: Long,
                totalBytes: Long,
                speedBytesPerSecond: Long,
                etaSeconds: Long
            ) {
                scope.launch {
                    repository.updateProgress(
                        slot.job.url, percent, downloadedBytes, totalBytes, speedBytesPerSecond, etaSeconds
                    )
                    slot.lastProgress = percent
                    slot.lastDownloadedBytes = downloadedBytes
                    slot.lastTotalBytes = totalBytes
                    slot.lastSpeed = speedBytesPerSecond
                    slot.lastEta = etaSeconds
                    // Bytes are flowing: the phase has done its job.
                    if (percent > 0 || downloadedBytes > 0) {
                        phaseStore.clearPhase(slot.job.url)
                    }
                    updateNotification(slot, percent, speedBytesPerSecond, etaSeconds)
                }
            }

            override fun onSaved(fileName: String, quality: String) {
                slot.fileName = fileName
                scope.launch { repository.markCompleted(slot.job.url, fileName, null) }
            }

            override fun onPaused(percent: Int) {
                slot.paused = true
                phaseStore.clearPhase(slot.job.url)
                scope.launch {
                    repository.updateStatus(slot.job.url, DownloadStatus.PAUSED, percent)
                    notificationManager.notify(
                        notifId(slot.job.url),
                        buildPausedNotification(slot.job, percent)
                    )
                    finishSlot(slot, keepNotification = true)
                }
            }

            override fun onFinished() {
                phaseStore.clearPhase(slot.job.url)
                scope.launch {
                    val current = repository.getByUrl(slot.job.url) ?: run {
                        finishSlot(slot, keepNotification = false)
                        return@launch
                    }
                    if (slot.paused) {
                        // Paused, not finished: the paused notice
                        // stays; the slot is done.
                        finishSlot(slot, keepNotification = true)
                        return@launch
                    }
                    if (slot.cancelled) {
                        // Beta3: a restart owns the reset — the
                        // row must not be marked cancelled first.
                        if (!slot.restartRequested) {
                            repository.updateStatus(slot.job.url, DownloadStatus.CANCELLED, 0)
                        }
                        finishSlot(slot, keepNotification = false)
                        return@launch
                    }
                    // Completion is decided from the slot, not
                    // the row: onSaved sets slot.fileName
                    // synchronously on the engine thread, while
                    // its Room write (markCompleted) is async —
                    // reading the row here could still say
                    // DOWNLOADING and a finished download would
                    // be failed + retried, its capsule stuck at
                    // 100% with Pause/Cancel.
                    if (slot.fileName != null || current.status == DownloadStatus.COMPLETED) {
                        // Beta3: the playlist's "12/55
                        // downloaded" counter. markItemDownloaded
                        // had NO callers in beta2 — the counter
                        // could never move — and the job's
                        // playlistId was always null. Both are
                        // fixed now: the use case carries the
                        // id, the service marks the item here.
                        current.playlistId?.let { playlistId ->
                            runCatching {
                                playlistRepository.markItemDownloaded(playlistId, slot.job.url)
                            }
                        }
                        // "✓ Saved: …" — the success state. It
                        // replaces the progress notification
                        // (same id), so the capsule ends with it,
                        // and it removes itself after 5s
                        // (setTimeoutAfter in
                        // buildDoneNotification) — a finished
                        // download must not linger.
                        notificationManager.notify(
                            notifId(slot.job.url),
                            buildDoneNotification(
                                slot.job.url,
                                "✓ " + getString(R.string.status_done) + " " +
                                    (slot.fileName ?: current.title)
                            )
                        )
                        finishSlot(slot, keepNotification = true)
                    } else if (current.status == DownloadStatus.DOWNLOADING) {
                        // Engine ended without saving: a failure.
                        failSlot(
                            slot,
                            slot.failedMessage ?: "Download failed.",
                            current.retryCount
                        )
                    } else {
                        finishSlot(slot, keepNotification = false)
                    }
                }
            }
        }

    // ---- Notifications ----

    /** Stable per-job notification id (same id = same job). */
    private fun notifId(url: String): Int =
        10_000 + (url.hashCode() and 0x7fffffff) % 80_000

    private fun updateNotification(
        slot: Slot,
        percent: Int,
        speed: Long,
        eta: Long
    ) {
        // Never re-post for a slot that already ended: a stale
        // engine callback (a progress event launched before a
        // cancel/failure/completion) must not resurrect a
        // dismissed capsule — or overwrite a done/failed notice
        // with a progress card.
        if (slots[slot.job.url] !== slot || slot.cancelled) return
        val now = System.currentTimeMillis()
        if (percent in 0..99 && now - slot.lastNotifUpdate < 400) return
        slot.lastNotifUpdate = now
        notificationManager.notify(
            notifId(slot.job.url),
            buildProgressNotification(slot.job, percent, speed, eta)
        )
    }

    /**
     * Beta3: the progress notification speaks the same language
     * as the Live Update and the in-app card — the file name as
     * the title, then "% • speed • ETA" (or the live phase while
     * the job is still extracting at 0%), the accent colour, and
     * Pause / Cancel while running. The engine's raw status text
     * is NOT appended any more: the phase store carries the
     * phase, and error text belongs in the failure notice.
     *
     * Beta4 (SDK 36): on Android 16+ the notification is built
     * with the platform Builder + ProgressStyle and NO custom
     * RemoteViews — a custom view disqualifies the notification
     * from Live Updates promotion, so the old custom layout is
     * kept only below API 36.
     */
    private fun buildProgressNotification(
        job: Download,
        percent: Int,
        speed: Long,
        eta: Long
    ): Notification =
        if (Build.VERSION.SDK_INT >= 36) {
            buildProgressNotificationApi36(job, percent, speed, eta)
        } else {
            buildProgressNotificationLegacy(job, percent, speed, eta)
        }

    /** "% • speed • ETA" (or the live phase while the job is
     * still extracting at 0%). Shared by both notification
     * paths, so the shade text is identical on every API. */
    private fun progressDetail(job: Download, percent: Int, speed: Long, eta: Long): String {
        val phase = phaseStore.phases.value[job.url]
        return buildString {
            // Beta3 (beta4): the live phase while the job is still
            // extracting at 0% — the notification says what the job
            // is doing instead of sitting at 0%. The engine's raw
            // status text is NOT appended any more: the phase store
            // carries the phase, and error text belongs in the
            // failure notice.
            if (phase != null && percent == 0) {
                append(phase)
            } else {
                if (percent in 0..100) append("$percent%")
                if (speed > 0) {
                    if (isNotEmpty()) append(" • ")
                    append(FormatUtils.formatSpeed(speed))
                }
                if (eta > 0) {
                    if (isNotEmpty()) append(" • ")
                    append(FormatUtils.formatEta(eta))
                }
            }
        }.toString()
    }

    /**
     * API 36+ progress notification, built to the Live Updates
     * eligibility rules: platform Builder, ProgressStyle, no
     * custom RemoteViews, no group summary, not colorized,
     * ongoing, content title, promotion request + short
     * critical text. The channel is IMPORTANCE_LOW (never
     * IMPORTANCE_MIN). Posting is never gated on
     * canPostPromotedNotifications() — it returns false on
     * ColorOS even when the chip renders.
     *
     * The typed setShortCriticalText exists in API 36.0; the
     * promotion request itself is written by LiveUpdateCompat
     * (extras key — the typed setter needs SDK 36.1).
     */
    @androidx.annotation.RequiresApi(36)
    private fun buildProgressNotificationApi36(
        job: Download,
        percent: Int,
        speed: Long,
        eta: Long
    ): Notification {
        val title = job.title.ifBlank { job.url }
        val detail = progressDetail(job, percent, speed, eta)
        val clamped = percent.coerceIn(0, 100)
        val notif = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(accentColor())
            .setContentTitle(title)
            .setContentText(detail.ifBlank { title })
            .setSubText(title)
            .setProgress(100, clamped, percent < 0)
            .setStyle(Notification.ProgressStyle().setProgress(clamped))
            // One value everywhere: the capsule text and the bar
            // are built from the same clamped percent, so they
            // can never disagree (the raw percent could exceed
            // 100 while the bar is clamped to it).
            .setShortCriticalText("$clamped%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDashboardIntent(job.url, DashboardActivity.KIND_PROGRESS))
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.pause), pauseIntent(job.url))
            .addAction(android.R.drawable.ic_delete, getString(R.string.cancel), cancelIntent(job.url))
            .build()
        // Beta3 Live Update (Android 16 / Fluid Cloud): the
        // capsule shows the percent; the same notification
        // expands to the full card.
        LiveUpdateCompat.promote(notif, "$clamped%")
        return notif
    }

    /** Pre-36: the custom GetGo layout — unchanged. */
    private fun buildProgressNotificationLegacy(
        job: Download,
        percent: Int,
        speed: Long,
        eta: Long
    ): Notification {
        val title = job.title.ifBlank { job.url }
        val detail = progressDetail(job, percent, speed, eta)
        val views = downloadRemoteViews(title, percent, detail.ifBlank { title })
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(accentColor())
            .setContentTitle(title)
            .setContentText(if (detail.isNotBlank()) detail else title)
            .setSubText(title)
            .setProgress(100, percent.coerceIn(0, 100), percent < 0)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDashboardIntent(job.url, DashboardActivity.KIND_PROGRESS))
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.pause), pauseIntent(job.url))
            .addAction(android.R.drawable.ic_delete, getString(R.string.cancel), cancelIntent(job.url))
            .build()
        // Beta3 Live Update (Android 16 / Fluid Cloud): the
        // capsule shows the percent; the same notification
        // expands to the full card. No-op below API 36.
        LiveUpdateCompat.promote(notif, "$percent%")
        return notif
    }

    /** The saved accent as an ARGB int, for notification colour. */
    private fun accentColor(): Int =
        Accent.fromKey(settings.accent.value.key).palette().main.toArgb()

    private fun buildPausedNotification(job: Download, percent: Int): Notification {
        val title = job.title.ifBlank { job.url }
        val views = downloadRemoteViews(title, percent, getString(R.string.status_paused))
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(accentColor())
            .setContentTitle(getString(R.string.status_paused))
            .setContentText("$title — $percent%")
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setOngoing(true)
            .setContentIntent(openDashboardIntent(job.url, DashboardActivity.KIND_PAUSED))
            .addAction(android.R.drawable.ic_media_play, getString(R.string.resume), resumeIntent(job.url))
            .addAction(android.R.drawable.ic_delete, getString(R.string.cancel), cancelIntent(job.url))
            .build()
    }

    private fun buildDoneNotification(url: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(accentColor())
            .setContentTitle("GetGo")
            .setContentText(text)
            .setContentIntent(openDashboardIntent(url, DashboardActivity.KIND_DONE))
            .setAutoCancel(true)
            // The success state shows briefly, then removes
            // itself — a finished download must not linger in
            // the shade. System-managed, so it still fires
            // even after the service stops itself.
            .setTimeoutAfter(5_000)
            .build()

    private fun buildFailedNotification(url: String, title: String, message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(accentColor())
            .setContentTitle(getString(R.string.status_failed))
            .setContentText("$title — $message")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title — $message"))
            .setContentIntent(openDashboardIntent(url, DashboardActivity.KIND_FAILED))
            .setAutoCancel(true)
            .build()

    /**
     * Beta6: the progress notification is a GetGo custom layout —
     * blue rounded progress bar + percent, speed and ETA — not the
     * plain system bar. DecoratedCustomViewStyle is the only
     * custom layout Android 12+ allows: the system keeps its
     * header and actions, the content area is ours.
     */
    private fun downloadRemoteViews(title: String, percent: Int, detail: String): RemoteViews =
        RemoteViews(packageName, R.layout.notification_download).apply {
            setTextViewText(R.id.notif_title, title)
            setProgressBar(R.id.notif_progress, 100, percent.coerceIn(0, 100), false)
            setTextViewText(R.id.notif_percent, "$percent%")
            setTextViewText(R.id.notif_detail, detail)
        }

    /**
     * Beta6: tapping a notification deep-links into the right
     * screen (progress/paused -> Home with its progress card;
     * done/failed -> the All library list), with the
     * liquid-glass entry animation. The request code is unique
     * per job — without it the system would reuse one
     * PendingIntent and every tap would open the same (first)
     * download's screen.
     */
    private fun openDashboardIntent(url: String? = null, kind: String = DashboardActivity.KIND_PROGRESS): PendingIntent {
        val intent = Intent(this, DashboardActivity::class.java).apply {
            putExtra(DashboardActivity.EXTRA_FROM_NOTIFICATION, true)
            putExtra(DashboardActivity.EXTRA_NOTIFICATION_KIND, kind)
            url?.let { putExtra(DashboardActivity.EXTRA_DOWNLOAD_URL, it) }
        }
        val requestCode = if (url != null) notifId(url) + 100 else 0
        return PendingIntent.getActivity(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun pauseIntent(url: String): PendingIntent = serviceIntent(ACTION_PAUSE, url, 1)
    private fun resumeIntent(url: String): PendingIntent = serviceIntent(ACTION_RESUME, url, 2)
    private fun cancelIntent(url: String): PendingIntent = serviceIntent(ACTION_CANCEL, url, 3)

    private fun serviceIntent(action: String, url: String, actionCode: Int): PendingIntent {
        val intent = Intent(this, GetGoDownloadService::class.java)
        intent.action = action
        intent.putExtra(EXTRA_URL, url)
        // Unique request code per (job, action): without it, the
        // system would reuse one PendingIntent for every job and
        // pausing job A would pause job B.
        val requestCode = notifId(url) + actionCode
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(false)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
