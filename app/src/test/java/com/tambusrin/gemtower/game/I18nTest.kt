package com.tambusrin.gemtower.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class I18nTest {

    @After
    fun resetLanguage() {
        I18n.lang = Lang.DEFAULT
    }

    @Test
    fun defaultIsKorean() {
        assertEquals(Lang.KO, Lang.DEFAULT)
        assertEquals("루비", GemType.RUBY.label)
    }

    @Test
    fun deviceLanguageMapping() {
        assertEquals(Lang.KO, Lang.forDevice("ko"))
        assertEquals(Lang.EN, Lang.forDevice("en"))
        assertEquals(Lang.JA, Lang.forDevice("ja"))
        assertEquals(Lang.ZH, Lang.forDevice("zh"))
        // 지원하지 않는 언어나 알 수 없으면 영어
        assertEquals(Lang.EN, Lang.forDevice("fr"))
        assertEquals(Lang.EN, Lang.forDevice(null))
    }

    @Test
    fun namesFollowLanguage() {
        I18n.lang = Lang.EN
        assertEquals("Flawless Sapphire", GemKey(GemType.SAPPHIRE, GemQuality.FLAWLESS).toString())
        assertEquals("Absolute Zero", SpecialKind.ABSOLUTE_ZERO.label)
        I18n.lang = Lang.JA
        assertEquals("無傷のサファイア", GemDB.stats(GemType.SAPPHIRE, GemQuality.FLAWLESS).name)
        I18n.lang = Lang.ZH
        assertEquals("铀", SpecialKind.URANIUM.label)
    }

    @Test
    fun everySpecialHasTranslatedNameAndDescription() {
        for (lang in Lang.entries) {
            I18n.lang = lang
            for (k in SpecialKind.entries) {
                val s = GemDB.special(k)
                assertTrue(s.name.isNotBlank())
                assertTrue(s.desc.isNotBlank())
                if (lang != Lang.KO) assertFalse("$lang $k: ${s.desc}", s.desc.any { it in '가'..'힣' })
            }
            // 모든 수치 설명 줄이 형식 오류 없이 만들어짐
            for (k in SpecialKind.entries) GemDB.describe(GemDB.special(k, 2))
            for (t in GemType.entries) GemDB.describe(GemDB.stats(t, GemQuality.PERFECT))
        }
    }

    @Test
    fun damageUnitsPerLanguage() {
        assertEquals("1.50만", Leaderboard.formatDamage(15000.0))
        I18n.lang = Lang.EN
        assertEquals("15.00K", Leaderboard.formatDamage(15000.0))
        assertEquals("2.50M", Leaderboard.formatDamage(2.5e6))
        I18n.lang = Lang.JA
        assertEquals("1.50万", Leaderboard.formatDamage(15000.0))
        I18n.lang = Lang.ZH
        assertEquals("3.00亿", Leaderboard.formatDamage(3e8))
    }

    @Test
    fun refreshTextsRenamesPlacedGems() {
        val g = Game(Random(1), routeRng = null)
        val c = Cell(18, 18)
        val t = g.placeGem(c, GemType.RUBY, GemQuality.CHIPPED)
        assertEquals("깨진 루비", t.stats.name)
        I18n.lang = Lang.EN
        g.refreshTexts()
        assertEquals("Chipped Ruby", t.stats.name)
    }
}
