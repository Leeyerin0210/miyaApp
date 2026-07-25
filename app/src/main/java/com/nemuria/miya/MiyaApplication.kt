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
        .build()
}
