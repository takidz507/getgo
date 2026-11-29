package com.taki.getgo.v3.util

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Phase 6: app language (System / English / العربية), applied by
 * wrapping the base context. No AppCompat dependency in the app,
 * so this is the classic createConfigurationContext approach:
 * DashboardActivity wraps itself in attachBaseContext, and a
 * language change recreates the activity.
 *
 * RTL comes free with the locale: when the configuration locale
 * is Arabic, Compose's LayoutDirection flips and Rows mirror
 * automatically.
 */
object LocaleHelper {
    const val SYSTEM = "system"
    const val ENGLISH = "en"
    const val ARABIC = "ar"

    val OPTIONS = listOf(SYSTEM, ENGLISH, ARABIC)

    fun wrap(context: Context, language: String): Context {
        val locale = when (language) {
            ARABIC -> Locale("ar")
            ENGLISH -> Locale.ENGLISH
            else -> return context
        }
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    /** The persisted language, read without Hilt (attachBaseContext runs before it). */
    fun persistedLanguage(context: Context): String =
        context.getSharedPreferences("getgo_prefs", Context.MODE_PRIVATE)
            .getString("v3_language", SYSTEM) ?: SYSTEM
}
