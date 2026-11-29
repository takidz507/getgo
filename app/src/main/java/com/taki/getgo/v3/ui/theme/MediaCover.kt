package com.taki.getgo.v3.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Beta6.1 — video/audio cover art everywhere.
 *
 * Taqi: "why is there no video cover in the interface?" The
 * mini-player showed a bare play triangle where the video's
 * cover belongs, and so did the recent-download rows and the
 * library rows. From 6.1 every download item shows its cover:
 * a video frame for videos, embedded cover art for songs/audio,
 * the site thumbnail (yt-dlp provides one, cached locally) for
 * items still downloading, and the playlist cover (or the first
 * item's thumbnail) for playlists. Graceful fallback: the play
 * / media icon only when no cover can be produced.
 *
 * Sources, in order:
 *  1. Local file — MediaMetadataRetriever: first video frame for
 *     videos, embedded picture for audio. Works for finished
 *     downloads; a partial in-progress file may return null, in
 *     which case (2) applies.
 *  2. Site thumbnail URL — downloaded once into the app cache
 *     (cacheDir/covers/<sha256(url)>.jpg) and decoded scaled.
 *  3. Fallback icon (never a blank box).
 *
 * No image-loading library: the app has no Coil/Glide dep, and
 * adding one for this would pull a whole dependency tree. The
 * loader below is ~90 lines of stdlib + framework calls, with an
 * in-memory LRU on top of the disk cache.
 */

/** True for the audio extensions GetGo downloads. */
fun isAudioPath(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val lower = uri.substringBefore('?').lowercase()
    return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
        lower.endsWith(".opus") || lower.endsWith(".flac") ||
        lower.endsWith(".aac") || lower.endsWith(".wav") ||
        lower.endsWith(".ogg")
}

/** In-memory cover cache: ~12 MB of scaled bitmaps. */
private val memoryCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount
}

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/** Target long edge for decoded covers (keeps memory small). */
private const val MAX_EDGE_PX = 320

private fun scaled(bitmap: Bitmap): Bitmap {
    val longEdge = maxOf(bitmap.width, bitmap.height)
    if (longEdge <= MAX_EDGE_PX) return bitmap
    val scale = MAX_EDGE_PX.toFloat() / longEdge
    return Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true
    )
}

private fun decodeScaled(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE_PX) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let(::scaled)
}

/**
 * Loads one cover bitmap. Call from Dispatchers.IO — it does file
 * and network I/O. Returns null when no cover can be produced;
 * the caller shows the fallback icon. Never throws.
 */
suspend fun loadCoverBitmap(
    context: Context,
    localUri: String?,
    remoteUrl: String?,
    isAudio: Boolean
): Bitmap? = withContext(Dispatchers.IO) {
    // 1. Local file: video frame / embedded audio art.
    if (!localUri.isNullOrBlank()) {
        memoryCache.get("file:$localUri")?.let { return@withContext it }
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                val uri = Uri.parse(localUri)
                if (localUri.startsWith("content://") || localUri.startsWith("file://")) {
                    retriever.setDataSource(context, uri)
                } else {
                    retriever.setDataSource(localUri)
                }
                val raw: Bitmap? = if (isAudio) {
                    retriever.embeddedPicture?.let { bytes -> decodeScaled(bytes) }
                } else {
                    retriever.getFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )?.let(::scaled)
                }
                if (raw != null) {
                    memoryCache.put("file:$localUri", raw)
                    return@withContext raw
                }
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
    // 2. Site thumbnail: disk cache first, then one download.
    if (!remoteUrl.isNullOrBlank()) {
        memoryCache.get("url:$remoteUrl")?.let { return@withContext it }
        runCatching {
            val dir = File(context.cacheDir, "covers").apply { mkdirs() }
            val file = File(dir, sha256(remoteUrl) + ".jpg")
            val bitmap: Bitmap? = if (file.exists() && file.length() > 0) {
                decodeScaled(file.readBytes())
            } else {
                val connection = URL(remoteUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = true
                try {
                    if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                        val bytes = connection.inputStream.use { it.readBytes() }
                        FileOutputStream(file).use { out -> out.write(bytes) }
                        decodeScaled(bytes)
                    } else {
                        null
                    }
                } finally {
                    connection.disconnect()
                }
            }
            if (bitmap != null) {
                memoryCache.put("url:$remoteUrl", bitmap)
                return@withContext bitmap
            }
        }
    }
    null
}

/**
 * A cover image for one media item: the real thumbnail when it
 * can be produced, the media icon otherwise. The whole tile is
 * part of the row/card click that plays the item — it is a cover,
 * not a second play button (beta6.1: the mini-player had two play
 * triangles; the cover replaces the left one, the right button
 * stays the single play/pause control).
 */
@Composable
fun MediaCover(
    localUri: String?,
    remoteUrl: String?,
    isAudio: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    fallbackIcon: ImageVector? = null
) {
    val context = LocalContext.current
    var bitmap by remember(localUri, remoteUrl, isAudio) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(localUri, remoteUrl, isAudio) {
        bitmap = loadCoverBitmap(context, localUri, remoteUrl, isAudio)
    }
    val shape = RoundedCornerShape(10.dp)
    val shown = bitmap
    if (shown != null) {
        Image(
            bitmap = shown.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .testTag("media-cover-image")
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(GetGoBlue.copy(alpha = 0.25f))
                .testTag("media-cover-fallback"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                fallbackIcon ?: if (isAudio) Icons.Filled.Audiotrack else Icons.Filled.Movie,
                contentDescription = null,
                tint = GetGoSky,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}
