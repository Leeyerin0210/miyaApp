package com.nemuria.miya.ui.shop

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
