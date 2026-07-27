package com.nemuria.miya

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MiyaApplication : Application(), ImageLoaderFactory {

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
        // Storage는 cacheControl을 지정하지 않은 파일에 private, max-age=0으로
        // 응답한다. 그러면 Coil이 이미 받아 둔 이미지도 매번 서버에 재검증을 걸어,
        // 테마 이미지가 화면을 열 때마다 한 박자 늦게 떴다. 업로드 쪽에서 캐시
        // 헤더를 붙이도록 고쳤지만(admin STORAGE_CACHE_CONTROL), 그 전에 올라간
        // 파일도 있으므로 여기서도 헤더에 기대지 않는다.
        //
        // 낡은 이미지가 남을 걱정은 없다. 파일을 교체하면 다운로드 토큰이 새로
        // 발급돼 URL이 통째로 달라지므로 캐시 키부터 서로 다르다.
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()
}
