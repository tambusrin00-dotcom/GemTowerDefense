package com.tambusrin.gemtower.audio

import com.tambusrin.gemtower.game.GemType
import com.tambusrin.gemtower.game.SpecialKind
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 효과음. BGM(DungeonTrack, A 하모닉 마이너)과 어울리도록 음이 있는 소리는 Am 화음 음(A·C·E)만 쓰고,
 * 보석마다 이름에 맞는 음색을 줌.
 *   루비 = 따뜻한 불꽃 · 사파이어 = 맑은 유리와 물방울 · 에메랄드 = 나무 마림바와 거품
 *   토파즈 = 전기 스파크 · 자수정 = 몽환적인 코러스 · 다이아몬드 = 높은 반짝임
 * 특수 보석은 이름 그대로 (서리 첨탑 = 얼음 깨지는 소리, 황금 우상 = 동전, 피의 결정 = 심장 박동 …).
 * 음원 파일 없이 코드로 합성함 (Android 의존성 없음 → 단위 테스트에서 WAV로 미리 들어 볼 수 있음).
 */
object Sfx {
    /** 소리를 바꾸면 올려서 기기에 캐시된 이전 효과음을 버리게 함 */
    const val VERSION = 3
    const val SAMPLE_RATE = 32000

    class Clip internal constructor(val id: Int, val name: String, private val make: () -> ShortArray) {
        fun render(): ShortArray = make()
        override fun toString() = name
    }

    private val list = ArrayList<Clip>()
    private fun clip(name: String, make: () -> ShortArray) = Clip(list.size, name, make).also { list.add(it) }

    val TAP = clip("tap") { tap() }
    val CRIT = clip("crit") { crit() }
    val KILL_GROUND = clip("kill_ground") { killGround() }
    val KILL_FLYING = clip("kill_flying") { killFlying() }
    val BOSS_KILL = clip("boss_kill") { bossKill() }
    private val attacks = GemType.entries.map { t -> clip("attack_${t.name.lowercase()}") { attack(t) } }
    private val places = GemType.entries.map { t -> clip("place_${t.name.lowercase()}") { place(t) } }
    private val combines = GemType.entries.map { t -> clip("combine_${t.name.lowercase()}") { combine(t) } }
    private val specials = SpecialKind.entries.map { k -> clip("special_${k.name.lowercase()}") { special(k) } }

    /** 모든 효과음 (id = 이 목록의 위치) */
    val all: List<Clip> get() = list

    fun attackClip(t: GemType) = attacks[t.ordinal]
    fun placeClip(t: GemType) = places[t.ordinal]
    fun combineClip(t: GemType) = combines[t.ordinal]
    fun specialClip(k: SpecialKind) = specials[k.ordinal]

    private const val SR = SAMPLE_RATE.toDouble()
    private fun hz(midi: Double) = 440.0 * 2.0.pow((midi - 69.0) / 12.0)
    private fun buf(sec: Double) = DoubleArray((sec * SR).toInt())

    // ================================================================ 기본 소리

    /** 버튼·칸을 누를 때: 아주 짧고 부드러운 유리 톡 소리 (A6) */
    private fun tap(): ShortArray {
        val b = buf(0.09)
        bell(b, 0.0, 93.0, 1.0, 0.035, index = 0.6)
        bell(b, 0.0, 81.0, 0.35, 0.03, index = 0.2)
        return finish(b, 0.32)
    }

    /** 공격: 보석 종류마다 Am 화음의 다른 음이라 여러 보석이 함께 쏘면 화음이 됨. 음색도 보석 느낌을 살짝 */
    private fun attack(t: GemType): ShortArray {
        val b = buf(0.14)
        val midi = when (t) {
            GemType.RUBY -> 69.0; GemType.SAPPHIRE -> 76.0; GemType.EMERALD -> 72.0
            GemType.TOPAZ -> 81.0; GemType.AMETHYST -> 64.0; GemType.DIAMOND -> 84.0
        }
        pluck(b, 0.0, midi, 1.0, 0.055, drop = 0.35)
        when (t) {
            GemType.RUBY -> noise(b, 0.0, 0.05, 0.3, 0.002, 0.02, 2500.0, 600.0, mode = LP, seed = 1)
            GemType.SAPPHIRE -> bell(b, 0.0, midi + 12, 0.25, 0.04, index = 0.3)
            GemType.EMERALD -> bubble(b, 0.01, 500.0, 900.0, 0.03, 0.2)
            GemType.TOPAZ -> buzz(b, 0.0, midi - 12, 0.25, 0.03)
            GemType.AMETHYST -> chorus(b, 0.0, midi + 12, 0.2, 0.003, 0.05, detune = 12.0)
            GemType.DIAMOND -> bell(b, 0.0, midi + 12, 0.3, 0.04, index = 0.8, ratio = 3.5)
        }
        noise(b, 0.0, 0.02, 0.2, 0.001, 0.006, 3000.0, 3000.0, mode = BP, seed = midi.toInt())
        return finish(b, 0.38)
    }

    /** 치명타: 칼날처럼 날카로운 '챙' + 묵직한 타격 + 높은 반짝임 (A6·E7). 일반 공격음보다 확실히 튀게 */
    private fun crit(): ShortArray {
        val b = buf(0.4)
        thump(b, 0.0, 52.0, 0.8, 0.06, bend = 3.0)
        noise(b, 0.0, 0.05, 0.6, 0.001, 0.012, 5000.0, 5000.0, mode = HP, seed = 5)
        metal(b, 0.0, 2600.0, 0.6, 0.12)
        bell(b, 0.0, 93.0, 0.7, 0.2, index = 2.5, ratio = 3.5)
        bell(b, 0.03, 100.0, 0.35, 0.15, index = 0.5)
        space(b, 0.15)
        return finish(b, 0.55)
    }

    /**
     * 땅 위의 적이 죽음: 아래로 꺼지는 '뿌웅' + 먼지가 퍽 + 작은 보상 반짝임.
     * 꺼지는 음은 E4 → A2 (Am 화음 음)
     */
    private fun killGround(): ShortArray {
        val b = buf(0.55)
        bubble(b, 0.0, 900.0, 260.0, 0.05, 0.45)
        glide(b, 0.0, hz(64.0), hz(45.0), 0.25, 0.55, 0.14)
        noise(b, 0.0, 0.35, 0.45, 0.005, 0.12, 1500.0, 200.0, mode = LP, seed = 3)
        bell(b, 0.12, 88.0, 0.25, 0.12, index = 0.8)
        space(b, 0.18)
        return finish(b, 0.5)
    }

    /** 날던 적이 죽음: 날갯짓이 파닥 + 휘익 떨어지는 소리 (E6 → A4) + 작은 반짝임 */
    private fun killFlying(): ShortArray {
        val b = buf(0.6)
        crackle(b, 0.0, 0.22, 260.0, 120.0, 0.25, 4, hp = 0.7)
        glide(b, 0.0, hz(88.0), hz(69.0), 0.35, 0.4, 0.2, tremolo = 18.0)
        noise(b, 0.0, 0.4, 0.3, 0.01, 0.15, 2500.0, 600.0, q = 1.5, mode = BP, seed = 6)
        bell(b, 0.15, 93.0, 0.2, 0.12, index = 0.8)
        space(b, 0.2)
        return finish(b, 0.48)
    }

    /** 보스가 죽음: 아래로 꺼지는 긴 신음 → 큰 울림 + Am 화음을 아래에서 위로 훑는 벨 */
    private fun bossKill(): ShortArray {
        val b = buf(1.9)
        glide(b, 0.0, hz(57.0), hz(33.0), 0.6, 0.6, 0.35, tremolo = 11.0)
        buzz(b, 0.0, 45.0, 0.25, 0.3, tremolo = 11.0)
        thump(b, 0.3, 33.0, 1.0, 0.45)
        noise(b, 0.3, 0.6, 0.4, 0.002, 0.12, 1500.0, 200.0, mode = LP, seed = 9)
        doubleArrayOf(69.0, 72.0, 76.0, 81.0, 84.0).forEachIndexed { i, m -> bell(b, 0.35 + i * 0.06, m, 0.6, 0.6, index = 1.2) }
        space(b, 0.3)
        return finish(b, 0.85)
    }

    // ================================================================ 보석 종류별 음색

    /** 이 보석 종류의 악기로 한 음 */
    private fun voice(b: DoubleArray, t: GemType, start: Double, midi: Double, vel: Double, seed: Int) {
        when (t) {
            // 루비: 따뜻하고 둥근 전자 피아노 + 타닥이는 불티
            GemType.RUBY -> {
                bell(b, start, midi, vel, 0.35, index = 0.8)
                crackle(b, start, 0.25, 40.0, 10.0, vel * 0.3, seed, hp = 0.6)
            }
            // 사파이어: 맑은 유리 (배음이 길게 남음)
            GemType.SAPPHIRE -> {
                bell(b, start, midi, vel * 0.8, 0.5, index = 0.5)
                bell(b, start, midi + 12, vel * 0.35, 0.6, index = 0.2)
                bell(b, start, midi + 24, vel * 0.15, 0.4, index = 0.1)
            }
            // 에메랄드: 나무 마림바
            GemType.EMERALD -> marimba(b, start, midi, vel, 0.3)
            // 토파즈: 지지직 전기가 섞인 밝은 소리
            GemType.TOPAZ -> {
                buzz(b, start, midi, vel * 0.5, 0.16, tremolo = 28.0)
                bell(b, start, midi + 12, vel * 0.5, 0.18, index = 1.5)
            }
            // 자수정: 살짝 어긋난 여러 음이 겹친 몽환적인 코러스
            GemType.AMETHYST -> chorus(b, start, midi, vel, 0.02, 0.45, detune = 9.0, vibrato = 5.0)
            // 다이아몬드: 한 옥타브 위의 반짝이는 벨
            GemType.DIAMOND -> {
                bell(b, start, midi + 12, vel, 0.3, index = 1.2)
                bell(b, start, midi + 24, vel * 0.35, 0.15, index = 0.3, ratio = 3.5)
            }
        }
    }

    /** 놓을 때 두 음 (종류마다 음역과 음정이 다름) */
    private fun placeNotes(t: GemType) = when (t) {
        GemType.RUBY -> 69.0 to 76.0       // A4 → E5
        GemType.SAPPHIRE -> 76.0 to 81.0   // E5 → A5
        GemType.EMERALD -> 72.0 to 76.0    // C5 → E5
        GemType.TOPAZ -> 81.0 to 84.0      // A5 → C6
        GemType.AMETHYST -> 64.0 to 72.0   // E4 → C5
        GemType.DIAMOND -> 81.0 to 88.0    // A5 → E6
    }

    /** 보석 배치: 낮은 '톡' + 이 보석의 악기로 두 음 + 이름에 맞는 효과 */
    private fun place(t: GemType): ShortArray {
        val b = buf(0.8)
        thump(b, 0.0, 45.0, 0.4, 0.05)
        val (n1, n2) = placeNotes(t)
        voice(b, t, 0.0, n1, 0.8, 11)
        voice(b, t, 0.07, n2, 0.7, 12)
        when (t) {
            GemType.RUBY -> noise(b, 0.0, 0.3, 0.35, 0.03, 0.1, 300.0, 2200.0, mode = LP, seed = 21)       // 불꽃이 확 일어남
            GemType.SAPPHIRE -> bubble(b, 0.03, 500.0, 1200.0, 0.06, 0.35)                                  // 물방울 '퐁'
            GemType.EMERALD -> { bubble(b, 0.1, 350.0, 700.0, 0.05, 0.25); bubble(b, 0.18, 450.0, 900.0, 0.04, 0.2) }
            GemType.TOPAZ -> crackle(b, 0.0, 0.18, 220.0, 60.0, 0.45, 23, hp = 0.9)                         // 전기 튀는 소리
            GemType.AMETHYST -> noise(b, 0.0, 0.5, 0.18, 0.2, 0.15, 3000.0, 6000.0, mode = HP, seed = 24)   // 신비로운 숨결
            GemType.DIAMOND -> coins(b, 0.05, 4, 0.25, 0.25, 25, low = 3500.0, high = 6000.0)               // 반짝반짝
        }
        space(b, 0.22)
        return finish(b, 0.7)
    }

    /** 합성: 위로 차오르는 바람 + 이 보석의 악기로 Am 화음을 빠르게 올라감 + 마지막에 높은 음 */
    private fun combine(t: GemType): ShortArray {
        val b = buf(1.2)
        noise(b, 0.0, 0.35, 0.35, 0.25, 0.08, 400.0, 4500.0, q = 1.5, mode = BP, seed = 31)
        val base = if (t == GemType.AMETHYST) 64.0 else 69.0
        val steps = doubleArrayOf(0.0, 3.0, 7.0, 12.0)
        steps.forEachIndexed { i, s -> voice(b, t, 0.12 + i * 0.055, base + s, 0.55 + 0.1 * i, 40 + i) }
        voice(b, t, 0.12 + 4 * 0.055, base + 19.0, 0.9, 49)
        thump(b, 0.34, 45.0, 0.5, 0.08)
        when (t) {
            GemType.RUBY -> noise(b, 0.34, 0.5, 0.35, 0.01, 0.15, 2500.0, 300.0, mode = LP, seed = 32)
            GemType.SAPPHIRE -> { bubble(b, 0.36, 600.0, 1300.0, 0.05, 0.3); bubble(b, 0.45, 800.0, 1600.0, 0.04, 0.2) }
            GemType.EMERALD -> repeat(4) { bubble(b, 0.36 + it * 0.07, 350.0 + it * 120, 800.0 + it * 150, 0.04, 0.2) }
            GemType.TOPAZ -> crackle(b, 0.34, 0.3, 300.0, 30.0, 0.5, 33, hp = 0.9)
            GemType.AMETHYST -> chorus(b, 0.34, base + 12, 0.35, 0.05, 0.6, detune = 14.0, vibrato = 4.0)
            GemType.DIAMOND -> coins(b, 0.34, 6, 0.35, 0.3, 34, low = 3500.0, high = 6500.0)
        }
        space(b, 0.3)
        return finish(b, 0.8)
    }

    // ================================================================ 특수 보석 (이름에 맞는 소리)

    private fun special(k: SpecialKind): ShortArray = when (k) {
        // 서리 첨탑: 차가운 바람 + 얼음 갈라지는 소리 + 유리 벨
        SpecialKind.FROST_SPIRE -> render(1.3, 0.85) { b ->
            noise(b, 0.0, 0.6, 0.25, 0.01, 0.25, 7000.0, 3000.0, mode = HP, seed = 101)
            crackle(b, 0.0, 0.6, 70.0, 15.0, 0.5, 102, hp = 0.95)
            bell(b, 0.02, 88.0, 0.7, 0.6, index = 0.8, ratio = 3.5)
            bell(b, 0.1, 93.0, 0.5, 0.7, index = 0.8, ratio = 3.5)
            bell(b, 0.18, 84.0, 0.4, 0.8, index = 0.5)
            space(b, 0.3)
        }
        // 맹독 송곳니: '콱' 두 번 무는 소리 + 독이 쉭 + 보글보글
        SpecialKind.VENOM_FANG -> render(1.1, 0.85) { b ->
            pluck(b, 0.0, 76.0, 0.9, 0.05, drop = 0.8)
            pluck(b, 0.08, 76.0, 0.8, 0.05, drop = 0.8)
            noise(b, 0.1, 0.5, 0.35, 0.02, 0.2, 3500.0, 5000.0, mode = HP, seed = 111)
            bubbles(b, 0.2, 0.6, 6, 180.0, 450.0, 0.35, 112)
            chorus(b, 0.1, 64.0, 0.3, 0.02, 0.5, detune = 25.0)
            space(b, 0.2)
        }
        // 태양 폭발핵: 펑 터지는 폭발 + 밝은 화음 + 불티
        SpecialKind.SUNBURST_CORE -> render(1.4, 0.9) { b ->
            thump(b, 0.0, 33.0, 1.0, 0.4)
            noise(b, 0.0, 0.9, 0.9, 0.002, 0.35, 6000.0, 300.0, mode = LP, seed = 121)
            for (m in doubleArrayOf(81.0, 84.0, 88.0)) bell(b, 0.05, m, 0.4, 0.7, index = 1.5)
            crackle(b, 0.05, 0.6, 50.0, 5.0, 0.3, 122, hp = 0.6)
            space(b, 0.3)
        }
        // 공허의 눈: 아래로 꺼지는 어두운 울림 + 기분 나쁘게 떨리는 높은 음
        SpecialKind.VOID_EYE -> render(1.5, 0.85) { b ->
            chorus(b, 0.0, 45.0, 0.6, 0.4, 0.6, detune = 10.0)
            chorus(b, 0.0, 52.0, 0.45, 0.4, 0.6, detune = 10.0)
            glide(b, 0.1, hz(88.0), hz(76.0), 0.9, 0.25, 0.6, tremolo = 9.0)
            noise(b, 0.0, 0.8, 0.3, 0.4, 0.2, 200.0, 2000.0, mode = LP, seed = 131)
            space(b, 0.35)
        }
        // 폭풍 첨탑: 휘몰아치는 바람 + 번개 튀는 소리
        SpecialKind.STORM_SPIRE -> render(1.3, 0.85) { b ->
            noise(b, 0.0, 1.1, 0.6, 0.15, 0.5, 300.0, 2500.0, q = 2.0, mode = BP, seed = 141)
            crackle(b, 0.1, 0.5, 90.0, 20.0, 0.5, 142, hp = 0.9)
            buzz(b, 0.3, 57.0, 0.5, 0.12, tremolo = 35.0)
            bell(b, 0.35, 81.0, 0.4, 0.4, index = 1.5)
            space(b, 0.25)
        }
        // 황금 우상: 짤랑짤랑 동전 + 금빛 벨
        SpecialKind.GOLDEN_IDOL -> render(1.3, 0.85) { b ->
            coins(b, 0.0, 10, 0.6, 0.6, 151)
            bell(b, 0.0, 84.0, 0.7, 0.8, index = 1.0)
            bell(b, 0.08, 88.0, 0.5, 0.8, index = 1.0)
            space(b, 0.25)
        }
        // 수정 감옥: '철컥' 닫히는 문 + 수정 화음
        SpecialKind.CRYSTAL_PRISON -> render(1.5, 0.85) { b ->
            thump(b, 0.0, 40.0, 0.7, 0.12)
            metal(b, 0.0, hz(81.0), 0.6, 0.9)
            for (m in doubleArrayOf(81.0, 84.0, 88.0)) bell(b, 0.0, m, 0.5, 1.0, index = 1.2, ratio = 3.5)
            crackle(b, 0.0, 0.12, 200.0, 50.0, 0.4, 161, hp = 0.9)
            space(b, 0.3)
        }
        // 피의 결정: 두근두근 심장 박동 두 번 + 어두운 벨
        SpecialKind.BLOOD_STONE -> render(1.5, 0.85) { b ->
            for (s in doubleArrayOf(0.0, 0.75)) {
                thump(b, s, 33.0, 1.0, 0.12, bend = 0.6)
                thump(b, s + 0.18, 33.0, 0.75, 0.12, bend = 0.6)
            }
            chorus(b, 0.0, 57.0, 0.4, 0.05, 1.0, detune = 6.0)
            bell(b, 0.05, 69.0, 0.4, 0.9, index = 0.6)
            space(b, 0.2)
        }
        // 물보라 첨탑: 촤악 물 튀는 소리 + 물방울
        SpecialKind.SPRAY_SPIRE -> render(1.1, 0.85) { b ->
            noise(b, 0.0, 0.4, 0.6, 0.005, 0.12, 1500.0, 4000.0, q = 1.0, mode = BP, seed = 171)
            bubbles(b, 0.05, 0.7, 12, 400.0, 1500.0, 0.4, 172)
            bell(b, 0.0, 76.0, 0.4, 0.4, index = 0.6)
            space(b, 0.25)
        }
        // 성운 포대: 쿵 하는 포격 + 우주처럼 퍼지는 화음
        SpecialKind.NEBULA_CANNON -> render(1.7, 0.9) { b ->
            thump(b, 0.0, 28.0, 1.0, 0.5)
            noise(b, 0.0, 0.8, 0.8, 0.002, 0.3, 2500.0, 150.0, mode = LP, seed = 181)
            for (m in doubleArrayOf(69.0, 76.0, 81.0)) chorus(b, 0.15, m, 0.3, 0.3, 0.8, detune = 8.0, vibrato = 3.0)
            bell(b, 0.4, 93.0, 0.3, 0.6, index = 0.5)
            space(b, 0.4)
        }
        // 역병 군주: 낮게 끓어오르는 거품 + 불길한 낮은 화음
        SpecialKind.PLAGUE_LORD -> render(1.5, 0.85) { b ->
            bubbles(b, 0.0, 1.0, 14, 80.0, 250.0, 0.6, 191)
            chorus(b, 0.0, 45.0, 0.5, 0.3, 0.9, detune = 20.0)
            chorus(b, 0.0, 52.0, 0.4, 0.3, 0.9, detune = 20.0)
            noise(b, 0.0, 0.8, 0.15, 0.2, 0.3, 4000.0, 4000.0, mode = HP, seed = 192)
            space(b, 0.25)
        }
        // 천둥 망치: '쾅' 금속 타격 + 번쩍 + 우르릉
        SpecialKind.THUNDER_HAMMER -> render(1.6, 0.9) { b ->
            metal(b, 0.0, hz(57.0), 0.9, 0.5)
            thump(b, 0.0, 36.0, 0.8, 0.2)
            crackle(b, 0.02, 0.15, 300.0, 100.0, 0.7, 201, hp = 0.7)
            noise(b, 0.0, 1.4, 0.6, 0.05, 0.6, 800.0, 120.0, mode = LP, seed = 202)
            space(b, 0.25)
        }
        // 별의 심장: 쏟아지는 별빛 + 따뜻한 두근거림
        SpecialKind.STAR_HEART -> render(1.5, 0.85) { b ->
            val notes = doubleArrayOf(81.0, 84.0, 88.0, 93.0, 96.0, 93.0, 88.0, 84.0, 88.0, 93.0)
            notes.forEachIndexed { i, m -> bell(b, i * 0.05, m, 0.35, 0.4, index = 0.5) }
            thump(b, 0.0, 40.0, 0.5, 0.1)
            thump(b, 0.2, 40.0, 0.4, 0.1)
            chorus(b, 0.0, 69.0, 0.3, 0.1, 1.0, detune = 6.0)
            space(b, 0.35)
        }
        // 혼돈의 균열: 마구 일그러지는 소리 + 공간이 찢어지는 소리
        SpecialKind.CHAOS_RIFT -> render(1.4, 0.85) { b ->
            chaos(b, 0.0, 69.0, 0.5, 1.0)
            noise(b, 0.0, 0.6, 0.5, 0.01, 0.4, 4000.0, 200.0, q = 3.0, mode = BP, seed = 221)
            crackle(b, 0.1, 0.6, 60.0, 20.0, 0.35, 222, hp = 0.8)
            space(b, 0.3)
        }
        // 화산의 심장: 땅 울림 + 분출 + 용암 튀는 소리
        SpecialKind.VOLCANO_HEART -> render(1.7, 0.9) { b ->
            thump(b, 0.0, 26.0, 1.0, 0.7)
            noise(b, 0.0, 1.2, 0.8, 0.15, 0.5, 200.0, 3000.0, mode = LP, seed = 231)
            crackle(b, 0.1, 1.0, 120.0, 20.0, 0.5, 232, hp = 0.5)
            for (m in doubleArrayOf(57.0, 64.0, 69.0)) bell(b, 0.2, m, 0.3, 1.0, index = 1.0)
            space(b, 0.25)
        }
        // 심연의 해일: 밀려왔다 빠지는 큰 파도 + 깊은 울림
        SpecialKind.ABYSS_TIDE -> render(1.9, 0.85) { b ->
            noise(b, 0.0, 1.6, 0.8, 0.5, 0.5, 150.0, 1200.0, mode = LP, seed = 241)
            noise(b, 0.3, 0.9, 0.3, 0.3, 0.3, 2000.0, 600.0, mode = BP, seed = 242)
            chorus(b, 0.0, 45.0, 0.5, 0.4, 1.0, detune = 10.0)
            bubbles(b, 0.6, 0.8, 5, 200.0, 600.0, 0.25, 243)
            space(b, 0.35)
        }
        // 맹독 세계수: 나무 마림바 화음 + 잎사귀 사락 + 독 거품
        SpecialKind.WORLD_TREE -> render(1.3, 0.85) { b ->
            doubleArrayOf(64.0, 69.0, 72.0, 76.0).forEachIndexed { i, m -> marimba(b, i * 0.05, m, 0.6, 0.45) }
            crackle(b, 0.0, 0.7, 400.0, 150.0, 0.18, 251, hp = 0.95)
            bubbles(b, 0.25, 0.6, 5, 200.0, 500.0, 0.3, 252)
            space(b, 0.25)
        }
        // 천공의 화살: 휙 날아가는 바람 + '탁' 꽂힘 + 높은 벨
        SpecialKind.SKY_ARROW -> render(1.1, 0.85) { b ->
            noise(b, 0.0, 0.3, 0.7, 0.2, 0.05, 800.0, 6000.0, q = 4.0, mode = BP, seed = 261)
            pluck(b, 0.3, 57.0, 0.8, 0.04, drop = 1.5)
            metal(b, 0.3, 900.0, 0.3, 0.15)
            bell(b, 0.32, 93.0, 0.5, 0.5, index = 1.0)
            space(b, 0.25)
        }
        // 절대영도: 아래로 미끄러지는 얼음 유리 + 쩍쩍 얼어붙는 소리 + 차가운 공기
        SpecialKind.ABSOLUTE_ZERO -> render(1.9, 0.9) { b ->
            doubleArrayOf(96.0, 93.0, 88.0, 84.0, 81.0, 76.0).forEachIndexed { i, m ->
                bell(b, i * 0.06, m, 0.45, 0.5, index = 2.0, ratio = 3.5)
            }
            crackle(b, 0.0, 1.0, 100.0, 10.0, 0.5, 271, hp = 0.95)
            noise(b, 0.0, 1.4, 0.2, 0.3, 0.8, 5000.0, 5000.0, mode = HP, seed = 272)
            chorus(b, 0.3, 57.0, 0.3, 0.3, 1.2, detune = 4.0)
            space(b, 0.35)
        }
        // 뇌신의 심판: 하늘이 갈라지는 번개 + 긴 천둥 + 웅장한 화음
        SpecialKind.THUNDER_GOD -> render(1.95, 0.95) { b ->
            crackle(b, 0.0, 0.12, 500.0, 200.0, 1.0, 281, hp = 0.6)
            thump(b, 0.0, 30.0, 1.0, 0.6)
            noise(b, 0.0, 1.8, 0.9, 0.03, 0.9, 1000.0, 80.0, mode = LP, seed = 282)
            for (m in doubleArrayOf(57.0, 60.0, 64.0, 69.0)) chorus(b, 0.2, m, 0.3, 0.3, 1.2, detune = 7.0, vibrato = 4.0)
            bell(b, 0.3, 81.0, 0.4, 1.0, index = 1.2)
            space(b, 0.35)
        }
        // 황금 사신: 낫이 휙 + 칼날이 울림 + 동전
        SpecialKind.GOLDEN_REAPER -> render(1.5, 0.85) { b ->
            noise(b, 0.0, 0.35, 0.6, 0.15, 0.1, 3000.0, 600.0, q = 3.0, mode = BP, seed = 291)
            metal(b, 0.33, 1400.0, 0.5, 0.4)
            coins(b, 0.35, 8, 0.5, 0.5, 292)
            chorus(b, 0.0, 45.0, 0.4, 0.2, 0.9, detune = 8.0)
            space(b, 0.25)
        }
        // 우라늄: 점점 빨라지는 가이거 계수기 + 낮은 웅웅거림
        SpecialKind.URANIUM -> render(1.7, 0.85) { b ->
            crackle(b, 0.0, 1.3, 8.0, 120.0, 0.9, 301, hp = 0.8)
            buzz(b, 0.0, 45.0, 0.25, 1.0)
            glide(b, 0.2, hz(81.0), hz(88.0), 0.8, 0.2, 0.5, tremolo = 6.0)
            space(b, 0.2)
        }
    }

    private inline fun render(sec: Double, peak: Double, draw: (DoubleArray) -> Unit): ShortArray {
        val b = buf(sec)
        draw(b)
        return finish(b, peak)
    }

    // ================================================================ 음색 재료

    /** 전자 피아노/벨 (FM). ratio가 정수가 아니면 유리·금속처럼 맑고 차가운 소리 */
    private fun bell(b: DoubleArray, start: Double, midi: Double, vel: Double, decay: Double, index: Double = 1.5, ratio: Double = 1.0) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.002) * exp(-t / decay)
            if (t > 0.01 && env < 1e-4) break
            val mod = index * exp(-t / (decay * 0.35)) * sin(2 * PI * f * ratio * t)
            val v = sin(2 * PI * f * t + mod) + 0.18 * sin(2 * PI * f * 4.0 * t) * exp(-t / (decay * 0.25))
            b[s0 + k] += vel * env * v
        }
    }

    /** 플럭: 사인 + 배음, 시작할 때 음이 살짝 높았다가 제자리로 */
    private fun pluck(b: DoubleArray, start: Double, midi: Double, vel: Double, decay: Double, drop: Double) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        var ph = 0.0
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.001) * exp(-t / decay)
            if (t > 0.01 && env < 1e-4) break
            ph += 2 * PI * f * (1.0 + drop * exp(-t / 0.012)) / SR
            val v = 0.75 * sin(ph) + 0.3 * sin(2 * ph) * exp(-t / (decay * 0.4)) + 0.12 * sin(3 * ph) * exp(-t / (decay * 0.25))
            b[s0 + k] += vel * env * v
        }
    }

    /** 마림바: 기본음 + 빨리 사라지는 높은 배음(약 4배) → 나무를 두드리는 소리 */
    private fun marimba(b: DoubleArray, start: Double, midi: Double, vel: Double, decay: Double) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.001) * exp(-t / decay)
            if (t > 0.01 && env < 1e-4) break
            val v = sin(2 * PI * f * t) + 0.5 * sin(2 * PI * f * 3.93 * t) * exp(-t / 0.03) + 0.2 * sin(2 * PI * f * 9.2 * t) * exp(-t / 0.008)
            b[s0 + k] += vel * env * v
        }
    }

    /** 낮게 '쿵': 음이 내려가는 사인 (BGM 킥과 같은 방식) */
    private fun thump(b: DoubleArray, start: Double, midi: Double, vel: Double, decay: Double, bend: Double = 1.5) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        var ph = 0.0
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.002) * exp(-t / decay)
            if (t > 0.01 && env < 1e-4) break
            ph += 2 * PI * f * (1.0 + bend * exp(-t / 0.02)) / SR
            b[s0 + k] += vel * env * sin(ph)
        }
    }

    /** 살짝 어긋난 사인 3개를 겹친 코러스 (몽환적·웅장한 소리). attack 동안 천천히 커짐 */
    private fun chorus(
        b: DoubleArray, start: Double, midi: Double, vel: Double, attack: Double, decay: Double,
        detune: Double = 8.0, vibrato: Double = 0.0,
    ) {
        val f = hz(midi)
        val ratios = doubleArrayOf(1.0, 2.0.pow(detune / 1200), 2.0.pow(-detune / 1200))
        val ph = DoubleArray(3)
        val s0 = (start * SR).toInt()
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = if (t < attack) t / attack else exp(-(t - attack) / decay)
            if (t > attack + 0.01 && env < 1e-4) break
            val vib = 1.0 + 0.004 * sin(2 * PI * vibrato * t)
            var v = 0.0
            for (i in 0 until 3) {
                ph[i] += 2 * PI * f * ratios[i] * vib / SR
                v += sin(ph[i]) + 0.25 * sin(2 * ph[i])
            }
            b[s0 + k] += vel * env * v / 3
        }
    }

    /** 홀수 배음 위주의 '지지직' 전기 소리. tremolo가 있으면 빠르게 떨림 */
    private fun buzz(b: DoubleArray, start: Double, midi: Double, vel: Double, decay: Double, tremolo: Double = 0.0) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.002) * exp(-t / decay)
            if (t > 0.01 && env < 1e-4) break
            var v = 0.0
            var n = 1
            while (n <= 9) { v += sin(2 * PI * f * n * t) / n; n += 2 }
            val trem = if (tremolo > 0) 0.6 + 0.4 * sin(2 * PI * tremolo * t) else 1.0
            b[s0 + k] += vel * env * trem * v * 0.6
        }
    }

    /** 금속을 때린 소리 (배음이 정수배가 아님) */
    private fun metal(b: DoubleArray, start: Double, f: Double, vel: Double, decay: Double) {
        val ratios = doubleArrayOf(1.0, 2.76, 5.40, 8.93, 13.34)
        val amps = doubleArrayOf(1.0, 0.6, 0.4, 0.25, 0.15)
        val s0 = (start * SR).toInt()
        for (k in 0 until b.size - s0) {
            val t = k / SR
            if (t > decay * 8) break
            var v = 0.0
            for (i in ratios.indices) {
                if (f * ratios[i] > SR * 0.45) continue
                v += amps[i] * sin(2 * PI * f * ratios[i] * t) * exp(-t / (decay / (1 + i * 0.6)))
            }
            b[s0 + k] += vel * min(1.0, t / 0.001) * v * 0.5
        }
    }

    /** 짤랑이는 동전: 높은 금속음을 여기저기 흩뿌림 */
    private fun coins(b: DoubleArray, start: Double, count: Int, span: Double, vel: Double, seed: Int, low: Double = 1800.0, high: Double = 4200.0) {
        val r = Random(seed)
        repeat(count) {
            metal(b, start + r.nextDouble() * span, low + r.nextDouble() * (high - low), vel * (0.5 + 0.5 * r.nextDouble()), 0.06 + r.nextDouble() * 0.08)
        }
    }

    /** 물방울: 음이 빠르게 올라가는 짧은 사인 */
    private fun bubble(b: DoubleArray, start: Double, f0: Double, f1: Double, dur: Double, vel: Double) {
        val s0 = (start * SR).toInt()
        var ph = 0.0
        val n = min((dur * 3 * SR).toInt(), b.size - s0)
        for (k in 0 until n) {
            val t = k / SR
            val f = f0 * (f1 / f0).pow(min(1.0, t / dur))
            ph += 2 * PI * f / SR
            b[s0 + k] += vel * min(1.0, t / 0.003) * exp(-t / (dur * 0.6)) * sin(ph)
        }
    }

    private fun bubbles(b: DoubleArray, start: Double, span: Double, count: Int, low: Double, high: Double, vel: Double, seed: Int) {
        val r = Random(seed)
        repeat(count) {
            val f0 = low + r.nextDouble() * (high - low)
            bubble(b, start + r.nextDouble() * span, f0, f0 * (1.6 + r.nextDouble()), 0.03 + r.nextDouble() * 0.04, vel * (0.4 + 0.6 * r.nextDouble()))
        }
    }

    /** 음이 미끄러지듯 바뀌는 사인 (tremolo가 있으면 떨림) */
    private fun glide(b: DoubleArray, start: Double, f0: Double, f1: Double, dur: Double, vel: Double, decay: Double, tremolo: Double = 0.0) {
        val s0 = (start * SR).toInt()
        var ph = 0.0
        for (k in 0 until b.size - s0) {
            val t = k / SR
            val env = min(1.0, t / 0.02) * exp(-t / decay)
            if (t > 0.03 && env < 1e-4) break
            ph += 2 * PI * f0 * (f1 / f0).pow(min(1.0, t / dur)) / SR
            val trem = if (tremolo > 0) 0.7 + 0.3 * sin(2 * PI * tremolo * t) else 1.0
            b[s0 + k] += vel * env * trem * sin(ph)
        }
    }

    /** 혼돈: 음높이가 불규칙하게 흔들리는 FM */
    private fun chaos(b: DoubleArray, start: Double, midi: Double, vel: Double, dur: Double) {
        val f = hz(midi)
        val s0 = (start * SR).toInt()
        var ph = 0.0
        var mph = 0.0
        val n = min((dur * SR).toInt(), b.size - s0)
        for (k in 0 until n) {
            val t = k / SR
            val wob = 1.0 + 0.3 * sin(2 * PI * 7.0 * t) * sin(2 * PI * 1.3 * t)
            ph += 2 * PI * f * wob / SR
            mph += 2 * PI * f * 1.41 * wob / SR
            val env = min(1.0, t / 0.01) * exp(-t / (dur * 0.4))
            b[s0 + k] += vel * env * sin(ph + 3.0 * exp(-t / 0.3) * sin(mph))
        }
    }

    /**
     * 타닥타닥 튀는 소리: 아주 짧은 잡음 덩어리를 무작위로. rate0 → rate1 (초당 개수)로 빈도가 바뀜.
     * hp가 클수록 높고 날카로움 (0~1)
     */
    private fun crackle(b: DoubleArray, start: Double, len: Double, rate0: Double, rate1: Double, vel: Double, seed: Int, hp: Double) {
        val r = Random(seed)
        val s0 = (start * SR).toInt()
        val n = min((len * SR).toInt(), b.size - s0)
        var env = 0.0
        var amp = 0.0
        var prev = 0.0
        val fall = exp(-1.0 / (0.0025 * SR))
        for (k in 0 until n) {
            val p = k.toDouble() / n
            val rate = rate0 + (rate1 - rate0) * p
            if (r.nextDouble() < rate / SR) {
                env = 1.0
                amp = vel * (0.3 + 0.7 * r.nextDouble()) * (1.0 - 0.6 * p)
            }
            val x = r.nextDouble() * 2 - 1
            val y = x - hp * prev   // 높을수록 낮은 소리를 더 깎음
            prev = x
            b[s0 + k] += amp * env * y
            env *= fall
        }
    }

    private const val LP = 0
    private const val BP = 1
    private const val HP = 2

    /** 걸러 낸 잡음 (바람·불·물·폭발). 필터 주파수가 f0 → f1로 바뀜 */
    private fun noise(
        b: DoubleArray, start: Double, len: Double, vel: Double, attack: Double, decay: Double,
        f0: Double, f1: Double, q: Double = 0.7, mode: Int = LP, seed: Int,
    ) {
        val r = Random(seed)
        val s0 = (start * SR).toInt()
        val n = min((len * SR).toInt(), b.size - s0)
        val k = 1.0 / q
        var ic1 = 0.0
        var ic2 = 0.0
        for (i in 0 until n) {
            val t = i / SR
            val fc = min(f0 * (f1 / f0).pow(t / len), SR * 0.45)
            // TPT 상태 변수 필터 (주파수를 바꿔도 안정적)
            val g = tan(PI * fc / SR)
            val a1 = 1.0 / (1.0 + g * (g + k))
            val a2 = g * a1
            val a3 = g * a2
            val x = r.nextDouble() * 2 - 1
            val v3 = x - ic2
            val v1 = a1 * ic1 + a2 * v3
            val v2 = ic2 + a2 * ic1 + a3 * v3
            ic1 = 2 * v1 - ic1
            ic2 = 2 * v2 - ic2
            val y = when (mode) { LP -> v2; BP -> v1 * 1.5; else -> x - k * v1 - v2 }
            val env = (if (t < attack) t / attack else exp(-(t - attack) / decay)) * (if (i > n - 160) (n - i) / 160.0 else 1.0)
            b[s0 + i] += vel * env * y
        }
    }

    /** BGM의 리버브처럼 살짝 울리는 공간감 (짧은 콤 필터 3개) */
    private fun space(b: DoubleArray, wet: Double) {
        val delays = intArrayOf((0.031 * SR).toInt(), (0.043 * SR).toInt(), (0.057 * SR).toInt())
        val out = DoubleArray(b.size)
        for (d in delays) {
            val line = DoubleArray(b.size)
            for (i in b.indices) {
                line[i] = b[i] + (if (i >= d) 0.55 * line[i - d] else 0.0)
                out[i] += if (i >= d) line[i - d] else 0.0
            }
        }
        for (i in b.indices) b[i] += wet * out[i] / delays.size
    }

    /** 최대 크기를 맞추고, 부드럽게 눌러 찌그러짐을 막고, 끝을 0으로 줄여 '틱' 소리를 없앰 */
    private fun finish(b: DoubleArray, peak: Double): ShortArray {
        val max = b.maxOf { abs(it) }.coerceAtLeast(1e-9)
        val fade = (0.03 * SR).toInt()
        return ShortArray(b.size) { i ->
            var v = tanh(b[i] / max * 1.2) / tanh(1.2) * peak
            if (i >= b.size - fade) v *= (b.size - i).toDouble() / fade
            (v * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    /** 모노 16비트 WAV 파일 내용 (SoundPool이 읽는 형식) */
    fun wav(pcm: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val buf = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray()).putInt(pcm.size * 2)
        for (s in pcm) buf.putShort(s)
        return buf.array()
    }
}
