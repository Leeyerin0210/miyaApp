# 보이스팩을 테마와 다른 방식으로 보여주기

작성일: 2026-07-28

## 배경

`테마` 화면(`ui/shop/ShopScreen.kt`)은 스킨 테마(`ThemeKind.SKIN`)와 보이스팩(`ThemeKind.VOICE_PACK`)을 **같은 3열 그리드에 섞어서** 보여준다. 상단 칩이 `전체 | 테마 | 보이스팩`이고 기본값이 `전체`라, 첫 화면에서 두 종류가 나란히 놓인다.

두 종류는 성격이 다르다.

**보이스팩은 표지가 없을 때가 많다.** 그리드 카드는 표지 이미지를 전제로 만들어졌다. `imageUrl`이 없으면 `ShopThemeCard`가 강조색 그라데이션 위에 ♪ 아이콘을 그려 빈칸을 메우는데(`ShopScreen.kt:206-231`), 이건 "보여줄 게 없다"를 가리는 장치지 보여줄 것이 아니다.

**보이스팩은 표지가 있어도 스킨과 구분되지 않는다.** 그래서 `보이스` 배지를 카드 위에 덧붙였다(`ShopScreen.kt:245-260`). 같은 격자에 섞어 놓은 탓에 생긴 군더더기다.

**보이스팩은 "적용"이 없다.** `Theme.isApplicable`이 `kind == SKIN`일 때만 참이다. 그리드 카드는 누르면 적용할 수 있는 물건처럼 보이지만 보이스팩은 아니다. 상세 시트에서야 "개방 완료 · 알람에서 선택할 수 있습니다"라는 안내로 대신한다.

**보이스팩의 핵심 정보는 그리드에 안 들어간다.** 목소리가 몇 개인지, 어떤 목소리인지가 판단 기준인데 카드에는 이름 하나뿐이다.

결과적으로 보이스팩 카드는 "표지 없는 고장난 테마 카드"처럼 읽힌다.

### 기존 구조에서 온 제약

**보안 규칙상 갤러리에 보이는 보이스팩은 목소리를 읽을 수 있다.** `firestore.rules:32-37`이 `voices` 읽기를 `isFreeTheme(themeId) || isUnlocked(themeId)`로 허용한다. 갤러리 목록(`AccessibleThemes.visibleThemes`)은 정의상 "무료 테마 ∪ 개방한 테마"다. 두 집합이 일치하므로 **미개방 상태에서도 목소리 개수와 미리듣기가 가능하다.** 새 Firestore 필드나 백필이 필요 없다.

**여러 테마의 목소리를 한 번에 가져오는 경로가 이미 있다.** `ShopViewModel`은 선택된 한 테마만 `getThemeVoices(theme.id)`로 구독하지만(`ShopViewModel.kt:112-116`), `VoiceRepository.getAllVoices()`는 접근 가능한 모든 테마의 목소리를 chunked `whereIn`으로 가져와 앱 스코프에서 공유한다(`VoiceRepositoryImpl.kt:49-58`, `@Singleton` 바인딩). `AlarmViewModel.allThemeVoices`(`:140-146`)가 이미 이 흐름을 `getVisibleThemesWithState()`와 합쳐 테마별로 묶어 쓰고 있다. **새 저장소 메서드도, 새 리스너도 필요 없다.**

**네비게이션은 `MainActivity`의 `when(currentScreen)` 분기다.** NavHost가 아니다. 화면을 새로 만들면 하단 탭과 분기 양쪽을 건드려야 한다.

## 결정 사항

1. **화면을 새로 만들지 않는다.** 지금 `테마` 화면 그대로 둔다. 새 탭도, 아래쪽 별도 섹션도 없다.
2. **`전체` 칩을 없앤다.** 칩은 `테마 | 보이스팩` 둘뿐이다. 한 번에 한 종류만 보이므로 둘이 섞일 일이 구조적으로 사라진다.
3. **칩에 따라 레이아웃이 바뀐다.** 테마는 지금의 3열 그리드, 보이스팩은 세로 목록 행.
4. **진입 기본값은 `테마`(SKIN)다.** 화면 제목과 하단 탭 이름이 모두 "테마"라 첫 화면이 보이스팩이면 어긋난다.
5. **행을 누르면 지금 쓰는 상세 바텀시트가 그대로 열린다.** `ThemeDetailSheetContent`는 이미 보이스팩을 제대로 다룬다 — `목소리 N개`, 적용 버튼 대신 안내 문구, 목소리별 미리듣기와 알람 만들기. 새로 만들 것이 없다.
6. **행의 ▶는 그 팩의 첫 목소리를 재생한다.** 목록이 이미 목소리 데이터를 들고 있어 추가 조회가 없다.
7. **목소리 개수는 기존 `VoiceRepository.getAllVoices()`를 재사용해 얻는다.** 테마 문서에 개수를 비정규화하지 않고, 저장소 인터페이스도 늘리지 않는다. `AlarmViewModel`이 쓰는 것과 같은 방식이다.
8. **Firestore 규칙·스키마·저장소 인터페이스·네비게이션은 변경하지 않는다.**

## 설계

### 화면 구성

```
┌────────────────────────────────────┐
│  테마                          +   │   MiyaTopBar (그대로)
│                                    │
│  ( 테마 ) ( 보이스팩 )              │   전체 칩 삭제
│                                    │
│  [🔍 ...으로 검색...            ]  │   자리표시자만 모드별로
│                                    │
│  ← 여기가 칩에 따라 바뀐다 →        │
└────────────────────────────────────┘
```

칩 위쪽(상단바·간격·칩 행·검색창·간격)은 전부 그대로다. 바뀌는 것은 검색창 아래 본문뿐이다.

| 칩 | 본문 |
|---|---|
| 테마 | `LazyVerticalGrid(GridCells.Fixed(3))` + `ShopThemeCard` — 지금 그대로 |
| 보이스팩 | `LazyColumn` + `VoicePackRow` — 신설 |

검색은 로직 변경이 없다. `applyGalleryFilter`가 "종류로 먼저 좁히고 이름으로 다시 좁히는" 순서라, 각 모드 안에서 이름 검색이 그대로 동작한다. 자리표시자 문구만 모드에 따라 `테마 이름으로 검색...` / `보이스팩 이름으로 검색...`으로 바꾼다.

### 보이스팩 행

```
┌────────────────────────────────────┐
│  [ ♪ ]  별빛 밤 보이스         ▶  │
│          목소리 4개                 │
├────────────────────────────────────┤
│  [사진]  생일 축하 팩        받기  │
│          목소리 6개                 │
└────────────────────────────────────┘
```

- **왼쪽** — 56dp 정사각(모서리 둥글게). `imageUrl`이 있으면 `AsyncImage`, 없으면 `theme.primaryHex` 배경 위에 `Icons.Default.MusicNote`.
- **가운데** — 팩 이름(굵게) + `목소리 N개`(작게, `inkMuted`). `weight(1f)`로 남는 폭을 먹는다.
- **오른쪽** — 개방 상태에 따라 갈린다.
  - `isUnlocked == false` → `받기` 알약 버튼. 누르면 `unlockTheme(theme.id)`. 시트를 열지 않는다.
  - `isUnlocked == true` → 원형 ▶ 버튼. 누르면 첫 목소리 재생. 재생 중이면 ■(정지), 버퍼링 중이면 `CircularProgressIndicator`.
- **행 본체** — 누르면 `selectTheme(theme)` → 기존 `ModalBottomSheet`.

오른쪽 버튼은 행 본체와 **별개의 클릭 대상**이다. 버튼을 눌렀을 때 시트가 같이 열리면 안 된다. 버튼에 자체 `clickable`을 걸어 행의 클릭이 삼켜지게 한다.

행 높이는 내용에 맡기고 세로 패딩 12dp, 행 간격 8dp. 색은 전부 `MiyaTheme.colors` 역할값만 쓴다(`surfaceMuted`, `ink`, `inkMuted`, `primary`, `onPrimary`, `secondary`).

미리듣기는 `VoiceAssetRow`(`ShopScreen.kt:456`)의 재생 원과 같은 시각 언어를 쓴다. 재생 상태 판정도 같은 방식이다 — `currentlyPlayingAssetId`가 그 팩 첫 목소리의 id와 같은지 본다.

목소리가 0개인 팩은 개수 줄을 `목소리 준비 중`으로 쓴다. 개방된 상태라면 ▶ 버튼을 그리지 않고(재생할 것이 없다) 오른쪽을 비운다. 미개방이면 `받기`는 그대로 보인다.

### 빈 상태

보이스팩 필터에 걸리는 것이 하나도 없으면 지금은 흰 화면만 남는다. 가운데에 한 줄을 놓는다.

- 검색어가 없을 때: `아직 받을 수 있는 보이스팩이 없어요`
- 검색어가 있을 때: `"{검색어}"와 맞는 보이스팩이 없어요`

테마(그리드) 쪽 빈 상태는 이번 범위 밖이다. 지금 동작을 유지한다.

### 데이터: 팩별 목소리

저장소는 손대지 않는다. `ShopViewModel`이 `VoiceRepository`를 주입받아 기존 `getAllVoices()`를 쓴다. `AlarmViewModel.allThemeVoices`(`:140-146`)와 같은 모양이다.

`ShopViewModel` 변경:

- 생성자에 `private val voiceRepository: VoiceRepository` 추가.
- `GalleryUiState`에 `voicesByPack: Map<String, List<VoiceAsset>> = emptyMap()` 추가.
- 기존 `getVisibleThemesWithState()` 구독을 `voiceRepository.getAllVoices()`와 `combine`한다. 목소리를 `themeId`로 묶어 `voicesByPack`에 넣는다. 팩이 아닌 테마의 목소리도 맵에 들어가지만 행을 그릴 때만 꺼내 쓰므로 걸러낼 필요가 없다.
- `GalleryUiState.filter` 기본값을 `GalleryFilter.ALL` → `GalleryFilter.SKIN`으로.
- 팩 미리듣기는 기존 `playVoice(assetId, audioUrl)`를 그대로 쓴다. 새 재생 경로를 만들지 않는다.
- 필터를 바꿀 때 재생 중이면 멈춘다(`onFilterChange`에서 `stopVoice()`).

`selectTheme()`의 `getThemeVoices` 구독은 **그대로 둔다.** 상세 시트는 지금 경로를 계속 쓴다. 목록과 시트가 서로 다른 흐름을 보게 되지만, 둘 다 같은 `voices` 컬렉션의 실시간 스냅샷이라 값이 어긋나지 않는다.

`getAllVoices()`는 `AccessibleThemes.accessibleIds`로 좁혀 묻기 때문에 규칙에 걸리지 않는다. 갤러리에 보이는 테마 집합과 정확히 같은 집합이다.

### 죽는 코드 정리

그리드가 스킨 전용이 되면서 `ShopThemeCard`의 보이스팩 대응이 도달 불가가 된다.

| 위치 | 처리 |
|---|---|
| `ShopScreen.kt:245-260` `보이스` 배지 | 삭제 |
| `ShopScreen.kt:222-229` `MusicNote` 대체 아이콘 | 삭제 |
| `ShopScreen.kt:209-220` 강조색 그라데이션 배경 | **유지** — 스킨도 표지가 없을 수 있다 |
| `ShopScreen.kt:278-282` 카드 이름 아래 고정 문구 `"Voices"` | 삭제 — 스킨 카드에 붙으면 뜻이 없다 |
| `GalleryFilter.ALL` / `applyGalleryFilter`의 `ALL` 분기 | 삭제 |

`ThemeDetailSheetContent`와 `VoiceAssetRow`의 보이스팩 대응은 **유지한다.** 상세 시트는 두 종류를 계속 다룬다.

### 손대는 파일

| 파일 | 변경 |
|---|---|
| `ui/shop/GalleryFiltering.kt` | `ALL` 제거 |
| `ui/shop/ShopScreen.kt` | 모드별 본문 분기, `VoicePackRow` 신설, 빈 상태, 카드 정리, 자리표시자 |
| `ui/shop/ShopViewModel.kt` | `VoiceRepository` 주입, `voicesByPack`, 기본 필터 SKIN, 필터 전환 시 정지 |
| `app/src/test/.../GalleryFilteringTest.kt` | `ALL` 케이스 정리 |

`firestore.rules`, Firestore 스키마, `domain/repository/Repositories.kt`, `data/repository/`, `MainActivity`, `BottomBar.kt`는 변경 없다.

## 검증

**단위 테스트** — `GalleryFilteringTest`

- `전체는 종류를 가리지 않는다`는 삭제한다. `ALL`이 사라지므로 검증할 대상이 없다.
- `ALL`을 쓰는 나머지 세 케이스(`검색어는 대소문자를 가리지 않고 앞뒤 공백을 무시한다`, `공백만 있는 검색어는 아무것도 걸러내지 않는다`, `걸리는 것이 없으면 빈 목록이다`)를 `SKIN` 또는 `VOICE_PACK` 기준으로 고쳐 쓴다. 기대값도 종류로 좁힌 결과에 맞춘다.
- `GalleryFilter.entries`가 정확히 `[SKIN, VOICE_PACK]`인지 확인하는 케이스를 더한다.

**수동 확인** (`adb`로 조작·캡처 — argent의 gesture/screenshot 도구는 이 환경에서 동작하지 않는다)

1. 테마 화면 진입 → 칩이 `테마 | 보이스팩` 둘뿐이고 `테마`가 선택되어 있다. 스킨만 그리드에 뜬다.
2. `보이스팩` 칩 → 세로 목록으로 바뀐다. 표지 없는 팩은 ♪, 있는 팩은 사진.
3. 미개방 팩 행에 `받기`가 있고, 개방된 팩 행에 ▶가 있다. 둘 다 `목소리 N개`가 상세 시트의 개수와 일치한다.
4. ▶ → 첫 목소리가 재생되고 아이콘이 ■로 바뀐다. 다시 누르면 멈춘다.
5. `받기` → 개방되고 그 행의 버튼이 ▶로 바뀐다.
6. 행 본체 → 기존 상세 시트가 열린다. 적용 버튼이 없고 안내 문구가 뜬다.
7. 검색창에 팩 이름 일부 → 그 팩만 남는다. 없는 이름 → 빈 상태 문구.
8. 재생 중에 `테마` 칩으로 전환 → 재생이 멈춘다.

## 범위 밖

- **테마(스킨) 그리드의 빈 상태.** 지금 동작을 유지한다.
- **보이스팩 정렬·분류.** 지금의 `order` 순서를 그대로 쓴다.
- **팩 표지 이미지 등록 흐름.** 콘솔에서 `mainImage`를 넣는 지금 방식 그대로다.
- **알람 편집 화면의 목소리 선택(`VoiceSelectionPage`).** 별개 화면이고 이미 목록형이다.
- **테마 문서에 목소리 개수 비정규화.** 이미 흐르고 있는 `getAllVoices()`로 충분하다.
- **상세 시트의 `getThemeVoices` 경로 통합.** 두 경로가 공존해도 값이 어긋나지 않으므로 이번에 건드리지 않는다.

## 남는 위험

**테마 화면이 목소리 흐름을 하나 더 구독한다.** `getAllVoices()`는 앱 스코프 `shareIn`이라 `AlarmViewModel`이 이미 떠 있으면 리스너가 늘지 않는다. 테마 화면만 열려 있으면 그때 리스너가 붙는다. 스냅샷 하나 분량이고 구독자가 없어지면 5초 뒤 끊긴다.

**개수만 쓰는데 문서 전체를 받는다.** `voices` 문서는 필드 셋(`themeId`, `name`, `audioUrl`)과 id뿐이라 지금 규모에서는 무시할 만하다. 오히려 미리듣기에 필요한 `audioUrl`이 같이 와서 추가 조회가 없다.

**"첫 목소리"의 순서가 정해져 있지 않다.** `voices` 컬렉션 질의에 `orderBy`가 없어서(`VoiceRepositoryImpl.kt:61-64`) 순서는 Firestore가 주는 문서 id 순이다. 대표 목소리를 지정하는 필드를 두는 방법이 있지만 스키마 변경을 피해 목록의 첫 항목으로 갈음한다. 팩 안에서 어느 목소리가 재생될지는 정해지지만 그것이 "대표"라는 보장은 없다.
