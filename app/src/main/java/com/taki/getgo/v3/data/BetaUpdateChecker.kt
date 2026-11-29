package com.taki.getgo.v3.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * App-update check for the BETA channel.
 *
 * Beta2's bug (reported 2026-11-06 as "Could not check for
 * updates"): the old checker asked the GitHub API for
 * takidz507/getgo-beta — but that repo is PRIVATE, so
 * unauthenticated API calls return 404 and the check could never
 * succeed. The app must not carry a GitHub token.
 *
 * Beta4 fix: the check reads a tiny public manifest, beta.json,
 * kept at the root of the PUBLIC takidz507/getgo repo:
 *   {"tag": "v3.0.0-beta6.1", "versionCode": 34,
 *    "url": "https://github.com/takidz507/getgo-beta/releases/tag/v3.0.0-beta6.1"}
 * The manifest is updated as part of every beta release (see
 * BUILD.md — beta release checklist). The release page itself
 * stays private; the URL just opens in the browser, where Taqi is
 * signed in as the owner. No token, no secret, nothing to leak.
 *
 * Comparison is by versionCode (all 6.2 betas share the
 * versionName "6.2", so a tag comparison cannot tell beta6.2
 * from a later 6.2.x).
 *
 * Same honest contract as the legacy AppUpdate: compare versions,
 * hand back a URL. No silent install: the user taps Update, the
 * browser opens the release page, and they install by hand.
 */
object BetaUpdateChecker {

    sealed class Result {
        data class Available(val tag: String, val url: String) : Result()
        data class UpToDate(val tag: String) : Result()
        data object Failed : Result()
    }

    /** Public manifest: latest beta tag + versionCode + release URL. */
    internal const val MANIFEST_URL =
        "https://raw.githubusercontent.com/takidz507/getgo/main/beta.json"

    data class Manifest(val tag: String, val versionCode: Int, val url: String)

    suspend fun check(currentVersionCode: Int): Result = withContext(Dispatchers.IO) {
        try {
            val conn = URL(MANIFEST_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "GetGo-Beta")
            if (conn.responseCode != 200) return@withContext Result.Failed
            val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).readText()
            val manifest = parseManifest(body) ?: return@withContext Result.Failed
            decide(manifest, currentVersionCode)
        } catch (e: Exception) {
            Result.Failed
        }
    }

    /** Pure: decide the outcome from a parsed manifest. */
    internal fun decide(manifest: Manifest, currentVersionCode: Int): Result =
        if (manifest.versionCode > currentVersionCode) {
            Result.Available(manifest.tag, manifest.url)
        } else {
            Result.UpToDate(manifest.tag)
        }

    /** Pure: parse the beta.json manifest. Null when malformed. */
    internal fun parseManifest(json: String): Manifest? {
        val tag = extractStringField(json, "tag") ?: return null
        val code = extractIntField(json, "versionCode") ?: return null
        val url = extractStringField(json, "url") ?: return null
        return Manifest(tag, code, url)
    }

    private fun extractStringField(json: String, key: String): String? {
        val i = json.indexOf("\"$key\"")
        if (i < 0) return null
        val colon = json.indexOf(':', i)
        val open = json.indexOf('"', colon)
        val close = json.indexOf('"', open + 1)
        if (colon < 0 || open < 0 || close < 0) return null
        return json.substring(open + 1, close)
    }

    private fun extractIntField(json: String, key: String): Int? {
        val i = json.indexOf("\"$key\"")
        if (i < 0) return null
        val colon = json.indexOf(':', i)
        if (colon < 0) return null
        val rest = json.substring(colon + 1).trimStart()
        val digits = rest.takeWhile { it.isDigit() }
        if (digits.isEmpty()) return null
        return digits.toIntOrNull()
    }
}
