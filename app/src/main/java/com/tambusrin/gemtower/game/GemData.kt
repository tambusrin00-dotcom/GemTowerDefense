package com.tambusrin.gemtower.game

import kotlin.math.pow
import kotlin.random.Random

enum class GemType(private val names: Tr, val color: Int) {
    RUBY(Tr("루비", "Ruby", "ルビー", "红宝石"), 0xFFF2263A.toInt()),
    SAPPHIRE(Tr("사파이어", "Sapphire", "サファイア", "蓝宝石"), 0xFF3373FF.toInt()),
    EMERALD(Tr("에메랄드", "Emerald", "エメラルド", "祖母绿"), 0xFF26D95A.toInt()),
    TOPAZ(Tr("토파즈", "Topaz", "トパーズ", "黄玉"), 0xFFFFCC26.toInt()),
    AMETHYST(Tr("자수정", "Amethyst", "アメジスト", "紫水晶"), 0xFFB34DF2.toInt()),
    DIAMOND(Tr("다이아몬드", "Diamond", "ダイヤモンド", "钻石"), 0xFFEAF4FF.toInt()),
    ;

    val label: String get() = names.get()
}

enum class GemQuality(private val names: Tr, val baseDamage: Float) {
    CHIPPED(Tr("깨진", "Chipped", "欠けた", "碎裂的"), 8f),
    FLAWED(Tr("흠있는", "Flawed", "傷のある", "瑕疵的"), 18f),
    NORMAL(Tr("일반", "Normal", "普通の", "普通的"), 40f),
    FLAWLESS(Tr("무결점", "Flawless", "無傷の", "无瑕的"), 90f),
    PERFECT(Tr("완벽한", "Perfect", "完璧な", "完美的"), 200f),
    ;

    val label: String get() = names.get()
}

/** hidden = 조합법 없이 아주 낮은 확률로만 나오는 히든 보석 */
enum class SpecialKind(private val names: Tr, val hidden: Boolean = false) {
    // 하급
    FROST_SPIRE(Tr("서리 첨탑", "Frost Spire", "霜の尖塔", "冰霜尖塔")),
    VENOM_FANG(Tr("맹독 송곳니", "Venom Fang", "猛毒の牙", "剧毒獠牙")),
    SUNBURST_CORE(Tr("태양 폭발핵", "Sunburst Core", "太陽爆核", "太阳爆核")),
    VOID_EYE(Tr("공허의 눈", "Void Eye", "虚空の眼", "虚空之眼")),
    STORM_SPIRE(Tr("폭풍 첨탑", "Storm Spire", "嵐の尖塔", "风暴尖塔")),
    GOLDEN_IDOL(Tr("황금 우상", "Golden Idol", "黄金の偶像", "黄金神像")),
    CRYSTAL_PRISON(Tr("수정 감옥", "Crystal Prison", "水晶の牢獄", "水晶牢笼")),
    BLOOD_STONE(Tr("피의 결정", "Bloodstone", "血の結晶", "血之结晶")),
    SPRAY_SPIRE(Tr("물보라 첨탑", "Spray Spire", "水しぶきの尖塔", "水雾尖塔")),
    // 중급
    NEBULA_CANNON(Tr("성운 포대", "Nebula Cannon", "星雲砲台", "星云炮台")),
    PLAGUE_LORD(Tr("역병 군주", "Plague Lord", "疫病の王", "瘟疫领主")),
    THUNDER_HAMMER(Tr("천둥 망치", "Thunder Hammer", "雷鳴の鎚", "雷霆之锤")),
    // 상급
    STAR_HEART(Tr("별의 심장", "Star Heart", "星の心臓", "星之心")),
    CHAOS_RIFT(Tr("혼돈의 균열", "Chaos Rift", "混沌の裂け目", "混沌裂隙")),
    VOLCANO_HEART(Tr("화산의 심장", "Volcano Heart", "火山の心臓", "火山之心")),
    ABYSS_TIDE(Tr("심연의 해일", "Abyss Tide", "深淵の津波", "深渊海啸")),
    WORLD_TREE(Tr("맹독 세계수", "Venom World Tree", "猛毒の世界樹", "剧毒世界树")),
    SKY_ARROW(Tr("천공의 화살", "Sky Arrow", "天空の矢", "天穹之箭")),
    // 전설 (특수 보석 2개 + 무결점 보석)
    ABSOLUTE_ZERO(Tr("절대영도", "Absolute Zero", "絶対零度", "绝对零度")),
    THUNDER_GOD(Tr("뇌신의 심판", "Thunder God's Judgment", "雷神の裁き", "雷神审判")),
    GOLDEN_REAPER(Tr("황금 사신", "Golden Reaper", "黄金の死神", "黄金死神")),
    // 히든 (조합 불가, 보석을 놓을 때 0.000001% 확률)
    URANIUM(Tr("우라늄", "Uranium", "ウラン", "铀"), hidden = true),
    ;

    val label: String get() = names.get()
}

data class GemStats(
    val name: String,
    val color: Int,
    val damage: Float,
    val range: Float = 3f,
    val cooldown: Float = 1f,
    val splashRadius: Float = 0f,
    val splashPct: Float = 0f,
    val slowPct: Float = 0f,
    val slowDur: Float = 0f,
    val poisonDps: Float = 0f,
    val poisonDur: Float = 0f,
    val targets: Int = 1,
    val critChance: Float = 0f,
    val critMult: Float = 1f,
    val airMult: Float = 1f,
    /** 연쇄 번개: 맞은 적에서 가까운 적에게 튕기는 횟수 */
    val chainCount: Int = 0,
    val chainRange: Float = 0f,
    /** 튕길 때마다 피해 배율 */
    val chainPct: Float = 0f,
    val stunChance: Float = 0f,
    val stunDur: Float = 0f,
    /** 이 보석이 처치한 적이 주는 추가 골드 */
    val bountyBonus: Int = 0,
    /** 체력이 이 비율 이하로 떨어진 적을 즉시 처치 (보스 제외) */
    val executePct: Float = 0f,
    val desc: String = "",
)

data class GemKey(val type: GemType, val quality: GemQuality) {
    override fun toString() = I18n.join(quality.label, type.label)
}

/**
 * 조합법. parts = 일반 보석 재료, specialParts = 특수 보석 재료 (전설 조합법만 사용).
 * 일반 보석 재료 중 하나는 반드시 이번 라운드 보석이어야 합성할 수 있음.
 */
data class Recipe(val result: SpecialKind, val parts: List<GemKey>, val specialParts: List<SpecialKind> = emptyList()) {
    /** 0 = 하급, 1 = 중급, 2 = 상급 (가장 높은 재료 등급 기준), 3 = 전설 (특수 보석이 재료) */
    val tier: Int
        get() = if (specialParts.isNotEmpty()) 3 else when (parts.maxOf { it.quality }) {
            GemQuality.PERFECT -> 2
            GemQuality.FLAWLESS -> 1
            else -> 0
        }

    /** 화면 표시용 재료 이름 (특수 보석 먼저) */
    val partLabels: List<String>
        get() = specialParts.map { it.label } + parts.map { it.toString() }
}

/** 보석 수치 / 확률표 / 조합법. 밸런스 조절은 여기서. */
object GemDB {
    // [레벨][깨진, 흠있는, 일반, 무결점, 완벽한] (%)
    private val chanceTable = arrayOf(
        intArrayOf(100, 0, 0, 0, 0),
        intArrayOf(70, 30, 0, 0, 0),
        intArrayOf(60, 30, 10, 0, 0),
        intArrayOf(50, 30, 20, 0, 0),
        intArrayOf(40, 30, 20, 10, 0),
        intArrayOf(30, 30, 30, 10, 0),
        intArrayOf(20, 30, 30, 20, 0),
        intArrayOf(10, 30, 30, 30, 0),
        intArrayOf(5, 25, 30, 30, 10),
    )

    val maxChanceLevel get() = chanceTable.size - 1
    fun chanceCost(level: Int) = 20 + 20 * level

    const val MAX_SPECIAL_LEVEL = 5
    fun specialUpgradeCost(level: Int) = 60 + 60 * level

    /** 보석을 하나 놓을 때 히든 보석(우라늄)이 나올 확률: 0.000001% = 1e-8 */
    const val HIDDEN_CHANCE = 1e-8

    val tierNames: List<String>
        get() = listOf(
            tr("하급", "Basic", "下級", "初级"),
            tr("중급", "Advanced", "中級", "中级"),
            tr("상급", "Superior", "上級", "高级"),
            tr("전설", "Legendary", "伝説", "传说"),
        )

    private fun k(t: GemType, q: GemQuality) = GemKey(t, q)
    private val C = GemQuality.CHIPPED
    private val F = GemQuality.FLAWED
    private val N = GemQuality.NORMAL
    private val FL = GemQuality.FLAWLESS
    private val P = GemQuality.PERFECT

    val recipes = listOf(
        // ---- 하급: 일반 + 흠있는/깨진 ----
        Recipe(SpecialKind.FROST_SPIRE, listOf(k(GemType.SAPPHIRE, N), k(GemType.DIAMOND, F), k(GemType.AMETHYST, C))),
        Recipe(SpecialKind.VENOM_FANG, listOf(k(GemType.EMERALD, N), k(GemType.RUBY, F), k(GemType.TOPAZ, C))),
        Recipe(SpecialKind.SUNBURST_CORE, listOf(k(GemType.RUBY, N), k(GemType.TOPAZ, F), k(GemType.DIAMOND, C))),
        Recipe(SpecialKind.VOID_EYE, listOf(k(GemType.AMETHYST, N), k(GemType.SAPPHIRE, F), k(GemType.EMERALD, F))),
        Recipe(SpecialKind.STORM_SPIRE, listOf(k(GemType.TOPAZ, N), k(GemType.SAPPHIRE, F), k(GemType.RUBY, C))),
        Recipe(SpecialKind.GOLDEN_IDOL, listOf(k(GemType.DIAMOND, N), k(GemType.TOPAZ, C), k(GemType.EMERALD, C))),
        Recipe(SpecialKind.CRYSTAL_PRISON, listOf(k(GemType.SAPPHIRE, N), k(GemType.AMETHYST, F), k(GemType.TOPAZ, F))),
        Recipe(SpecialKind.BLOOD_STONE, listOf(k(GemType.RUBY, N), k(GemType.EMERALD, F), k(GemType.AMETHYST, C))),
        Recipe(SpecialKind.SPRAY_SPIRE, listOf(k(GemType.TOPAZ, N), k(GemType.DIAMOND, F), k(GemType.SAPPHIRE, C))),
        // ---- 중급: 무결점 + 일반 ----
        Recipe(SpecialKind.NEBULA_CANNON, listOf(k(GemType.AMETHYST, FL), k(GemType.DIAMOND, N), k(GemType.SAPPHIRE, N))),
        Recipe(SpecialKind.PLAGUE_LORD, listOf(k(GemType.EMERALD, FL), k(GemType.TOPAZ, N), k(GemType.RUBY, N))),
        Recipe(SpecialKind.THUNDER_HAMMER, listOf(k(GemType.DIAMOND, FL), k(GemType.TOPAZ, N), k(GemType.SAPPHIRE, N))),
        // ---- 상급: 완벽한 + 무결점 ----
        Recipe(SpecialKind.STAR_HEART, listOf(k(GemType.DIAMOND, P), k(GemType.RUBY, FL), k(GemType.SAPPHIRE, FL))),
        Recipe(SpecialKind.CHAOS_RIFT, listOf(k(GemType.AMETHYST, P), k(GemType.EMERALD, FL), k(GemType.TOPAZ, FL))),
        Recipe(SpecialKind.VOLCANO_HEART, listOf(k(GemType.RUBY, P), k(GemType.TOPAZ, FL), k(GemType.DIAMOND, FL))),
        Recipe(SpecialKind.ABYSS_TIDE, listOf(k(GemType.SAPPHIRE, P), k(GemType.EMERALD, FL), k(GemType.AMETHYST, FL))),
        Recipe(SpecialKind.WORLD_TREE, listOf(k(GemType.EMERALD, P), k(GemType.SAPPHIRE, FL), k(GemType.DIAMOND, FL))),
        Recipe(SpecialKind.SKY_ARROW, listOf(k(GemType.TOPAZ, P), k(GemType.RUBY, FL), k(GemType.AMETHYST, FL))),
        // ---- 전설: 특수 보석 2개 + 무결점 (재료 특수 보석은 바위가 되고 강화 단계도 사라짐) ----
        Recipe(SpecialKind.ABSOLUTE_ZERO, listOf(k(GemType.SAPPHIRE, FL)), listOf(SpecialKind.FROST_SPIRE, SpecialKind.CRYSTAL_PRISON)),
        Recipe(SpecialKind.THUNDER_GOD, listOf(k(GemType.TOPAZ, FL)), listOf(SpecialKind.STORM_SPIRE, SpecialKind.THUNDER_HAMMER)),
        Recipe(SpecialKind.GOLDEN_REAPER, listOf(k(GemType.DIAMOND, FL)), listOf(SpecialKind.GOLDEN_IDOL, SpecialKind.BLOOD_STONE)),
    )

    fun recipeFor(k: SpecialKind) = recipes.first { it.result == k }

    /** 이 보석이 재료로 들어가는 조합법 */
    fun recipesUsing(key: GemKey) = recipes.filter { key in it.parts }

    /** 이 특수 보석이 재료로 들어가는 전설 조합법 */
    fun recipesUsing(k: SpecialKind) = recipes.filter { k in it.specialParts }

    fun rollQuality(level: Int, rng: Random): GemQuality {
        val row = chanceTable[level.coerceIn(0, maxChanceLevel)]
        val r = rng.nextInt(100)
        var acc = 0
        for (i in row.indices) {
            acc += row[i]
            if (r < acc) return GemQuality.entries[i]
        }
        return GemQuality.CHIPPED
    }

    fun chanceText(level: Int): String {
        val row = chanceTable[level.coerceIn(0, maxChanceLevel)]
        return row.indices.filter { row[it] > 0 }
            .joinToString("  ") { "${GemQuality.entries[it].label} ${row[it]}%" }
    }

    fun stats(t: GemType, q: GemQuality): GemStats {
        val qi = q.ordinal
        val bd = q.baseDamage
        val name = I18n.join(q.label, t.label)
        return when (t) {
            GemType.RUBY -> GemStats(name, t.color, bd, splashRadius = 1.2f + 0.1f * qi, splashPct = 0.5f)
            GemType.SAPPHIRE -> GemStats(name, t.color, bd * 0.7f, range = 3.2f, slowPct = 0.2f + 0.06f * qi, slowDur = 2f)
            GemType.EMERALD -> GemStats(name, t.color, bd * 0.6f, cooldown = 0.9f, poisonDps = bd * 0.5f, poisonDur = 4f)
            GemType.TOPAZ -> GemStats(name, t.color, bd * 0.55f, range = 3.2f, targets = 2 + qi / 2)
            GemType.AMETHYST -> GemStats(name, t.color, bd * 0.9f, range = 4.5f + 0.1f * qi, cooldown = 1.3f, airMult = 2f)
            GemType.DIAMOND -> GemStats(name, t.color, bd * 1.3f, cooldown = 0.85f, critChance = 0.2f + 0.04f * qi, critMult = 2.5f)
        }
    }

    fun special(k: SpecialKind, level: Int = 0): GemStats {
        val n = k.label
        val base = when (k) {
            SpecialKind.FROST_SPIRE -> GemStats(n, 0xFF99EBFF.toInt(), 70f, range = 4f, cooldown = 0.8f,
                slowPct = 0.5f, slowDur = 2.5f, splashRadius = 1.5f, splashPct = 0.4f,
                desc = tr("주변 적을 얼려 크게 둔화시킵니다.", "Freezes nearby enemies, slowing them greatly.", "周囲の敵を凍らせて大きく減速させます。", "冻结周围的敌人，使其大幅减速。"))
            SpecialKind.VENOM_FANG -> GemStats(n, 0xFF73FF33.toInt(), 45f, range = 3.8f, cooldown = 0.7f,
                poisonDps = 60f, poisonDur = 4f, targets = 3,
                desc = tr("여러 적에게 강한 독을 겁니다.", "Inflicts strong poison on several enemies.", "複数の敵に強い毒を与えます。", "对多个敌人施加强力毒素。"))
            SpecialKind.SUNBURST_CORE -> GemStats(n, 0xFFFF8C1A.toInt(), 150f, range = 3.5f, cooldown = 1.1f,
                splashRadius = 2f, splashPct = 0.7f,
                desc = tr("넓은 범위를 폭발로 태웁니다.", "Burns a wide area with explosions.", "広い範囲を爆発で焼き払います。", "以爆炸焚烧大片区域。"))
            SpecialKind.VOID_EYE -> GemStats(n, 0xFF8C40D9.toInt(), 260f, range = 5.5f, cooldown = 1.4f,
                airMult = 2.5f, critChance = 0.2f, critMult = 2f,
                desc = tr("먼 거리의 적을 강하게 저격합니다.", "Snipes distant enemies with heavy shots.", "遠くの敵を強力に狙撃します。", "强力狙击远处的敌人。"))
            SpecialKind.STORM_SPIRE -> GemStats(n, 0xFFFFF07A.toInt(), 55f, range = 3.8f, cooldown = 0.9f,
                chainCount = 4, chainRange = 2.2f, chainPct = 0.8f,
                desc = tr("번개가 주변 적에게 4번 튕깁니다.", "Lightning bounces to nearby enemies 4 times.", "稲妻が周囲の敵に4回跳ね返ります。", "闪电在周围敌人间弹跳4次。"))
            SpecialKind.GOLDEN_IDOL -> GemStats(n, 0xFFFFB31A.toInt(), 40f, range = 3.5f, cooldown = 0.8f,
                targets = 2, bountyBonus = 2,
                desc = tr("이 보석이 처치한 적은 골드를 2 더 줍니다.", "Enemies killed by this gem give 2 extra gold.", "この宝石が倒した敵はゴールドを2多く落とします。", "被此宝石击杀的敌人额外掉落2金币。"))
            SpecialKind.CRYSTAL_PRISON -> GemStats(n, 0xFF7FE0D0.toInt(), 60f, range = 3.5f, cooldown = 1f,
                stunChance = 0.25f, stunDur = 1f, slowPct = 0.3f, slowDur = 2f,
                desc = tr("적을 수정에 가둬 기절시킵니다.", "Traps enemies in crystal, stunning them.", "敵を水晶に閉じ込めて気絶させます。", "将敌人困在水晶中使其眩晕。"))
            SpecialKind.BLOOD_STONE -> GemStats(n, 0xFFC4163A.toInt(), 90f, range = 3.2f, cooldown = 0.9f,
                splashRadius = 1.3f, splashPct = 0.5f, executePct = 0.15f,
                desc = tr("빈사 상태의 적을 즉시 처치합니다.", "Instantly finishes off nearly dead enemies.", "瀕死の敵を即座に倒します。", "立即击杀濒死的敌人。"))
            SpecialKind.SPRAY_SPIRE -> GemStats(n, 0xFF4FC3F7.toInt(), 50f, range = 3.6f, cooldown = 0.8f,
                targets = 3, slowPct = 0.3f, slowDur = 2f,
                desc = tr("여러 적에게 물보라를 뿌려 함께 둔화시킵니다.", "Sprays several enemies at once, slowing them all.", "複数の敵に水しぶきを浴びせてまとめて減速させます。", "向多个敌人喷洒水雾，使其一同减速。"))
            SpecialKind.NEBULA_CANNON -> GemStats(n, 0xFF5A6BFF.toInt(), 380f, range = 6f, cooldown = 1.3f,
                splashRadius = 1.8f, splashPct = 0.6f, airMult = 2.5f,
                desc = tr("먼 거리를 광역 포격합니다. 공중 유닛에 강합니다.", "Long-range area bombardment. Strong against air units.", "遠距離を範囲砲撃します。空中ユニットに強いです。", "远距离范围炮击。克制空中单位。"))
            SpecialKind.PLAGUE_LORD -> GemStats(n, 0xFF3FAF3F.toInt(), 160f, range = 4.2f, cooldown = 0.8f,
                poisonDps = 200f, poisonDur = 4f, targets = 4, slowPct = 0.2f, slowDur = 2f,
                desc = tr("네 명에게 치명적인 역병을 퍼뜨립니다.", "Spreads a deadly plague to four enemies.", "4体の敵に致命的な疫病を広めます。", "向四个敌人传播致命瘟疫。"))
            SpecialKind.THUNDER_HAMMER -> GemStats(n, 0xFFE0E4FF.toInt(), 420f, range = 4f, cooldown = 1.2f,
                chainCount = 3, chainRange = 2.5f, chainPct = 0.75f, stunChance = 0.35f, stunDur = 1.2f,
                critChance = 0.25f, critMult = 2f,
                desc = tr("연쇄 번개로 여러 적을 기절시킵니다.", "Chain lightning stuns several enemies.", "連鎖する稲妻で複数の敵を気絶させます。", "连锁闪电使多个敌人眩晕。"))
            SpecialKind.STAR_HEART -> GemStats(n, 0xFFFFF2B3.toInt(), 1500f, range = 5f, cooldown = 1f,
                splashRadius = 2.2f, splashPct = 0.6f, critChance = 0.3f, critMult = 3f,
                desc = tr("별의 힘으로 모든 것을 태웁니다.", "Burns everything with the power of the stars.", "星の力ですべてを焼き尽くします。", "以星辰之力焚尽一切。"))
            SpecialKind.CHAOS_RIFT -> GemStats(n, 0xFFE040FB.toInt(), 900f, range = 5.5f, cooldown = 0.7f,
                chainCount = 6, chainRange = 3f, chainPct = 0.85f, poisonDps = 400f, poisonDur = 4f, airMult = 10f,
                desc = tr("혼돈의 번개가 6번 튕기며 독을 퍼뜨립니다. 공중 유닛에게 10배 피해를 줍니다.", "Chaos lightning bounces 6 times, spreading poison. Deals 10x damage to air units.", "混沌の稲妻が6回跳ねて毒を広めます。空中ユニットに10倍のダメージを与えます。", "混沌闪电弹跳6次并传播毒素。对空中单位造成10倍伤害。"))
            SpecialKind.VOLCANO_HEART -> GemStats(n, 0xFFFF5722.toInt(), 1700f, range = 4.5f, cooldown = 1.1f,
                splashRadius = 2.6f, splashPct = 0.8f,
                desc = tr("화산처럼 폭발해 아주 넓은 범위를 불태웁니다.", "Erupts like a volcano, burning a huge area.", "火山のように爆発し、とても広い範囲を焼き払います。", "如火山般爆发，焚烧极大范围。"))
            SpecialKind.ABYSS_TIDE -> GemStats(n, 0xFF2979FF.toInt(), 1100f, range = 5f, cooldown = 0.8f,
                splashRadius = 2f, splashPct = 0.5f, slowPct = 0.6f, slowDur = 3f,
                desc = tr("거대한 해일로 넓은 범위의 적을 크게 둔화시킵니다.", "A giant tidal wave greatly slows enemies in a wide area.", "巨大な津波で広い範囲の敵を大きく減速させます。", "巨大海啸使大范围内的敌人大幅减速。"))
            SpecialKind.WORLD_TREE -> GemStats(n, 0xFF00E676.toInt(), 700f, range = 4.8f, cooldown = 0.8f,
                poisonDps = 450f, poisonDur = 4f, targets = 5,
                desc = tr("다섯 명에게 동시에 맹독을 퍼뜨립니다.", "Spreads deadly venom to five enemies at once.", "5体の敵に同時に猛毒を広めます。", "同时向五个敌人散布剧毒。"))
            SpecialKind.SKY_ARROW -> GemStats(n, 0xFFFFD740.toInt(), 1000f, range = 5.2f, cooldown = 0.6f,
                targets = 6, airMult = 2f,
                desc = tr("여섯 명을 빠르게 동시에 꿰뚫습니다. 공중 유닛에 강합니다.", "Rapidly pierces six enemies at once. Strong against air units.", "6体の敵を素早く同時に貫きます。空中ユニットに強いです。", "快速同时贯穿六个敌人。克制空中单位。"))
            SpecialKind.ABSOLUTE_ZERO -> GemStats(n, 0xFFD6F6FF.toInt(), 2600f, range = 5f, cooldown = 1f,
                splashRadius = 2.2f, splashPct = 0.6f, slowPct = 0.7f, slowDur = 3f, stunChance = 0.3f, stunDur = 1.5f,
                desc = tr("모든 것을 얼려 멈춥니다. 넓은 범위를 크게 둔화시키고 기절시킵니다.", "Freezes everything solid. Greatly slows and stuns a wide area.", "すべてを凍らせて止めます。広い範囲を大きく減速させ、気絶させます。", "冻结一切。使大范围敌人大幅减速并眩晕。"))
            SpecialKind.THUNDER_GOD -> GemStats(n, 0xFFFFF59D.toInt(), 3000f, range = 5.5f, cooldown = 0.9f,
                chainCount = 8, chainRange = 3f, chainPct = 0.9f, stunChance = 0.35f, stunDur = 1.2f, critChance = 0.3f, critMult = 2.5f,
                desc = tr("하늘의 번개가 8번 튕기며 적을 기절시킵니다.", "Heavenly lightning bounces 8 times, stunning enemies.", "天の稲妻が8回跳ねて敵を気絶させます。", "天雷弹跳8次并使敌人眩晕。"))
            SpecialKind.GOLDEN_REAPER -> GemStats(n, 0xFFFFD54F.toInt(), 2800f, range = 4.5f, cooldown = 0.8f,
                targets = 2, critChance = 0.3f, critMult = 3f, executePct = 0.25f, bountyBonus = 5,
                desc = tr("빈사의 적을 거두고, 처치한 적은 골드를 5 더 줍니다.", "Reaps nearly dead enemies; its kills give 5 extra gold.", "瀕死の敵を刈り取り、倒した敵はゴールドを5多く落とします。", "收割濒死的敌人，其击杀的敌人额外掉落5金币。"))
            // 공격력은 Game.refreshHiddenGems()가 매 프레임 "필드의 다른 모든 보석 공격력 합"으로 채움
            SpecialKind.URANIUM -> GemStats(n, 0xFF9CFF3A.toInt(), 0f, range = 4.5f, cooldown = 1f,
                desc = tr("히든 보석! 필드에 있는 다른 모든 보석의 공격력을 합친 만큼 피해를 줍니다.", "Hidden gem! Deals damage equal to the combined damage of every other gem on the field.", "隠し宝石！フィールドにある他のすべての宝石の攻撃力の合計分のダメージを与えます。", "隐藏宝石！造成等同于场上其他所有宝石攻击力总和的伤害。"))
        }
        if (level <= 0 || k.hidden) return base
        val m = 1.7f.pow(level)
        return base.copy(
            name = "${base.name} +$level",
            damage = base.damage * m,
            poisonDps = base.poisonDps * m,
            range = base.range + 0.2f * level,
        )
    }

    fun recipeText(r: Recipe) = "${r.result.label} = " + r.partLabels.joinToString(" + ")

    fun describe(s: GemStats): List<String> = buildList {
        val dmg = formatShort(s.damage)
        add(tr("공격력 $dmg · 사거리 %.1f · 간격 %.2f초", "Damage $dmg · Range %.1f · Interval %.2fs",
            "攻撃力 $dmg · 射程 %.1f · 間隔 %.2f秒", "攻击力 $dmg · 射程 %.1f · 间隔 %.2f秒").format(s.range, s.cooldown))
        if (s.splashRadius > 0) add(tr("범위 피해 %.0f%% (반경 %.1f)", "Splash %.0f%% (radius %.1f)",
            "範囲ダメージ %.0f%% (半径 %.1f)", "溅射伤害 %.0f%% (半径 %.1f)").format(s.splashPct * 100, s.splashRadius))
        if (s.slowPct > 0) add(tr("둔화 %.0f%% (%.1f초)", "Slow %.0f%% (%.1fs)",
            "減速 %.0f%% (%.1f秒)", "减速 %.0f%% (%.1f秒)").format(s.slowPct * 100, s.slowDur))
        if (s.poisonDps > 0) {
            val p = formatShort(s.poisonDps)
            add(tr("독 초당 $p (%.0f초)", "Poison $p/s (%.0fs)", "毒 毎秒 $p (%.0f秒)", "毒 每秒 $p (%.0f秒)").format(s.poisonDur))
        }
        if (s.targets > 1) add(tr("동시 공격 ${s.targets}명", "Hits ${s.targets} targets", "同時攻撃 ${s.targets}体", "同时攻击 ${s.targets}个目标"))
        if (s.critChance > 0) add(tr("치명타 %.0f%% (x%.1f)", "Crit %.0f%% (x%.1f)",
            "クリティカル %.0f%% (x%.1f)", "暴击 %.0f%% (x%.1f)").format(s.critChance * 100, s.critMult))
        if (s.airMult > 1f) add(tr("공중 유닛 피해 x%.1f", "Air unit damage x%.1f",
            "空中ユニットへのダメージ x%.1f", "对空中单位伤害 x%.1f").format(s.airMult))
        if (s.chainCount > 0) add(tr("연쇄 ${s.chainCount}회 (튕길 때마다 %.0f%%)", "Chains ${s.chainCount} times (%.0f%% per bounce)",
            "連鎖 ${s.chainCount}回 (跳ねるたびに %.0f%%)", "连锁 ${s.chainCount}次 (每次弹跳 %.0f%%)").format(s.chainPct * 100))
        if (s.stunChance > 0) add(tr("기절 %.0f%% 확률 (%.1f초, 보스는 절반)", "%.0f%% stun chance (%.1fs, half on bosses)",
            "気絶 %.0f%% の確率 (%.1f秒、ボスは半分)", "%.0f%% 概率眩晕 (%.1f秒，首领减半)").format(s.stunChance * 100, s.stunDur))
        if (s.bountyBonus > 0) add(tr("처치 시 추가 골드 +${s.bountyBonus}", "Bonus gold on kill +${s.bountyBonus}",
            "撃破時の追加ゴールド +${s.bountyBonus}", "击杀额外金币 +${s.bountyBonus}"))
        if (s.executePct > 0) add(tr("체력 %.0f%% 이하 즉시 처치 (보스 제외)", "Instantly kills enemies below %.0f%% HP (not bosses)",
            "体力 %.0f%% 以下の敵を即撃破 (ボス除く)", "生命值低于 %.0f%% 时立即击杀 (首领除外)").format(s.executePct * 100))
        if (s.desc.isNotEmpty()) add(s.desc)
    }
}
