# 보이스팩 목록 표현 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 테마 화면에서 보이스팩을 스킨과 같은 격자에 섞지 않고, 목소리 개수와 미리듣기를 지닌 세로 목록으로 따로 보여준다.

**Architecture:** 화면도 탭도 늘리지 않는다. `전체` 칩을 없애 한 번에 한 종류만 보이게 하고, 칩에 따라 본문만 그리드/목록으로 갈린다. 목소리 개수와 미리듣기 데이터는 이미 앱 스코프에서 공유되는 `VoiceRepository.getAllVoices()`를 재사용한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, JUnit4

설계: `docs/superpowers/specs/2026-07-28-voice-pack-list-presentation-design.md`

## Global Constraints

- **Firestore 규칙·스키마·저장소 인터페이스·네비게이션은 건드리지 않는다.** 새 쿼리도 백필도 없다.
- 색은 `MiyaTheme.colors` 역할값만 쓴다 (`surfaceMuted`·`ink`·`inkMuted`·`primary`·`onPrimary`·`secondary`). 하드코딩 색은 넣지 않는다.
- `ThemeDetailSheetContent`와 `VoiceAssetRow`의 보이스팩 대응은 **유지한다.** 상세 시트는 두 종류를 계속 다룬다.
- 주석은 한국어로, 무엇이 아니라 **왜** 그렇게 했는지를 적는다.
- 칩 위쪽(상단바·간격·칩 행·검색창·간격)의 배치는 바꾸지 않는다. 자리표시자 문구만 모드별로 달라진다.

---

### Task 1: `GalleryFilter.ALL` 제거

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/GalleryFiltering.kt`
- Modify: `app/src/test/java/com/nemuria/miya/ui/shop/GalleryFilteringTest.kt`

**Interfaces:**
- Consumes: `Theme`, `ThemeKind`
- Produces: `GalleryFilter` = `[SKIN, VOICE_PACK]`

- [ ] **Step 1: 테스트를 먼저 고친다**

`전체는 종류를 가리지 않는다`를 삭제하고, `ALL`을 쓰던 세 케이스를 종류 기준으로 고쳐 쓴다. 기대값도 좁힌 결과에 맞춘다.

- `검색어는 대소문자를 가리지 않고 앞뒤 공백을 무시한다` → `GalleryFilter.SKIN`
- `공백만 있는 검색어는 아무것도 걸러내지 않는다` → `SKIN`은 `[skinA, skinB]`, `VOICE_PACK`은 `[packA, packB]`를 그대로 돌려준다
- `걸리는 것이 없으면 빈 목록이다` → `SKIN` 기준

`칩은 테마와 보이스팩 둘뿐이다` 케이스를 더한다:

```kotlin
    @Test
    fun `칩은 테마와 보이스팩 둘뿐이다`() {
        assertEquals(listOf(GalleryFilter.SKIN, GalleryFilter.VOICE_PACK), GalleryFilter.entries)
    }
```

- [ ] **Step 2: enum과 `when`에서 `ALL` 제거**

`GalleryFilter`에서 `ALL("전체")` 줄을 지우고, `applyGalleryFilter`의 `when`에서 `GalleryFilter.ALL -> themes` 분기를 지운다. 두 분기만 남으면 `when`이 exhaustive하다.

- [ ] **Step 3: 테스트 실행**

Run: `./gradlew :app:testDebugUnitTest --tests "*GalleryFilteringTest*"`
Expected: BUILD SUCCESSFUL

이 시점에 `ShopViewModel`이 `GalleryFilter.ALL`을 참조하고 있어 앱 컴파일은 깨진다. Task 2에서 고친다.

---

### Task 2: `ShopViewModel` — 팩별 목소리와 기본 필터

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`

**Interfaces:**
- Consumes: `VoiceRepository.getAllVoices()`, `ThemeRepository.getVisibleThemesWithState()`
- Produces: `GalleryUiState.voicesByPack: Map<String, List<VoiceAsset>>`

- [ ] **Step 1: 생성자에 `VoiceRepository` 주입**

```kotlin
class ShopViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val voiceRepository: VoiceRepository,
    private val themeManager: ThemeManager,
) : ViewModel() {
```

`import com.nemuria.miya.domain.repository.VoiceRepository`를 더한다. `VoiceRepositoryImpl`은 이미 `@Singleton`으로 바인딩돼 있어 모듈 변경이 없다.

- [ ] **Step 2: 기본 필터를 `SKIN`으로**

`GalleryUiState.filter` 기본값을 `GalleryFilter.ALL` → `GalleryFilter.SKIN`으로 바꾸고, `voicesByPack` 필드를 더한다.

```kotlin
    val filter: GalleryFilter = GalleryFilter.SKIN,
    ...
    /** 팩 행의 `목소리 N개`와 ▶에 쓰는, themeId로 묶은 목소리. */
    val voicesByPack: Map<String, List<VoiceAsset>> = emptyMap(),
```

- [ ] **Step 3: 테마 구독을 목소리와 `combine`**

`init`의 `getVisibleThemesWithState().collectLatest { ... }` 블록을 아래로 바꾼다.

```kotlin
        viewModelScope.launch {
            // 개수와 미리듣기를 위해 목소리를 같이 본다. getAllVoices()는 앱 스코프
            // shareIn이라 알람 화면이 이미 떠 있으면 리스너가 늘지 않는다.
            combine(
                themeRepository.getVisibleThemesWithState(),
                voiceRepository.getAllVoices(),
            ) { themes, voices -> themes to voices }
                .collectLatest { (themes, voices) ->
                    _uiState.update { state ->
                        val updatedSelected = state.selectedTheme?.let { sel -> themes.find { it.id == sel.id } }
                        state.copy(
                            themes = themes,
                            filteredThemes = applyGalleryFilter(themes, state.searchQuery, state.filter),
                            selectedTheme = updatedSelected ?: state.selectedTheme,
                            // 팩이 아닌 테마의 목소리도 들어오지만 행을 그릴 때만 꺼내
                            // 쓰므로 걸러낼 필요가 없다.
                            voicesByPack = voices.groupBy { it.themeId },
                        )
                    }
                }
        }
```

`import kotlinx.coroutines.flow.combine`을 더한다.

- [ ] **Step 4: 칩을 바꾸면 재생을 멈춘다**

`onFilterChange`의 첫 줄에 `stopVoice()`를 넣는다. 보이스팩 목록에서 재생 중에 `테마` 칩으로 넘어가면 소리만 남고 멈출 버튼이 사라지기 때문이다.

`selectTheme()`의 `getThemeVoices` 구독은 **그대로 둔다.** 상세 시트는 지금 경로를 계속 쓴다.

- [ ] **Step 5: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

---

### Task 3: `ShopScreen` — 모드별 본문과 `VoicePackRow`

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`

**Interfaces:**
- Consumes: `GalleryUiState.voicesByPack`, `viewModel.unlockTheme`, `viewModel.playVoice`, `viewModel.selectTheme`
- Produces: `VoicePackRow` 컴포저블

- [ ] **Step 1: 검색창 자리표시자를 모드별로**

```kotlin
                placeholder = {
                    val hint = if (uiState.filter == GalleryFilter.VOICE_PACK) "보이스팩 이름으로 검색..."
                    else "테마 이름으로 검색..."
                    Text(hint, color = colors.primary.copy(alpha = 0.5f))
                },
```

- [ ] **Step 2: 본문을 칩에 따라 가른다**

지금의 `LazyVerticalGrid` 블록을 `when (uiState.filter)` 로 감싼다. `SKIN` 가지는 지금 그리드 그대로. `VOICE_PACK` 가지는 아래.

```kotlin
                GalleryFilter.VOICE_PACK -> {
                    if (uiState.filteredThemes.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (uiState.searchQuery.isBlank()) "아직 받을 수 있는 보이스팩이 없어요"
                                else "\"${uiState.searchQuery.trim()}\"와 맞는 보이스팩이 없어요",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(uiState.filteredThemes) { pack ->
                                val voices = uiState.voicesByPack[pack.id].orEmpty()
                                val first = voices.firstOrNull()
                                VoicePackRow(
                                    pack = pack,
                                    voiceCount = voices.size,
                                    isBuffering = uiState.isBuffering && first != null && uiState.currentlyPlayingAssetId == first.id,
                                    isPlaying = uiState.isPlaying && first != null && uiState.currentlyPlayingAssetId == first.id,
                                    onClick = { viewModel.selectTheme(pack) },
                                    onUnlock = { viewModel.unlockTheme(pack.id) },
                                    onPlay = first?.let { { viewModel.playVoice(it.id, it.audioUrl) } },
                                )
                            }
                            // 바텀 탭에 마지막 행이 가리지 않게 띄운다. 그리드 쪽과 같은 몫.
                            item { Spacer(modifier = Modifier.height(100.dp)) }
                        }
                    }
                }
```

테마(그리드) 쪽 빈 상태는 이번 범위 밖이다 — 지금 동작을 유지한다.

- [ ] **Step 3: `VoicePackRow` 신설**

`ShopThemeCard` 아래에 새로 만든다.

- 왼쪽 56dp 정사각(`RoundedCornerShape(14.dp)`). `imageUrl`이 있으면 `AsyncImage`, 없으면 `pack.primaryHex` 옅은 배경 위에 `Icons.Default.MusicNote`.
- 가운데 `weight(1f)`: 이름(SemiBold) + 개수 줄. 목소리가 0개면 `목소리 준비 중`.
- 오른쪽: 미개방이면 `받기` 알약, 개방됐고 `onPlay != null`이면 원형 ▶/■/스피너, 개방됐는데 목소리가 없으면 아무것도 그리지 않는다.
- 오른쪽 버튼은 자체 `clickable`을 가져 행의 클릭을 삼킨다. 버튼을 눌렀을 때 시트가 같이 열리면 안 된다.
- 재생 원의 시각 언어는 `VoiceAssetRow`와 맞춘다(`colors.secondary` 15% 배경, 정지는 둥근 사각).

- [ ] **Step 4: 죽는 코드 정리**

그리드가 스킨 전용이 되면서 도달 불가가 된 것들을 지운다.

| 위치 | 처리 |
|---|---|
| `ShopThemeCard`의 `보이스` 배지 `Surface` 블록 | 삭제 |
| `ShopThemeCard`의 `if (theme.kind == ThemeKind.VOICE_PACK) { Icon(MusicNote) }` | 삭제 (감싼 그라데이션 `Box`는 유지 — 스킨도 표지가 없을 수 있다) |
| 카드 이름 아래 고정 문구 `"Voices"`와 그 위 `Spacer` | 삭제 |

`ThemeKind` import가 `ShopScreen.kt`에서 계속 쓰이는지 확인한다 — `ThemeDetailSheetContent`가 아직 쓰므로 남는다.

- [ ] **Step 5: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

---

### Task 4: 전체 검증과 커밋

**Files:** 없음

- [ ] **Step 1: 단위 테스트 전체**

Run: `./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: 디버그 빌드**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/shop/ app/src/test/java/com/nemuria/miya/ui/shop/ docs/superpowers/plans/
git commit -m "feat: 보이스팩을 테마와 분리해 목록으로 보여준다"
```

---

### Task 5: 눈으로 확인

**Files:** 없음

argent의 gesture/screenshot 도구는 이 환경(win32)에서 동작하지 않는다. 조작·캡처는 adb로 직접 한다.
`ADB="/c/Users/user/AppData/Local/Android/Sdk/platform-tools/adb.exe"`, 화면 1080×2424, 테마 탭 좌표 `539,2278`.

- [ ] **Step 1: 설치**

Run: `./gradlew :app:installDebug`

- [ ] **Step 2: 확인 항목**

1. 테마 화면 진입 → 칩이 `테마 | 보이스팩` 둘뿐이고 `테마`가 선택돼 있다. 스킨만 그리드에 뜬다.
2. `보이스팩` 칩 → 세로 목록으로 바뀐다. 표지 없는 팩은 ♪, 있는 팩은 사진.
3. 미개방 팩 행에 `받기`, 개방된 팩 행에 ▶. 둘 다 `목소리 N개`가 상세 시트 개수와 일치한다.
4. ▶ → 첫 목소리가 재생되고 아이콘이 ■로 바뀐다. 다시 누르면 멈춘다.
5. `받기` → 개방되고 그 행의 버튼이 ▶로 바뀐다.
6. 행 본체 → 기존 상세 시트가 열린다. 적용 버튼이 없고 안내 문구가 뜬다.
7. 검색창에 팩 이름 일부 → 그 팩만 남는다. 없는 이름 → 빈 상태 문구.
8. 재생 중에 `테마` 칩으로 전환 → 재생이 멈춘다.
