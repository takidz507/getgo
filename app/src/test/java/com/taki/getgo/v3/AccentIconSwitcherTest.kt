package com.taki.getgo.v3

import android.content.ComponentName
import android.content.pm.PackageManager
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.AccentIconSwitcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Beta4: the launcher icon follows the accent (restored after
 * the Beta4 alias removal). One activity-alias per accent in
 * the manifest; exactly one is enabled at a time, and GetGoApp
 * re-applies the saved accent's alias at startup so the icon
 * keeps its colour across restarts and reboots.
 *
 * The apply() test runs under Robolectric: the shadow
 * PackageManager records setComponentEnabledSetting calls, so
 * the enabled/disabled states after a switch are asserted for
 * real — a mapping-only test could not catch a wrong
 * ComponentName or a missing disable of the other aliases.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccentIconSwitcherTest {

    @Test
    fun aliasFor_mapsEveryAccentToItsOwnAlias() {
        assertEquals(
            "com.taki.getgo.DashboardActivityBlue",
            AccentIconSwitcher.aliasFor(Accent.BLUE)
        )
        assertEquals(
            "com.taki.getgo.DashboardActivityGreen",
            AccentIconSwitcher.aliasFor(Accent.GREEN)
        )
        assertEquals(
            "com.taki.getgo.DashboardActivityPink",
            AccentIconSwitcher.aliasFor(Accent.PINK)
        )
        assertEquals(
            "com.taki.getgo.DashboardActivityRed",
            AccentIconSwitcher.aliasFor(Accent.RED)
        )
    }

    @Test
    fun aliases_areFourDistinctComponentsInThisPackage() {
        val aliases = AccentIconSwitcher.aliases
        assertEquals(4, aliases.size)
        assertEquals(4, aliases.toSet().size)
        aliases.forEach { alias ->
            assertTrue(alias, alias.startsWith("com.taki.getgo."))
        }
    }

    @Test
    fun apply_enablesExactlyThePickedAlias() {
        val context = RuntimeEnvironment.getApplication()
        AccentIconSwitcher.apply(context, Accent.RED)
        val pm = context.packageManager
        Accent.entries.forEach { accent ->
            val state = pm.getComponentEnabledSetting(
                ComponentName(context, AccentIconSwitcher.aliasFor(accent))
            )
            if (accent == Accent.RED) {
                assertEquals(
                    "$accent must be enabled",
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    state
                )
            } else {
                assertEquals(
                    "$accent must be disabled",
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    state
                )
            }
        }
        // The activity itself stays enabled — it is the aliases'
        // target; disabling it would break the app.
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(
                ComponentName(
                    context,
                    "com.taki.getgo.v3.ui.dashboard.DashboardActivity"
                )
            )
        )
    }

    @Test
    fun apply_switchesFromOneAccentToAnother() {
        val context = RuntimeEnvironment.getApplication()
        AccentIconSwitcher.apply(context, Accent.GREEN)
        AccentIconSwitcher.apply(context, Accent.PINK)
        val pm = context.packageManager
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(
                ComponentName(context, AccentIconSwitcher.aliasFor(Accent.PINK))
            )
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(
                ComponentName(context, AccentIconSwitcher.aliasFor(Accent.GREEN))
            )
        )
    }
}
