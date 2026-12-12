package com.oneasmr.app

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.content.res.Configuration
import android.os.LocaleList
import com.oneasmr.app.data.local.Collection
import com.oneasmr.app.ui.player.SleepTimerPresets
import com.oneasmr.app.ui.singles.displayName
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "en-rUS")
class AppLanguageTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun systemSelectionRespectsTheOrderOfSupportedLanguages() {
        fun label(tags: String): String {
            val config = Configuration().apply { setLocales(LocaleList.forLanguageTags(tags)) }
            val context = app.createConfigurationContext(config)
            return AppLanguage.localizedContext(context).getString(R.string.settings)
        }
        assertEquals("设置", label("zh-CN,en-US"))
        assertEquals("Settings", label("en-GB,ja-JP"))
        assertEquals("設定", label("ja-JP,zh-CN"))
        assertEquals("设置", label("ko-KR"))
    }

    @Test
    fun legacySelectionSurvivesRecreationAndCanReturnToSystem() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        AppLanguage.initialize(app)
        assertEquals(UiLanguage.SYSTEM, AppLanguage.selection(app))
        AppLanguage.select(controller.get(), UiLanguage.JAPANESE)
        assertEquals(UiLanguage.JAPANESE, AppLanguage.selection(app))
        assertEquals("設定", AppLanguage.localizedContext(app).getString(R.string.settings))
        assertEquals("曲の終了時", SleepTimerPresets.END_OF_TRACK_LABEL)
        assertEquals("音量 65%", appString(R.string.volume_level, 65))

        AppLanguage.select(controller.get(), UiLanguage.CHINESE)
        assertEquals("设置", AppLanguage.localizedContext(app).getString(R.string.settings))
        assertEquals("播完当前曲", SleepTimerPresets.END_OF_TRACK_LABEL)

        AppLanguage.select(controller.get(), UiLanguage.SYSTEM)
        assertEquals("Settings", AppLanguage.localizedContext(app).getString(R.string.settings))
        assertEquals("End of track", SleepTimerPresets.END_OF_TRACK_LABEL)
        assertEquals("65% played", appString(R.string.played_percent, 65))
    }

    @Test
    fun onlySystemCollectionsUseTheLocalizedFavoritesName() {
        val system = Collection(name = "收藏", isSystem = true, sortIndex = 0, createdAt = 0L)
        val custom = system.copy(isSystem = false)
        assertEquals("Favorites", system.displayName(app.resources))
        assertEquals("收藏", custom.displayName(app.resources))
    }

    @Test
    @Config(sdk = [34])
    fun platformLanguageChangesAndAppPickerShareOneSelection() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val manager = checkNotNull(activity.getSystemService(LocaleManager::class.java))
        manager.applicationLocales = LocaleList.forLanguageTags("ja-JP")
        assertEquals(UiLanguage.JAPANESE, AppLanguage.selection(activity))
        AppLanguage.select(activity, UiLanguage.ENGLISH)
        assertEquals("en", manager.applicationLocales.toLanguageTags())
        AppLanguage.select(activity, UiLanguage.SYSTEM)
        assertEquals(LocaleList.getEmptyLocaleList(), manager.applicationLocales)
    }
}
