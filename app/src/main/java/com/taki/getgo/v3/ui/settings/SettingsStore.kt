package com.taki.getgo.v3.ui.settings

import android.content.Context
import android.content.SharedPreferences
import com.taki.getgo.v3.ui.theme.Accent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * v3 settings, stored in the SAME "getgo_prefs" file the legacy
 * [com.taki.getgo.Prefs] uses, with the SAME keys for dark mode and
 * liquid glass — so a user moving between the v2 interface and the
 * v3 dashboard keeps their choices. AMOLED true-black is new in v3.
 *
 * No account, no telemetry, no server: everything here lives in
 * the app's own SharedPreferences.
 */
@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _dark = MutableStateFlow(prefs.getBoolean(KEY_DARK, true))
    val dark: StateFlow<Boolean> = _dark.asStateFlow()

    private val _amoled = MutableStateFlow(prefs.getBoolean(KEY_AMOLED, true))
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    private val _glass = MutableStateFlow(prefs.getBoolean(KEY_GLASS, true))
    val glass: StateFlow<Boolean> = _glass.asStateFlow()

    // Phase 2: remembered format defaults (last used wins). No
    // account, no server — same local file as everything else.
    private val _audioFormat = MutableStateFlow(prefs.getString(KEY_AUDIO_FORMAT, "mp3") ?: "mp3")
    val audioFormat: StateFlow<String> = _audioFormat.asStateFlow()

    private val _audioBitrate = MutableStateFlow(prefs.getString(KEY_AUDIO_BITRATE, "0") ?: "0")
    val audioBitrate: StateFlow<String> = _audioBitrate.asStateFlow()

    private val _subtitleLangs = MutableStateFlow(prefs.getString(KEY_SUB_LANGS, "") ?: "")
    val subtitleLangs: StateFlow<String> = _subtitleLangs.asStateFlow()

    private val _embedMetadata = MutableStateFlow(prefs.getBoolean(KEY_EMBED_META, true))
    val embedMetadata: StateFlow<Boolean> = _embedMetadata.asStateFlow()

    private val _embedThumbnail = MutableStateFlow(prefs.getBoolean(KEY_EMBED_THUMB, true))
    val embedThumbnail: StateFlow<Boolean> = _embedThumbnail.asStateFlow()

    // Phase 3: how many downloads run at once (1–5, default 3).
    // The service reads this live; lowering it never kills a
    // running job, it only stops new ones starting.
    private val _maxConcurrent = MutableStateFlow(
        prefs.getInt(KEY_MAX_CONCURRENT, DEFAULT_MAX_CONCURRENT).coerceIn(1, 5)
    )
    val maxConcurrent: StateFlow<Int> = _maxConcurrent.asStateFlow()

    fun setDark(value: Boolean) {
        prefs.edit().putBoolean(KEY_DARK, value).apply()
        _dark.value = value
    }

    fun setAmoled(value: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED, value).apply()
        _amoled.value = value
    }

    /** Liquid Glass is DEFAULT ON (beta4: dark + AMOLED + glass all ON on first launch). */
    fun setGlass(value: Boolean) {
        prefs.edit().putBoolean(KEY_GLASS, value).apply()
        _glass.value = value
    }

    fun setAudioFormat(value: String) {
        prefs.edit().putString(KEY_AUDIO_FORMAT, value).apply()
        _audioFormat.value = value
    }

    fun setAudioBitrate(value: String) {
        prefs.edit().putString(KEY_AUDIO_BITRATE, value).apply()
        _audioBitrate.value = value
    }

    fun setSubtitleLangs(value: String) {
        prefs.edit().putString(KEY_SUB_LANGS, value).apply()
        _subtitleLangs.value = value
    }

    fun setEmbedMetadata(value: Boolean) {
        prefs.edit().putBoolean(KEY_EMBED_META, value).apply()
        _embedMetadata.value = value
    }

    fun setEmbedThumbnail(value: Boolean) {
        prefs.edit().putBoolean(KEY_EMBED_THUMB, value).apply()
        _embedThumbnail.value = value
    }

    fun setMaxConcurrent(value: Int) {
        val clamped = value.coerceIn(1, 5)
        prefs.edit().putInt(KEY_MAX_CONCURRENT, clamped).apply()
        _maxConcurrent.value = clamped
    }

    // Phase 6: app language — "system" (default), "en", "ar".
    private val _language = MutableStateFlow(prefs.getString(KEY_LANGUAGE, "system") ?: "system")
    val language: StateFlow<String> = _language.asStateFlow()

    fun setLanguage(value: String) {
        val clean = if (value in listOf("system", "en", "ar")) value else "system"
        prefs.edit().putString(KEY_LANGUAGE, clean).apply()
        _language.value = clean
    }

    // Phase 7: yt-dlp engine updater — installed version, last
    // check time, and the automatic nightly check (default ON).
    // A failed check never blocks a download; the bundled binary
    // simply stays in place.
    private val _ytdlpVersion = MutableStateFlow(prefs.getString(KEY_YTDLP_VERSION, "") ?: "")
    val ytdlpVersion: StateFlow<String> = _ytdlpVersion.asStateFlow()

    private val _ytdlpLastCheck = MutableStateFlow(prefs.getLong(KEY_YTDLP_LAST_CHECK, 0L))
    val ytdlpLastCheck: StateFlow<Long> = _ytdlpLastCheck.asStateFlow()

    private val _ytdlpAutoUpdate = MutableStateFlow(prefs.getBoolean(KEY_YTDLP_AUTO_UPDATE, true))
    val ytdlpAutoUpdate: StateFlow<Boolean> = _ytdlpAutoUpdate.asStateFlow()

    // Beta3: accent colour — "blue" (default, the original
    // #368ECD), "green", "pink", "red". Hue swap only: the same
    // local getgo_prefs file, the same pattern as dark/amoled/
    // glass, so the choice survives closing and reopening the
    // app. An unknown stored value falls back to blue.
    private val _accent = MutableStateFlow(Accent.fromKey(prefs.getString(KEY_ACCENT, Accent.BLUE.key)))
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    fun setAccent(value: Accent) {
        prefs.edit().putString(KEY_ACCENT, value.key).apply()
        _accent.value = value
    }

    fun setYtdlpVersion(value: String) {
        prefs.edit().putString(KEY_YTDLP_VERSION, value).apply()
        _ytdlpVersion.value = value
    }

    fun setYtdlpLastCheck(value: Long) {
        prefs.edit().putLong(KEY_YTDLP_LAST_CHECK, value).apply()
        _ytdlpLastCheck.value = value
    }

    fun setYtdlpAutoUpdate(value: Boolean) {
        prefs.edit().putBoolean(KEY_YTDLP_AUTO_UPDATE, value).apply()
        _ytdlpAutoUpdate.value = value
    }

    // Beta6: UI sounds — a soft click on button taps (default
    // ON, quiet volume). Sonification audio attributes, so it
    // respects silent mode; the toggle lives in Settings.
    private val _uiSounds = MutableStateFlow(prefs.getBoolean(KEY_UI_SOUNDS, true))
    val uiSounds: StateFlow<Boolean> = _uiSounds.asStateFlow()

    fun setUiSounds(value: Boolean) {
        prefs.edit().putBoolean(KEY_UI_SOUNDS, value).apply()
        _uiSounds.value = value
    }

    // v1.0: UI-sounds volume (0..1, default 0.2) + reset. Taqi:
    // the toggle alone is not enough — users who find the clicks
    // annoying must be able to lower the volume or reset the
    // sounds to defaults. Persists in the same prefs file.
    private val _uiSoundsVolume = MutableStateFlow(
        prefs.getFloat(KEY_UI_SOUNDS_VOLUME, DEFAULT_UI_SOUNDS_VOLUME).coerceIn(0f, 1f)
    )
    val uiSoundsVolume: StateFlow<Float> = _uiSoundsVolume.asStateFlow()

    fun setUiSoundsVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_UI_SOUNDS_VOLUME, clamped).apply()
        _uiSoundsVolume.value = clamped
    }

    /** Restore the sound defaults: ON, quiet volume 0.2. */
    fun resetUiSounds() {
        prefs.edit()
            .putBoolean(KEY_UI_SOUNDS, true)
            .putFloat(KEY_UI_SOUNDS_VOLUME, DEFAULT_UI_SOUNDS_VOLUME)
            .apply()
        _uiSounds.value = true
        _uiSoundsVolume.value = DEFAULT_UI_SOUNDS_VOLUME
    }

    // Beta6: notification permission — asked ONCE, on first v3
    // entry (own flag, not the v2 one: v2 asked in 2.4.0 and the
    // v3 rewrite lost the prompt). Only asked when the permission
    // is not already granted; a denial is never re-asked, the
    // Settings row offers the system settings instead.
    private val _notifAsked = MutableStateFlow(prefs.getBoolean(KEY_NOTIF_ASKED, false))
    val notifAsked: StateFlow<Boolean> = _notifAsked.asStateFlow()

    fun setNotifAsked() {
        prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
        _notifAsked.value = true
    }

    companion object {
        // FILE / KEY_ACCENT are public (not private): GetGoApp
        // reads the saved accent at startup to re-apply the
        // launcher-icon alias — the same single source of truth,
        // no duplicated strings.
        const val FILE = "getgo_prefs"
        private const val KEY_DARK = "dark_mode"
        private const val KEY_AMOLED = "amoled_mode"
        private const val KEY_GLASS = "liquid_glass"
        private const val KEY_AUDIO_FORMAT = "v3_audio_format"
        private const val KEY_AUDIO_BITRATE = "v3_audio_bitrate"
        private const val KEY_SUB_LANGS = "v3_sub_langs"
        private const val KEY_EMBED_META = "v3_embed_meta"
        private const val KEY_EMBED_THUMB = "v3_embed_thumb"
        private const val KEY_MAX_CONCURRENT = "v3_max_concurrent"
        private const val KEY_LANGUAGE = "v3_language"
        private const val KEY_YTDLP_VERSION = "v3_ytdlp_version"
        private const val KEY_YTDLP_LAST_CHECK = "v3_ytdlp_last_check"
        private const val KEY_YTDLP_AUTO_UPDATE = "v3_ytdlp_auto_update"
        private const val KEY_UI_SOUNDS = "v3_ui_sounds"
        private const val KEY_UI_SOUNDS_VOLUME = "v3_ui_sounds_volume"
        const val DEFAULT_UI_SOUNDS_VOLUME = 0.2f
        private const val KEY_NOTIF_ASKED = "v3_notif_asked"
        const val KEY_ACCENT = "v3_accent"
        const val DEFAULT_MAX_CONCURRENT = 3
    }
}
