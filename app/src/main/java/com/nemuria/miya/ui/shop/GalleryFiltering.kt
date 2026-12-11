package com.nemuria.miya.ui.shop

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoicePack

/**
 * 갤러리 상단 필터 칩.
 *
 * `전체`가 있던 시절에는 스킨과 보이스팩이 같은 격자에 섞여, 표지 없는 보이스팩이
 * 고장난 테마 카드처럼 보였다. 한 번에 한 종류만 두어 섞일 일을 없앤다.
 * 테마와 보이스팩은 서로 다른 컬렉션이라, 칩은 어느 목록을 보여 줄지만 고른다.
 */
enum class GalleryFilter(val label: String) {
    SKIN("테마"),
    VOICE_PACK("보이스팩"),
}

/**
 * 이름에 검색어가 들어간 항목만 남긴다. 대소문자와 앞뒤 공백은 가리지 않는다.
 *
 * Firestore에 닿지 않는 순수 함수로 둬서 단위 테스트가 가능하다.
 */
internal fun <T> filterByName(items: List<T>, query: String, nameOf: (T) -> String): List<T> {
    if (query.isBlank()) return items
    val needle = query.trim()
    return items.filter { nameOf(it).contains(needle, ignoreCase = true) }
}

/**
 * [theme]에 보일 보이스팩. [packs]의 순서를 지킨다.
 *
 * 팩은 여러 테마에 걸릴 수 있다. 보이는 테마([themes])에 걸리는 연결이 하나도 없는 팩
 * (옛 팩이거나, 지워진 테마만 가리키는 팩)은 어디에도 안 보이지 않도록 기본 테마에 붙이고,
 * 기본 테마가 없으면 첫 테마에 붙인다.
 */
internal fun packsForTheme(theme: Theme, themes: List<Theme>, packs: List<VoicePack>): List<VoicePack> {
    val visibleIds = themes.mapTo(HashSet()) { it.id }
    val fallbackId = (themes.firstOrNull { it.isDefault } ?: themes.firstOrNull())?.id
    return packs.filter { pack ->
        val linked = pack.themeIds.filter { it in visibleIds }
        if (linked.isEmpty()) theme.id == fallbackId else theme.id in linked
    }
}
