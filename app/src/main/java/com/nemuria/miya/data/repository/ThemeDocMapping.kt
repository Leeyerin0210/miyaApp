package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind

/**
 * Firestore 문서 필드를 도메인 값으로 옮기는 순수 변환.
 *
 * Firestore에 닿지 않는 부분만 모아 둔 이유는 단위 테스트를 위해서다.
 */

/** 문서에 kind가 없으면 스킨 테마로 본다(기존 문서 호환). */
internal fun themeKindOf(raw: String?): ThemeKind =
    if (raw == "voicePack") ThemeKind.VOICE_PACK else ThemeKind.SKIN

/**
 * 기본으로 삼을 테마를 고른다.
 *
 * 문서 ID를 코드에 박아 두면 안 된다 — 관리자 웹으로 만든 테마는 자동 생성된 ID를
 * 갖고, 실제로 그 불일치 때문에 신규 유저의 홈 화면이 비어 있었다. 대신 문서가
 * 스스로 밝히는 isDefault를 따른다.
 *
 * 아무 테마에도 표시가 없으면 첫 번째 테마라도 쓴다. 홈이 비는 것보다는 낫다.
 * 그래서 **넘겨주는 목록의 순서가 결과를 정한다** — 호출부는 갤러리와 같은
 * order 순으로 정렬해 넘겨야 한다. 정렬 없이 넘기면 표시가 없을 때 Firestore가
 * 돌려준 임의 순서의 첫 테마가 기본이 된다.
 */
internal fun defaultThemeIdFrom(themes: List<Theme>): String? =
    themes.firstOrNull { it.isDefault }?.id ?: themes.firstOrNull()?.id
