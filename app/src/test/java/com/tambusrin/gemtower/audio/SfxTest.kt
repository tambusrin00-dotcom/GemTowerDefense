package com.tambusrin.gemtower.audio

import com.tambusrin.gemtower.game.GemType
import com.tambusrin.gemtower.game.SpecialKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class SfxTest {
    @Test
    fun rendersEveryClipAndWritesPreview() {
        val dir = File("build/sfx-preview").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        for (clip in Sfx.all) {
            val pcm = clip.render()
            val sec = pcm.size / Sfx.SAMPLE_RATE.toDouble()
            assertTrue("$clip length $sec", sec in 0.05..2.0)
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue("$clip peak=$peak", peak in 6000..32000)
            // 끝이 0으로 줄어 있어야 재생 끝에 '틱' 소리가 나지 않음
            assertTrue("$clip tail=${pcm.last()}", abs(pcm.last().toInt()) < 200)
            // 미리 듣기용 WAV: app/build/sfx-preview/*.wav
            File(dir, "${clip.name}.wav").writeBytes(Sfx.wav(pcm))
        }
    }

    @Test
    fun wavHeaderMatchesData() {
        val pcm = Sfx.TAP.render()
        val wav = Sfx.wav(pcm)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
    }

    @Test
    fun everyGemAndSpecialHasItsOwnSound() {
        val all = Sfx.all
        assertEquals("ids are positions", all.indices.toList(), all.map { it.id })
        assertEquals("unique names", all.size, all.map { it.name }.toSet().size)
        for (kinds in listOf(GemType.entries.map { Sfx.placeClip(it) }, GemType.entries.map { Sfx.combineClip(it) }, GemType.entries.map { Sfx.attackClip(it) })) {
            assertEquals(GemType.entries.size, kinds.toSet().size)
        }
        assertEquals(SpecialKind.entries.size, SpecialKind.entries.map { Sfx.specialClip(it) }.toSet().size)
    }

    @Test
    fun soundsActuallyDifferBetweenGems() {
        // 같은 소리를 복사해 둔 것이 아닌지: 보석마다 파형이 달라야 함
        val places = GemType.entries.map { Sfx.placeClip(it).render().toList() }
        assertEquals(places.size, places.toSet().size)
        val specials = SpecialKind.entries.map { Sfx.specialClip(it).render().toList() }
        assertEquals(specials.size, specials.toSet().size)
    }
}
