package com.studytimer.app.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

private const val LANGUAGE_KEY = "language"

private fun Context.languagePreferences() =
    getSharedPreferences("app_locale", Context.MODE_PRIVATE)

// Android 13+ persists the choice and recreates the activity on a locale change.
// Older releases need an explicit configuration override on the activity context.
fun Context.withAppLanguage(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = languagePreferences().getString(LANGUAGE_KEY, null) ?: return this
    val config = Configuration(resources.configuration).apply {
        setLocale(Locale.forLanguageTag(tag))
    }
    return createConfigurationContext(config)
}

fun Context.refreshLanguage() {
    val context = withAppLanguage()
    Language.current = Language.from(context.resources.configuration.locales[0])
}

fun Activity.selectLanguage(language: Language) {
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags(language.tag)
    } else {
        languagePreferences().edit { putString(LANGUAGE_KEY, language.tag) }
        if (language != Language.current) {
            Language.current = language
            recreate()
        }
    }
}
