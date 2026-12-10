package com.nemuria.miya.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.nemuria.miya.domain.model.BundledFont
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeFont

/**
 * Firestore 문서 필드를 도메인 값으로 옮기는 순수 변환.
 *
 * Firestore에 닿지 않는 부분만 모아 둔 이유는 단위 테스트를 위해서다.
 */

/** 서버에 올린 글꼴을 쓴다는 `font` 필드 값. 이때 `fontUrl`이 있어야 한다. */
internal const val CUSTOM_FONT_KEY = "custom"

/**
 * 테마 문서의 글꼴 필드를 읽는다.
 *
 * - `font`가 앱에 든 글꼴 키면 그것을 쓴다.
 * - `font`가 `custom`이고 `fontUrl`이 있으면 서버 글꼴을 쓴다. `fontBoldUrl`은 선택이다.
 * - 그 밖에는 (필드가 없거나, custom인데 파일이 아직 안 올라왔거나) [ThemeFont.Default].
 */
internal fun themeFontOf(font: String?, fontUrl: String?, fontBoldUrl: String?): ThemeFont {
    if (font == CUSTOM_FONT_KEY) {
        val regular = fontUrl?.takeIf { it.isNotBlank() } ?: return ThemeFont.Default
        return ThemeFont.Remote(regularUrl = regular, boldUrl = fontBoldUrl?.takeIf { it.isNotBlank() })
    }
    return BundledFont.fromKey(font)?.let { ThemeFont.Bundled(it) } ?: ThemeFont.Default
}

/**
 * 목소리·영상 문서가 속한 보이스팩.
 *
 * 테마와 보이스팩을 나누기 전 문서는 `themeId`만 갖고 있다. 이관 스크립트
 * (scripts/migrate-voice-packs.mjs)는 같은 ID로 보이스팩을 만들기 때문에
 * `themeId` 값이 그대로 팩 ID가 된다. 이관이 끝나기 전에도 앱이 동작하도록 읽어 준다.
 */
internal fun assetPackIdOf(packId: String?, legacyThemeId: String?): String =
    packId?.takeIf { it.isNotBlank() } ?: legacyThemeId.orEmpty()

internal fun packIdOf(doc: DocumentSnapshot): String =
    assetPackIdOf(doc.getString("packId"), doc.getString("themeId"))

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
 *
 * 구독자 잠금(minSubMonth > 0)이 걸린 테마는 기본에서 뺀다. 기본 테마는 비구독자도
 * 열 수 있어야 한다. 모두 잠겼으면 null이다.
 */
internal fun defaultThemeIdFrom(themes: List<Theme>): String? {
    val unlocked = themes.filter { it.minSubMonth <= 0 }
    return unlocked.firstOrNull { it.isDefault }?.id ?: unlocked.firstOrNull()?.id
}
