# 테마 색상 시스템 단순화

작성일: 2026-07-22

## 배경

테마 하나를 만들 때 관리자가 hex 색상 **12개**를 손으로 고른다. `primary`, `secondary`, 그리고 라이트/다크 각각의 `background`, `surfaceA`, `onSurfaceA`, `surfaceB`, `onSurfaceB`다. 실제로 앱이 쓰는 방식을 실측하면 이 12개가 담고 있는 독립적인 정보는 훨씬 적다.

앱 코드의 실사용 횟수:

| 슬롯 | 사용 | 실제 역할 | 기본 팔레트(라이트) |
|---|---:|---|---|
| `primary` | 96 | 브랜드 강조 | `#C5A059` |
| `onSurfaceA` | 54 | 본문 글자 | `#3A3632` |
| `neutral` | 51 | 보조 글자 | `#9C9892` |
| `background` | 36 | 화면 바탕 + primary 위 글자색 | `#F5F5F5` |
| `surfaceA` | 19 | 카드 바탕 | `#FFFFFF` |
| `secondary` | 13 | ✦ 장식·아이콘 tint | `#D9BE84` |
| `surfaceB` | 13 | 입력필드·칩·구분선 배경 | `#EDEBE8` |
| `onSurfaceB` | 7 | 다이얼로그 소제목 | `#6B5A3F` |

기본 팔레트 자체가 구조를 드러낸다. 독립적인 정보는 두 종류뿐이다.

- 브랜드색 1개 — `#C5A059`
- 중성 그레이 스케일 — `#F5F5F5 → #FFFFFF → #EDEBE8 → #9C9892 → #3A3632`

`secondary #D9BE84`는 primary를 바탕 쪽으로 연하게 섞은 값이고, `onSurfaceB #6B5A3F`는 primary의 어두운 변주다. 다크 팔레트도 같은 구조다. 즉 관리자가 고르는 12개 중 절반은 파생 가능한 값이다.

### 부수적으로 드러난 결함 두 가지

1. **`background`의 이중 역할.** 화면 바탕이면서 동시에 primary 버튼 *위의* 글자색으로 쓰인다(`ShopScreen.kt:266`, `ShopScreen.kt:288` 등). 어두운 바탕 테마를 만들면 primary 버튼의 글자가 바탕에 묻힌다.
2. **무음 실패 경로.** `ThemeManager.kt`의 스냅샷 리스너는 `lightTheme`/`darkTheme` 맵이 둘 다 있을 때만 색을 적용하고, 없으면 조용히 무시한다. 문서에 필드가 빠지면 "갤러리에는 테마가 뜨는데 적용해도 색이 안 변하는" 상태가 되고 아무 로그도 남지 않는다.

## 결정 사항

1. **테마가 정하는 것은 강조색(primary)뿐이다.** 바탕과 글자색은 모든 테마가 공유하는 앱 고정 상수다. 테마의 차별화는 primary + 메인 이미지 + 폰트 + 목소리가 담당한다.
2. **primary는 라이트/다크 2개를 관리자가 직접 입력한다.** 라이트 primary에서 다크 primary를 자동으로 계산하지 않는다. 어두운 바탕에서 진한 색이 묻히는 문제는 사람이 직접 판단한다. (primary *위의 글자색*을 자동 판정하는 것은 별개이며, 아래 `onPrimary` 항목을 따른다.)
3. **`secondary`는 primary에서 자동 파생한다.** `onSurfaceB`는 삭제한다.

## 설계

### 색 슬롯

`MiyaColors`의 슬롯 수는 8개로 그대로다(`onSurfaceB`가 빠지고 `onPrimary`가 들어온다). 줄어드는 것은 슬롯 수가 아니라 **사람이 값을 정해야 하는 슬롯 수**다. 8개 중 7개가 고정 상수이거나 파생값이 되고, 테마가 정하는 것은 `primary` 하나뿐이다.

| 슬롯 | 출처 | 기존 이름 |
|---|---|---|
| `background` | 모드별 상수 | `background` |
| `surface` | 모드별 상수 | `surfaceA` |
| `surfaceMuted` | 모드별 상수 | `surfaceB` |
| `ink` | 모드별 상수 | `onSurfaceA` |
| `inkMuted` | 모드별 상수 | `neutral` |
| `primary` | 테마 지정 (모드별) | `primary` |
| `secondary` | primary에서 파생 | `secondary` |
| `onPrimary` | primary에서 파생 | *(신규)* |

`onSurfaceB`는 삭제하고 호출부 7곳을 `ink`로 흡수한다.

고정 상수는 현재 기본 팔레트 값을 그대로 승계한다.

```
라이트:  background #F5F5F5,  surface #FFFFFF,  surfaceMuted #EDEBE8,
        ink #3A3632,  inkMuted #9C9892
다크:    background #1A1A1A,  surface #242424,  surfaceMuted #2E2C29,
        ink #EDEBE8,  inkMuted #8A8680
```

### 파생 규칙

**secondary**

```kotlin
secondary = lerp(primary, background, 0.22f)
```

primary를 해당 모드의 바탕 쪽으로 22% 섞는다. 라이트 모드에서는 연해지고 다크 모드에서는 가라앉는데, 이는 현재 기본 팔레트가 손으로 하고 있는 일과 같다. 검산하면 `#C5A059 → #D0B37B`(현재 값 `#D9BE84`), `#D9B978 → #AF9663`(현재 값 `#C9A66B`)로 같은 계열에 떨어진다.

**onPrimary**

```kotlin
onPrimary = if (primary.luminance() > 0.5f) ink else Color.White
```

현재 `background`가 겸하던 역할을 넘겨받아 배경 이중 역할 결함을 해소한다. 현재 팔레트로 검산하면 라이트 primary `#C5A059`는 휘도 0.38로 흰 글자, 다크 primary `#D9B978`은 0.51로 어두운 글자가 되어 **기존 동작을 그대로 재현**한다. 동시에 어두운 primary를 골라도 대비가 유지된다.

### 데이터 흐름

```
Firestore themes/{id}
  ├ primaryLight, primaryDark  ─┐
  ├ fontType                   ─┤
  └ mainImage                  ─┤
                                ▼
                          ThemeManager
              (primary 2개 + 폰트 + 이미지만 보유)
                                │
                                ▼
                       MiyaTheme(composable)
        고정 상수 + primary → MiyaColors 7슬롯 조립
```

`ThemeManager`는 `MiyaColors`를 더 이상 알지 못한다. hex 문자열 2개와 폰트 타입, 이미지 URL만 `StateFlow`로 들고 있고, 색 조립은 전부 `MiyaTheme`에서 일어난다. 파싱할 맵이 없으므로 `lightMap != null && darkMap != null` 가드가 사라지고, 그와 함께 무음 실패 경로도 사라진다.

### Firestore 스키마

```diff
  themes/{id}
    name, mainImage, fontType, order, isDefault, unlockMethod
+   primaryLight: "#C5A059"
+   primaryDark:  "#D9B978"
-   primary, secondary
-   lightTheme: { background, surfaceA, onSurfaceA, surfaceB, onSurfaceB }
-   darkTheme:  { background, surfaceA, onSurfaceA, surfaceB, onSurfaceB }
```

관리자 입력이 색 12개에서 2개로 줄어든다.

**마이그레이션은 하지 않는다.** 읽기 측에서 폴백 체인을 둔다.

```kotlin
primaryLight = doc.getString("primaryLight") ?: doc.getString("primary") ?: "#C5A059"
primaryDark  = doc.getString("primaryDark")  ?: primaryLight
```

기존 문서는 `primary` 값을 그대로 쓰게 되고, 관리자가 편집·저장할 때 자연스럽게 새 필드가 채워진다. 남은 `lightTheme`/`darkTheme` 필드는 앱이 읽지 않으므로 방치해도 무해하다.

### 도메인 모델

```diff
- data class ThemeModeColors(backgroundHex, surfaceAHex, onSurfaceAHex,
-                            surfaceBHex, onSurfaceBHex, neutralHex)
- data class StreamerTheme(primaryHex, secondaryHex, light, dark, fontType, mainImageUrl)
+ data class StreamerTheme(primaryLightHex, primaryDarkHex, fontType, mainImageUrl)
```

`ThemeModeColors`는 삭제한다.

### 이름 변경

`surfaceA`/`surfaceB`/`onSurfaceA`/`onSurfaceB`라는 이름 자체가 복잡함의 큰 몫이다. 위 표대로 `surface`/`surfaceMuted`/`ink`/`inkMuted`로 바꾼다. 호출부 약 137곳의 기계적 치환이며 컴파일러가 누락을 전부 잡는다.

### 관리자 웹

- `types.ts` — `ThemeModeColors` 삭제, `ThemeDoc`에서 `lightTheme`/`darkTheme`/`secondary` 제거, `primaryLight`/`primaryDark` 추가
- `ThemeEditPage.tsx` — "라이트 모드"·"다크 모드" 패널(`ColorPickerField` 10개) 삭제, "브랜드 컬러" 패널을 `primaryLight`/`primaryDark` 2개로 교체
- `ThemePreview.tsx` — 고정 상수 + 파생 규칙을 그대로 반영해 앱과 동일한 결과를 보여준다

## 범위 밖

- **언락 uid 캡처 버그.** `ThemeRepositoryImpl`의 `unlockedIdsShared`가 `by lazy`로 uid를 한 번만 캡처해, 로그인 시점에 따라 언락 목록이 빈 값으로 고정된다. 이번 작업과 무관한 별도 수정이다.
- **진단 로그 정리.** 위 버그를 잡으려고 `MiyaThemeDebug` 태그로 심어둔 로그는 그 수정과 함께 정리한다.

## 검증

- 기본 테마(`nemuria_miya`)의 라이트/다크 화면이 변경 전후로 동일하게 보일 것. 고정 상수와 파생 규칙이 모두 현재 팔레트를 재현하도록 설계했으므로, 눈에 띄는 차이가 있다면 파생 규칙이 틀린 것이다.
- `primaryLight`/`primaryDark`가 없고 `primary`만 있는 기존 문서로도 색이 정상 적용될 것.
- 어두운 primary(예: `#800101`)를 지정했을 때 primary 버튼의 글자가 읽힐 것.
