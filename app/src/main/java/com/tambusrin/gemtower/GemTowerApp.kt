package com.tambusrin.gemtower

import android.app.Application
import android.util.Log
import androidx.work.Configuration

/**
 * WorkManager는 앱이 직접 쓰지 않고 AdMob이 내부에서 씀.
 * 기기 저장 공간 부족·DB 파일 손상 등으로 WorkManager 데이터베이스를 열지 못하면
 * 기본 설정에서는 앱 전체가 종료되므로, 로그만 남기고 계속 실행하도록 함
 * (이 경우 광고 일부 기능만 동작하지 않음).
 * 매니페스트에서 기본 WorkManagerInitializer를 제거했기 때문에, 처음 쓰일 때 이 설정으로 초기화됨.
 */
class GemTowerApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setInitializationExceptionHandler { e ->
                Log.e(TAG, "WorkManager 초기화 실패 (게임은 계속 실행)", e)
            }
            .build()

    private companion object {
        const val TAG = "GemTowerApp"
    }
}
