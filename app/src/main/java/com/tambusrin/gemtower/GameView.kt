package com.tambusrin.gemtower

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.LocaleList
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import android.view.WindowInsets
import com.tambusrin.gemtower.game.Beam
import com.tambusrin.gemtower.game.Cell
import com.tambusrin.gemtower.game.CellType
import com.tambusrin.gemtower.game.DamageText
import com.tambusrin.gemtower.game.formatShort
import com.tambusrin.gemtower.game.Game
import com.tambusrin.gemtower.game.GameRecord
import com.tambusrin.gemtower.game.GameState
import com.tambusrin.gemtower.game.GemDB
import com.tambusrin.gemtower.game.GemKey
import com.tambusrin.gemtower.game.GemQuality
import com.tambusrin.gemtower.game.I18n
import com.tambusrin.gemtower.game.Lang
import com.tambusrin.gemtower.game.Leaderboard
import com.tambusrin.gemtower.game.Tower
import com.tambusrin.gemtower.game.tr
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 게임 화면: Canvas 2D 렌더링 + 터치 처리. 게임 루프는 Choreographer로 메인 스레드에서 돌림. */
class GameView(context: Context) : View(context) {

    val game = Game()

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var speed = 1
    private var running = false
    private var lastFrameNanos = 0L
    private val frameCallback = Choreographer.FrameCallback { onFrame(it) }

    // ---- 레이아웃 ----
    private var safeL = 0f
    private var safeT = 0f
    private var safeR = 0f
    private var safeB = 0f
    private var cs = 1f          // 칸 크기(px)
    private var ox = 0f          // 보드 원점
    private var oy = 0f
    private val boardRect = RectF()   // 보드 전체 (화면 밖으로 나갈 수 있음)
    private val viewRect = RectF()    // 보드를 보여 주는 창
    private var minCs = 1f
    private var maxCs = 1f
    private var zoomInit = false
    private var panelHidden = false
    private var startZoomFit = false
    private val sideRect = RectF()   // 패널 숨김 때 간략 버튼 스크롤 영역
    private var sideScroll = 0f
    private var downSideScroll = 0f
    private var downInSide = false
    private val panelRect = RectF()
    private val scrollRect = RectF()
    private var scrollY = 0f
    private var contentHeight = 0f

    // ---- UI 상태 ----
    private var showRecipes = false
    /** 옵션 창(소리·언어)이 열려 있는지 */
    private var showOptions = false
    /** 일시 정지 창(재개·랭킹·새 게임·설정)이 열려 있는지. 열려 있는 동안 게임 멈춤 */
    private var showPause = false
    /** 배속 고르기 목록이 열려 있는지, 그리고 그 목록을 띄운 배속 버튼의 화면 위치 */
    private var showSpeedMenu = false
    private val speedAnchor = RectF()
    private val languageStore = LanguageStore(context)
    /** 부수기 확인 팝업을 띄운 칸 */
    private var confirmBreak: Cell? = null
    private var recipeScroll = 0f
    private var downRecipeScroll = 0f
    private var downInRecipe = false
    private var newGameArmedUntil = 0L
    private var passArmedUntil = 0L
    private var flashCell: Cell? = null
    private var flashTime = 0f

    // ---- 시작 화면 / 기록 ----
    private enum class Screen { TITLE, RECORDS, GAME }
    private var screen = Screen.TITLE
    /** 기록 화면에서 "돌아가기"를 누르면 갈 화면 (일시 정지 창에서 열었으면 게임으로) */
    private var recordsBack = Screen.TITLE
    private val recordStore = RecordStore(context)
    private var records = recordStore.load()
    private val saveStore = SaveStore(context)
    /** 이어 하기 저장본 (없으면 null). 시작 화면의 "이어 하기" 버튼에 씀 */
    private var savedGame: String? = saveStore.load()
    /** 스크린샷용 실행에서는 저장하지 않음 */
    private var saveEnabled = true
    private var lastSavedState: GameState? = null
    private var lastSavedWave = 0
    private var lastRecord: GameRecord? = null   // 방금 끝난 판
    private var lastRank: Int? = null
    private var recordsScroll = 0f
    private var downRecordsScroll = 0f
    private var menuTime = 0f
    private var menuDown = false
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titleText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var titleBg: Shader? = null
    private var titleBgW = 0
    private var titleBgH = 0
    private var titleTextShader: Shader? = null
    private var titleTextY = 0f
    private val titleGlow = RadialGradient(
        0f, 0f, 1f, intArrayOf(0x88A866F2.toInt(), 0x2A7B30D2, 0x007B30D2), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
    )

    /** silent = 눌러도 터치음을 내지 않음 (창 안의 빈 곳 등) */
    private class Button(val rect: RectF, val enabled: Boolean, val silent: Boolean = false, val action: () -> Unit)

    /** 버튼 누름: 터치음 + 동작 */
    private fun press(b: Button) {
        if (!b.enabled) return
        if (!b.silent) sfx?.tap()
        b.action()
    }
    private val buttons = ArrayList<Button>()

    // ---- 터치 ----
    private var downX = 0f
    private var downY = 0f
    private var downScroll = 0f
    private var dragging = false
    private var downInScroll = false
    private var downInBoard = false
    private var lastX = 0f
    private var lastY = 0f
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector) = downInBoard
        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoomAt(d.focusX, d.focusY, d.scaleFactor)
            dragging = true
            return true
        }
    })

    // ---- 페인트 ----
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val dmgText = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val dmgOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = 0xFF1A1020.toInt()
        textAlign = Paint.Align.CENTER
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tmpRect = RectF()
    private val tmpPath = Path()
    private val gemArt = GemArt()
    private val routePath = Path()
    private var routeVersion = -1
    private var routeCs = -1f
    private var routeOx = 0f
    private var routeOy = 0f
    private val layoutCache = HashMap<String, StaticLayout>()

    private companion object {
        val SAVED_WAVE = Regex("(?m)^wave=([0-9]+)$")
        const val BG = 0xFF0E1117.toInt()
        const val BOARD = 0xFF1C2028.toInt()
        const val TILE_A = 0xFF4F5E4A.toInt()
        const val TILE_B = 0xFF45533F.toInt()
        const val PANEL = 0xF0151922.toInt()
        const val BTN = 0xFF34405A.toInt()
        const val BTN_DISABLED = 0xFF242833.toInt()
        const val BTN_GREEN = 0xFF2E7D4F.toInt()
        const val BTN_GOLD = 0xFF9A7420.toInt()
        const val BTN_PURPLE = 0xFF6A3FA0.toInt()
        const val BTN_RED = 0xFF9A3030.toInt()
        const val GOLD = 0xFFFFD866.toInt()
        const val TEXT_DIM = 0xFFC5CBD6.toInt()
        const val BTN_TEAL = 0xFF237A80.toInt()
        const val MOVE_COLOR = 0xFF5CE6F0.toInt()
        const val OWNED = 0xFF6BF08A.toInt()
        const val MISSING = 0xFF7A8290.toInt()
        const val DEFAULT_CELL_DP = 34f
        const val SIDE_BTN = 0xCC34405A.toInt()
        val TITLE: String get() = tr("보석 타워 디펜스", "Gem Tower Defense", "宝石タワーディフェンス", "宝石塔防")
        const val DOWNLOAD_URL = "https://play.google.com/store/apps/details?id=com.tambusrin.gemtower"
        val SPEEDS = intArrayOf(1, 3, 6)
        val TITLE_GEMS = arrayOf(
            floatArrayOf(0.07f, 0.16f), floatArrayOf(0.93f, 0.12f), floatArrayOf(0.05f, 0.80f),
            floatArrayOf(0.95f, 0.82f), floatArrayOf(0.47f, 0.07f), floatArrayOf(0.44f, 0.90f),
        )
        val TITLE_GEM_COLORS = intArrayOf(
            0xFFFF4D6A.toInt(), 0xFF4D8DFF.toInt(), 0xFF3FE08A.toInt(),
            0xFFFFC93C.toInt(), 0xFFE8F0FF.toInt(), 0xFFB56BFF.toInt(),
        )
        val TITLE_ROUTE = floatArrayOf(
            0f, 0.86f, 0.14f, 0.86f, 0.14f, 0.34f, 0.34f, 0.34f, 0.34f, 0.08f, 0.62f, 0.08f,
            0.62f, 0.94f, 0.84f, 0.94f, 0.84f, 0.40f, 1f, 0.40f,
        )
    }

    init {
        isFocusable = true
        keepScreenOn = true
        game.onFinished = { r ->
            val (list, rank) = Leaderboard.add(records, r)
            records = list
            lastRecord = r
            lastRank = rank
            if (rank != null) recordStore.save(list)
            clearSave()
        }
    }

    /** 스크린샷용 */
    internal fun debugShowRecipes() {
        showRecipes = true
        recipeScroll = 0f
    }

    /** 스크린샷용: 처음부터 보드 전체가 보이는 배율로 시작 */
    internal fun debugStartZoomFit() {
        startZoomFit = true
    }

    /** 스크린샷용: 시작 화면을 건너뜀 (keepRecords가 아니면 기록도 저장하지 않음) */
    internal fun debugSkipTitle(keepRecords: Boolean = false) {
        screen = Screen.GAME
        if (!keepRecords) game.onFinished = null
        saveEnabled = false
    }

    /** 스크린샷용: 예시 기록이 있는 시작 화면 */
    internal fun debugShowTitle(list: List<GameRecord>) {
        records = list
        screen = Screen.TITLE
    }

    /** 스크린샷용: 저장하지 않고 예시 기록을 보여 줌 */
    internal fun debugShowRecords(list: List<GameRecord>, highlight: Int) {
        records = list
        lastRecord = list.getOrNull(highlight)
        screen = Screen.RECORDS
    }

    internal fun debugSetSpeed(s: Int) {
        speed = s
    }

    // =================================================================== 루프

    fun resume() {
        if (running) return
        running = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun pause() {
        saveProgress()
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun onFrame(nanos: Long) {
        if (!running) return
        if (lastFrameNanos != 0L) {
            val dt = ((nanos - lastFrameNanos) / 1e9f).coerceIn(0f, 0.1f)
            if (screen != Screen.GAME) menuTime += dt
            if (screen == Screen.GAME && !showOptions && !showPause) {  // 옵션·일시 정지 창이 열려 있으면 게임 멈춤
                game.update(dt * speed)
                game.tickUi(dt)
                autoSave()
            }
            if (flashTime > 0f) flashTime -= dt
        }
        lastFrameNanos = nanos
        invalidate()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    // =================================================================== 레이아웃

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        safeL = i.left.toFloat(); safeT = i.top.toFloat(); safeR = i.right.toFloat(); safeB = i.bottom.toFloat()
        computeLayout()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        computeLayout()
    }

    /** 오른쪽 버튼 열이 차지하는 폭. 보드는 이 영역을 피해서 배치됨 */
    private val controlsW get() = dp(if (panelHidden) 128f else 50f)
    private val boardRight get() = max(viewRect.left + dp(40f), viewRect.right - controlsW)
    private val boardCenterX get() = (viewRect.left + boardRight) / 2f

    private fun computeLayout() {
        if (width == 0 || height == 0) return
        val pad = dp(8f)
        val l = safeL + pad
        val t = safeT + pad
        val r = width - safeR - pad
        val b = height - safeB - pad
        // 오른쪽 패널은 고정 폭, 나머지는 보드를 보여 주는 창(스크롤·확대 가능)
        if (panelHidden) {
            viewRect.set(l, t, r, b)
            panelRect.setEmpty()
            scrollRect.setEmpty()
        } else {
            val panelW = ((r - l) * 0.36f).coerceIn(min(dp(240f), (r - l) * 0.45f), dp(340f))
            viewRect.set(l, t, r - panelW - pad, b)
            panelRect.set(viewRect.right + pad, t, r, b)
        }

        // 최소 배율 = 보드 전체가 창에 들어옴, 기본 배율 = 칸이 손가락으로 누르기 좋은 크기
        minCs = min((boardRight - viewRect.left) / (Game.W + 0.6f), viewRect.height() / (Game.H + 0.6f))
        maxCs = max(minCs, dp(72f))
        if (!zoomInit) {
            cs = if (startZoomFit) minCs else dp(DEFAULT_CELL_DP).coerceIn(minCs, maxCs)
            ox = boardCenterX - cs * Game.W / 2f
            oy = viewRect.centerY() - cs * Game.H / 2f
            zoomInit = true
        } else {
            val n = cs.coerceIn(minCs, maxCs)
            if (n != cs) zoomAt(boardCenterX, viewRect.centerY(), n / cs)
        }
        clampPan()
    }

    /** 보드가 창 밖으로 완전히 밀려나지 않게 위치 보정. 창보다 작으면 가운데 정렬. */
    private fun clampPan() {
        val m = cs * 0.3f
        val bw = cs * Game.W
        val bh = cs * Game.H
        ox = if (bw + 2 * m <= boardRight - viewRect.left) boardCenterX - bw / 2f
        else ox.coerceIn(boardRight - m - bw, viewRect.left + m)
        oy = if (bh + 2 * m <= viewRect.height()) viewRect.centerY() - bh / 2f
        else oy.coerceIn(viewRect.bottom - m - bh, viewRect.top + m)
        boardRect.set(ox, oy, ox + bw, oy + bh)
    }

    /** (fx, fy) 화면 지점을 고정한 채 factor 배 확대/축소 */
    private fun zoomAt(fx: Float, fy: Float, factor: Float) {
        val n = (cs * factor).coerceIn(minCs, maxCs)
        if (n == cs) return
        ox = fx - (fx - ox) * n / cs
        oy = fy - (fy - oy) * n / cs
        cs = n
        clampPan()
    }

    private fun togglePanel() {
        panelHidden = !panelHidden
        scrollY = 0f
        computeLayout()
    }

    /** 보드 오른쪽 위 버튼 열: 패널 토글 + 확대/축소. 패널을 숨기면 속도·조합법·품질·선택 행동 버튼도 간략하게 표시. */
    private fun drawSideControls(c: Canvas) {
        sideRect.setEmpty()
        if (showRecipes) return
        val gap = dp(6f)
        val zoomIn = { zoomAt(boardCenterX, viewRect.centerY(), 1.35f) }
        val zoomOut = { zoomAt(boardCenterX, viewRect.centerY(), 1f / 1.35f) }
        val zoomFit = { zoomAt(boardCenterX, viewRect.centerY(), minCs / cs) }

        if (!panelHidden) {
            val s = dp(38f)
            val x = viewRect.right - dp(8f) - s
            var y = viewRect.top + dp(8f)
            button(c, RectF(x, y, x + s, y + s), "»", color = SIDE_BTN, action = ::togglePanel)
            y += s + gap * 2
            button(c, RectF(x, y, x + s, y + s), "+", enabled = cs < maxCs, color = SIDE_BTN, action = zoomIn)
            y += s + gap
            button(c, RectF(x, y, x + s, y + s), "−", enabled = cs > minCs, color = SIDE_BTN, action = zoomOut)
            y += s + gap
            button(c, RectF(x, y, x + s, y + s), tr("전체", "Fit", "全体", "全图"), enabled = cs > minCs, color = SIDE_BTN, action = zoomFit)
            return
        }

        val w = dp(116f)
        val bh = dp(34f)
        val x = viewRect.right - dp(8f) - w
        var y = viewRect.top + dp(8f)
        // "패널 보기"·정지는 고정, 그 아래는 화면보다 길면 위아래로 스크롤
        button(c, RectF(x, y, x + w - bh - gap, y + bh), tr("« 패널 보기", "« Show panel", "« パネル表示", "« 显示面板"), color = SIDE_BTN, action = ::togglePanel)
        pauseButton(c, RectF(x + w - bh, y, x + w, y + bh), SIDE_BTN)
        y += bh + gap
        sideRect.set(x - dp(4f), y, viewRect.right, viewRect.bottom - dp(4f))
        val top = y
        val dy = -sideScroll
        c.save()
        c.clipRect(sideRect)
        c.translate(0f, dy)
        fun btn(l: Float, r: Float, label: String, enabled: Boolean, color: Int, action: () -> Unit) =
            button(c, RectF(l, y, r, y + bh), label, enabled, color, clip = sideRect, dy = dy, action = action)
        fun row(label: String, enabled: Boolean, color: Int, action: () -> Unit) {
            btn(x, x + w, label, enabled, color, action)
            y += bh + gap
        }

        y = drawSideStatus(c, x, y, w) + gap
        // 확대/축소는 한 줄에 3개
        val bw3 = (w - gap * 2) / 3f
        btn(x, x + bw3, "+", cs < maxCs, SIDE_BTN, zoomIn)
        btn(x + bw3 + gap, x + bw3 * 2 + gap, "−", cs > minCs, SIDE_BTN, zoomOut)
        btn(x + (bw3 + gap) * 2, x + w, tr("전체", "Fit", "全体", "全图"), cs > minCs, SIDE_BTN, zoomFit)
        y += bh + gap
        val bw2 = (w - gap) / 2f
        qualityAct()?.let { row(it.short, it.enabled, it.color, it.action) }
        val anchorTop = y + dy
        btn(x, x + bw2, "${speed}x ▾", true, if (speed > 1) BTN_GOLD else SIDE_BTN) {
            speedAnchor.set(x, anchorTop, x + bw2, anchorTop + bh)
            showSpeedMenu = true
        }
        btn(x + bw2 + gap, x + w, tr("조합법", "Recipes", "レシピ", "配方"), true, SIDE_BTN) { showRecipes = true }
        y += bh + gap * 2

        passAct()?.let { row(it.short, it.enabled, it.color, it.action) }
        game.selected?.let { sel -> for (a in selectionActs(sel)) row(a.short, a.enabled, a.color, a.action) }
        c.restore()

        // 스크롤 범위 보정 + 스크롤바
        val contentH = y - gap - top
        val maxScroll = max(0f, contentH - sideRect.height())
        sideScroll = sideScroll.coerceIn(0f, maxScroll)
        // 버튼이 없는 아래쪽 빈 곳을 끌면 보드가 움직이도록 터치 영역을 내용 높이까지만
        sideRect.bottom = min(sideRect.bottom, top + contentH)
        if (maxScroll > 0f) {
            val trackH = sideRect.height()
            val thumbH = max(dp(24f), trackH * trackH / contentH)
            val thumbY = sideRect.top + (trackH - thumbH) * (sideScroll / maxScroll)
            fill.color = 0x88FFFFFF.toInt()
            c.drawRoundRect(x - dp(4f), thumbY, x - dp(1.5f), thumbY + thumbH, dp(2f), dp(2f), fill)
        }
    }

    /** 보석 배치 패스 (잘못 누르지 않게 두 번 눌러 확정) */
    private fun passAct(): Act? {
        if (!game.canPass) return null
        val armed = System.currentTimeMillis() < passArmedUntil
        val label = if (armed) tr("정말 패스? (바로 전투 시작)", "Really pass? (battle starts now)", "本当にパス？(すぐ戦闘開始)", "确定跳过？(立即开始战斗)") else tr("배치 패스 (공격력 +10%)", "Skip placing (+10% damage)", "配置パス (攻撃力 +10%)", "跳过放置 (攻击力 +10%)")
        return Act(label, if (armed) tr("정말 패스?", "Really pass?", "本当にパス？", "确定跳过？") else tr("패스 +10%", "Pass +10%", "パス +10%", "跳过 +10%"), true, if (armed) BTN_RED else BTN_TEAL) {
            if (System.currentTimeMillis() < passArmedUntil) {
                passArmedUntil = 0L
                game.passRound()
            } else passArmedUntil = System.currentTimeMillis() + 3000L
        }
    }

    /** 품질 업그레이드 행동 (최대 레벨이면 null) */
    private fun qualityAct(): Act? {
        if (game.chanceLevel >= GemDB.maxChanceLevel) return null
        val cost = GemDB.chanceCost(game.chanceLevel)
        val ok = game.gold >= cost && game.state != GameState.GAME_OVER && game.state != GameState.VICTORY
        return Act(tr("품질 업그레이드 (${cost}G)", "Upgrade quality (${cost}G)", "品質アップグレード (${cost}G)", "品质升级 (${cost}G)"), tr("품질↑ ${cost}G", "Quality↑ ${cost}G", "品質↑ ${cost}G", "品质↑ ${cost}G"), ok, BTN_GOLD) { game.upgradeChance() }
    }

    private fun cx(x: Float) = ox + (x + 0.5f) * cs
    private fun cy(y: Float) = oy + (y + 0.5f) * cs

    // =================================================================== 그리기

    /** 글자 모양을 고를 언어. 한중일 한자는 언어마다 모양이 달라서, 고른 언어의 글꼴 모양으로 그림 */
    private var paintLang: Lang? = null
    private var textLocales = LocaleList.getDefault()

    private fun syncTextLocale() {
        if (paintLang == I18n.lang) return
        paintLang = I18n.lang
        textLocales = LocaleList.forLanguageTags(
            when (I18n.lang) { Lang.KO -> "ko-KR"; Lang.EN -> "en-US"; Lang.JA -> "ja-JP"; Lang.ZH -> "zh-CN" }
        )
        text.textLocales = textLocales
        titleText.textLocales = textLocales
        layoutCache.clear()
    }

    override fun onDraw(canvas: Canvas) {
        syncTextLocale()
        canvas.drawColor(BG)
        buttons.clear()
        if (cs <= 1f) computeLayout()
        if (screen == Screen.TITLE) { drawTitle(canvas); drawOptions(canvas); return }
        if (screen == Screen.RECORDS) { drawRecords(canvas); return }

        canvas.save()
        canvas.clipRect(viewRect)
        drawBoard(canvas)
        drawEntities(canvas)
        drawSelection(canvas)
        drawSideControls(canvas)
        drawBoardOverlay(canvas)
        canvas.restore()
        if (!panelHidden) drawPanel(canvas)
        drawSpeedMenu(canvas)
        drawBreakConfirm(canvas)
        drawPauseMenu(canvas)
        drawOptions(canvas)
    }

    /** 정지(일시 정지) 버튼: 두 줄 막대 모양 */
    private fun pauseButton(c: Canvas, r: RectF, color: Int) {
        button(c, r, "", color = color) {
            showSpeedMenu = false
            newGameArmedUntil = 0L
            showPause = true
        }
        val h = min(r.width(), r.height()) * 0.42f
        val bw = h * 0.32f
        val cx = r.centerX()
        val cy = r.centerY()
        fill.color = Color.WHITE
        c.drawRoundRect(cx - bw * 1.6f, cy - h / 2f, cx - bw * 0.6f, cy + h / 2f, dp(1.5f), dp(1.5f), fill)
        c.drawRoundRect(cx + bw * 0.6f, cy - h / 2f, cx + bw * 1.6f, cy + h / 2f, dp(1.5f), dp(1.5f), fill)
    }

    /** 배속 버튼 위(공간이 없으면 아래)에 뜨는 배속 목록. 밖을 누르면 닫힘 */
    private fun drawSpeedMenu(c: Canvas) {
        if (!showSpeedMenu) return
        buttons.clear()
        buttons.add(Button(RectF(0f, 0f, width.toFloat(), height.toFloat()), true, silent = true) { showSpeedMenu = false })
        val pad = dp(6f)
        val ih = dp(38f)
        val gap = dp(4f)
        val w = max(speedAnchor.width(), dp(76f))
        val h = pad * 2 + ih * SPEEDS.size + gap * (SPEEDS.size - 1)
        var top = speedAnchor.top - gap - h
        if (top < safeT + dp(4f)) top = min(speedAnchor.bottom + gap, height - safeB - dp(4f) - h)
        val l = speedAnchor.left.coerceIn(safeL + dp(4f), max(safeL + dp(4f), width - safeR - dp(4f) - w))
        val box = RectF(l, top, l + w, top + h)
        buttons.add(Button(RectF(box), true, silent = true) {})
        fill.color = 0xF21E222B.toInt()
        c.drawRoundRect(box, dp(10f), dp(10f), fill)
        stroke.color = 0xFF555B6A.toInt()
        stroke.strokeWidth = dp(1.5f)
        c.drawRoundRect(box, dp(10f), dp(10f), stroke)
        SPEEDS.forEachIndexed { i, s ->
            val y = top + pad + i * (ih + gap)
            button(c, RectF(l + pad, y, l + w - pad, y + ih), (if (speed == s) "✓ " else "") + "${s}x", color = if (speed == s) BTN_GOLD else BTN) {
                speed = s
                showSpeedMenu = false
            }
        }
    }

    /** 일시 정지 창: 재개 · 랭킹 · 새 게임 · 설정. 열려 있는 동안 게임이 멈춤 */
    private fun drawPauseMenu(c: Canvas) {
        if (!showPause) return
        buttons.clear()
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        buttons.add(Button(RectF(0f, 0f, width.toFloat(), height.toFloat()), true, silent = true) {})

        val w = min(dp(320f), width - dp(32f))
        val pad = dp(18f)
        val inner = w - pad * 2
        val bh = dp(46f)
        val gap = dp(10f)
        val titleH = dp(26f)
        val h = pad + titleH + dp(12f) + bh * 2 + gap + pad
        val l = (width - w) / 2f
        val top = max(safeT + dp(8f), (height - h) / 2f)
        val panel = RectF(l, top, l + w, top + h)
        fill.color = 0xFF1E222B.toInt()
        c.drawRoundRect(panel, dp(14f), dp(14f), fill)
        stroke.color = 0xFF555B6A.toInt()
        stroke.strokeWidth = dp(1.5f)
        c.drawRoundRect(panel, dp(14f), dp(14f), stroke)

        var y = top + pad
        drawWrapped(c, tr("일시 정지", "Paused", "一時停止", "暂停"), l + pad, y, inner, dp(18f), Color.WHITE, bold = true)
        y += titleH + dp(12f)

        val bw = (inner - gap) / 2f
        val x1 = l + pad
        val x2 = x1 + bw + gap
        button(c, RectF(x1, y, x1 + bw, y + bh), tr("▶ 재개", "▶ Resume", "▶ 再開", "▶ 继续"), color = BTN_GREEN) {
            showPause = false
        }
        button(c, RectF(x2, y, x2 + bw, y + bh), tr("★ 랭킹", "★ Rankings", "★ ランキング", "★ 排行榜"), color = BTN_PURPLE) {
            saveProgress()
            recordsScroll = 0f
            recordsBack = Screen.GAME
            screen = Screen.RECORDS
        }
        y += bh + gap
        val armed = System.currentTimeMillis() < newGameArmedUntil
        button(c, RectF(x1, y, x1 + bw, y + bh), if (armed) tr("정말 새 게임?", "Really restart?", "本当に新しいゲーム？", "确定开新游戏？") else tr("새 게임", "New game", "新しいゲーム", "新游戏"), color = if (armed) BTN_RED else BTN) {
            if (System.currentTimeMillis() < newGameArmedUntil) {
                newGameArmedUntil = 0L
                goTitle()
            } else newGameArmedUntil = System.currentTimeMillis() + 3000L
        }
        button(c, RectF(x2, y, x2 + bw, y + bh), tr("⚙ 설정", "⚙ Settings", "⚙ 設定", "⚙ 设置")) { showOptions = true }
    }

    private fun drawBoard(c: Canvas) {
        fill.color = BOARD
        tmpRect.set(boardRect.left - cs * 0.3f, boardRect.top - cs * 0.3f, boardRect.right + cs * 0.3f, boardRect.bottom + cs * 0.3f)
        c.drawRoundRect(tmpRect, cs * 0.3f, cs * 0.3f, fill)

        val inset = cs * 0.04f
        for (x in 0 until Game.W) for (y in 0 until Game.H) {
            fill.color = if ((x + y) % 2 == 0) TILE_A else TILE_B
            c.drawRect(ox + x * cs + inset, oy + y * cs + inset, ox + (x + 1) * cs - inset, oy + (y + 1) * cs - inset, fill)
        }

        // 적의 경로 (흐르는 점선)
        if (routeVersion != game.pathVersion || routeCs != cs || routeOx != ox || routeOy != oy) {
            routeOx = ox
            routeOy = oy
            routePath.reset()
            game.groundPath.forEachIndexed { i, p ->
                if (i == 0) routePath.moveTo(cx(p.x.toFloat()), cy(p.y.toFloat()))
                else routePath.lineTo(cx(p.x.toFloat()), cy(p.y.toFloat()))
            }
            routeVersion = game.pathVersion
            routeCs = cs
        }
        pathPaint.strokeWidth = cs * 0.14f
        pathPaint.color = 0x55FFD24D
        pathPaint.pathEffect = null
        c.drawPath(routePath, pathPaint)
        pathPaint.strokeWidth = cs * 0.08f
        pathPaint.color = 0xCCFFE07A.toInt()
        pathPaint.pathEffect = DashPathEffect(floatArrayOf(cs * 0.25f, cs * 0.35f), -game.time * cs * 2f)
        c.drawPath(routePath, pathPaint)
        pathPaint.pathEffect = null

        // 체크포인트
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        val wps = game.waypoints  // 번호 = 이번 게임의 방문 순서
        wps.forEachIndexed { i, wp ->
            fill.color = when (i) {
                0 -> 0xFF33D45A.toInt()
                wps.size - 1 -> 0xFFFF4545.toInt()
                else -> 0xFF4D8CFF.toInt()
            }
            val px = cx(wp.x.toFloat())
            val py = cy(wp.y.toFloat())
            c.drawCircle(px, py, cs * 0.42f, fill)
            val label = when (i) { 0 -> tr("출발", "Start", "スタート", "起点"); wps.size - 1 -> tr("도착", "Goal", "ゴール", "终点"); else -> i.toString() }
            text.color = Color.WHITE
            text.textSize = if (label.length > 1) cs * 0.32f else cs * 0.5f
            val lw = text.measureText(label)
            if (lw > cs * 0.78f) text.textSize *= cs * 0.78f / lw  // "Start", "スタート" 등 긴 글자
            c.drawText(label, px, py - (text.descent() + text.ascent()) / 2f, text)
        }
        text.typeface = Typeface.DEFAULT
    }

    private fun drawEntities(c: Canvas) {
        // 바위와 보석
        for (x in 0 until Game.W) for (y in 0 until Game.H) {
            val cell = Cell(x, y)
            when (game.cellType(cell)) {
                CellType.ROCK -> drawRock(c, x, y)
                CellType.GEM -> game.towerAt(cell)?.let { drawTower(c, it) }
                else -> {}
            }
        }

        // 적
        for (e in game.enemies) {
            val px = cx(e.x)
            val py = cy(e.y)
            val r = cs * if (e.boss) 0.42f else 0.25f
            var col = e.color
            if (e.slowed) col = blend(col, 0xFF66B3FF.toInt(), 0.55f)
            if (e.poisoned) col = blend(col, 0xFF4DFF33.toInt(), 0.45f)
            if (e.flying) {
                fill.color = 0x55000000
                c.drawOval(px - r * 0.8f, py + cs * 0.25f, px + r * 0.8f, py + cs * 0.4f, fill) // 그림자
                val bob = sin(game.time * 8f + e.progress) * cs * 0.05f
                fill.color = darken(col, 0.75f)
                c.drawOval(px - r * 1.9f, py - r * 0.35f + bob, px - r * 0.3f, py + r * 0.35f + bob, fill)
                c.drawOval(px + r * 0.3f, py - r * 0.35f + bob, px + r * 1.9f, py + r * 0.35f + bob, fill)
                fill.color = col
                c.drawCircle(px, py, r * 0.85f, fill)
            } else {
                fill.color = col
                c.drawCircle(px, py, r, fill)
                stroke.color = 0xAA000000.toInt()
                stroke.strokeWidth = cs * if (e.boss) 0.08f else 0.04f
                c.drawCircle(px, py, r, stroke)
            }
            if (e.stunned) {
                // 기절: 수정 고리
                stroke.color = 0xFFB3FFF2.toInt()
                stroke.strokeWidth = cs * 0.06f
                c.drawCircle(px, py, r * 1.3f, stroke)
            }
            // 체력바
            val w = r * 2.4f
            val by = py - r - cs * 0.18f
            fill.color = Color.BLACK
            c.drawRect(px - w / 2 - 1, by - 1, px + w / 2 + 1, by + cs * 0.1f + 1, fill)
            val f = (e.hp / e.maxHp).coerceIn(0f, 1f)
            fill.color = blend(0xFFFF3333.toInt(), 0xFF4DFF4D.toInt(), f)
            c.drawRect(px - w / 2, by, px - w / 2 + w * f, by + cs * 0.1f, fill)
        }

        // 연쇄 번개
        for (b in game.beams) {
            val a = (b.ttl / Beam.DURATION).coerceIn(0f, 1f)
            stroke.color = b.color
            stroke.alpha = (a * 255).toInt()
            stroke.strokeWidth = cs * 0.09f
            c.drawLine(cx(b.x1), cy(b.y1), cx(b.x2), cy(b.y2), stroke)
            stroke.color = Color.WHITE
            stroke.alpha = (a * 255).toInt()
            stroke.strokeWidth = cs * 0.035f
            c.drawLine(cx(b.x1), cy(b.y1), cx(b.x2), cy(b.y2), stroke)
        }
        stroke.alpha = 255

        // 투사체
        for (p in game.projectiles) {
            fill.color = if (p.crit) Color.WHITE else p.src.stats.color
            c.drawCircle(cx(p.x), cy(p.y), cs * if (p.crit) 0.13f else 0.09f, fill)
        }

        drawDamageTexts(c)
    }

    /** 피해 숫자: 위로 떠오르며 사라짐. 치명타는 크고 주황색 + "!" 로 강조하고 살짝 튀어오름 */
    private fun drawDamageTexts(c: Canvas) {
        val list = game.damageTexts
        if (list.isEmpty()) return
        dmgText.textAlign = Paint.Align.CENTER
        for (t in list) {
            val f = (t.age / DamageText.DURATION).coerceIn(0f, 1f)
            val alpha = ((1f - f * f) * 255).toInt()
            val px = cx(t.x)
            val py = cy(t.y) - f * cs * 0.8f
            val label: String
            if (t.crit) {
                // 처음 0.15초 동안 크게 튀었다가 제자리 크기로
                val pop = if (f < 0.2f) 1f + (0.2f - f) * 2.5f else 1f
                dmgText.textSize = cs * 0.5f * pop
                dmgText.color = 0xFFFF9A1F.toInt()
                label = formatShort(t.amount) + "!"
            } else {
                dmgText.textSize = cs * 0.32f
                dmgText.color = Color.WHITE
                label = formatShort(t.amount)
            }
            dmgOutline.textSize = dmgText.textSize
            dmgOutline.strokeWidth = dmgText.textSize * 0.16f
            dmgOutline.alpha = alpha
            dmgText.alpha = alpha
            c.drawText(label, px, py, dmgOutline)
            c.drawText(label, px, py, dmgText)
            if (t.crit && f < 0.5f) {
                // 작은 "치명타" 꼬리표
                val tag = tr("치명타", "CRIT", "会心", "暴击")
                val ts = dmgText.textSize
                dmgText.textSize = cs * 0.2f
                dmgOutline.textSize = dmgText.textSize
                dmgOutline.strokeWidth = dmgText.textSize * 0.2f
                dmgText.color = 0xFFFFE066.toInt()
                dmgText.alpha = alpha
                c.drawText(tag, px, py - ts * 0.9f, dmgOutline)
                c.drawText(tag, px, py - ts * 0.9f, dmgText)
            }
        }
    }

    private fun drawRock(c: Canvas, x: Int, y: Int) {
        val l = ox + x * cs
        val t = oy + y * cs
        fill.color = 0xFF5E5A55.toInt()
        tmpRect.set(l + cs * 0.1f, t + cs * 0.1f, l + cs * 0.9f, t + cs * 0.9f)
        c.drawRoundRect(tmpRect, cs * 0.15f, cs * 0.15f, fill)
        fill.color = 0xFF7A756F.toInt()
        tmpRect.set(l + cs * 0.18f, t + cs * 0.16f, l + cs * 0.75f, t + cs * 0.55f)
        c.drawRoundRect(tmpRect, cs * 0.12f, cs * 0.12f, fill)
    }

    private fun drawTower(c: Canvas, t: Tower) {
        val px = cx(t.cell.x.toFloat())
        val py = cy(t.cell.y.toFloat())
        val half = cs * 0.43f

        fill.color = 0xFF2E313B.toInt()
        tmpRect.set(px - half, py - half, px + half, py + half)
        c.drawRoundRect(tmpRect, cs * 0.12f, cs * 0.12f, fill)

        val sp = t.special
        if (sp == null) {
            val qi = t.quality.ordinal
            val bob = if (t.kept) 0f else sin(game.time * 3f + t.cell.x) * cs * 0.04f
            gemArt.drawBasic(c, px, py - cs * 0.05f + bob, cs, t.stats.color, t.quality, game.time + t.cell.x * 0.7f + t.cell.y * 0.3f)
            // 품질 점
            fill.color = GOLD
            val n = qi + 1
            val gap = cs * 0.11f
            val startX = px - gap * (n - 1) / 2f
            for (i in 0 until n) c.drawCircle(startX + gap * i, py + cs * 0.35f, cs * 0.035f, fill)
        } else {
            gemArt.drawSpecial(c, px, py - cs * 0.03f, cs, t.stats.color, sp, game.time + t.cell.x * 0.7f + t.cell.y * 0.3f)
            if (!sp.hidden) gemArt.drawUpgradeStar(c, px + cs * 0.27f, py + cs * 0.27f, cs * 0.15f, t.specialLevel, GemDB.MAX_SPECIAL_LEVEL, game.time)
        }

        if (!t.kept) {
            val combinable = game.state == GameState.BUILD_CHOOSE && game.countSame(t) >= 2
            stroke.color = if (combinable) 0xFF66FF77.toInt() else 0xCCFFFFFF.toInt()
            stroke.strokeWidth = cs * 0.05f
            val pulse = if (game.state == GameState.BUILD_CHOOSE) (sin(game.time * 5f) * 0.5f + 0.5f) * cs * 0.04f else 0f
            tmpRect.set(px - half - pulse, py - half - pulse, px + half + pulse, py + half + pulse)
            c.drawRoundRect(tmpRect, cs * 0.12f, cs * 0.12f, stroke)
        }
    }

    private fun drawSelection(c: Canvas) {
        val sel = game.selected ?: return
        val ct = game.cellType(sel)
        if (ct != CellType.GEM && ct != CellType.ROCK) {
            game.selected = null
            return
        }
        val px = cx(sel.x.toFloat())
        val py = cy(sel.y.toFloat())
        game.towerAt(sel)?.let { t ->
            val r = t.stats.range * cs
            c.save()
            c.clipRect(boardRect) // 사거리 원이 보드 밖으로 나가지 않게
            fill.color = 0x1AFFFFFF
            c.drawCircle(px, py, r, fill)
            stroke.color = 0x99FFFFFF.toInt()
            stroke.strokeWidth = dp(1.5f)
            c.drawCircle(px, py, r, stroke)
            c.restore()
        }
        stroke.color = GOLD
        stroke.strokeWidth = dp(2.5f)
        tmpRect.set(ox + sel.x * cs, oy + sel.y * cs, ox + (sel.x + 1) * cs, oy + (sel.y + 1) * cs)
        c.drawRoundRect(tmpRect, cs * 0.1f, cs * 0.1f, stroke)

        // 위치 바꾸기 중: 옮길 보석을 하늘색으로 깜빡임
        val mv = game.movingFrom ?: return
        val pulse = sin(game.time * 6f) * 0.5f + 0.5f
        fill.color = MOVE_COLOR
        fill.alpha = (60 + pulse * 70).toInt()
        tmpRect.set(ox + mv.x * cs, oy + mv.y * cs, ox + (mv.x + 1) * cs, oy + (mv.y + 1) * cs)
        c.drawRoundRect(tmpRect, cs * 0.1f, cs * 0.1f, fill)
        fill.alpha = 255
        stroke.color = MOVE_COLOR
        stroke.strokeWidth = dp(3f)
        c.drawRoundRect(tmpRect, cs * 0.1f, cs * 0.1f, stroke)
    }

    private fun drawBoardOverlay(c: Canvas) {
        // 배치 불가 칸 깜빡임
        val fc = flashCell
        if (fc != null && flashTime > 0f) {
            fill.color = Color.argb((flashTime / 0.6f * 160).toInt().coerceIn(0, 255), 255, 40, 40)
            c.drawRect(ox + fc.x * cs, oy + fc.y * cs, ox + (fc.x + 1) * cs, oy + (fc.y + 1) * cs, fill)
        }

        // 메시지
        if (game.messageTimer > 0f && game.message.isNotEmpty()) {
            text.textSize = dp(15f)
            text.typeface = Typeface.DEFAULT_BOLD
            text.textAlign = Paint.Align.CENTER
            val tw = text.measureText(game.message)
            val mx = viewRect.centerX()
            val my = viewRect.top + dp(22f)
            val alpha = (game.messageTimer.coerceAtMost(0.5f) / 0.5f)
            fill.color = Color.argb((alpha * 200).toInt(), 0, 0, 0)
            tmpRect.set(mx - tw / 2 - dp(12f), my - dp(17f), mx + tw / 2 + dp(12f), my + dp(9f))
            c.drawRoundRect(tmpRect, dp(10f), dp(10f), fill)
            text.color = Color.argb((alpha * 255).toInt(), 255, 240, 160)
            c.drawText(game.message, mx, my, text)
            text.typeface = Typeface.DEFAULT
        }

        // 게임 종료
        if (game.state == GameState.GAME_OVER || game.state == GameState.VICTORY) {
            fill.color = 0xAA000000.toInt()
            c.drawRect(viewRect, fill)
            text.textAlign = Paint.Align.CENTER
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(44f)
            text.color = if (game.state == GameState.VICTORY) GOLD else Color.WHITE
            c.drawText(if (game.state == GameState.VICTORY) tr("승리!", "Victory!", "勝利！", "胜利！") else tr("게임 오버", "Game Over", "ゲームオーバー", "游戏结束"), viewRect.centerX(), viewRect.centerY() - dp(52f), text)
            text.typeface = Typeface.DEFAULT
            lastRecord?.let { r ->
                text.textSize = dp(14f)
                text.color = TEXT_DIM
                c.drawText(if (r.wave >= Game.MAX_WAVE) Leaderboard.formatDamage(r.bossDamage).let { tr("최종 보스 피해 $it", "Final boss damage $it", "最終ボスへのダメージ $it", "对最终首领伤害 $it") } else tr("웨이브 ${r.wave} 도달", "Reached wave ${r.wave}", "ウェーブ ${r.wave} 到達", "到达第 ${r.wave} 波"), viewRect.centerX(), viewRect.centerY() - dp(24f), text)
                text.typeface = Typeface.DEFAULT_BOLD
                text.color = GOLD
                c.drawText(lastRank?.let { tr("랭킹 ${it}위!", "Rank #$it!", "ランキング ${it}位！", "排名第${it}！") } ?: tr("10위 밖 기록", "Outside the top 10", "10位圏外", "未进前10名"), viewRect.centerX(), viewRect.centerY() - dp(2f), text)
                text.typeface = Typeface.DEFAULT
            }
            val bw = min(dp(130f), (viewRect.width() - dp(32f)) / 2f)
            val top = viewRect.centerY() + dp(14f)
            button(c, RectF(viewRect.centerX() - bw - dp(4f), top, viewRect.centerX() - dp(4f), top + dp(44f)), tr("다시 하기", "Play again", "もう一度", "再来一局"), color = BTN_GREEN) { startGame() }
            button(c, RectF(viewRect.centerX() + dp(4f), top, viewRect.centerX() + bw + dp(4f), top + dp(44f)), tr("처음 화면", "Title screen", "タイトルへ", "返回标题")) { goTitle() }
        }

        if (showRecipes) drawRecipeWindow(c)
    }

    /** 보석 부수기 확인 팝업. 이 팝업이 떠 있는 동안에는 팝업 버튼만 눌림. */
    private fun drawBreakConfirm(c: Canvas) {
        val cell = confirmBreak ?: return
        val t = game.towerAt(cell)
        if (t == null || !game.canBreakGem(cell)) { confirmBreak = null; return }
        buttons.clear()
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        val w = min(dp(320f), width - dp(32f))
        val inner = w - dp(36f)
        val gem = t.stats.name
        val body = tr("「$gem」을(를) 부술까요?\n부순 보석은 되돌릴 수 없습니다. (비용 없음)",
            "Break \"$gem\"?\nA broken gem can't be restored. (Free)",
            "「$gem」を壊しますか？\n壊した宝石は元に戻せません。(無料)",
            "要粉碎「$gem」吗？\n粉碎的宝石无法恢复。(免费)")
        val textH = wrappedLayout(body, inner, dp(14f), false).height
        val h = dp(18f) + dp(26f) + textH + dp(18f) + dp(44f) + dp(18f)
        val l = (width - w) / 2f
        val top = (height - h) / 2f
        tmpRect.set(l, top, l + w, top + h)
        fill.color = 0xFF1E222B.toInt()
        c.drawRoundRect(tmpRect, dp(14f), dp(14f), fill)
        stroke.color = 0xFF555B6A.toInt()
        stroke.strokeWidth = dp(1.5f)
        c.drawRoundRect(tmpRect, dp(14f), dp(14f), stroke)
        var y = top + dp(18f)
        y += drawWrapped(c, tr("보석 부수기", "Break gem", "宝石を壊す", "粉碎宝石"), l + dp(18f), y, inner, dp(18f), Color.WHITE, bold = true) + dp(8f)
        y += drawWrapped(c, body, l + dp(18f), y, inner, dp(14f), TEXT_DIM) + dp(18f)
        val bw = (inner - dp(10f)) / 2f
        button(c, RectF(l + dp(18f), y, l + dp(18f) + bw, y + dp(44f)), tr("취소", "Cancel", "キャンセル", "取消")) { confirmBreak = null }
        button(c, RectF(l + dp(28f) + bw, y, l + dp(28f) + bw * 2, y + dp(44f)), tr("부수기", "Break", "壊す", "粉碎"), color = BTN_RED) {
            game.breakGem(cell)
            confirmBreak = null
        }
    }

    private fun drawRecipeWindow(c: Canvas) {
        fill.color = 0xF0101318.toInt()
        c.drawRoundRect(viewRect, dp(12f), dp(12f), fill)
        val x = viewRect.left + dp(20f)
        val w = viewRect.width() - dp(40f)
        val top = viewRect.top + dp(12f)
        val bottom = viewRect.bottom - dp(12f)

        c.save()
        c.clipRect(viewRect.left, top, viewRect.right, bottom)
        c.translate(0f, -recipeScroll)
        var y = top + dp(10f)
        y += drawWrapped(c, GemDB.recipes.size.let { tr("특수 조합법 (${it}종)", "Special recipes ($it)", "特殊レシピ (${it}種)", "特殊配方 (${it}种)") }, x, y, w, dp(19f), GOLD, bold = true) + dp(6f)
        y += drawWrapped(c, tr("재료 보석이 필드에 모두 있고 그중 하나가 이번 라운드 보석이면, 선택 단계에서 그 보석을 눌러 합성할 수 있습니다. 이미 남긴 재료 보석은 바위가 됩니다.", "If all ingredient gems are on the field and one of them is from this round, tap it during the choose step to combine. Ingredient gems you already kept turn into rocks.", "材料の宝石がすべてフィールドにあり、そのうち1つが今回のラウンドの宝石なら、選択段階でその宝石をタップして合成できます。すでに残した材料の宝石は岩になります。", "如果所有材料宝石都在场上，且其中一颗是本回合的宝石，就可以在选择阶段点击它进行合成。已保留的材料宝石会变成岩石。"), x, y, w, dp(12f), TEXT_DIM) + dp(4f)
        y += drawWrapped(c, tr("초록색 = 지금 필드에 있는 재료", "Green = ingredients on the field now", "緑色 = 今フィールドにある材料", "绿色 = 当前场上已有的材料"), x, y, w, dp(12f), OWNED, bold = true) + dp(10f)

        for (tier in GemDB.tierNames.indices) {
            val list = GemDB.recipes.filter { it.tier == tier }
            if (list.isEmpty()) continue
            val tierDesc = when (tier) {
                0 -> tr("일반 보석이 핵심 재료", "Key ingredient: a Normal gem", "普通の宝石が主な材料", "核心材料为普通宝石")
                1 -> tr("무결점 보석이 핵심 재료", "Key ingredient: a Flawless gem", "無傷の宝石が主な材料", "核心材料为无瑕宝石")
                2 -> tr("완벽한 보석이 핵심 재료", "Key ingredient: a Perfect gem", "完璧な宝石が主な材料", "核心材料为完美宝石")
                else -> tr("특수 보석 2개 + 무결점 보석 (재료 특수 보석의 강화는 사라짐)", "2 special gems + a Flawless gem (upgrades on ingredient gems are lost)", "特殊宝石2個 + 無傷の宝石 (材料の特殊宝石の強化は消えます)", "2颗特殊宝石 + 无瑕宝石 (材料特殊宝石的强化会消失)")
            }
            y += drawWrapped(c, "━ ${GemDB.tierNames[tier]} · $tierDesc", x, y, w, dp(14f), Color.WHITE, bold = true) + dp(8f)
            for (r in list) {
                val s = GemDB.special(r.result)
                // 재료 표시 순서는 partLabels와 같게 (특수 보석 먼저)
                val owned = r.specialParts.map { game.hasSpecialOnField(it) } + r.parts.map { game.hasGemOnField(it) }
                val ready = owned.all { it }
                y += drawWrapped(c, "◆ ${r.result.label}" + if (ready) tr("  ✓ 재료 모두 있음", "  ✓ All ingredients ready", "  ✓ 材料がすべてあり", "  ✓ 材料齐全") else "", x, y, w, dp(15f), s.color, bold = true) + dp(2f)

                val sb = SpannableStringBuilder()
                r.partLabels.forEachIndexed { i, label ->
                    if (i > 0) sb.append(" + ")
                    val start = sb.length
                    sb.append(label)
                    sb.setSpan(ForegroundColorSpan(if (owned[i]) OWNED else MISSING), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val key = r.result.name + owned.joinToString("") { if (it) "1" else "0" }
                y += drawWrapped(c, sb, x + dp(16f), y, w - dp(16f), dp(13f), MISSING, key = key) + dp(1f)
                y += drawWrapped(c, s.desc, x + dp(16f), y, w - dp(16f), dp(12f), TEXT_DIM) + dp(10f)
            }
            y += dp(4f)
        }
        y += drawWrapped(c, tr("위아래로 밀어서 스크롤 · 누르면 닫힘", "Swipe up/down to scroll · Tap to close", "上下にスワイプでスクロール · タップで閉じる", "上下滑动滚动 · 点击关闭"), x, y, w, dp(12f), 0xFF8A93A3.toInt())
        c.restore()

        val contentH = y + dp(10f) - top
        val maxScroll = max(0f, contentH - (bottom - top))
        recipeScroll = recipeScroll.coerceIn(0f, maxScroll)
        if (maxScroll > 0f) {
            val trackH = bottom - top
            val thumbH = max(dp(24f), trackH * trackH / contentH)
            val thumbY = top + (trackH - thumbH) * (recipeScroll / maxScroll)
            fill.color = 0x55FFFFFF
            c.drawRoundRect(viewRect.right - dp(7f), thumbY, viewRect.right - dp(3f), thumbY + thumbH, dp(2f), dp(2f), fill)
        }
    }

    // =================================================================== 패널

    private fun drawPanel(c: Canvas) {
        fill.color = PANEL
        c.drawRoundRect(panelRect, dp(12f), dp(12f), fill)

        val pad = dp(12f)
        val x = panelRect.left + pad
        val w = panelRect.width() - pad * 2
        var y = panelRect.top + pad

        y += drawWrapped(c, TITLE, x, y, w, dp(17f), GOLD, bold = true) + dp(4f)
        y += drawWrapped(c, tr("웨이브 ${game.wave}", "Wave ${game.wave}", "ウェーブ ${game.wave}", "第 ${game.wave} 波"), x, y, w, dp(14f), Color.WHITE, bold = true) + dp(2f)
        y += drawWrapped(c, tr("생명 ${game.lives}    골드 ${game.gold}G", "Lives ${game.lives}    Gold ${game.gold}G", "ライフ ${game.lives}    ゴールド ${game.gold}G", "生命 ${game.lives}    金币 ${game.gold}G"), x, y, w, dp(14f), 0xFFFFE9A8.toInt(), bold = true) + dp(8f)

        // 하단 고정 버튼 영역
        val bh = dp(38f)
        val gap = dp(6f)
        val footerTop = panelRect.bottom - pad - bh
        val quality = qualityAct()
        val qualityTop = footerTop - bh - gap
        quality?.let { a -> button(c, RectF(x, qualityTop, x + w, qualityTop + bh), a.label, a.enabled, a.color, action = a.action) }
        // 배속(누르면 고르기) | 조합법 | 정지(누르면 일시 정지 창)
        val sw = bh * 1.6f
        val pw = bh * 1.2f
        val speedRect = RectF(x, footerTop, x + sw, footerTop + bh)
        button(c, speedRect, "${speed}x ▾", color = if (speed > 1) BTN_GOLD else BTN) {
            speedAnchor.set(speedRect)
            showSpeedMenu = true
        }
        button(c, RectF(x + sw + gap, footerTop, x + w - pw - gap, footerTop + bh), if (showRecipes) tr("조합법 닫기", "Close recipes", "レシピを閉じる", "关闭配方") else tr("조합법", "Recipes", "レシピ", "配方")) { showRecipes = !showRecipes }
        pauseButton(c, RectF(x + w - pw, footerTop, x + w, footerTop + bh), BTN)

        // 스크롤 영역
        scrollRect.set(panelRect.left, y, panelRect.right, (if (quality != null) qualityTop else footerTop) - gap)
        contentHeight = drawPanelBody(c, x, w)
        val maxScroll = max(0f, contentHeight - scrollRect.height())
        scrollY = scrollY.coerceIn(0f, maxScroll)
        if (maxScroll > 0f) {
            // 스크롤바
            val trackH = scrollRect.height()
            val thumbH = max(dp(24f), trackH * scrollRect.height() / contentHeight)
            val thumbY = scrollRect.top + (trackH - thumbH) * (scrollY / maxScroll)
            fill.color = 0x55FFFFFF
            c.drawRoundRect(panelRect.right - dp(5f), thumbY, panelRect.right - dp(2f), thumbY + thumbH, dp(2f), dp(2f), fill)
        }
    }

    /** 스크롤되는 패널 본문. @return 콘텐츠 높이 */
    private fun drawPanelBody(c: Canvas, x: Float, w: Float): Float {
        c.save()
        c.clipRect(scrollRect)
        c.translate(0f, scrollRect.top - scrollY)
        var y = 0f
        passAct()?.let { a ->
            button(c, RectF(x, y, x + w, y + dp(38f)), a.label, a.enabled, a.color, scrolled = true, action = a.action)
            y += dp(44f)
        }

        // 선택한 보석의 행동 버튼이 가장 먼저 보이도록 맨 위에 배치
        if (game.selected != null) {
            y = drawSelectionInfo(c, x, y, w) + dp(4f)
            y = divider(c, x, y, w)
        }

        y += drawWrapped(c, stateText(), x, y, w, dp(13f), TEXT_DIM) + dp(10f)
        y = divider(c, x, y, w)

        // 품질 확률
        y += drawWrapped(c, tr("보석 품질 레벨 ${game.chanceLevel}", "Gem quality level ${game.chanceLevel}", "宝石品質レベル ${game.chanceLevel}", "宝石品质等级 ${game.chanceLevel}"), x, y, w, dp(14f), Color.WHITE, bold = true) + dp(2f)
        y += drawWrapped(c, GemDB.chanceText(game.chanceLevel), x, y, w, dp(12f), TEXT_DIM) + dp(6f)
        if (game.passCount > 0) {
            y += drawWrapped(c, tr("패스 ${game.passCount}회 · 모든 보석 공격력 +%.0f%%", "Passed ${game.passCount}x · All gems +%.0f%% damage", "パス ${game.passCount}回 · 全宝石の攻撃力 +%.0f%%", "跳过 ${game.passCount}次 · 所有宝石攻击力 +%.0f%%").format(game.passBonusPct), x, y, w, dp(12f), 0xFF7FE0D0.toInt()) + dp(6f)
        }
        if (game.selected == null) {
            y = divider(c, x, y + dp(4f), w)
            y += drawWrapped(c, tr("보석이나 바위를 눌러 정보를 확인하세요.", "Tap a gem or rock to see its info.", "宝石や岩をタップすると情報が見られます。", "点击宝石或岩石查看信息。"), x, y, w, dp(12f), 0xFF8A93A3.toInt())
        }

        c.restore()
        return y + dp(8f)
    }

    private fun drawSelectionInfo(c: Canvas, x: Float, y0: Float, w: Float): Float {
        var y = y0
        val bh = dp(38f)
        val gap = dp(6f)
        val sel = game.selected ?: return y
        val rock = game.cellType(sel) == CellType.ROCK
        val t = if (rock) null else game.towerAt(sel) ?: return y

        if (t == null) {
            y += drawWrapped(c, tr("바위", "Rock", "岩", "岩石"), x, y, w, dp(15f), Color.WHITE, bold = true) + dp(2f)
            y += drawWrapped(c, tr("적의 길을 막는 장애물입니다.", "An obstacle that blocks the enemy path.", "敵の道をふさぐ障害物です。", "阻挡敌人道路的障碍物。"), x, y, w, dp(12f), TEXT_DIM) + dp(6f)
        } else {
            y += drawWrapped(c, t.stats.name, x, y, w, dp(15f), t.stats.color, bold = true) + dp(6f)
            val sp = t.special
            if (sp != null && !sp.hidden) {
                val max = GemDB.MAX_SPECIAL_LEVEL
                val r = dp(13f)
                gemArt.drawUpgradeStar(c, x + r + dp(2f), y + r, r, t.specialLevel, max, game.time)
                val label = if (t.specialLevel >= max) tr("최대 강화 ★", "Max upgrade ★", "最大強化 ★", "最高强化 ★") else tr("강화 ${t.specialLevel}/$max", "Upgrade ${t.specialLevel}/$max", "強化 ${t.specialLevel}/$max", "强化 ${t.specialLevel}/$max")
                drawWrapped(c, label, x + r * 2 + dp(10f), y + r - dp(9f), w - r * 2 - dp(10f), dp(13f),
                    if (t.specialLevel >= max) GOLD else TEXT_DIM, bold = true)
                y += r * 2 + dp(8f)
            }
        }
        for (a in selectionActs(sel)) {
            button(c, RectF(x, y, x + w, y + bh), a.label, a.enabled, a.color, scrolled = true, action = a.action)
            y += bh + gap
        }
        if (t == null) return y - gap
        if (game.movingFrom == sel) {
            y += drawWrapped(c, tr("옮길 칸을 누르세요. (보석당 1번만)\n빈 칸 → 이동 · 보석/바위 → 자리 교환",
                "Tap where to move. (Once per gem)\nEmpty cell → move · Gem/rock → swap",
                "移動先のマスをタップ。(宝石ごとに1回のみ)\n空きマス → 移動 · 宝石/岩 → 入れ替え",
                "点击要移动到的格子。(每颗宝石限1次)\n空格 → 移动 · 宝石/岩石 → 交换"), x, y, w, dp(12f), MOVE_COLOR, bold = true) + dp(6f)
        }

        for (line in GemDB.describe(t.stats)) y += drawWrapped(c, line, x, y, w, dp(12f), TEXT_DIM)
        if (t.kept) y += drawWrapped(c, formatShort(t.totalDamage).let { tr("처치 ${t.kills} · 누적 피해 $it", "Kills ${t.kills} · Total damage $it", "撃破 ${t.kills} · 累計ダメージ $it", "击杀 ${t.kills} · 累计伤害 $it") }, x, y, w, dp(12f), 0xFFA8E6B0.toInt())
        val sp = t.special
        val uses = if (sp == null) GemDB.recipesUsing(GemKey(t.type, t.quality)) else GemDB.recipesUsing(sp)
        if (uses.isNotEmpty()) {
            y += dp(4f)
            y += drawWrapped(c, tr("재료로 쓰임: ", "Used in: ", "材料になる: ", "可用于: ") + uses.joinToString(", ") { it.result.label }, x, y, w, dp(12f), 0xFFD9B3FF.toInt())
        }
        return y
    }

    /** 행동 버튼: label = 패널용, short = 패널을 숨겼을 때 보드 옆 작은 버튼용 */
    private class Act(val label: String, val short: String, val enabled: Boolean, val color: Int, val action: () -> Unit)

    /** 선택한 보석/바위로 지금 할 수 있는 행동 (패널과 간략 버튼이 같이 사용) */
    private fun selectionActs(sel: Cell): List<Act> {
        val out = ArrayList<Act>()
        if (game.cellType(sel) == CellType.ROCK) {
            val cost = Game.ROCK_REMOVE_COST
            out += Act(tr("바위 제거 (${cost}G)", "Remove rock (${cost}G)", "岩を撤去 (${cost}G)", "移除岩石 (${cost}G)"), tr("바위 제거 ${cost}G", "Remove ${cost}G", "撤去 ${cost}G", "移除 ${cost}G"), game.isBuildState && game.gold >= cost, BTN) { game.removeRock(sel) }
            return out
        }
        val t = game.towerAt(sel) ?: return out

        if (t.kept && t.special != null && t.special?.hidden != true && t.specialLevel < GemDB.MAX_SPECIAL_LEVEL) {
            val cost = GemDB.specialUpgradeCost(t.specialLevel)
            out += Act(tr("특수 보석 강화 (${cost}G)", "Upgrade special gem (${cost}G)", "特殊宝石を強化 (${cost}G)", "强化特殊宝石 (${cost}G)"), tr("강화 ${cost}G", "Upgrade ${cost}G", "強化 ${cost}G", "强化 ${cost}G"), game.isBuildState && game.gold >= cost, BTN_PURPLE) { game.upgradeSpecial(t) }
        }
        if (game.state == GameState.BUILD_CHOOSE && t in game.roundGems) {
            out += Act(tr("이 보석 남기기", "Keep this gem", "この宝石を残す", "保留此宝石"), tr("남기기", "Keep", "残す", "保留"), true, BTN_GREEN) { game.keep(t) }
            for (levels in 1..2) {
                if (!game.canCombine(t, levels)) continue
                val q = GemQuality.entries[t.quality.ordinal + levels]
                val name = if (levels == 1) tr("합성", "Combine", "合成", "合成") else tr("대합성", "Super combine", "大合成", "大合成")
                out += Act("$name → ${I18n.join(q.label, t.type.label)}", "$name → ${q.label}", true, BTN_GOLD) { game.combine(t, levels) }
            }
            for (r in GemDB.recipes) {
                if (game.findRecipeParts(t, r) == null) continue
                out += Act(tr("특수 합성 → ${r.result.label}", "Special combine → ${r.result.label}", "特殊合成 → ${r.result.label}", "特殊合成 → ${r.result.label}"), r.result.label, true, BTN_PURPLE) { game.makeSpecial(t, r) }
            }
        }
        if (game.canBreakGem(sel)) {
            out += Act(tr("보석 부수기 (무료)", "Break gem (free)", "宝石を壊す (無料)", "粉碎宝石 (免费)"), tr("부수기", "Break", "壊す", "粉碎"), true, BTN_RED) { confirmBreak = sel }
        }
        if (game.isBuildState && t.special != null) {
            out += when {
                game.movingFrom == sel -> Act(tr("이동 취소", "Cancel move", "移動キャンセル", "取消移动"), tr("이동 취소", "Cancel move", "移動キャンセル", "取消移动"), true, BTN_RED) { game.cancelMove() }
                t.moved -> Act(tr("위치 바꾸기 사용함", "Move already used", "移動済み", "已使用移动"), tr("이동 사용함", "Moved", "移動済み", "已移动"), false, BTN) {}
                else -> Act(tr("위치 바꾸기 (${Game.MOVE_COST}G)", "Move (${Game.MOVE_COST}G)", "移動 (${Game.MOVE_COST}G)", "移动 (${Game.MOVE_COST}G)"), tr("이동 ${Game.MOVE_COST}G", "Move ${Game.MOVE_COST}G", "移動 ${Game.MOVE_COST}G", "移动 ${Game.MOVE_COST}G"), game.canStartMove(sel), BTN_TEAL) { game.startMove(sel) }
            }
        }
        return out
    }

    /** 패널을 숨겼을 때 간략 버튼 열에 보이는 웨이브/생명/골드 정보. @return 다음 y */
    private fun drawSideStatus(c: Canvas, x: Float, y0: Float, w: Float): Float {
        class Line(val s: String, val size: Float, val color: Int, val bold: Boolean)
        val lines = ArrayList<Line>()
        lines += Line(tr("웨이브 ${game.wave}", "Wave ${game.wave}", "ウェーブ ${game.wave}", "第 ${game.wave} 波"), dp(14f), Color.WHITE, true)
        lines += Line(tr("생명 ${game.lives} · ${game.gold}G", "Lives ${game.lives} · ${game.gold}G", "ライフ ${game.lives} · ${game.gold}G", "生命 ${game.lives} · ${game.gold}G"), dp(13f), 0xFFFFE9A8.toInt(), true)
        if (game.passCount > 0) lines += Line(tr("공격력 +%.0f%%", "Damage +%.0f%%", "攻撃力 +%.0f%%", "攻击力 +%.0f%%").format(game.passBonusPct), dp(12f), 0xFF7FE0D0.toInt(), true)
        val hint = when {
            game.movingFrom != null -> tr("옮길 칸을 누르세요", "Tap where to move", "移動先をタップ", "点击目标格子")
            game.state == GameState.BUILD_PLACE -> {
                val n = "${game.roundGems.size}/${Game.GEMS_PER_ROUND}"
                val next = game.waveInfo(game.wave).label
                tr("보석 배치 $n\n다음: $next", "Place gems $n\nNext: $next", "宝石配置 $n\n次: $next", "放置宝石 $n\n下一波: $next")
            }
            game.state == GameState.BUILD_CHOOSE -> game.waveInfo(game.wave).label.let { next ->
                tr("남길 보석 선택\n다음: $next", "Choose a gem to keep\nNext: $next", "残す宝石を選択\n次: $next", "选择要保留的宝石\n下一波: $next")
            }
            game.state == GameState.WAVE -> {
                val lbl = game.currentWave.label
                val left = game.remainingEnemies
                tr("전투 · $lbl\n남은 적 $left", "Battle · $lbl\nEnemies left $left", "戦闘 · $lbl\n残りの敵 $left", "战斗 · $lbl\n剩余敌人 $left")
            }
            game.state == GameState.VICTORY -> tr("승리!", "Victory!", "勝利！", "胜利！")
            else -> tr("패배", "Defeat", "敗北", "失败")
        }
        lines += Line(hint, dp(12f), if (game.movingFrom != null) MOVE_COLOR else TEXT_DIM, game.movingFrom != null)
        game.selected?.let { sel ->
            val t = game.towerAt(sel)
            if (t != null) lines += Line(t.stats.name, dp(12f), t.stats.color, true)
            else if (game.cellType(sel) == CellType.ROCK) lines += Line(tr("바위", "Rock", "岩", "岩石"), dp(12f), Color.WHITE, true)
        }

        val pad = dp(8f)
        val tw = w - pad * 2
        val layouts = lines.map { wrappedLayout(it.s, tw, it.size, it.bold) }
        val h = layouts.sumOf { it.height } + pad * 2 + dp(2f) * (lines.size - 1)
        tmpRect.set(x, y0, x + w, y0 + h)
        fill.color = 0xCC0E1117.toInt()
        c.drawRoundRect(tmpRect, dp(8f), dp(8f), fill)
        var y = y0 + pad
        lines.forEach { l -> y += drawWrapped(c, l.s, x + pad, y, tw, l.size, l.color, l.bold) + dp(2f) }
        return y0 + h
    }

    private fun stateText(): String = when (game.state) {
        GameState.BUILD_PLACE -> {
            val n = "${game.roundGems.size}/${Game.GEMS_PER_ROUND}"
            val next = game.waveInfo(game.wave).label
            tr("[건설] 보석 배치 $n\n빈 칸을 눌러 무작위 보석을 놓으세요. 보석과 바위로 미로를 만들어 적의 길을 늘리세요.\n다음 웨이브: $next",
                "[Build] Place gems $n\nTap empty cells to place random gems. Use gems and rocks to build a maze and lengthen the enemy path.\nNext wave: $next",
                "[建設] 宝石配置 $n\n空いたマスをタップしてランダムな宝石を置きましょう。宝石と岩で迷路を作り、敵の道を長くしましょう。\n次のウェーブ: $next",
                "[建造] 放置宝石 $n\n点击空格放置随机宝石。用宝石和岩石建造迷宫，拉长敌人的路线。\n下一波: $next")
        }
        GameState.BUILD_CHOOSE ->
            tr("[선택] 테두리가 빛나는 이번 라운드 보석 중 하나를 눌러 남기세요. 나머지는 바위가 됩니다.\n같은 보석 2개 → 합성, 4개 → 대합성 (초록 테두리)",
                "[Choose] Tap one of this round's glowing gems to keep it. The rest turn into rocks.\n2 identical gems → Combine, 4 → Super combine (green outline)",
                "[選択] 枠が光っている今回のラウンドの宝石から1つをタップして残しましょう。残りは岩になります。\n同じ宝石2個 → 合成、4個 → 大合成 (緑の枠)",
                "[选择] 点击本回合发光边框的宝石之一将其保留，其余的会变成岩石。\n2颗相同宝石 → 合成，4颗 → 大合成 (绿色边框)")
        GameState.WAVE -> {
            val lbl = game.currentWave.label
            val left = game.remainingEnemies
            val len = game.groundPath.size
            tr("[전투] 웨이브 ${game.wave} ($lbl)\n남은 적 $left · 경로 ${len}칸",
                "[Battle] Wave ${game.wave} ($lbl)\nEnemies left $left · Path $len cells",
                "[戦闘] ウェーブ ${game.wave} ($lbl)\n残りの敵 $left · 経路 ${len}マス",
                "[战斗] 第 ${game.wave} 波 ($lbl)\n剩余敌人 $left · 路线 ${len}格")
        }
        GameState.GAME_OVER -> tr("웨이브 ${game.wave}에서 패배했습니다.", "Defeated at wave ${game.wave}.", "ウェーブ ${game.wave} で敗北しました。", "在第 ${game.wave} 波失败了。")
        GameState.VICTORY -> tr("축하합니다! 모든 웨이브를 클리어했습니다!", "Congratulations! You cleared every wave!", "おめでとうございます！すべてのウェーブをクリアしました！", "恭喜！你通关了所有波次！")
    }

    private fun divider(c: Canvas, x: Float, y: Float, w: Float): Float {
        fill.color = 0x22FFFFFF
        c.drawRect(x, y, x + w, y + dp(1f), fill)
        return y + dp(10f)
    }

    // =================================================================== UI 도우미

    /**
     * 버튼을 그리고 터치 영역을 등록. scrolled=true면 패널 스크롤 영역 안의 좌표.
     * clip/dy: 다른 스크롤 영역 안의 버튼 (화면 좌표 = r + dy, clip 밖은 터치 안 됨).
     */
    private fun button(
        c: Canvas, r: RectF, label: String, enabled: Boolean = true, color: Int = BTN,
        scrolled: Boolean = false, clip: RectF? = null, dy: Float = 0f, action: () -> Unit,
    ) {
        fill.color = if (enabled) color else BTN_DISABLED
        c.drawRoundRect(r, dp(8f), dp(8f), fill)
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = dp(14f)
        val maxW = r.width() - dp(10f)
        val tw = text.measureText(label)
        if (tw > maxW) text.textSize *= maxW / tw
        text.color = if (enabled) Color.WHITE else 0xFF6A707C.toInt()
        c.drawText(label, r.centerX(), r.centerY() - (text.descent() + text.ascent()) / 2f, text)
        text.typeface = Typeface.DEFAULT

        val hit = RectF(r)
        if (scrolled) {
            hit.offset(0f, scrollRect.top - scrollY)
            if (!hit.intersect(scrollRect)) return
        } else if (clip != null) {
            hit.offset(0f, dy)
            if (!hit.intersect(clip)) return
        }
        buttons.add(Button(hit, enabled, action = action))
    }

    /** 줄바꿈 텍스트 (색 span 지원). @return 높이 */
    private fun drawWrapped(
        c: Canvas, s: CharSequence, x: Float, y: Float, w: Float, size: Float, color: Int,
        bold: Boolean = false, key: String = s.toString(),
    ): Float {
        if (w <= 0f) return 0f
        val layout = wrappedLayout(s, w, size, bold, key)
        layout.paint.color = color
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return layout.height.toFloat()
    }

    /** 줄바꿈 레이아웃 (캐시). 그리기 전에 높이를 미리 알아야 할 때도 사용. */
    private fun wrappedLayout(s: CharSequence, w: Float, size: Float, bold: Boolean, key: String = s.toString()): StaticLayout {
        val cacheKey = "$size|$bold|${w.toInt()}|$key"
        return layoutCache.getOrPut(cacheKey) {
            if (layoutCache.size > 300) layoutCache.clear()
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textLocales = this@GameView.textLocales
                textSize = size
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.1f)
                .build()
        }
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        val u = 1f - t
        return Color.argb(
            255,
            (Color.red(a) * u + Color.red(b) * t).toInt(),
            (Color.green(a) * u + Color.green(b) * t).toInt(),
            (Color.blue(a) * u + Color.blue(b) * t).toInt(),
        )
    }

    private fun darken(a: Int, f: Float) =
        Color.argb(255, (Color.red(a) * f).toInt(), (Color.green(a) * f).toInt(), (Color.blue(a) * f).toInt())

    // =================================================================== 터치

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (screen != Screen.GAME) { onMenuTouch(e); return true }
        if (showOptions && sliderTouch(e)) return true
        if (confirmBreak != null || showOptions || showPause || showSpeedMenu) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
                MotionEvent.ACTION_MOVE -> if (abs(e.y - downY) > touchSlop || abs(e.x - downX) > touchSlop) dragging = true
                MotionEvent.ACTION_UP -> if (!dragging) {
                    val b = buttons.lastOrNull { it.rect.contains(e.x, e.y) }
                    if (b != null) press(b) else confirmBreak = null
                }
            }
            return true
        }
        scaleDetector.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                lastX = e.x
                lastY = e.y
                downScroll = scrollY
                dragging = false
                downInScroll = !showRecipes && scrollRect.contains(e.x, e.y)
                downInRecipe = showRecipes && viewRect.contains(e.x, e.y)
                downInSide = sideRect.contains(e.x, e.y)
                downSideScroll = sideScroll
                downInBoard = !showRecipes && !downInSide && viewRect.contains(e.x, e.y)
                downRecipeScroll = recipeScroll
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                // 손가락 수가 바뀌면 기준점을 다시 잡아 보드가 튀지 않게
                dragging = true
                val skip = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
                focal(e, skip)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && (abs(e.y - downY) > touchSlop || abs(e.x - downX) > touchSlop)) dragging = true
                // 범위는 그릴 때 보정
                if (dragging && downInScroll) scrollY = downScroll - (e.y - downY)
                if (dragging && downInRecipe) recipeScroll = downRecipeScroll - (e.y - downY)
                if (dragging && downInSide) sideScroll = downSideScroll - (e.y - downY)
                val px = lastX
                val py = lastY
                focal(e, -1)
                if (dragging && downInBoard) {
                    ox += lastX - px
                    oy += lastY - py
                    clampPan()
                }
            }
            MotionEvent.ACTION_UP -> if (!dragging) handleTap(e.x, e.y)
        }
        return true
    }

    /** 손가락들의 평균 위치를 lastX/lastY에 저장 (skip 번째 포인터 제외) */
    private fun focal(e: MotionEvent, skip: Int) {
        var sx = 0f
        var sy = 0f
        var n = 0
        for (i in 0 until e.pointerCount) {
            if (i == skip) continue
            sx += e.getX(i); sy += e.getY(i); n++
        }
        if (n > 0) { lastX = sx / n; lastY = sy / n }
    }

    // =================================================================== 시작 화면 / 기록

    /** 게임 화면이면 지금 상태를 저장 (전투 중이면 웨이브 시작 시점). 끝난 게임이면 저장본을 지움 */
    private fun saveProgress() {
        if (!saveEnabled || screen != Screen.GAME) return
        lastSavedState = game.state
        lastSavedWave = game.wave
        val s = game.saveState()
        if (s == null) clearSave() else if (s != savedGame) {
            savedGame = s
            saveStore.save(s)
        }
    }

    private fun clearSave() {
        savedGame = null
        if (saveEnabled) saveStore.clear()
    }

    /** 단계가 바뀔 때마다 저장 (앱이 갑자기 종료돼도 최대한 최근 상태가 남도록) */
    private fun autoSave() {
        if (game.state != lastSavedState || game.wave != lastSavedWave) saveProgress()
    }

    /** 배경 음악 (MainActivity가 연결, 옵션 창에서 켜기/끄기) */
    var bgm: BgmPlayer? = null

    /** 효과음 (MainActivity가 연결). 게임 로직의 효과음도 여기로 보냄 */
    var sfx: SoundPlayer? = null
        set(v) {
            field = v
            game.sounds = v
        }

    private fun continueGame() {
        val s = savedGame ?: return
        if (!game.loadState(s)) {
            clearSave()
            Toast.makeText(context, tr("저장된 게임을 불러오지 못했습니다", "Couldn't load the saved game", "セーブデータを読み込めませんでした", "无法读取存档"), Toast.LENGTH_SHORT).show()
            return
        }
        scrollY = 0f
        showRecipes = false
        confirmBreak = null
        showPause = false
        showSpeedMenu = false
        lastRecord = null
        lastRank = null
        screen = Screen.GAME
        lastSavedState = game.state
        lastSavedWave = game.wave
    }

    /** 시작 화면의 "게임 시작" 전에 끼워 넣을 동작 (MainActivity가 전면 광고를 연결). 없으면 바로 시작 */
    var beforeStart: ((then: () -> Unit) -> Unit)? = null

    private fun startGame() {
        game.newGame()
        clearSave()
        scrollY = 0f
        showRecipes = false
        confirmBreak = null
        showPause = false
        showSpeedMenu = false
        lastRecord = null
        lastRank = null
        screen = Screen.GAME
    }

    private fun goTitle() {
        saveProgress()
        showRecipes = false
        confirmBreak = null
        showPause = false
        showSpeedMenu = false
        screen = Screen.TITLE
    }

    private fun drawTitle(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = menuTime

        // 배경
        if (titleBg == null || titleBgW != width || titleBgH != height) {
            titleBgW = width
            titleBgH = height
            titleBg = LinearGradient(0f, 0f, w, h, intArrayOf(0xFF1B1538.toInt(), 0xFF11142A.toInt(), 0xFF0A0D18.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        titlePaint.shader = titleBg
        c.drawRect(0f, 0f, w, h, titlePaint)
        titlePaint.shader = null
        drawTitleMaze(c, w, h, t)

        // 주변에 떠 있는 작은 보석
        for (i in TITLE_GEMS.indices) {
            val m = TITLE_GEMS[i]
            val by = kotlin.math.sin(t * 0.9f + i * 1.3f) * dp(5f)
            drawGemShape(c, m[0] * w, m[1] * h + by, dp(11f), TITLE_GEM_COLORS[i], 120)
        }

        val l = safeL + dp(16f)
        val r = w - safeR - dp(16f)
        val areaT = safeT + dp(8f)
        val areaB = h - safeB - dp(8f)
        val cy = (areaT + areaB) / 2f
        val cw = min(r - l, dp(660f))
        val x0 = (l + r - cw) / 2f

        // 왼쪽: 빛나는 큰 보석
        val gemCx = x0 + cw * 0.25f
        val g = min(cw * 0.19f, (areaB - areaT) * 0.3f)
        val bob = kotlin.math.sin(t * 1.5f) * dp(5f)
        val gemCy = cy + bob
        val pulse = 1f + kotlin.math.sin(t * 1.8f) * 0.05f

        c.save()
        c.translate(gemCx, gemCy)
        c.rotate(t * 8f)
        titlePaint.color = 0x09FFFFFF
        for (i in 0 until 8) {
            tmpPath.reset()
            tmpPath.moveTo(0f, 0f)
            tmpPath.lineTo(-g * 0.2f, -g * 2.1f)
            tmpPath.lineTo(g * 0.2f, -g * 2.1f)
            tmpPath.close()
            c.drawPath(tmpPath, titlePaint)
            c.rotate(45f)
        }
        c.restore()

        c.save()
        c.translate(gemCx, gemCy)
        c.scale(g * 2.1f * pulse, g * 2.1f * pulse)
        titlePaint.color = Color.WHITE
        titlePaint.shader = titleGlow
        c.drawCircle(0f, 0f, 1f, titlePaint)
        titlePaint.shader = null
        c.restore()

        drawGemShape(c, gemCx, gemCy - g * 0.75f, g, 0xFFA866F2.toInt(), 255)
        drawSparkle(c, gemCx + g * 0.95f, gemCy - g * 0.95f, g * 0.26f, t * 2.2f)
        drawSparkle(c, gemCx - g * 1.15f, gemCy - g * 0.2f, g * 0.15f, t * 2.2f + 2f)
        drawSparkle(c, gemCx + g * 0.45f, gemCy + g * 0.95f, g * 0.13f, t * 2.2f + 4f)

        // 오른쪽: 제목과 버튼
        val colX = x0 + cw * 0.52f
        val colW = cw * 0.48f
        val bh = dp(46f)
        titleText.typeface = Typeface.DEFAULT_BOLD
        titleText.textAlign = Paint.Align.LEFT
        titleText.textSize = dp(32f)
        val tw = titleText.measureText(TITLE)
        if (tw > colW) titleText.textSize *= colW / tw
        val titleH = titleText.textSize * 1.25f
        val saved = savedGame
        val total = titleH + dp(22f) + dp(12f) + dp(30f) + dp(14f) + bh * 2 + dp(10f) + (if (saved != null) bh + dp(10f) else 0f)
        var y = cy - total / 2f

        val base = y + titleText.textSize
        if (titleTextShader == null || titleTextY != base) {
            titleTextY = base
            titleTextShader = LinearGradient(0f, y, 0f, base + dp(4f), 0xFFFFF3C4.toInt(), 0xFFFFB938.toInt(), Shader.TileMode.CLAMP)
        }
        titleText.shader = titleTextShader
        titleText.setShadowLayer(dp(10f), 0f, dp(2f), 0xCC6A2FD0.toInt())
        c.drawText(TITLE, colX, base, titleText)
        titleText.shader = null
        titleText.clearShadowLayer()
        y += titleH

        text.textAlign = Paint.Align.LEFT
        text.typeface = Typeface.DEFAULT
        text.textSize = dp(13.5f)
        text.color = 0xFFC9C2E6.toInt()
        c.drawText(tr("미로를 짓고, 합성하고, 막아내라", "Build the maze. Combine. Hold the line.", "迷路を築き、合成し、守り抜け", "筑迷宫，合宝石，守到底"), colX, y + dp(15f), text)
        y += dp(22f) + dp(12f)

        // 최고 기록
        val best = records.firstOrNull()
        val bestText = if (best == null) tr("첫 기록에 도전하세요", "Go for your first record", "最初の記録に挑戦しよう", "来挑战第一个纪录吧")
        else tr("최고 기록 · ", "Best · ", "最高記録 · ", "最佳纪录 · ") + if (best.wave >= Game.MAX_WAVE) {
            val dmg = Leaderboard.formatDamage(best.bossDamage)
            (if (best.cleared) tr("클리어", "Cleared", "クリア", "通关") else tr("최종 보스", "Final Boss", "最終ボス", "最终首领")) +
                tr(" · 보스 피해 $dmg", " · Boss damage $dmg", " · ボスへのダメージ $dmg", " · 首领伤害 $dmg")
        } else tr("웨이브 ${best.wave}", "Wave ${best.wave}", "ウェーブ ${best.wave}", "第 ${best.wave} 波")
        titlePaint.color = 0xE0231F42.toInt()
        tmpRect.set(colX, y, colX + colW, y + dp(30f))
        c.drawRoundRect(tmpRect, dp(15f), dp(15f), titlePaint)
        text.textSize = dp(12f)
        text.typeface = Typeface.DEFAULT_BOLD
        val maxText = colW - dp(24f)
        val bw = text.measureText(bestText)
        if (bw > maxText) text.textSize *= maxText / bw
        text.color = GOLD
        c.drawText(bestText, colX + dp(12f), tmpRect.centerY() - (text.descent() + text.ascent()) / 2f, text)
        text.typeface = Typeface.DEFAULT
        y += dp(30f) + dp(14f)

        if (saved != null) {
            val w = SAVED_WAVE.find(saved)?.groupValues?.get(1)
            menuButton(c, RectF(colX, y, colX + colW, y + bh), tr("⟳  이어 하기", "⟳  Continue", "⟳  つづきから", "⟳  继续游戏") + (w?.let { tr(" (웨이브 $it)", " (wave $it)", " (ウェーブ $it)", " (第 $it 波)") } ?: ""), 0xFFE0A030.toInt(), 0xFF9A6514.toInt()) { continueGame() }
            y += bh + dp(10f)
        }
        menuButton(c, RectF(colX, y, colX + colW, y + bh), if (saved != null) tr("▶  새 게임", "▶  New game", "▶  新しいゲーム", "▶  新游戏") else tr("▶  게임 시작", "▶  Start game", "▶  ゲーム開始", "▶  开始游戏"), 0xFF43B873.toInt(), 0xFF23774A.toInt()) {
            val gate = beforeStart
            if (gate == null) startGame() else gate { if (screen == Screen.TITLE) startGame() }
        }
        y += bh + dp(10f)
        menuButton(c, RectF(colX, y, colX + colW, y + bh), tr("★  기록 TOP ${Leaderboard.SIZE}", "★  Top ${Leaderboard.SIZE} records", "★  記録 TOP ${Leaderboard.SIZE}", "★  纪录 TOP ${Leaderboard.SIZE}"), 0xFF4A4F8C.toInt(), 0xFF2D3060.toInt()) {
            recordsScroll = 0f
            recordsBack = Screen.TITLE
            screen = Screen.RECORDS
        }
        // 오른쪽 위: 옵션(톱니바퀴) 버튼
        val gs = dp(40f)
        val gr = w - safeR - dp(12f)
        val gt = safeT + dp(12f)
        gearButton(c, RectF(gr - gs, gt, gr, gt + gs))
    }

    /** 톱니바퀴 모양의 옵션 버튼 */
    private fun gearButton(c: Canvas, r: RectF) {
        button(c, r, "", color = if (showOptions) BTN_TEAL else BTN) { showOptions = true }
        val cx = r.centerX()
        val cy = r.centerY()
        val outer = min(r.width(), r.height()) * 0.32f
        val inner = outer * 0.74f
        tmpPath.reset()
        val teeth = 8
        for (i in 0 until teeth * 2) {
            // 이와 홈을 번갈아 그려 톱니 모양을 만듦
            val rad = if (i % 2 == 0) outer else inner
            val a0 = Math.PI * 2 * (i - 0.5) / (teeth * 2)
            val a1 = Math.PI * 2 * (i + 0.5) / (teeth * 2)
            val x0 = cx + (rad * cos(a0)).toFloat()
            val y0 = cy + (rad * sin(a0)).toFloat()
            if (i == 0) tmpPath.moveTo(x0, y0) else tmpPath.lineTo(x0, y0)
            tmpPath.lineTo(cx + (rad * cos(a1)).toFloat(), cy + (rad * sin(a1)).toFloat())
        }
        tmpPath.close()
        tmpPath.addCircle(cx, cy, outer * 0.34f, Path.Direction.CCW)
        tmpPath.fillType = Path.FillType.EVEN_ODD
        fill.color = Color.WHITE
        c.drawPath(tmpPath, fill)
        tmpPath.fillType = Path.FillType.WINDING
    }

    /** 음량 슬라이더. hit = 누를 수 있는 영역 (트랙보다 넉넉하게) */
    private class Slider(val hit: RectF, val left: Float, val right: Float, val set: (Float) -> Unit, val release: () -> Unit) {
        fun valueAt(x: Float) = ((x - left) / (right - left)).coerceIn(0f, 1f)
    }
    private val sliders = ArrayList<Slider>()
    private var activeSlider: Slider? = null

    /** 이름 | 슬라이더 | 퍼센트 한 줄 */
    private fun volumeRow(
        c: Canvas, x: Float, y: Float, w: Float, h: Float, label: String, value: Float, enabled: Boolean,
        set: (Float) -> Unit, release: () -> Unit,
    ) {
        val labelW = w * 0.3f
        val pctW = dp(48f)
        val lh = wrappedLayout(label, labelW, dp(14f), false).height
        drawWrapped(c, label, x, y + (h - lh) / 2f, labelW, dp(14f), TEXT_DIM)
        val knob = dp(10f)
        val trackL = x + labelW + knob
        val trackR = x + w - pctW - knob
        val cy = y + h / 2f
        val v = if (enabled) value else 0f
        fill.color = BTN
        c.drawRoundRect(trackL, cy - dp(3f), trackR, cy + dp(3f), dp(3f), dp(3f), fill)
        val kx = trackL + (trackR - trackL) * v
        fill.color = if (enabled && v > 0f) BTN_TEAL else BTN_DISABLED
        c.drawRoundRect(trackL, cy - dp(3f), kx, cy + dp(3f), dp(3f), dp(3f), fill)
        fill.color = if (enabled) Color.WHITE else 0xFF6A707C.toInt()
        c.drawCircle(kx, cy, knob, fill)
        text.textAlign = Paint.Align.RIGHT
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = dp(13f)
        text.color = if (enabled) Color.WHITE else 0xFF6A707C.toInt()
        val pct = if (v <= 0f) tr("끔", "Off", "オフ", "关") else "${(v * 100).roundToInt()}%"
        c.drawText(pct, x + w, cy - (text.descent() + text.ascent()) / 2f, text)
        text.typeface = Typeface.DEFAULT
        if (enabled) sliders.add(Slider(RectF(trackL - knob * 2, y, trackR + knob * 2, y + h), trackL, trackR, set, release))
    }

    /** 옵션 창의 슬라이더 끌기. 처리했으면 true */
    private fun sliderTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val s = sliders.lastOrNull { it.hit.contains(e.x, e.y) } ?: return false
                activeSlider = s
                s.set(s.valueAt(e.x))
                return true
            }
            MotionEvent.ACTION_MOVE -> activeSlider?.let { it.set(it.valueAt(e.x)); return true }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> activeSlider?.let {
                activeSlider = null
                it.release()
                return true
            }
        }
        return false
    }

    /** 옵션 창: 소리 설정과 언어 설정. 창 밖을 누르거나 닫기를 누르면 닫힘. 게임 중이면 그동안 멈춤 */
    private fun drawOptions(c: Canvas) {
        if (!showOptions) return
        buttons.clear()
        fill.color = 0xAA000000.toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        // 창 밖을 누르면 닫기 (나중에 추가된 버튼이 먼저 눌림)
        buttons.add(Button(RectF(0f, 0f, width.toFloat(), height.toFloat()), true) { showOptions = false })

        val w = min(dp(380f), width - dp(32f))
        val pad = dp(18f)
        val inner = w - pad * 2
        val rowH = dp(40f)
        val gap = dp(8f)
        val titleH = dp(26f)
        val sectionH = dp(22f)
        val h = pad + titleH + dp(12f) + sectionH + rowH * 2 + gap + dp(16f) + sectionH + rowH * 2 + gap + dp(20f) + dp(44f) + pad
        val l = (width - w) / 2f
        val top = max(safeT + dp(8f), (height - h) / 2f)
        val panel = RectF(l, top, l + w, top + h)
        buttons.add(Button(RectF(panel), true, silent = true) {})  // 창 안의 빈 곳은 눌러도 닫히지 않음
        fill.color = 0xFF1E222B.toInt()
        c.drawRoundRect(panel, dp(14f), dp(14f), fill)
        stroke.color = 0xFF555B6A.toInt()
        stroke.strokeWidth = dp(1.5f)
        c.drawRoundRect(panel, dp(14f), dp(14f), stroke)

        var y = top + pad
        drawWrapped(c, tr("옵션", "Options", "オプション", "选项"), l + pad, y, inner, dp(18f), Color.WHITE, bold = true)
        y += titleH + dp(12f)

        // 소리
        drawWrapped(c, tr("소리", "Sound", "サウンド", "声音"), l + pad, y, inner, dp(13f), GOLD, bold = true)
        y += sectionH
        sliders.clear()
        val music = bgm
        volumeRow(c, l + pad, y, inner, rowH, tr("배경 음악", "Music", "BGM", "背景音乐"),
            music?.volume ?: 0f, music != null, { v -> music?.volume = v }, {})
        y += rowH + gap
        val effects = sfx
        volumeRow(c, l + pad, y, inner, rowH, tr("효과음", "Effects", "効果音", "音效"),
            effects?.volume ?: 0f, effects != null, { v -> effects?.volume = v }, { effects?.preview() })
        y += rowH + dp(16f)

        // 언어 (2 x 2)
        drawWrapped(c, tr("언어", "Language", "言語", "语言"), l + pad, y, inner, dp(13f), GOLD, bold = true)
        y += sectionH
        val cellW = (inner - gap) / 2f
        Lang.entries.forEachIndexed { i, lang ->
            val bx = l + pad + (i % 2) * (cellW + gap)
            val by = y + (i / 2) * (rowH + gap)
            val selected = lang == I18n.lang
            button(c, RectF(bx, by, bx + cellW, by + rowH), (if (selected) "✓ " else "") + lang.nativeName,
                color = if (selected) BTN_TEAL else BTN) { setLanguage(lang) }
        }
        y += rowH * 2 + gap + dp(20f)

        button(c, RectF(l + pad, y, l + pad + inner, y + dp(44f)), tr("닫기", "Close", "閉じる", "关闭"), color = BTN_GREEN) {
            showOptions = false
        }
    }

    /** 옵션 창에서 언어를 고름: 저장하고 (Android 13+) 앱 언어로도 등록 */
    private fun setLanguage(lang: Lang) {
        if (lang == I18n.lang) return
        languageStore.save(lang)
        applyLanguage(lang)
    }

    /** 화면 문구를 이 언어로 바꿈 (설정 앱에서 앱 언어를 바꿨을 때 MainActivity도 호출) */
    fun applyLanguage(lang: Lang) {
        if (lang == I18n.lang) return
        I18n.lang = lang
        game.refreshTexts()
        invalidate()
    }

    /** 배경의 희미한 격자와, 적이 지나가는 듯 흐르는 미로 경로 */
    private fun drawTitleMaze(c: Canvas, w: Float, h: Float, t: Float) {
        val cell = dp(36f)
        titlePaint.style = Paint.Style.STROKE
        titlePaint.strokeWidth = dp(1f)
        titlePaint.color = 0x0FFFFFFF
        var x = cell
        while (x < w) { c.drawLine(x, 0f, x, h, titlePaint); x += cell }
        var y = cell
        while (y < h) { c.drawLine(0f, y, w, y, titlePaint); y += cell }

        fun snap(v: Float) = kotlin.math.round(v / cell) * cell
        tmpPath.reset()
        tmpPath.moveTo(snap(TITLE_ROUTE[0] * w), snap(TITLE_ROUTE[1] * h))
        for (i in 2 until TITLE_ROUTE.size step 2) tmpPath.lineTo(snap(TITLE_ROUTE[i] * w), snap(TITLE_ROUTE[i + 1] * h))
        titlePaint.strokeWidth = dp(2f)
        titlePaint.color = 0x38FFD866
        titlePaint.pathEffect = DashPathEffect(floatArrayOf(dp(9f), dp(7f)), -t * dp(16f))
        c.drawPath(tmpPath, titlePaint)
        titlePaint.pathEffect = null
        titlePaint.style = Paint.Style.FILL
    }

    /** 앱 아이콘과 같은 비율의 보석. (cx, top)이 윗면 중앙, g는 절반 너비 */
    private fun drawGemShape(c: Canvas, cx: Float, top: Float, g: Float, color: Int, alpha: Int) {
        val mid = top + g * 0.43f
        val bot = top + g * 1.5f
        fun facet(col: Int, vararg p: Float) {
            tmpPath.reset()
            tmpPath.moveTo(cx + p[0] * g, p[1])
            for (i in 2 until p.size step 2) tmpPath.lineTo(cx + p[i] * g, p[i + 1])
            tmpPath.close()
            titlePaint.color = col
            titlePaint.alpha = alpha
            c.drawPath(tmpPath, titlePaint)
        }
        facet(blend(color, Color.WHITE, 0.3f), -0.57f, top, -0.29f, mid, -1f, mid)
        facet(blend(color, Color.WHITE, 0.7f), -0.57f, top, 0.57f, top, 0.29f, mid, -0.29f, mid)
        facet(color, 0.57f, top, 1f, mid, 0.29f, mid)
        facet(blend(color, Color.BLACK, 0.08f), -1f, mid, -0.29f, mid, 0f, bot)
        facet(blend(color, Color.BLACK, 0.27f), -0.29f, mid, 0.29f, mid, 0f, bot)
        facet(blend(color, Color.BLACK, 0.47f), 0.29f, mid, 1f, mid, 0f, bot)
    }

    /** 커졌다 작아지며 반짝이는 별 */
    private fun drawSparkle(c: Canvas, x: Float, y: Float, r: Float, phase: Float) {
        val s = (kotlin.math.sin(phase) + 1f) / 2f
        val size = r * (0.35f + 0.65f * s)
        val k = size * 0.18f
        tmpPath.reset()
        tmpPath.moveTo(x, y - size)
        tmpPath.lineTo(x + k, y - k)
        tmpPath.lineTo(x + size, y)
        tmpPath.lineTo(x + k, y + k)
        tmpPath.lineTo(x, y + size)
        tmpPath.lineTo(x - k, y + k)
        tmpPath.lineTo(x - size, y)
        tmpPath.lineTo(x - k, y - k)
        tmpPath.close()
        titlePaint.color = Color.WHITE
        titlePaint.alpha = (110 + 145 * s).toInt()
        c.drawPath(tmpPath, titlePaint)
    }

    private fun menuButton(c: Canvas, r: RectF, label: String, top: Int, bottom: Int, action: () -> Unit) {
        val pressed = menuDown && !dragging && r.contains(downX, downY)
        val a = if (pressed) blend(top, Color.BLACK, 0.25f) else top
        val b = if (pressed) blend(bottom, Color.BLACK, 0.25f) else bottom
        val radius = dp(14f)
        titlePaint.color = Color.WHITE
        titlePaint.shader = LinearGradient(0f, r.top, 0f, r.bottom, a, b, Shader.TileMode.CLAMP)
        c.drawRoundRect(r, radius, radius, titlePaint)
        titlePaint.shader = null
        stroke.strokeWidth = dp(1f)
        stroke.color = 0x55FFFFFF
        c.drawRoundRect(r, radius, radius, stroke)
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = dp(16f)
        text.color = Color.WHITE
        c.drawText(label, r.centerX(), r.centerY() - (text.descent() + text.ascent()) / 2f, text)
        text.typeface = Typeface.DEFAULT
        buttons.add(Button(RectF(r), true, action = action))
    }

    private fun drawRecords(c: Canvas) {
        val l = safeL + dp(16f)
        val r = width - safeR - dp(16f)
        var y = safeT + dp(10f)

        text.textAlign = Paint.Align.LEFT
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = dp(20f)
        text.color = GOLD
        c.drawText(tr("기록 TOP ${Leaderboard.SIZE}", "Top ${Leaderboard.SIZE} records", "記録 TOP ${Leaderboard.SIZE}", "纪录 TOP ${Leaderboard.SIZE}"), l, y + dp(24f), text)
        text.typeface = Typeface.DEFAULT
        button(c, RectF(r - dp(92f), y, r, y + dp(36f)), tr("돌아가기", "Back", "戻る", "返回")) { screen = recordsBack }
        button(c, RectF(r - dp(212f), y, r - dp(100f), y + dp(36f)), tr("1위 공유하기", "Share #1", "1位をシェア", "分享第1名"), records.isNotEmpty(), BTN_GREEN) { shareBest() }
        y += dp(42f)
        text.textAlign = Paint.Align.LEFT
        text.textSize = dp(11.5f)
        text.color = TEXT_DIM
        val rule = tr("순위 기준: 최종 보스 피해 > 도달 웨이브 > 보스 시간 > 총 시간 > 남은 생명 > 남은 골드",
            "Ranked by: final boss damage > wave reached > boss time > total time > lives left > gold left",
            "順位基準: 最終ボスへのダメージ > 到達ウェーブ > ボス時間 > 総時間 > 残りライフ > 残りゴールド",
            "排名依据: 对最终首领伤害 > 到达波次 > 首领用时 > 总用时 > 剩余生命 > 剩余金币")
        val ruleW = text.measureText(rule)
        if (ruleW > r - l) text.textSize *= (r - l) / ruleW
        c.drawText(rule, l, y + dp(10f), text)
        y += dp(20f)

        val heads = listOf(
            tr("순위", "Rank", "順位", "排名"),
            tr("최종 보스 피해", "Final boss dmg", "最終ボスへのダメージ", "对最终首领伤害"),
            tr("보스 시간", "Boss time", "ボス時間", "首领用时"),
            tr("총 시간", "Total time", "総時間", "总用时"),
            tr("생명", "Lives", "ライフ", "生命"),
            tr("골드", "Gold", "ゴールド", "金币"),
            tr("도달", "Reached", "到達", "到达"),
        )
        val weights = floatArrayOf(0.7f, 1.4f, 1.1f, 1.1f, 0.7f, 1f, 1.2f)
        val unit = (r - l) / weights.sum()
        fun rowCells(cells: List<String>, rowY: Float, h: Float, color: Int, bold: Boolean) {
            text.textAlign = Paint.Align.CENTER
            text.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            var x = l
            for (i in cells.indices) {
                val w = weights[i] * unit
                text.textSize = dp(13f)
                val tw = text.measureText(cells[i])
                if (tw > w - dp(4f)) text.textSize *= (w - dp(4f)) / tw
                text.color = color
                c.drawText(cells[i], x + w / 2, rowY + h / 2 - (text.descent() + text.ascent()) / 2, text)
                x += w
            }
            text.typeface = Typeface.DEFAULT
        }
        val headH = dp(26f)
        fill.color = BTN
        c.drawRoundRect(l, y, r, y + headH, dp(6f), dp(6f), fill)
        rowCells(heads, y, headH, Color.WHITE, true)
        y += headH + dp(2f)

        val bottom = height - safeB - dp(8f)
        if (records.isEmpty()) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = dp(15f)
            text.color = TEXT_DIM
            c.drawText(tr("아직 기록이 없습니다. 첫 기록을 세워 보세요!", "No records yet. Set your first one!", "まだ記録がありません。最初の記録を作りましょう！", "还没有纪录。来创造第一个纪录吧！"), (l + r) / 2f, (y + bottom) / 2f, text)
            return
        }
        val rowH = dp(32f)
        val maxScroll = max(0f, records.size * rowH - (bottom - y))
        recordsScroll = recordsScroll.coerceIn(0f, maxScroll)
        c.save()
        c.clipRect(l, y, r, bottom)
        records.forEachIndexed { i, rec ->
            val ry = y + i * rowH - recordsScroll
            if (rec === lastRecord) {
                fill.color = 0x559A7420
                c.drawRoundRect(l, ry + dp(1f), r, ry + rowH - dp(1f), dp(6f), dp(6f), fill)
            } else if (i % 2 == 0) {
                fill.color = 0xFF171B24.toInt()
                c.drawRect(l, ry, r, ry + rowH, fill)
            }
            rowCells(
                listOf(
                    "${i + 1}",
                    if (rec.wave >= Game.MAX_WAVE) Leaderboard.formatDamage(rec.bossDamage) else "-",
                    if (rec.wave >= Game.MAX_WAVE) Leaderboard.formatTime(rec.bossTime) else "-",
                    Leaderboard.formatTime(rec.totalTime), "${rec.lives}", "${rec.gold}G",
                    if (rec.cleared) tr("클리어", "Cleared", "クリア", "通关") else tr("웨이브 ${rec.wave}", "Wave ${rec.wave}", "ウェーブ ${rec.wave}", "第 ${rec.wave} 波"),
                ),
                ry, rowH, if (i == 0 || rec.cleared) GOLD else Color.WHITE, i == 0,
            )
        }
        c.restore()
        if (maxScroll > 0f) {
            val trackH = bottom - y
            val thumbH = max(dp(24f), trackH * trackH / (records.size * rowH))
            val thumbY = y + (trackH - thumbH) * (recordsScroll / maxScroll)
            fill.color = 0x55FFFFFF
            c.drawRoundRect(r + dp(3f), thumbY, r + dp(6f), thumbY + thumbH, dp(2f), dp(2f), fill)
        }
    }

    /** 1위 기록을 Play 스토어 다운로드 링크와 함께 공유 */
    private fun shareBest() {
        val best = records.firstOrNull() ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tr("보석 타워 디펜스 1위 기록", "Gem Tower Defense #1 record", "宝石タワーディフェンス 1位の記録", "宝石塔防第1名纪录"))
            putExtra(Intent.EXTRA_TEXT, Leaderboard.shareText(best, DOWNLOAD_URL))
        }
        try {
            context.startActivity(Intent.createChooser(send, tr("1위 기록 공유", "Share #1 record", "1位の記録をシェア", "分享第1名纪录")))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, tr("공유할 수 있는 앱이 없습니다", "No app available to share with", "共有できるアプリがありません", "没有可用于分享的应用"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun onMenuTouch(e: MotionEvent) {
        if (showOptions && sliderTouch(e)) { menuDown = false; return }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                downRecordsScroll = recordsScroll
                menuDown = true
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && (abs(e.y - downY) > touchSlop || abs(e.x - downX) > touchSlop)) dragging = true
                if (dragging && screen == Screen.RECORDS) recordsScroll = downRecordsScroll - (e.y - downY)
            }
            MotionEvent.ACTION_CANCEL -> menuDown = false
            MotionEvent.ACTION_UP -> {
                menuDown = false
                if (!dragging) buttons.lastOrNull { it.rect.contains(e.x, e.y) && it.enabled }?.let { press(it) }
            }
        }
    }

    private fun handleTap(x: Float, y: Float) {
        if (showRecipes) {
            // 조합법 창이 떠 있으면 버튼 외의 터치는 창을 닫음
            val b = buttons.lastOrNull { it.rect.contains(x, y) }
            if (b != null && b.enabled && !viewRect.contains(x, y)) press(b) else { sfx?.tap(); showRecipes = false }
            return
        }
        for (i in buttons.indices.reversed()) {
            val b = buttons[i]
            if (b.rect.contains(x, y)) {
                press(b)
                return
            }
        }
        if (viewRect.contains(x, y) && boardRect.contains(x, y)) {
            val cell = Cell(((x - ox) / cs).toInt(), ((y - oy) / cs).toInt())
            if (!game.inBounds(cell)) return
            if (game.state == GameState.GAME_OVER || game.state == GameState.VICTORY) return
            val placedBefore = game.roundGems.size
            val ok = game.tapCell(cell)
            // 보석을 놓았으면 배치음이 이미 났으므로 터치음은 생략
            if (game.roundGems.size == placedBefore) sfx?.tap()
            if (!ok) {
                flashCell = cell
                flashTime = 0.6f
            }
            if (game.selected != null) scrollY = 0f
        } else if (!panelRect.contains(x, y)) {
            game.cancelMove()
            game.selected = null
        }
    }
}
