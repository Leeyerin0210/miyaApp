package com.nemuria.miya.ui.shop

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind

/**
 * 갤러리 상단 필터 칩.
 *
 * `전체`가 있던 시절에는 스킨과 보이스팩이 같은 격자에 섞여, 표지 없는 보이스팩이
 * 고장난 테마 카드처럼 보였다. 한 번에 한 종류만 두어 섞일 일을 없앤다.
 */
enum class GalleryFilter(val label: String) {
    SKIN("테마"),
    VOICE_PACK("보이스팩"),
}

/**
 * 종류 필터와 검색어를 함께 적용한다. 둘은 AND로 겹친다.
 *
 * Firestore에 닿지 않는 순수 함수로 둬서 단위 테스트가 가능하다.
 */
internal fun applyGalleryFilter(
    themes: List<Theme>,
    query: String,
    filter: GalleryFilter,
): List<Theme> {
    val byKind = when (filter) {
        GalleryFilter.SKIN -> themes.filter { it.kind == ThemeKind.SKIN }
        GalleryFilter.VOICE_PACK -> themes.filter { it.kind == ThemeKind.VOICE_PACK }
    }
    if (query.isBlank()) return byKind
    return byKind.filter { it.name.contains(query.trim(), ignoreCase = true) }
}
