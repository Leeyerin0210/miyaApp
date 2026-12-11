# 테마 꾹 누르기 보이스팩 시트 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 테마 탭의 보이스팩 칩·목록을 없애고, 테마를 꾹 누르면 그 테마 색으로 물든 시트에 메인 컬러와 연결된 보이스팩을 보여 준다.

**Architecture:** 보이스팩 문서에 `themeIds` 를 더하고, 앱은 순수 함수로 테마별 팩을 고른다. `ShopViewModel` 은 칩 대신 `previewThemeId` 를 들고, 새 `ThemePreviewSheet` 가 그 테마의 색으로 시트를 그린다. 어드민 보이스팩 편집은 테마를 하나 이상 골라야 저장된다.

**Tech Stack:** Kotlin, Jetpack Compose(Material3 `ModalBottomSheet`), Hilt, Firestore / React + TypeScript(Vite), Vitest.

**Spec:** `docs/superpowers/specs/2026-12-11-theme-longpress-voicepack-design.md`

## Global Constraints

- 모든 사용자 문구는 한국어, 기존 말투(“~해요”)를 따른다.
- 새 Firestore 필드 이름은 `themeIds`(문자열 배열). 목소리·영상 문서의 예전 `themeId` 는 건드리지 않는다.
- 시트 강조색은 시트에 띄운 테마의 `primaryHex`, 그 위 글자색은 `buildMiyaColors(color, isDark).onPrimary`.
- 잠긴 테마 시트는 `coverUrl` 만 쓰고 `imageUrl` 로 넘어가지 않는다.
- 짧게 누르기 = 지금처럼 적용. 꾹 누르기 = 시트.
- 안내 문구: `테마를 꾹 누르면 보이스팩을 볼 수 있어요`, 빈 시트: `아직 보이스팩이 없어요`, 적용 버튼: `이 테마 적용하기` / `적용 중`.
- 빌드 전 준비(JDK 21, ANDROID_HOME, google-services.json 복사)는 메모리의 worktree 빌드 사전 준비를 따른다.

## Review Focus

1. 팩의 `themeIds` 가 모두 지워졌거나 draft인 테마를 가리킴 → 기본 테마 시트에 나와야 한다(사라지면 안 됨). — Task 1 테스트
2. 잠긴 테마에 `coverUrl` 이 없음 → 메인 이미지가 아니라 그라데이션. — Task 1 테스트
3. 목소리 재생 중 시트를 아래로 쓸어 닫음 → 소리가 멈춘다. — Task 2 테스트(`closePreview` 가 재생 상태를 지움)
4. 아주 밝은 테마 색(예: `#FFF5E0`) → 적용 버튼 글자가 흰색이 아니라 ink. — Task 3 프리뷰로 눈 확인
5. 기본 테마가 없거나 draft → 연결 안 된 팩은 첫 테마에 붙는다. — Task 1 테스트

---

### Task 1: 팩-테마 연결 모델과 순수 함수

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt` (`VoicePack`)
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/VoicePackRepositoryImpl.kt` (매핑)
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/SubscriberLock.kt` (시트 이미지)
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/GalleryFiltering.kt` (`packsForTheme` 추가)
- Test: `app/src/test/java/com/nemuria/miya/ui/shop/GalleryFilteringTest.kt`
- Test: `app/src/test/java/com/nemuria/miya/domain/model/SubscriberLockTest.kt`

**Interfaces:**
- Produces: `VoicePack.themeIds: List<String> = emptyList()`
- Produces: `internal fun packsForTheme(theme: Theme, themes: List<Theme>, packs: List<VoicePack>): List<VoicePack>` — `packs` 순서 유지
- Produces: `fun Theme.sheetImageUrl(isLocked: Boolean): String?`

- [ ] **Step 1: 실패하는 테스트 쓰기** — `GalleryFilteringTest` 에서 `칩은 테마와 보이스팩 둘뿐이다` 를 지우고 아래를 더한다.

```kotlin
private val def = Theme(id = "def", name = "기본", isDefault = true)
private val winter = Theme(id = "winter", name = "겨울밤")
private val all = listOf(def, winter)

@Test fun `테마에 연결된 팩만 고른다`() {
    val p = VoicePack("p", "겨울 인사", themeIds = listOf("winter"))
    assertEquals(listOf(p), packsForTheme(winter, all, listOf(p)))
    assertEquals(emptyList<VoicePack>(), packsForTheme(def, all, listOf(p)))
}
@Test fun `팩 하나가 여러 테마에 나온다`() {
    val p = VoicePack("p", "공용", themeIds = listOf("def", "winter"))
    assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
    assertEquals(listOf(p), packsForTheme(winter, all, listOf(p)))
}
@Test fun `연결 없는 팩은 기본 테마에 붙는다`() {
    val p = VoicePack("p", "옛 팩")
    assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
    assertEquals(emptyList<VoicePack>(), packsForTheme(winter, all, listOf(p)))
}
@Test fun `보이지 않는 테마만 가리키는 팩도 기본 테마에 붙는다`() {
    val p = VoicePack("p", "지워진 테마 팩", themeIds = listOf("gone"))
    assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
}
@Test fun `기본 테마가 없으면 첫 테마에 붙는다`() {
    val p = VoicePack("p", "옛 팩")
    val noDefault = listOf(winter, Theme(id = "b", name = "봄"))
    assertEquals(listOf(p), packsForTheme(winter, noDefault, listOf(p)))
}
```

`SubscriberLockTest` 에 더한다.

```kotlin
@Test fun `잠긴 테마 시트는 표지만 쓴다`() {
    assertEquals("c", Theme("t", "t", imageUrl = "m", coverUrl = "c").sheetImageUrl(isLocked = true))
    assertNull(Theme("t", "t", imageUrl = "m").sheetImageUrl(isLocked = true))
}
@Test fun `열린 테마 시트는 메인 이미지를 먼저 쓴다`() {
    assertEquals("m", Theme("t", "t", imageUrl = "m", coverUrl = "c").sheetImageUrl(isLocked = false))
    assertEquals("c", Theme("t", "t", coverUrl = "c").sheetImageUrl(isLocked = false))
}
```

- [ ] **Step 2: 실패 확인** — Run: `./gradlew :app:testDebugUnitTest --tests "*GalleryFilteringTest" --tests "*SubscriberLockTest"` → 컴파일 실패(`themeIds`, `packsForTheme`, `sheetImageUrl` 없음).

- [ ] **Step 3: 구현**
  - `VoicePack` 에 `val themeIds: List<String> = emptyList()` (KDoc: 이 팩이 보일 테마들, 비면 기본 테마로 임시 표시).
  - 저장소 매핑: `themeIds = (it.get("themeIds") as? List<*>)?.filterIsInstance<String>().orEmpty()`.
  - `packsForTheme`: 보이는 테마 ID 집합에 걸리는 `themeIds` 가 하나도 없는 팩을 "연결 없음"으로 보고, 그 팩들은 `themes.firstOrNull { it.isDefault } ?: themes.firstOrNull()` 의 ID와 같을 때만 포함.
  - `sheetImageUrl`: 잠김이면 `coverUrl`, 아니면 `imageUrl ?: coverUrl`.
  - `GalleryFilter` enum은 아직 두고(화면이 쓰고 있어 지우면 컴파일이 깨진다) Task 3에서 지운다.

- [ ] **Step 4: 통과 확인** — 같은 명령 → PASS.

- [ ] **Step 5: Commit** — `feat: 보이스팩에 연결 테마를 두고 테마별 팩을 고른다`

### Task 2: ShopViewModel — 칩을 미리보기 상태로 바꾸기

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`

**Interfaces:**
- Consumes: `packsForTheme`, `VoicePack.themeIds`
- Produces (in `GalleryUiState`): `previewThemeId: String?`, `fun previewTheme(): Theme?`, `fun previewPacks(): List<VoicePack>` (= `packsForTheme(previewTheme, themes, packs)`, 미리보기 없으면 빈 목록)
- Produces (in `ShopViewModel`): `fun openPreview(theme: Theme)`, `fun closePreview()`
- Removes: `filter`, `filteredPacks`, `onFilterChange`

- [ ] **Step 1: 구현**
  - `openPreview`: `stopVoice()` 후 `previewThemeId = theme.id`, `expandedPackId = null`.
  - `closePreview`: `stopVoice()` 후 `previewThemeId = null`, `expandedPackId = null`.
  - `applyTheme` / `togglePack` 이 잠금 시트를 띄울 때 `previewThemeId = null` 로 미리보기를 닫는다(시트 두 장이 겹치지 않게).
  - 테마 목록 갱신 때 `previewThemeId` 의 테마가 사라졌으면 `null` 로.
  - 검색은 `filteredThemes` 만 갱신.

- [ ] **Step 2: 컴파일 확인** — Run: `./gradlew :app:compileDebugKotlin` → Task 3 전이라 `ShopScreen.kt` 의 `GalleryFilter` 참조만 남아 실패해야 한다. 다른 오류가 없으면 다음으로.

(커밋은 Task 3과 함께. ViewModel은 MediaPlayer·Hilt 의존이라 단위 테스트를 새로 두지 않고, Review Focus 3은 Task 4의 기기 확인으로 본다.)

### Task 3: 테마 카드 꾹 누르기와 ThemePreviewSheet

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/shop/ThemePreviewSheet.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`

**Interfaces:**
- Consumes: Task 2의 상태·함수, `Theme.sheetImageUrl`, `buildMiyaColors`, `lockBadgeText`, `VoiceAssetRow`
- Produces: `@Composable fun ThemePreviewSheet(theme: Theme, packs: List<VoicePack>, voicesByPack: Map<String, List<VoiceAsset>>, isApplied: Boolean, isLocked: Boolean, isPackLocked: (VoicePack) -> Boolean, expandedPackId: String?, playingVoiceId: String?, isBuffering: Boolean, isPlaying: Boolean, onApply: () -> Unit, onTogglePack: (VoicePack) -> Unit, onPlayVoice: (VoiceAsset) -> Unit, onCreateAlarmWithVoice: (VoiceAsset) -> Unit, onDismiss: () -> Unit)`
- Modifies: `ShopThemeCard(..., onLongClick: () -> Unit = {})`, `VoicePackCard(..., accent: Color = MiyaTheme.colors.primary)`

- [ ] **Step 1: ShopScreen 정리**
  - 칩 `Row` 와 보이스팩 `LazyColumn` 분기 삭제, `GalleryFiltering.kt` 의 `GalleryFilter` enum 삭제, 검색 자리표시자는 `테마 이름으로 검색...` 하나.
  - 검색창 아래 `bodySmall`, `inkMuted` 로 `테마를 꾹 누르면 보이스팩을 볼 수 있어요`.
  - `ShopThemeCard` 의 `.clickable` → `.combinedClickable(onClick, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })`.
  - `uiState.previewTheme()` 가 있으면 `ThemePreviewSheet` 를 띄우고, 콜백은 `applyTheme`, `togglePack`, `playVoice`, `onCreateAlarmWithVoice`(먼저 `stopVoice`), `closePreview` 에 잇는다.
  - `VoicePackCard` 의 `colors.primary` 사용처를 `accent` 로 바꾼다(아이콘 배경 `accent.copy(alpha = 0.12f)` 대신 시트에서는 아래 B안 대로 꽉 찬 `accent` 바탕 + `onAccent` 아이콘이 되도록 `accentFilled: Boolean = false` 를 함께 둔다).

- [ ] **Step 2: ThemePreviewSheet (시안 B)**
  - `ModalBottomSheet`(`skipPartiallyExpanded = true`), 닫힘 → `onDismiss`.
  - 머리: 높이 160dp, `theme.sheetImageUrl(isLocked)` 를 `ContentScale.Crop` 으로, 없으면 `accent` 0.45 → `accent` 세로 그라데이션. 아래 검은 그라데이션 위 흰 글씨로 이름. 잠김이면 왼쪽 위 `LockBadge(theme.minSubMonth)`.
  - 머리 아래 6dp `accent` 띠.
  - `보이스팩 N개` 라벨(`accent` 색) + `VoicePackCard(accent = accent, accentFilled = true, …)` 목록. 비면 `아직 보이스팩이 없어요`.
  - 맨 아래 버튼: 잠김 → `lockBadgeText(theme.minSubMonth)` 글자, 누르면 `onApply`(VM이 잠금 시트로 돌린다). 적용 중 → `적용 중`, `enabled = false`. 그 밖 → `이 테마 적용하기`. 바탕 `accent`, 글자 `buildMiyaColors(accent, isSystemInDarkTheme()).onPrimary`.
  - `@Preview` 세 개: 열린 테마, 잠긴 테마(표지 없음), 밝은 색 `#FFF5E0`.

- [ ] **Step 3: 빌드·테스트** — Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` → BUILD SUCCESSFUL, 모든 테스트 통과.

- [ ] **Step 4: Commit** — `feat: 테마를 꾹 누르면 그 테마 색의 보이스팩 시트를 띄운다` (Task 1~3 변경 포함)

### Task 4: 기기 확인

- [ ] **Step 1:** 에뮬레이터에 설치(`./gradlew :app:installDebug`), 테마 탭에서 확인. Windows에서는 메모리대로 화면 캡처·조작에 adb를 직접 쓴다.
  - 짧게 누르기로 적용되는지, 꾹 누르면 진동과 함께 시트가 뜨는지
  - 시트 색이 그 테마 색인지, 적용 버튼 글자가 읽히는지
  - 목소리 재생 중 시트를 쓸어 닫으면 멈추는지
  - 잠긴 테마 시트가 흐린 표지(또는 그라데이션)만 보이는지, 버튼이 잠금 시트로 가는지
  - 지금 서버 데이터(아직 `themeIds` 없음)에서 모든 팩이 기본 테마 시트에 나오는지

### Task 5: 어드민 — 테마 고르기와 연결 없는 팩 표시

**Files:**
- Modify: `admin/src/voicepacks/types.ts`
- Create: `admin/src/voicepacks/themeLinks.ts`
- Test: `admin/src/voicepacks/themeLinks.test.ts`
- Modify: `admin/src/voicepacks/VoicePackEditPage.tsx`
- Modify: `admin/src/voicepacks/VoicePackListPage.tsx`

**Interfaces:**
- Produces: `VoicePackDoc.themeIds?: string[]`
- Produces: `export function liveThemeIds(themeIds: string[] | undefined, existing: { id: string }[]): string[]` — 지금 있는 테마만 남김
- Produces: `export function isUnlinked(themeIds: string[] | undefined, existing: { id: string }[]): boolean`

- [ ] **Step 1: 실패하는 테스트**

```ts
const themes = [{ id: 'a' }, { id: 'b' }]
it('지금 있는 테마만 남긴다', () => expect(liveThemeIds(['a', 'gone'], themes)).toEqual(['a']))
it('필드가 없으면 빈 목록', () => expect(liveThemeIds(undefined, themes)).toEqual([]))
it('있는 테마가 하나도 없으면 연결 없음', () => {
  expect(isUnlinked(['gone'], themes)).toBe(true)
  expect(isUnlinked([], themes)).toBe(true)
  expect(isUnlinked(['b'], themes)).toBe(false)
})
```

- [ ] **Step 2: 실패 확인** — Run: `cd admin && npx vitest run src/voicepacks/themeLinks.test.ts` → FAIL(모듈 없음).
- [ ] **Step 3: `themeLinks.ts` 구현** 후 같은 명령 → PASS.
- [ ] **Step 4: 편집 화면**
  - `themes` 컬렉션을 `orderBy('order')` 로 한 번 읽어, "기본" 패널에 `span-2` 체크박스 목록 `연결할 테마` 를 둔다(테마 이름, draft면 `(작업 중)` 덧붙임).
  - 불러올 때 `themeIds` 를 `liveThemeIds` 로 걸러 체크 상태로 쓴다.
  - 저장 시 `themeIds` 를 문서에 쓴다. 고른 테마가 없으면 저장 버튼을 `disabled` 로 두고 그 옆에 `테마를 하나 이상 골라야 저장할 수 있습니다` 를 `error-text` 로 보인다. `handleSave` 첫머리에서도 같은 조건이면 토스트 후 반환.
- [ ] **Step 5: 목록 화면** — `themes` 를 구독하고, `isUnlinked(pack.themeIds, themes)` 인 행 상태 칸에 `· 테마 없음` 을 `error-text` 로 붙인다.
- [ ] **Step 6: 확인** — Run: `cd admin && npm test && npx tsc -b` → 통과. 메모리대로 어드민 변경은 브라우저에서 직접 열어 체크박스·저장 막힘·`테마 없음` 표시를 본다(`npm run dev`).
- [ ] **Step 7: Commit** — `feat: 관리자 웹에서 보이스팩에 테마를 연결하고 연결 없는 팩을 표시한다`

### Task 6: 문서

- [ ] `docs/APP-OVERVIEW.md` 의 테마/보이스팩 설명을 "테마를 꾹 누르면 연결된 보이스팩" 으로 고치고, `voicePacks.themeIds` 를 데이터 설명에 더한다. 연결 없는 팩의 임시 처리와 걷어낼 조건(모든 팩 연결)을 한 줄 적는다.
- [ ] Commit — `docs: 테마별 보이스팩 연결을 앱 개요에 적는다`
