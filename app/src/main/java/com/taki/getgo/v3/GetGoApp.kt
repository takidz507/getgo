package com.taki.getgo.v3

import android.app.Application
import com.taki.getgo.v3.ui.settings.SettingsStore
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.AccentIconSwitcher
import dagger.hilt.android.HiltAndroidApp

/**
 * Hilt entry point for the v3 app.
 *
 * On startup the launcher icon is set to the saved accent's
 * alias: the enabled alias is per-install state, not per-launch
 * — without this, a reboot (or an app update) would leave the
 * blue alias enabled even though the user picked another colour.
 * Best effort: a failure here must never break startup — the
 * in-app accent still applies either way.
 */
@HiltAndroidApp
class GetGoApp : Application() {

    override fun onCreate() {
        super.onCreate()
        runCatching {
            val prefs = getSharedPreferences(SettingsStore.FILE, MODE_PRIVATE)
            val accent = Accent.fromKey(prefs.getString(SettingsStore.KEY_ACCENT, Accent.BLUE.key))
            AccentIconSwitcher.apply(this, accent)
        }
    }
}
