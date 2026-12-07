package com.tambusrin.gemtower

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import com.tambusrin.gemtower.audio.Sfx
import com.tambusrin.gemtower.game.GameSounds
import com.tambusrin.gemtower.game.GemQuality
import com.tambusrin.gemtower.game.GemType
import com.tambusrin.gemtower.game.SpecialKind
import java.io.File
import kotlin.math.pow

/**
 * 효과음 재생. 소리는 Sfx로 합성해 백업 제외 내부 저장소에 WAV로 캐시하고(처음 한 번, 백그라운드) SoundPool로 재생.
 * 음량은 기기에 저장됨 (0 = 끔).
 */
class SoundPlayer(context: Context) : GameSounds {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val dir = File(context.noBackupFilesDir, "sfx_v${Sfx.VERSION}")

    /** 효과음 음량 0~1 */
    var volume: Float = prefs.getFloat(KEY_VOLUME, 0.8f).coerceIn(0f, 1f)
        set(v) {
            field = v.coerceIn(0f, 1f)
            prefs.edit().putFloat(KEY_VOLUME, field).apply()
        }

    private val pool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    /** 소리 → SoundPool id (불러오기가 끝난 것만) */
    private val ids = arrayOfNulls<Int>(Sfx.all.size)
    private val pending = HashMap<Int, Sfx.Clip>()
    /** 같은 종류의 소리가 너무 촘촘히 겹치지 않게: 마지막 재생 시각(ms) */
    private val lastPlay = LongArray(Group.entries.size)

    private enum class Group(val minGapMs: Long) { TAP(30), PLACE(40), SPECIAL(100), ATTACK(55), CRIT(70), KILL(45), BOSS(300) }

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            val clip = synchronized(pending) { pending.remove(sampleId) } ?: return@setOnLoadCompleteListener
            if (status == 0) ids[clip.id] = sampleId
        }
        Thread({ prepare() }, "sfx").start()
    }

    private fun prepare() {
        runCatching {
            // 이전 버전 캐시는 지움
            dir.parentFile?.listFiles { f -> f.name.startsWith("sfx_v") && f.name != dir.name }?.forEach { it.deleteRecursively() }
            dir.mkdirs()
            for (clip in Sfx.all) {
                val f = File(dir, "${clip.name}.wav")
                if (!f.isFile || f.length() <= 44) {
                    val tmp = File(f.path + ".tmp")
                    tmp.writeBytes(Sfx.wav(clip.render()))
                    tmp.renameTo(f)
                }
                synchronized(pending) {
                    val id = pool.load(f.path, 1)
                    pending[id] = clip
                }
            }
        }
    }

    private fun play(clip: Sfx.Clip, group: Group, gain: Float = 1f, rate: Float = 1f, priority: Int = 1) {
        if (volume <= 0f) return
        val id = ids[clip.id] ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastPlay[group.ordinal] < group.minGapMs) return
        lastPlay[group.ordinal] = now
        // 사람 귀는 크기를 로그로 느끼므로 슬라이더 값을 제곱해 쓰면 고르게 커지는 느낌
        val v = (volume * volume * gain).coerceIn(0f, 1f)
        pool.play(id, v, v, priority, 0, rate)
    }

    /** 버튼·칸을 눌렀을 때 */
    fun tap() = play(Sfx.TAP, Group.TAP, gain = 0.8f)

    /** 음량을 바꾼 뒤 들려 주는 소리 */
    fun preview() = play(Sfx.placeClip(GemType.DIAMOND), Group.PLACE)

    // ---- 게임에서 오는 소리 ----

    /**
     * 보석 종류마다 다른 배치음. 품질이 높을수록 같은 소리를 높여서 재생하는데,
     * 옮기는 음정이 모두 Am 화음 음이라 BGM과 어긋나지 않음 (깨진 C · 흠있는 E · 일반 A · 무결점 C · 완벽한 E).
     * 히든 보석(우라늄)이 나오면 우라늄 소리.
     */
    override fun gemPlaced(type: GemType, quality: GemQuality, hidden: Boolean) {
        if (hidden) {
            play(Sfx.specialClip(SpecialKind.URANIUM), Group.SPECIAL, priority = 3)
            return
        }
        val semis = intArrayOf(-9, -5, 0, 3, 7)[quality.ordinal]
        play(Sfx.placeClip(type), Group.PLACE, rate = 2f.pow(semis / 12f), priority = 2)
    }

    /** 합성: 보석 종류마다 다른 소리 */
    override fun gemCombined(type: GemType, quality: GemQuality) =
        play(Sfx.combineClip(type), Group.SPECIAL, priority = 3)

    /** 특수 보석 조합: 특수 보석마다 이름에 맞는 소리 */
    override fun specialMade(kind: SpecialKind) = play(Sfx.specialClip(kind), Group.SPECIAL, priority = 3)

    override fun attack(type: GemType) = play(Sfx.attackClip(type), Group.ATTACK, gain = 0.55f)

    /**
     * 치명타. 보석 종류마다 Am 화음 음만큼 높이를 바꿔 같은 소리만 반복되지 않게 함
     * (루비 A · 사파이어 E · 에메랄드 C · 토파즈 A↑ · 자수정 E↓ · 다이아몬드 C↑)
     */
    override fun criticalHit(type: GemType) {
        val semis = intArrayOf(0, 7, 3, 12, -5, 3)[type.ordinal]
        play(Sfx.CRIT, Group.CRIT, gain = 0.8f, rate = 2f.pow(semis / 12f), priority = 2)
    }

    /** 적이 죽는 소리: 땅 위 적 / 날던 적 / 보스가 각각 다름 */
    override fun enemyKilled(boss: Boolean, flying: Boolean) = when {
        boss -> play(Sfx.BOSS_KILL, Group.BOSS, priority = 3)
        flying -> play(Sfx.KILL_FLYING, Group.KILL, gain = 0.7f, priority = 2)
        else -> play(Sfx.KILL_GROUND, Group.KILL, gain = 0.7f, priority = 2)
    }

    fun release() = pool.release()

    private companion object {
        const val KEY_VOLUME = "sfx_volume"
    }
}
