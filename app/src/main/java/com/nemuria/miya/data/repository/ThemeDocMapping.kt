package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind
import com.nemuria.miya.domain.model.ThemeUnlockMethod

/**
 * Firestore 문서 필드를 도메인 값으로 옮기는 순수 변환.
 *
 * Firestore에 닿지 않는 부분만 모아 둔 이유는 단위 테스트를 위해서다.
 */

/** 문서에 kind가 없으면 스킨 테마로 본다(기존 문서 호환). */
internal fun themeKindOf(raw: String?): ThemeKind =
    if (raw == "voicePack") ThemeKind.VOICE_PACK else ThemeKind.SKIN

/** 문서에 unlockMethod가 없으면 무료로 본다. */
internal fun unlockMethodOf(raw: String?): ThemeUnlockMethod =
    if (raw == "code") ThemeUnlockMethod.CODE else ThemeUnlockMethod.FREE

/** Firestore whereIn 한 번에 넣을 수 있는 값의 최대 개수. */
internal const val WHERE_IN_LIMIT = 30

/** 테마가 많아지면 whereIn 한도에 걸리므로 나눠서 질의한다. */
internal fun chunkForWhereIn(ids: Collection<String>): List<List<String>> =
    ids.toList().chunked(WHERE_IN_LIMIT)

/**
 * 기본으로 삼을 테마를 고른다.
 *
 * 문서 ID를 코드에 박아 두면 안 된다 — 관리자 웹으로 만든 테마는 자동 생성된 ID를
 * 갖고, 실제로 그 불일치 때문에 신규 유저의 홈 화면이 비어 있었다. 대신 문서가
 * 스스로 밝히는 isDefault를 따른다.
 *
 * 아무 테마에도 표시가 없으면 첫 번째 테마라도 쓴다. 홈이 비는 것보다는 낫다.
 */
internal fun defaultThemeIdFrom(themes: List<Theme>): String? =
    themes.firstOrNull { it.isDefault }?.id ?: themes.firstOrNull()?.id

/**
 * 무료 테마 목록과 개방된 숨김 테마를 하나로 합친다.
 *
 * 숨김 테마는 목록 쿼리로 가져올 수 없어 문서 단위로 따로 관찰한다. 그 둘을
 * 여기서 합치는데, 같은 테마가 양쪽에 나오면(무료 테마를 개방한 경우) 무료 목록
 * 쪽을 남겨 갤러리 정렬 순서를 지킨다.
 */
internal fun mergeThemes(
    free: List<Theme>,
    unlockedDocs: List<Theme>,
    unlockedIds: Set<String>,
): List<Theme> {
    val byId = LinkedHashMap<String, Theme>()
    free.forEach { byId[it.id] = it }
    unlockedDocs.forEach { theme -> byId.putIfAbsent(theme.id, theme) }
    return byId.values.map { theme ->
        theme.copy(isUnlocked = theme.isDefault || theme.id in unlockedIds)
    }
}
