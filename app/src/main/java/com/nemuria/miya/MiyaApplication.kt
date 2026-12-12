package com.nemuria.miya

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.google.firebase.auth.FirebaseAuth
import com.nemuria.miya.util.FirebaseStorageAuthInterceptor
import android.util.Log
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.util.AlarmVoiceFetcher
import com.nemuria.miya.util.BroadcastAlarmScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class MiyaApplication : Application(), ImageLoaderFactory {

    @Inject lateinit var broadcastAlarmScheduler: BroadcastAlarmScheduler
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var alarmVoiceFetcher: AlarmVoiceFetcher

    override fun onCreate() {
        super.onCreate()
        // 예전 버전이 만든 익명 세션을 버린다. 로그인하지 않은 이용자에게는 세션을 만들지
        // 않기로 했다(2026-12-12, 처리방침 참고). 치지직 로그인 세션은 그대로 둔다.
        FirebaseAuth.getInstance().let { auth ->
            if (auth.currentUser?.isAnonymous == true) auth.signOut()
        }
        // 오프라인에서 저장한 알람의 목소리를 연결되는 대로 받는다. 연결돼 있으면 바로 한 번 돈다.
        alarmVoiceFetcher.watchNetwork()
        // 업데이트 직후나 오프라인이었던 기기도 앱을 켜면 방송 알림 구독과 옛 정각
        // 예약 정리가 맞춰지도록, 프로세스가 시작될 때마다 한 번 동기화한다.
        appScope.launch {
            try {
                broadcastAlarmScheduler.sync()
            } catch (e: Exception) {
                Log.w("MiyaAlarm", "앱 시작 시 방송 알람 동기화 실패", e)
            }
        }
    }

    /**
     * Coil은 기본 설정으로 GIF를 움직이게 그리지 못한다. 디코더를 등록하지 않으면
     * 첫 프레임만 정지 이미지로 보인다. 미야가 올리는 테마 메인 이미지에 움직이는
     * GIF를 쓸 수 있어야 하므로 여기서 디코더를 붙인다.
     *
     * [ImageDecoderDecoder]는 플랫폼 ImageDecoder를 쓰고 API 28+에서만 동작한다.
     * 이 앱의 minSdk는 26이라 그 아래에서는 [GifDecoder]로 내려간다.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        // 테마·D-Day 이미지는 storage.rules가 로그인과 개방 여부를 보고 내준다.
        // Coil은 Storage SDK를 타지 않고 URL을 직접 열기 때문에, 인증을 실어
        // 보내지 않으면 전부 403이 된다.
        .okHttpClient {
            OkHttpClient.Builder()
                .addInterceptor(FirebaseStorageAuthInterceptor(FirebaseAuth.getInstance()))
                .build()
        }
        // Storage는 cacheControl을 지정하지 않은 파일에 private, max-age=0으로
        // 응답한다. 그러면 Coil이 이미 받아 둔 이미지도 매번 서버에 재검증을 걸어,
        // 테마 이미지가 화면을 열 때마다 한 박자 늦게 떴다. 업로드 쪽에서 캐시
        // 헤더를 붙이도록 고쳤지만(admin STORAGE_CACHE_CONTROL), 그 전에 올라간
        // 파일도 있으므로 여기서도 헤더에 기대지 않는다.
        //
        // 캐시 키는 Coil에 넘긴 URL 문자열이다. 예전에는 파일을 교체하면 다운로드
        // 토큰이 새로 발급돼 URL이 저절로 달라졌지만, 이제 토큰을 쓰지 않으므로
        // 그 효과가 없다. 대신 어드민이 업로드할 때 `?v=<업로드 시각>`을 붙여
        // 교체한 파일이 새 키를 갖게 한다(admin buildStorageUrl).
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()
}
