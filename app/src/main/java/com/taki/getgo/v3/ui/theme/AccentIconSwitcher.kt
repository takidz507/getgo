package com.taki.getgo.v3.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Beta3: the launcher icon follows the accent.
 *
 * The manifest declares one `activity-alias` per accent, each
 * pointing at [com.taki.getgo.v3.ui.dashboard.DashboardActivity]
 * with its own icon drawable; only the alias matching the saved
 * accent is enabled. Switching is a PackageManager call — the
 * icon changes, the app itself is untouched.
 *
 * Honest limits (told to Taqi in the plan): the launcher may
 * take a few seconds to redraw the icon, and the icon itself
 * never animates — the animation lives inside the app (the logo
 * and every coloured element glide via animateColorAsState).
 * The shape never changes, only the colour.
 */
object AccentIconSwitcher {

    private const val PACKAGE = "com.taki.getgo"
    private const val ACTIVITY = "com.taki.getgo.v3.ui.dashboard.DashboardActivity"

    /** Alias class names, in manifest order. */
    val aliases: List<String> = listOf(
        "$PACKAGE.DashboardActivityBlue",
        "$PACKAGE.DashboardActivityGreen",
        "$PACKAGE.DashboardActivityPink",
        "$PACKAGE.DashboardActivityRed"
    )

    fun aliasFor(accent: Accent): String = when (accent) {
        Accent.BLUE -> aliases[0]
        Accent.GREEN -> aliases[1]
        Accent.PINK -> aliases[2]
        Accent.RED -> aliases[3]
    }

    /**
     * Enable the alias for [accent] and disable the other three.
     * The main activity itself has no launcher filter (the
     * aliases own it), so exactly one icon ever shows. Best
     * effort: a failure here must never break the accent change
     * itself — the in-app colour still applies.
     */
    fun apply(context: Context, accent: Accent) {
        val target = aliasFor(accent)
        val pm = context.packageManager
        for (alias in aliases) {
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(context, alias),
                    if (alias == target) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        // The main activity stays enabled (it is the target of
        // the aliases) — only its launcher entry is owned by
        // the aliases, so nothing here disables the app itself.
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context, ACTIVITY),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
