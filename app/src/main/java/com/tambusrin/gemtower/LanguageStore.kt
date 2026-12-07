package com.tambusrin.gemtower

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import com.tambusrin.gemtower.game.Lang

/**
 * 게임 언어 설정.
 * 직접 고른 적이 없으면 폰의 기본 언어를 따르고, 지원하지 않는 언어면 영어.
 *
 * Android 13 이상에서는 고른 언어를 시스템의 "앱 언어"로도 등록한다.
 * 그러면 홈 화면의 앱 이름도 그 언어로 바뀌고, 설정 > 앱 > 언어에서 바꾼 것도 게임에 반영된다.
 */
class LanguageStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Lang {
        // 설정 앱에서 정한 앱 언어가 있으면 그것이 가장 최근의 선택
        systemAppLanguage()?.let { lang ->
            if (prefs.getString(KEY, null) != lang.code) prefs.edit().putString(KEY, lang.code).apply()
            return lang
        }
        return Lang.ofCode(prefs.getString(KEY, null)) ?: deviceLanguage()
    }

    fun save(lang: Lang) {
        prefs.edit().putString(KEY, lang.code).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags(lang.code)
        }
    }

    /** Android 13+ 시스템에 등록된 이 앱의 언어 (없거나 지원하지 않으면 null) */
    private fun systemAppLanguage(): Lang? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return null
        if (locales.isEmpty) return null
        return Lang.ofCode(locales[0]?.language)
    }

    /** 폰 언어 설정의 첫 번째 언어 (중국어는 간체·번체 모두 简体中文으로) */
    private fun deviceLanguage(): Lang =
        Lang.forDevice(context.resources.configuration.locales[0]?.language)

    private companion object {
        const val KEY = "language"
    }
}
