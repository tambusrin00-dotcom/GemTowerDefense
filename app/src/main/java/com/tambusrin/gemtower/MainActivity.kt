package com.tambusrin.gemtower

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import com.tambusrin.gemtower.game.I18n

class MainActivity : Activity() {
    private lateinit var gameView: GameView
    private lateinit var bgm: BgmPlayer
    private lateinit var sfx: SoundPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        // 화면을 만들기 전에 언어를 정함 (저장된 선택 → 없으면 폰 언어)
        I18n.lang = LanguageStore(this).load()
        bgm = BgmPlayer(this)
        gameView = GameView(this)
        gameView.bgm = bgm
        sfx = SoundPlayer(this)
        gameView.sfx = sfx
        val ads = AdManager(this)
        gameView.beforeStart = { then -> ads.showThen(then) }
        setContentView(gameView)
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        gameView.resume()
        bgm.onResume()
    }

    override fun onPause() {
        bgm.onPause()
        gameView.pause()
        super.onPause()
    }

    /** 매니페스트에서 locale 변경을 직접 처리: 설정 앱에서 앱 언어/폰 언어를 바꾸면 화면을 다시 만들지 않고 문구만 바꿈 */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        gameView.applyLanguage(LanguageStore(this).load())
    }

    override fun onDestroy() {
        sfx.release()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    private fun hideSystemUi() {
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
