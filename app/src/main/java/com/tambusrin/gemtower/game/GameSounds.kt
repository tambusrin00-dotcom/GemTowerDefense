package com.tambusrin.gemtower.game

/** 게임 로직이 효과음을 내야 할 때 부르는 곳 (Android 쪽 SoundPlayer가 구현) */
interface GameSounds {
    /** 보석을 놓음. hidden = 히든 보석(우라늄)이 나옴 */
    fun gemPlaced(type: GemType, quality: GemQuality, hidden: Boolean)
    /** 같은 보석끼리 합성해 품질이 오름 */
    fun gemCombined(type: GemType, quality: GemQuality)
    /** 특수 보석 조합 */
    fun specialMade(kind: SpecialKind)
    /** 보석이 공격할 때 (한 번 쏠 때 한 번) */
    fun attack(type: GemType)
    /** 치명타가 적에게 맞음 */
    fun criticalHit(type: GemType)
    /** 적이 죽음 (보스·비행 유닛은 소리가 다름) */
    fun enemyKilled(boss: Boolean, flying: Boolean)
}
