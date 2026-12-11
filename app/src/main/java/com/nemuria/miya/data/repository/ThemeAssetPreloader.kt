package com.nemuria.miya.data.repository

import android.content.Context
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.nemuria.miya.domain.model.Theme
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 테마를 적용하기 전에 그 테마가 쓰는 파일(홈 메인 이미지, 서버 글꼴)을 미리 받아 둔다.
 *
 * 적용은 테마 ID만 바꾸고, 색은 Firestore 캐시에서 바로 온다. 그래서 오프라인에서
 * 적용하면 색만 바뀌고 이미지는 빈 색 덩어리, 글꼴은 기본 글꼴인 어중간한 화면이 됐다.
 * 갤러리 카드는 표지를 먼저 쓰므로, 썸네일이 보인다고 메인 이미지가 받아져 있는 것도 아니다.
 * 다 받은 뒤에만 적용하면 오프라인이든 느린 망이든 반쯤 바뀐 화면이 보이지 않는다.
 *
 * Coil과 글꼴 저장소는 같은 URL로 다시 부르면 받아 둔 것을 쓰므로, 적용 직후 홈이
 * 이 파일을 그대로 쓴다.
 */
@Singleton
class ThemeAssetPreloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fontStore: RemoteFontStore,
) {
    /** 다 받았거나 받을 것이 없으면 true. 하나라도 못 받으면 false. */
    suspend fun preload(theme: Theme): Boolean = preloadThemeAssets(
        imageUrl = theme.imageUrl,
        fontUrls = theme.fontUrls,
        loadImage = { url ->
            context.imageLoader.execute(ImageRequest.Builder(context).data(url).build()) is SuccessResult
        },
        loadFont = { url -> fontStore.fetch(url) != null },
    )
}

/** 이보다 오래 걸리면 못 받은 것으로 본다. 그동안 카드에 로딩이 돈다. */
internal const val THEME_PRELOAD_TIMEOUT_MILLIS = 20_000L

/** [ThemeAssetPreloader]의 판정. 받는 방법을 인자로 받아 테스트에서 바꿔 끼운다. */
internal suspend fun preloadThemeAssets(
    imageUrl: String?,
    fontUrls: List<String>,
    loadImage: suspend (String) -> Boolean,
    loadFont: suspend (String) -> Boolean,
    timeoutMillis: Long = THEME_PRELOAD_TIMEOUT_MILLIS,
): Boolean = withTimeoutOrNull(timeoutMillis) {
    coroutineScope {
        val image = imageUrl?.takeIf { it.isNotBlank() }?.let { url -> async { runCatching { loadImage(url) }.getOrDefault(false) } }
        val fonts = fontUrls.map { url -> async { runCatching { loadFont(url) }.getOrDefault(false) } }
        (listOfNotNull(image) + fonts).awaitAll().all { it }
    }
} ?: false
