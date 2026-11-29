package com.reianix.reianix_local.ui.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.util.ULocale
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import com.reianix.reianix_local.MainActivity
import java.util.Locale

internal object ReiAnixAppLocales {
    private const val PREFS = "reianix_app_locale"
    private const val KEY = "language_tag"
    private const val FALLBACK_LOCALE = "en"
    val supported = listOf(
        "pt-BR", "en", "es", "ru", "ja", "de", "ko", "zh-Hans", "it", "fr",
        "id", "pl", "tr", "vi", "nb",
        "th", "uk", "fil", "nl", "ro", "cs", "sv", "hi", "bn", "fi",
        "el", "ms", "hu", "da", "bg",
    )

    fun selected(context: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            supportedTag(PlatformLocales.selected(context))?.let { return it }
        }
        return initialSelection(context)
    }

    fun initializeDefault(context: Context) {
        if (Build.VERSION.SDK_INT >= 33) {
            // Android retains the app locale and lets users change it from system settings.
            if (PlatformLocales.selected(context) == null) {
                PlatformLocales.change(context, initialSelection(context))
            }
        } else if (savedSelection(context) == null) {
            // Before Android 13, use the same preference for the initial locale and manual choices.
            preferences(context).edit().putString(KEY, deviceSelection(context)).apply()
        }
    }

    private fun initialSelection(context: Context): String =
        savedSelection(context) ?: deviceSelection(context)

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun savedSelection(context: Context): String? =
        preferences(context).getString(KEY, null)?.let { supportedTag(Locale.forLanguageTag(it)) }

    private fun deviceSelection(context: Context): String {
        val locales = if (Build.VERSION.SDK_INT >= 33) {
            PlatformLocales.systemLocales(context)
        } else {
            Resources.getSystem().configuration.locales
        }
        return supportedTag(locales[0]) ?: FALLBACK_LOCALE
    }

    private fun supportedTag(locale: Locale?): String? {
        if (locale == null) return null
        val canonicalTag = locale.toLanguageTag()
        if (canonicalTag in supported) return canonicalTag
        if (locale.language == "zh" && ULocale.addLikelySubtags(ULocale.forLocale(locale)).script != "Hans") {
            return null
        }
        return supported.firstOrNull { Locale.forLanguageTag(it).language == locale.language }
    }

    fun localizedContext(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val tag = selected(context)
        val configuration = Configuration()
        configuration.setLocales(LocaleList.forLanguageTags(tag))
        return context.createConfigurationContext(configuration)
    }

    fun change(context: Context, tag: String) {
        if (tag !in supported || selected(context) == tag) return
        if (Build.VERSION.SDK_INT >= 33) {
            PlatformLocales.change(context, tag)
        } else {
            val activity = context.findActivity() ?: return
            preferences(context).edit().putString(KEY, tag).apply()
            when (activity) {
                is MainActivity -> activity.refreshLegacyLocaleResources()
                else -> activity.recreate()
            }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> if (baseContext === this) null else baseContext.findActivity()
        else -> null
    }

    @RequiresApi(33)
    private object PlatformLocales {
        fun selected(context: Context): Locale? =
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.get(0)

        fun systemLocales(context: Context): LocaleList =
            context.getSystemService(LocaleManager::class.java)?.systemLocales
                ?: Resources.getSystem().configuration.locales

        fun change(context: Context, tag: String) {
            context.getSystemService(LocaleManager::class.java)?.let {
                it.applicationLocales = LocaleList.forLanguageTags(tag)
            }
        }
    }
}
