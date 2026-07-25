package com.nemuria.miya.ui.shop

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind

/** 갤러리 상단 필터 칩. */
enum class GalleryFilter(val label: String) {
    ALL("전체"),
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
        GalleryFilter.ALL -> themes
        GalleryFilter.SKIN -> themes.filter { it.kind == ThemeKind.SKIN }
        GalleryFilter.VOICE_PACK -> themes.filter { it.kind == ThemeKind.VOICE_PACK }
    }
    if (query.isBlank()) return byKind
    return byKind.filter { it.name.contains(query.trim(), ignoreCase = true) }
}
