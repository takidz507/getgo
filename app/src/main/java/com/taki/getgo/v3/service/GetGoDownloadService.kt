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
import com.taki.getgo.R
import com.taki.getgo.v3.data.engine.DownloadEngineBridge
import com.taki.getgo.v3.domain.model.Download
import com.taki.getgo.v3.domain.model.DownloadStatus
import com.taki.getgo.v3.domain.repository.DownloadRepository
import com.taki.getgo.v3.ui.dashboard.DashboardActivity
import com.taki.getgo.v3.ui.settings.SettingsStore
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
        var watcher: Job? = null
    )

    @Inject
    lateinit var repository: DownloadRepository

    @Inject
    lateinit var settings: SettingsStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var notificationManager: NotificationManager

    private val slots = mutableMapOf<String, Slot>()
    private val superviseMutex = Mutex()
    private var maxConcurrent = SettingsStore.DEFAULT_MAX_CONCURRENT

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
        scope.launch {
            runCatching {
                repository.observeDownloads().first()
                    .filter { it.status == DownloadStatus.DOWNLOADING }
                    .forEach { repository.updateStatus(it.url, DownloadStatus.QUEUED, it.progress) }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        when (intent?.action) {
            ACTION_PAUSE -> scope.launch { url?.let { pauseJob(it) } }
            ACTION_RESUME -> scope.launch { resumeJob(url) }
            ACTION_CANCEL -> scope.launch { url?.let { cancelJob(it) } }
            ACTION_START_QUEUE -> scope.launch { supervise() }
            else -> Unit
        }
        return START_NOT_STICKY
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
            val notif = buildProgressNotification(job, job.progress, "", 0L, 0L)
            if (slots.size == 1) {
                startForeground(notifId(job.url), notif)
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
            finishSlot(slot, keepNotification = false)
        }
    }

    /** Content failures (login-only, DRM, unsupported site) are
     * permanent: retrying them burns data and time. The engine
     * already says so in its message; trust it. */
    private fun isPermanentFailure(message: String): Boolean =
        message.contains("login", ignoreCase = true) ||
            message.contains("DRM", ignoreCase = true) ||
            message.contains("private", ignoreCase = true) ||
            message.contains("unsupported", ignoreCase = true)

    /** Remove a finished slot; keep the service alive while work remains. */
    private fun finishSlot(slot: Slot, keepNotification: Boolean) {
        slots.remove(slot.job.url)
        slot.watcher?.cancel()
        if (!keepNotification) {
            notificationManager.cancel(notifId(slot.job.url))
        }
        scope.launch {
            if (slots.isEmpty()) {
                // Nothing left running: detach from foreground but
                // do NOT wipe other notifications (done / paused /
                // failed notices stay until the user dismisses them).
                stopForegroundCompat()
                stopSelf()
            } else {
                // Keep the service foregrounded with a remaining
                // job's notification (the finished one's is gone).
                val remaining = slots.values.first()
                val notif = buildProgressNotification(
                    remaining.job, remaining.lastProgress, "", 0L, 0L
                )
                notificationManager.notify(notifId(remaining.job.url), notif)
                startForeground(notifId(remaining.job.url), notif)
            }
            supervise()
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
    }

    // ---- Engine callbacks (per slot) ----

    private fun engineCallback(slot: Slot): DownloadEngineBridge.Callback =
        object : DownloadEngineBridge.Callback {
            override fun onStatus(text: String) {
                slot.failedMessage = text
                scope.launch {
                    val current = repository.getByUrl(slot.job.url) ?: return@launch
                    if (current.status == DownloadStatus.DOWNLOADING) {
                        updateNotification(slot, current.progress, text, current.speedBytesPerSecond, current.etaSeconds)
                    }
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
                    updateNotification(slot, percent, "", speedBytesPerSecond, etaSeconds)
                }
            }

            override fun onSaved(fileName: String, quality: String) {
                slot.fileName = fileName
                scope.launch { repository.markCompleted(slot.job.url, fileName, null) }
            }

            override fun onPaused(percent: Int) {
                slot.paused = true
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
                        repository.updateStatus(slot.job.url, DownloadStatus.CANCELLED, 0)
                        finishSlot(slot, keepNotification = false)
                        return@launch
                    }
                    when (current.status) {
                        DownloadStatus.COMPLETED -> {
                            notificationManager.notify(
                                notifId(slot.job.url),
                                buildDoneNotification(
                                    slot.job.url,
                                    getString(R.string.status_done) + " " +
                                        (slot.fileName ?: current.title)
                                )
                            )
                            finishSlot(slot, keepNotification = true)
                        }
                        DownloadStatus.DOWNLOADING -> {
                            // Engine ended without saving: a failure.
                            failSlot(
                                slot,
                                slot.failedMessage ?: "Download failed.",
                                current.retryCount
                            )
                        }
                        else -> finishSlot(slot, keepNotification = false)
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
        statusText: String,
        speed: Long,
        eta: Long
    ) {
        val now = System.currentTimeMillis()
        if (percent in 0..99 && now - slot.lastNotifUpdate < 400) return
        slot.lastNotifUpdate = now
        notificationManager.notify(
            notifId(slot.job.url),
            buildProgressNotification(slot.job, percent, statusText, speed, eta)
        )
    }

    private fun buildProgressNotification(
        job: Download,
        percent: Int,
        statusText: String,
        speed: Long,
        eta: Long
    ): Notification {
        val title = job.title.ifBlank { job.url }
        val detail = buildString {
            if (speed > 0) append(FormatUtils.formatSpeed(speed))
            if (eta > 0) {
                if (isNotEmpty()) append(" • ")
                append(FormatUtils.formatEta(eta))
            }
            if (statusText.isNotBlank()) {
                if (isNotEmpty()) append(" — ")
                append(statusText)
            }
        }
        val views = downloadRemoteViews(title, percent, detail.ifBlank { title })
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.notif_downloading))
            .setContentText(if (detail.isNotBlank()) "$percent% • $detail" else title)
            .setSubText(title)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDashboardIntent(job.url, DashboardActivity.KIND_PROGRESS))
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.pause), pauseIntent(job.url))
            .addAction(android.R.drawable.ic_delete, getString(R.string.cancel), cancelIntent(job.url))
            .build()
    }

    private fun buildPausedNotification(job: Download, percent: Int): Notification {
        val title = job.title.ifBlank { job.url }
        val views = downloadRemoteViews(title, percent, getString(R.string.status_paused))
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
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
            .setContentTitle("GetGo")
            .setContentText(text)
            .setContentIntent(openDashboardIntent(url, DashboardActivity.KIND_DONE))
            .setAutoCancel(true)
            .build()

    private fun buildFailedNotification(url: String, title: String, message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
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
