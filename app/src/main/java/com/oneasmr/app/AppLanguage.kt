package com.oneasmr.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Names stay readable even if the current interface language is unfamiliar. */
internal enum class UiLanguage(val tag: String, private val nativeName: String) {
    SYSTEM("", ""),
    CHINESE("zh-Hans", "简体中文"),
    ENGLISH("en", "English"),
    JAPANESE("ja", "日本語"),
    ;

    fun label(resources: Resources): String =
        if (this == SYSTEM) resources.getString(R.string.language_system) else nativeName

    companion object {
        fun fromTag(tag: String?): UiLanguage = when (tag?.substringBefore('-')) {
            "zh" -> CHINESE
            "en" -> ENGLISH
            "ja" -> JAPANESE
            else -> SYSTEM
        }
    }
}

/**
 * Android 13+ owns the selection, including changes made from system settings.
 * Earlier releases need a synchronous preference before Activity.onCreate.
 * This is independent of the metadata language and never changes Locale.getDefault().
 */
internal object AppLanguage {
    private const val PREFERENCES = "app_language"
    private const val LANGUAGE_TAG = "tag"

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun initialize(application: Context) {
        // Preserve the user's choice when a device upgrades to Android 13.
        if (Build.VERSION.SDK_INT >= 33) {
            val prefs = preferences(application)
            val previous = prefs.getString(LANGUAGE_TAG, null)
            val manager = application.getSystemService(LocaleManager::class.java)
            if (previous != null && manager != null) {
                if (previous.isNotEmpty() && manager.applicationLocales.isEmpty) {
                    manager.applicationLocales = LocaleList.forLanguageTags(previous)
                }
                prefs.edit().remove(LANGUAGE_TAG).apply()
            }
        }
        refresh(application)
    }

    fun selection(context: Context): UiLanguage {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales == null || locales.isEmpty) null else locales[0].language
        } else {
            preferences(context).getString(LANGUAGE_TAG, null)
        }
        return UiLanguage.fromTag(tag)
    }

    fun select(activity: Activity, language: UiLanguage) {
        if (language == selection(activity)) return
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                LocaleList.forLanguageTags(language.tag)
        } else {
            preferences(activity).edit().putString(LANGUAGE_TAG, language.tag).apply()
            refresh(activity.applicationContext)
            activity.recreate()
        }
    }

    fun localizedContext(base: Context): Context {
        val selected = selection(base)
        val locales = base.resources.configuration.locales
        val locale = when {
            selected != UiLanguage.SYSTEM -> Locale.forLanguageTag(selected.tag)
            locales.size() <= 1 -> return base
            // Chinese is the unqualified resource set. Resolve a multilingual list
            // in preference order before a secondary language can override it.
            else -> (0 until locales.size()).map { locales[it] }
                .firstOrNull { UiLanguage.fromTag(it.language) != UiLanguage.SYSTEM } ?: return base
        }
        if (locales.size() == 1 && locales[0].language == locale.language) return base
        return base.createConfigurationContext(Configuration().apply { setLocale(locale) })
    }

    // Only application resources are retained, never an Activity or a Compose context.
    @Volatile
    var resources: Resources? = null
        private set

    private val currentLocale = MutableStateFlow(Locale.SIMPLIFIED_CHINESE)
    val locale = currentLocale.asStateFlow()

    fun refresh(application: Context) {
        val localized = localizedContext(application.applicationContext).resources
        resources = localized
        currentLocale.value = localized.configuration.locales[0]
    }
}

/** The optional fallback lets pure Kotlin functions run without an Android application. */
internal fun appString(
    @StringRes id: Int,
    vararg args: Any?,
    fallback: (() -> String)? = null,
): String {
    val resources = AppLanguage.resources
        ?: return checkNotNull(fallback) { "AppLanguage is not initialized" }.invoke()
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}
