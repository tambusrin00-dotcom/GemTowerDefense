package com.tambusrin.gemtower

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * Google AdMob 전면 광고.
 * 게임 시작 전에 [showThen]으로 광고를 띄우고, 광고가 닫히면(또는 준비가 안 됐으면 바로) 다음 동작을 실행.
 * 광고 길이(15초 동영상 등)는 코드가 아니라 AdMob 콘솔의 광고 단위 설정(동영상 허용)으로 정해짐.
 */
class AdManager(private val activity: Activity) {
    private val unitId = activity.getString(R.string.admob_interstitial_id)
    private val handler = Handler(Looper.getMainLooper())
    private var ad: InterstitialAd? = null
    private var loading = false
    private var showing = false
    /** 광고를 받는 중에 시작 버튼을 눌렀을 때, 광고가 오면 실행할 동작 */
    private var pending: (() -> Unit)? = null
    private val giveUp = Runnable {
        // 기다려도 광고가 안 오면 광고 없이 시작
        pending?.let { pending = null; it() }
    }

    init {
        // 초기화는 백그라운드에서 (메인 스레드를 막지 않도록)
        Thread {
            MobileAds.initialize(activity) {}
            activity.runOnUiThread { load() }
        }.start()
    }

    private fun load() {
        if (ad != null || loading || activity.isFinishing) return
        loading = true
        InterstitialAd.load(activity, unitId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(loaded: InterstitialAd) {
                loading = false
                ad = loaded
                Log.d(TAG, "전면 광고 준비됨")
                pending?.let {
                    pending = null
                    handler.removeCallbacks(giveUp)
                    show(loaded, it)
                }
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                Log.w(TAG, "전면 광고 불러오기 실패: ${error.code} ${error.message}")
                loading = false
                ad = null
                pending?.let {
                    pending = null
                    handler.removeCallbacks(giveUp)
                    it()
                }
            }
        })
    }

    /**
     * 광고가 준비돼 있으면 보여 주고 닫힌 뒤 [then] 실행.
     * 아직 받는 중이면 최대 [WAIT_MS] 기다렸다가 보여 주고, 끝내 안 오면 광고 없이 [then] 실행 (게임을 막지 않음).
     */
    fun showThen(then: () -> Unit) {
        if (showing || pending != null) return
        val current = ad
        if (current != null) {
            show(current, then)
            return
        }
        load()
        if (!loading) {
            then()
            return
        }
        pending = then
        handler.postDelayed(giveUp, WAIT_MS)
    }

    private fun show(current: InterstitialAd, then: () -> Unit) {
        if (activity.isFinishing) return
        ad = null
        showing = true
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                showing = false
                then()
                load()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "전면 광고 표시 실패: ${error.code} ${error.message}")
                showing = false
                then()
                load()
            }
        }
        current.show(activity)
    }
}

private const val TAG = "GemTowerAds"
private const val WAIT_MS = 5000L
