package com.taki.getgo.v3

import android.content.Context
import com.taki.getgo.v3.ui.settings.SettingsStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Beta6: the UI-sounds toggle defaults to ON (a quiet click on
 * button taps), and the notification-permission prompt starts
 * unasked (it asks once, on first entry). Both persist in the
 * same getgo_prefs file as the other v3 settings.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Beta6SettingsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("getgo_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun uiSounds_defaultsOn() {
        assertTrue(SettingsStore(context).uiSounds.value)
    }

    @Test
    fun notifAsked_defaultsFalse() {
        assertFalse(SettingsStore(context).notifAsked.value)
    }

    @Test
    fun setUiSounds_persists() {
        val store = SettingsStore(context)
        store.setUiSounds(false)
        assertFalse(store.uiSounds.value)
        assertFalse(SettingsStore(context).uiSounds.value)
    }

    @Test
    fun setNotifAsked_persists() {
        val store = SettingsStore(context)
        store.setNotifAsked()
        assertTrue(store.notifAsked.value)
        assertTrue(SettingsStore(context).notifAsked.value)
    }
}
