package com.tambusrin.gemtower.game

/** 게임이 지원하는 언어. code = 저장·기기 언어 비교에 쓰는 ISO 639-1 코드 */
enum class Lang(val code: String, val nativeName: String) {
    KO("ko", "한국어"),
    EN("en", "English"),
    JA("ja", "日本語"),
    ZH("zh", "简体中文"),
    ;

    companion object {
        /** 기본 언어 (게임 로직·테스트의 기준 언어) */
        val DEFAULT = KO

        /** 기기 언어가 지원 목록에 없을 때 쓰는 언어 */
        val FALLBACK = EN

        fun ofCode(code: String?): Lang? = entries.firstOrNull { it.code == code }

        /** 기기 언어 코드(예: "ja", "zh")에 맞는 언어. 지원하지 않는 언어면 영어 */
        fun forDevice(languageCode: String?): Lang = ofCode(languageCode?.lowercase()) ?: FALLBACK
    }
}

/** 화면에 보이는 문구의 현재 언어. 앱 시작 때 저장된 설정 또는 기기 언어로 정해짐 */
object I18n {
    var lang: Lang = Lang.DEFAULT

    /** 일본어·중국어는 수식어와 이름 사이를 띄우지 않음 (예: 欠けたルビー) */
    fun join(a: String, b: String) = if (lang == Lang.JA || lang == Lang.ZH) a + b else "$a $b"
}

/** 지금 언어의 문구를 고름 */
fun tr(ko: String, en: String, ja: String, zh: String): String = when (I18n.lang) {
    Lang.KO -> ko
    Lang.EN -> en
    Lang.JA -> ja
    Lang.ZH -> zh
}

/** 네 언어의 이름 묶음 (enum 등에 넣어 두고 쓸 때 현재 언어로 꺼냄) */
class Tr(private val ko: String, private val en: String, private val ja: String, private val zh: String) {
    fun get() = tr(ko, en, ja, zh)
    override fun toString() = get()
}
