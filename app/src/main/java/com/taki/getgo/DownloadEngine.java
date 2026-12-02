package com.taki.getgo;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.taki.getgo.v3.data.engine.YtDlpEngine;
import com.taki.getgo.v3.domain.model.DownloadOptions;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;
import com.yausername.youtubedl_android.YoutubeDLRequest;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

import kotlin.Unit;
import kotlin.jvm.functions.Function3;

/**
 * v2.3 download engine, extracted verbatim from MainActivity's
 * download code (same routing, same format selectors, same
 * MediaStore destination, same index format). It owns no UI:
 * it talks only through Listener, so both MainActivity (UI
 * progress) and DownloadService (notification progress) can
 * run the SAME engine, instead of two copies drifting apart.
 *
 * Context is always the application context, so a download
 * survives its starting Activity being destroyed.
 */
public final class DownloadEngine {
    public interface Listener {
        void onStatus(String text);
        void onProgress(int percent, String text);
        void onSaved(String fileName, String quality);
        void onFinished();
        // v2.4: default so existing listeners keep compiling.
        // Fired INSTEAD of a failure when a download is paused:
        // the partial file is kept and the job is saved in Prefs.
        default void onPaused(int percent) {
        }
        // Beta3: fired for extractor lines that carry no progress
        // value (the extraction phase: "[youtube:tab] Downloading
        // item 3 of 55", "[youtube] Extracting URL: ..."). The
        // library delivers every line (progress -1 when the line
        // carries none); forwarding them lets the UI say what is
        // actually happening during the 0% extraction stall
        // instead of looking stuck. Default so existing listeners
        // keep compiling.
        default void onPhase(String line) {
        }
    }

    // Phase 3: per-job isolation. Two jobs running at once must
    // never share an extractor process id or a temp dir — the
    // "newest file" scan, the stale-file clear, pause and cancel
    // all key off them. The key is a stable hash of the URL, so
    // the SAME job always lands in the SAME dir (resume finds its
    // partial) while different jobs never collide.
    private String processId = "getgo-download";
    private String tempDirName = "getgo-yt";

    private static String jobKey(String link) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    link.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(Math.abs(link.hashCode()));
        }
    }

    /** Point this engine instance at one job's process + temp dir. */
    private void setJobIsolation(String link) {
        String key = jobKey(link);
        processId = "getgo-download-" + key;
        tempDirName = "getgo-yt-" + key;
    }

    private File jobTempDir() {
        return new File(ctx.getExternalFilesDir(null), tempDirName);
    }
    private static boolean ytdlpUpdateAttempted = false;

    private final Context ctx;
    private final Listener listener;
    private volatile boolean cancelled;
    private volatile boolean paused;
    private volatile int lastPercent;
    private volatile HttpURLConnection activeConn;
    private Thread thread;
    private String curLink = "";
    private boolean curAudio;
    private String curQuality = "Best";
    // Phase 2: the format options of the running job, so pause
    // saves them and resume restores them exactly.
    private DownloadOptions curOptions = DownloadOptions.defaults();

    public DownloadEngine(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public void start(final String rawLink, final boolean audioOnly,
                      final String quality) {
        start(rawLink, audioOnly, quality, DownloadOptions.defaults());
    }

    /** Phase 2: start with the user's format options. */
    public void start(final String rawLink, final boolean audioOnly,
                      final String quality, final DownloadOptions options) {
        cancelled = false;
        paused = false;
        lastPercent = 0;
        curLink = rawLink;
        curAudio = audioOnly;
        curQuality = quality != null ? quality : "Best";
        curOptions = options != null ? options : DownloadOptions.defaults();
        setJobIsolation(rawLink);
        final boolean direct = isDirectFileLink(rawLink);
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                if (direct) {
                    downloadDirect(rawLink, audioOnly, quality, false, 0, null);
                } else {
                    downloadViaExtractor(rawLink, audioOnly, quality, false, curOptions);
                }
            }
        });
        thread.start();
    }

    /** Resume the job saved in Prefs by pause(). Returns false if none. */
    public boolean resumePaused() {
        if (!Prefs.hasPausedJob(ctx)) {
            return false;
        }
        final String link = Prefs.getPausedLink(ctx);
        final boolean audioOnly = Prefs.isPausedAudio(ctx);
        final String quality = Prefs.getPausedQuality(ctx);
        final boolean direct = Prefs.isPausedDirect(ctx);
        final String tempName = Prefs.getPausedTempName(ctx);
        final long downloaded = Prefs.getPausedDownloaded(ctx);
        // Phase 2: the paused job's own options — a paused FLAC
        // download must resume as FLAC, not silently become MP3.
        final DownloadOptions options = new DownloadOptions(
                emptyToNull(Prefs.getPausedVideoFormatId(ctx)),
                Prefs.getPausedAudioFormat(ctx),
                Prefs.getPausedAudioBitrate(ctx),
                Prefs.getPausedSubLangs(ctx),
                Prefs.getPausedSubFormat(ctx),
                Prefs.isPausedEmbedSubs(ctx),
                Prefs.isPausedEmbedMeta(ctx),
                Prefs.isPausedEmbedThumb(ctx));
        cancelled = false;
        paused = false;
        lastPercent = Prefs.getPausedPercent(ctx);
        curLink = link;
        curAudio = audioOnly;
        curQuality = quality;
        curOptions = options;
        setJobIsolation(link);
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                if (direct) {
                    downloadDirect(link, audioOnly, quality, true,
                            downloaded, tempName);
                } else {
                    downloadViaExtractor(link, audioOnly, quality, true, options);
                }
            }
        });
        thread.start();
        return true;
    }

    /**
     * Phase 3: resume a job from the v3 Room row, WITHOUT Prefs.
     * The v3 service is the source of truth for pause state, and
     * Prefs holds only ONE paused job — with 3-5 concurrent
     * downloads that single slot is the wrong place. The partial
     * file lives in this job's own temp dir (per-job isolation),
     * so resume finds it: yt-dlp --continue for site links, an
     * HTTP Range request from the temp file's real length for
     * direct links. A direct link with no partial restarts
     * honestly instead of failing on a missing temp name.
     */
    public void resumeJob(final String link, final boolean audioOnly,
                          final String quality, final DownloadOptions options,
                          final long downloadedBytes) {
        cancelled = false;
        paused = false;
        lastPercent = 0;
        curLink = link;
        curAudio = audioOnly;
        curQuality = quality != null ? quality : "Best";
        curOptions = options != null ? options : DownloadOptions.defaults();
        setJobIsolation(link);
        final boolean direct = isDirectFileLink(link);
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                if (direct) {
                    String tempName = findDirectTempName();
                    if (tempName != null) {
                        File tempFile = new File(jobTempDir(), tempName);
                        long done = tempFile.exists() ? tempFile.length() : downloadedBytes;
                        downloadDirect(link, audioOnly, quality, true, done, tempName);
                    } else {
                        downloadDirect(link, audioOnly, quality, false, 0, null);
                    }
                } else {
                    downloadViaExtractor(link, audioOnly, quality, true, curOptions);
                }
            }
        });
        thread.start();
    }

    /** The single "direct_<name>" partial in this job's temp dir, if any. */
    private String findDirectTempName() {
        File dir = jobTempDir();
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File file : files) {
            if (file.isFile() && file.getName().startsWith("direct_")) {
                return file.getName();
            }
        }
        return null;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    public boolean isRunning() {
        return thread != null && thread.isAlive();
    }

    /**
     * v2.4 pause: stop the running process but KEEP the partial
     * file and save the job in Prefs, so resumePaused() can
     * continue it with yt-dlp --continue (site) or an HTTP
     * Range request (direct). Unlike cancel(), nothing is
     * deleted here; the download thread itself records the
     * paused job when it unwinds (see pauseReached()).
     */
    public void pause() {
        if (!isRunning()) {
            return;
        }
        paused = true;
        if (thread != null) {
            thread.interrupt();
        }
        if (activeConn != null) {
            try {
                activeConn.disconnect();
            } catch (Exception ignored) {
            }
        }
        try {
            YoutubeDL.getInstance().destroyProcessById(processId);
        } catch (Exception ignored) {
        }
    }

    public void cancel() {
        cancelled = true;
        paused = false;
        if (isRunning()) {
            if (thread != null) {
                thread.interrupt();
            }
            if (activeConn != null) {
                try {
                    activeConn.disconnect();
                } catch (Exception ignored) {
                }
            }
            try {
                YoutubeDL.getInstance().destroyProcessById(processId);
            } catch (Exception ignored) {
            }
        } else {
            // Cancelling a PAUSED job (no live thread): delete its
            // partial files so they can never leak into a later
            // download, then drop the saved job.
            cleanupPausedFiles();
            Prefs.clearPausedJob(ctx);
        }
    }

    /**
     * Phase 3: cancel a PAUSED job whose engine is gone (no live
     * thread). Only THIS job's partials are deleted — the per-job
     * temp dir makes that possible; the old shared dir meant
     * cancelling one paused job wiped every job's partials.
     */
    public void cancelPausedJob(String link) {
        setJobIsolation(link);
        cleanupPausedFiles();
        Prefs.clearPausedJob(ctx);
    }

    private void cleanupPausedFiles() {
        try {
            File tempDir = jobTempDir();
            File[] files = tempDir.listFiles();
            if (files != null) {
                for (int i = 0; i < files.length; i++) {
                    files[i].delete();
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Shared pause exit: save the job, report it, finish the thread. */
    private void pauseReached(boolean direct, String tempName, long downloaded) {
        Prefs.setPausedJob(ctx, curLink, curAudio, curQuality, direct,
                lastPercent, tempName, downloaded, curOptions);
        listener.onStatus(ctx.getString(R.string.status_paused));
        listener.onPaused(lastPercent);
        listener.onFinished();
    }

    private boolean isDirectFileLink(String rawLink) {
        String path = rawLink;
        int q = path.indexOf('?');
        if (q >= 0) {
            path = path.substring(0, q);
        }
        int h = path.indexOf('#');
        if (h >= 0) {
            path = path.substring(0, h);
        }
        String lower = path.toLowerCase();
        String[] exts = {".mp4", ".mp3", ".m4a", ".mkv", ".webm",
                ".mov", ".avi", ".flac", ".opus", ".wav",
                ".pdf", ".zip", ".txt", ".epub"};
        for (int i = 0; i < exts.length; i++) {
            if (lower.endsWith(exts[i])) {
                return true;
            }
        }
        return false;
    }

    private String formatSelector(String quality) {
        if (quality == null) {
            return "bestvideo+bestaudio/best";
        }
        if (quality.startsWith("1080")) {
            return "bestvideo[height<=1080]+bestaudio/best[height<=1080]";
        }
        if (quality.startsWith("720")) {
            return "bestvideo[height<=720]+bestaudio/best[height<=720]";
        }
        if (quality.startsWith("480")) {
            return "bestvideo[height<=480]+bestaudio/best[height<=480]";
        }
        if (quality.startsWith("360")) {
            return "bestvideo[height<=360]+bestaudio/best[height<=360]";
        }
        return "bestvideo+bestaudio/best";
    }

    private void downloadViaExtractor(final String rawLink,
            final boolean audioOnly, final String quality,
            final boolean resume, final DownloadOptions options) {
        try {
            // Phase 2: the engine init is shared with the v3
            // metadata fetcher (YtDlpEngine) — extracted once per
            // process, whichever runs first.
            if (!YtDlpEngine.INSTANCE.isReady()) {
                listener.onStatus(ctx.getString(R.string.status_preparing_engine));
                String initError = YtDlpEngine.ensureReadyError(ctx);
                if (initError != null) {
                    listener.onStatus(ctx.getString(R.string.status_engine_failed)
                            + " " + initError);
                    listener.onFinished();
                    return;
                }
            }

            // v2.1: update yt-dlp once per process, before the
            // first site download. NIGHTLY, not STABLE, because
            // YouTube/SABR fixes land there weeks earlier. A
            // failed update is NOT fatal: the bundled binary
            // stays in place and the download is still attempted,
            // so the user sees the real download result, not an
            // update error. This runs on the download thread,
            // never on the UI thread.
            if (!ytdlpUpdateAttempted) {
                ytdlpUpdateAttempted = true;
                try {
                    listener.onStatus(ctx.getString(R.string.status_updating_ytdlp));
                    YoutubeDL.getInstance().updateYoutubeDL(ctx,
                            YoutubeDL.UpdateChannel.NIGHTLY.INSTANCE);
                    String v = null;
                    try {
                        v = YoutubeDL.getInstance().version(ctx);
                    } catch (Exception ignored) {
                        // Version display is a nicety, not a gate.
                    }
                    listener.onStatus(ctx.getString(R.string.status_ytdlp_updated)
                            + " " + (v != null ? v.trim() : ""));
                } catch (Exception e) {
                    listener.onStatus(ctx.getString(R.string.status_ytdlp_update_failed)
                            + " " + (e.getMessage() != null ? e.getMessage() : ""));
                }
            }

            // Title preview, best-effort via reflection (see class
            // header: only getTitle() is used, nothing else from
            // VideoInfo is compile-time pinned). A preview failure
            // does NOT abort: the execute step is the real test,
            // and its failure is what the user is shown.
            try {
                Object info = YoutubeDL.getInstance().getInfo(rawLink);
                if (info != null) {
                    Method getTitle = info.getClass().getMethod("getTitle");
                    Object title = getTitle.invoke(info);
                    if (title != null && !title.toString().trim().isEmpty()) {
                        listener.onStatus(ctx.getString(R.string.status_found)
                                + " " + title.toString().trim());
                    }
                }
            } catch (Exception ignored) {
                // Preview is a nicety, not a gate.
            }
            if (paused) {
                pauseReached(false, null, 0);
                return;
            }
            if (cancelled) {
                listener.onStatus(ctx.getString(R.string.status_cancelled));
                listener.onFinished();
                return;
            }

            File tempDir = jobTempDir();
            if (!tempDir.exists() && !tempDir.mkdirs() && !tempDir.exists()) {
                listener.onStatus(ctx.getString(R.string.status_failed) + " temp dir");
                listener.onFinished();
                return;
            }
            // Clear stale temp files from a previous run, so the
            // "newest file" scan below cannot pick up an old one.
            // NEVER on resume: those "stale" files ARE the paused
            // download (.part + .ytdl) that --continue needs.
            if (!resume) {
                File[] stale = tempDir.listFiles();
                if (stale != null) {
                    for (int i = 0; i < stale.length; i++) {
                        stale[i].delete();
                    }
                }
            }

            YoutubeDLRequest request = new YoutubeDLRequest(rawLink);
            request.addOption("--no-playlist");
            request.addOption("--no-mtime");
            request.addOption("--restrict-filenames");
            if (resume) {
                // yt-dlp's own resume: partially downloaded
                // files/fragments are continued, not restarted.
                // This is the default, stated explicitly so a
                // future option change cannot silently drop it.
                request.addOption("--continue");
            }
            request.addOption("-o", tempDir.getAbsolutePath() + "/%(title)s.%(ext)s");
            if (audioOnly) {
                request.addOption("-f", "bestaudio");
                request.addOption("--extract-audio");
                // Phase 2: the user picks the container + bitrate.
                request.addOption("--audio-format", options.getAudioFormat());
                request.addOption("--audio-quality", options.getAudioBitrate());
            } else {
                String formatId = options.getVideoFormatId();
                if (formatId != null && !formatId.isEmpty()) {
                    // The exact stream picked in the format sheet,
                    // merged with the best audio for that height.
                    request.addOption("-f", formatId + "+bestaudio/best");
                } else {
                    request.addOption("-f", formatSelector(quality));
                }
                request.addOption("--merge-output-format", "mp4");
            }
            // Phase 2: subtitles, metadata, cover art.
            // --write-subs downloads what the site actually offers
            // for the requested languages; unavailable languages
            // are skipped by yt-dlp, never faked.
            if (options.getWantsSubtitles()) {
                request.addOption("--write-subs");
                request.addOption("--write-auto-subs");
                request.addOption("--sub-langs", options.getSubtitleLangs());
                request.addOption("--sub-format", options.getSubtitleFormat());
                if (options.getEmbedSubtitles()) {
                    request.addOption("--embed-subs");
                }
            }
            if (options.getEmbedMetadata()) {
                request.addOption("--embed-metadata");
            }
            if (options.getEmbedThumbnail()) {
                request.addOption("--embed-thumbnail");
            }

            final Function3<Float, Long, String, Unit> callback =
                    new Function3<Float, Long, String, Unit>() {
                        @Override
                        public Unit invoke(Float progress, Long eta, String line) {
                            if (progress != null && progress.floatValue() >= 0) {
                                int pct = (int) progress.floatValue();
                                if (pct > 100) {
                                    pct = 100;
                                }
                                lastPercent = pct;
                                String text = line != null && !line.isEmpty()
                                        ? line : pct + "%";
                                listener.onProgress(pct, text);
                            } else if (line != null && !line.isEmpty()) {
                                // Beta3: a line with no progress value
                                // is the extractor talking, not the
                                // download — forward it as the phase
                                // (see Listener.onPhase).
                                listener.onPhase(line);
                            }
                            return Unit.INSTANCE;
                        }
                    };
            YoutubeDL.getInstance().execute(request, processId, callback);

            if (paused) {
                pauseReached(false, null, 0);
                return;
            }
            if (cancelled) {
                listener.onStatus(ctx.getString(R.string.status_cancelled));
                listener.onFinished();
                return;
            }
            File[] produced = tempDir.listFiles();
            File best = null;
            if (produced != null) {
                for (int i = 0; i < produced.length; i++) {
                    if (produced[i].isFile() && produced[i].length() > 0
                            && (best == null
                            || produced[i].lastModified() > best.lastModified())) {
                        best = produced[i];
                    }
                }
            }
            if (best == null) {
                listener.onStatus(ctx.getString(R.string.status_no_file));
                listener.onFinished();
                return;
            }
            if (moveTempFileToLibrary(best, quality)) {
                // Phase 2: subtitle sidecars share the video's base
                // name (<title>.<lang>.srt) — save them next to it,
                // or they would be wiped with the temp dir on the
                // next run. Best-effort: a failed subtitle save
                // never fails the download itself.
                saveSubtitleSidecars(best);
                // A completed download is not a paused job any more.
                // Only cleared on a real save: if the move failed,
                // the partial stays resumable.
                Prefs.clearPausedJob(ctx);
            }
        } catch (YoutubeDLException e) {
            if (paused) {
                // Killed by pause(), not by the site: the partial
                // files are still in tempDir, so keep the job.
                pauseReached(false, null, 0);
            } else {
                // yt-dlp's own failure: unsupported site, login-only
                // content, DRM, or a site that changed. Say so plainly
                // instead of blaming the network or the user.
                String msg = ctx.getString(R.string.status_site_failed)
                        + " " + (e.getMessage() != null ? e.getMessage() : "");
                if (resume) {
                    msg += " " + ctx.getString(R.string.status_resume_kept);
                }
                listener.onStatus(msg);
            }
        } catch (Exception e) {
            if (paused) {
                pauseReached(false, null, 0);
            } else {
                String msg = ctx.getString(R.string.status_failed)
                        + " " + (e.getMessage() != null ? e.getMessage() : "");
                if (resume) {
                    msg += " " + ctx.getString(R.string.status_resume_kept);
                }
                listener.onStatus(msg);
            }
        } finally {
            listener.onFinished();
        }
    }

    /** Returns true only when the file was actually saved. */
    private boolean moveTempFileToLibrary(File tempFile, String quality) {
        OutputStream out = null;
        Uri savedUri = null;
        try {
            String fileName = tempFile.getName();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE,
                        "application/octet-stream");
                values.put(MediaStore.Downloads.RELATIVE_PATH, "Download/GetGo");
                savedUri = ctx.getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (savedUri == null) {
                    throw new Exception("MediaStore insert returned null");
                }
                out = ctx.getContentResolver().openOutputStream(savedUri);
            } else {
                File dir = new File(
                        ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "GetGo");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File file = new File(dir, fileName);
                savedUri = Uri.fromFile(file);
                out = new FileOutputStream(file);
            }
            if (out == null) {
                throw new Exception("Could not open output stream");
            }
            FileInputStream in = new FileInputStream(tempFile);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            in.close();
            out.close();
            out = null;
            long size = tempFile.length();
            tempFile.delete();
            DownloadIndex.append(ctx, new DownloadIndex.Entry(
                    fileName, size, savedUri.toString(), System.currentTimeMillis()));
            listener.onProgress(100, DownloadIndex.formatSize(size));
            listener.onStatus(ctx.getString(R.string.status_done) + " " + fileName
                    + " (" + quality + ")");
            listener.onSaved(fileName, quality);
            return true;
        } catch (Exception e) {
            listener.onStatus(ctx.getString(R.string.status_failed)
                    + " " + (e.getMessage() != null ? e.getMessage() : ""));
            return false;
        } finally {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Phase 2: subtitle sidecars (<title>.<lang>.srt) live in the
     * same temp dir as the video. Move each one into Download/GetGo
     * next to it. Best-effort per file: a failed subtitle save is
     * reported but never fails the download.
     */
    private void saveSubtitleSidecars(File best) {
        File dir = best.getParentFile();
        if (dir == null) return;
        String name = best.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File sidecar : files) {
            String sideName = sidecar.getName();
            if (sidecar.equals(best) || !sidecar.isFile()) continue;
            if (!sideName.startsWith(base + ".")) continue;
            String lower = sideName.toLowerCase(java.util.Locale.ROOT);
            if (!lower.endsWith(".srt") && !lower.endsWith(".vtt")
                    && !lower.endsWith(".ass")) {
                continue;
            }
            try {
                saveSidecarToLibrary(sidecar);
            } catch (Exception e) {
                listener.onStatus("Subtitle not saved: " + sideName);
            }
        }
    }

    /** Copy one sidecar file into Download/GetGo via MediaStore. */
    private void saveSidecarToLibrary(File sidecar) throws Exception {
        OutputStream out = null;
        Uri savedUri = null;
        try {
            String fileName = sidecar.getName();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                values.put(MediaStore.Downloads.RELATIVE_PATH, "Download/GetGo");
                savedUri = ctx.getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (savedUri == null) {
                    throw new Exception("MediaStore insert returned null");
                }
                out = ctx.getContentResolver().openOutputStream(savedUri);
            } else {
                File dir = new File(
                        ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "GetGo");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File file = new File(dir, fileName);
                savedUri = Uri.fromFile(file);
                out = new FileOutputStream(file);
            }
            if (out == null) {
                throw new Exception("Could not open output stream");
            }
            FileInputStream in = new FileInputStream(sidecar);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            in.close();
            out.close();
            out = null;
            long size = sidecar.length();
            sidecar.delete();
            DownloadIndex.append(ctx, new DownloadIndex.Entry(
                    fileName, size, savedUri.toString(), System.currentTimeMillis()));
        } finally {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * v2.4 direct downloads go through a temp file first (same
     * getgo-yt dir as site downloads), so pause/resume works
     * here too: pause keeps the temp file + a Prefs job, resume
     * re-opens it with an HTTP Range request. Only on success
     * is the file moved into Download/GetGo via MediaStore
     * (previously a cancelled direct download could leave an
     * orphan partial file in the public folder).
     */
    private void downloadDirect(String rawLink, boolean audioOnly, String quality,
                                boolean resume, long resumeDownloaded,
                                String resumeTempName) {
        HttpURLConnection conn = null;
        OutputStream out = null;
        String fileName = null;
        File tempFile = null;
        String tempName = null;
        // Declared outside try so the catch path can save the
        // exact byte count already written, not the stale resume
        // offset (appending from a stale offset would duplicate
        // bytes in the temp file).
        long downloaded = resume ? resumeDownloaded : 0;
        try {
            File tempDir = jobTempDir();
            if (!tempDir.exists() && !tempDir.mkdirs() && !tempDir.exists()) {
                listener.onStatus(ctx.getString(R.string.status_failed) + " temp dir");
                listener.onFinished();
                return;
            }
            URL url = new URL(rawLink);
            conn = (HttpURLConnection) url.openConnection();
            activeConn = conn;
            conn.setRequestProperty("User-Agent", "GetGo/1.0");
            if (resume && downloaded > 0) {
                conn.setRequestProperty("Range", "bytes=" + downloaded + "-");
            }
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            conn.connect();
            int code = conn.getResponseCode();
            if (resume && code == 416) {
                // Range beyond the file: the temp file is already
                // complete. Save it instead of failing.
                tempFile = new File(tempDir, resumeTempName);
                if (tempFile.exists() && tempFile.length() > 0) {
                    File finalTemp = new File(tempDir,
                            tempFile.getName().replaceFirst("^direct_", ""));
                    tempFile.renameTo(finalTemp);
                    if (moveTempFileToLibrary(finalTemp, quality)) {
                        Prefs.clearPausedJob(ctx);
                    }
                    return;
                }
            }
            if (code < 200 || code >= 300) {
                String msg = ctx.getString(R.string.status_http_error) + " " + code;
                if (resume) {
                    msg += " " + ctx.getString(R.string.status_resume_kept);
                }
                listener.onStatus(msg);
                listener.onFinished();
                return;
            }
            String contentType = conn.getContentType();
            if (contentType != null && contentType.startsWith("text/html")) {
                // A web page is not a file. Refuse honestly instead
                // of saving HTML and calling it a video.
                listener.onStatus(ctx.getString(R.string.status_no_site_extraction));
                listener.onFinished();
                return;
            }
            fileName = fileNameFrom(conn, rawLink);
            boolean isVideoFile = fileName.toLowerCase().endsWith(".mp4")
                    || fileName.toLowerCase().endsWith(".mkv")
                    || fileName.toLowerCase().endsWith(".webm");
            if (audioOnly && isVideoFile) {
                listener.onStatus(ctx.getString(R.string.status_audio_note));
            }
            if (resume && downloaded > 0 && code == 200) {
                // Server ignored Range: it cannot resume, so the
                // honest fallback is a restart, said out loud.
                listener.onStatus(ctx.getString(R.string.status_no_range));
                conn.disconnect();
                downloaded = 0;
                tempName = resumeTempName;
                conn = (HttpURLConnection) url.openConnection();
                activeConn = conn;
                conn.setRequestProperty("User-Agent", "GetGo/1.0");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.connect();
                code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    listener.onStatus(ctx.getString(R.string.status_http_error)
                            + " " + code);
                    listener.onFinished();
                    return;
                }
            }
            long remaining = conn.getContentLengthLong();
            long total = remaining > 0 ? downloaded + remaining : -1;
            tempName = resume ? resumeTempName : "direct_" + fileName;
            tempFile = new File(tempDir, tempName);
            out = new FileOutputStream(tempFile, resume && downloaded > 0
                    && code == 206);
            if (out == null) {
                throw new Exception("Could not open output stream");
            }
            InputStream in = conn.getInputStream();
            byte[] buffer = new byte[8192];
            int read;
            long lastUi = 0;
            while ((read = in.read(buffer)) != -1) {
                if (paused) {
                    try {
                        out.close();
                    } catch (Exception ignored) {
                    }
                    out = null;
                    lastPercent = total > 0 ? (int) (downloaded * 100 / total) : 0;
                    pauseReached(true, tempName, downloaded);
                    return;
                }
                if (cancelled || Thread.currentThread().isInterrupted()) {
                    try {
                        out.close();
                    } catch (Exception ignored) {
                    }
                    out = null;
                    tempFile.delete();
                    Prefs.clearPausedJob(ctx);
                    listener.onStatus(ctx.getString(R.string.status_cancelled));
                    listener.onFinished();
                    return;
                }
                out.write(buffer, 0, read);
                downloaded += read;
                long now = System.currentTimeMillis();
                if (now - lastUi > 200) {
                    lastUi = now;
                    if (total > 0) {
                        int pct = (int) (downloaded * 100 / total);
                        lastPercent = pct;
                        listener.onProgress(pct, DownloadIndex.formatSize(downloaded)
                                + " / " + DownloadIndex.formatSize(total));
                    } else {
                        listener.onProgress(0, DownloadIndex.formatSize(downloaded));
                    }
                }
            }
            out.close();
            out = null;
            File finalTemp = new File(tempDir, fileName);
            if (!tempFile.getAbsolutePath().equals(finalTemp.getAbsolutePath())) {
                tempFile.renameTo(finalTemp);
            }
            if (moveTempFileToLibrary(finalTemp, quality)) {
                Prefs.clearPausedJob(ctx);
                if (audioOnly && isVideoFile) {
                    // moveTempFileToLibrary already reported Saved;
                    // keep v1's direct-file audio note as well.
                    listener.onStatus(ctx.getString(R.string.status_done) + " " + fileName
                            + " — " + ctx.getString(R.string.status_audio_note)
                            + " (" + quality + ")");
                }
            }
        } catch (Exception e) {
            if (paused) {
                pauseReached(true, tempName, downloaded);
            } else {
                String msg = ctx.getString(R.string.status_failed) + " " + e.getMessage();
                if (resume) {
                    msg += " " + ctx.getString(R.string.status_resume_kept);
                }
                listener.onStatus(msg);
            }
        } finally {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
            if (conn != null) {
                conn.disconnect();
            }
            activeConn = null;
            listener.onFinished();
        }
    }

    private String fileNameFrom(HttpURLConnection conn, String rawLink) {
        String disposition = conn.getHeaderField("Content-Disposition");
        if (disposition != null && disposition.contains("filename=")) {
            String name = disposition.substring(disposition.indexOf("filename=") + 9);
            name = name.replace("\"", "").trim();
            if (!name.isEmpty()) {
                return sanitize(name);
            }
        }
        try {
            String path = new URL(rawLink).getPath();
            int slash = path.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < path.length()) {
                String name = path.substring(slash + 1);
                int q = name.indexOf('?');
                if (q >= 0) {
                    name = name.substring(0, q);
                }
                if (!name.isEmpty()) {
                    return sanitize(name);
                }
            }
        } catch (Exception ignored) {
        }
        return "getgo_download_" + System.currentTimeMillis();
    }

    private String sanitize(String name) {
        String clean = name.replaceAll("[^A-Za-z0-9._\\-]", "_");
        if (clean.length() > 100) {
            clean = clean.substring(0, 100);
        }
        if (clean.isEmpty() || clean.equals(".") || clean.equals("..")) {
            clean = "getgo_download_" + System.currentTimeMillis();
        }
        return clean;
    }
}
