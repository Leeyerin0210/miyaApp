# 테마 기반 목소리 개방 시스템 Design Spec

> 작성일: 2026-07-13

## 1. 제품 모델 (What the app is)

miyaApp은 버튜버 **미야(단일 아티스트)**가 **직접 녹음해 올린 목소리**를 유저가 **알람 목소리**로 사용하는 앱이다. TTS 자동 생성은 이 앱의 방향이 아니다(2026-07-13 `backend/` Qwen3-TTS 모델 삭제 완료).

- 미야 1명 안에 **여러 비주얼 테마(스킨)**가 존재한다.
- **각 테마마다 새로운 목소리가 개방(unlock)**된다.
- 목소리는 유저가 **무료로 "받기"** 하면 개방되며, **개방 이력은 유저별로 영구 저장**된다.
- **개방된 목소리는 현재 적용 중인 테마와 무관하게** 알람에 사용할 수 있다.
- 일부 테마는 **코드 입력으로만 개방**되며, **코드를 입력하지 않은 유저에게는 존재 자체가 보이지 않는다.**
- 신규 유저는 **기본 테마 1개 + 그 목소리들**을 가입 즉시 자동 보유한다.

## 2. 범위 (Scope)

### In scope
- 도메인/데이터 구조를 "아티스트/팔로우/구매" → "테마/개방"으로 리네이밍.
- 코인/구매 레이어 완전 제거.
- 테마 갤러리(무료 받기 + 적용), 코드 입력으로 개방, 코드 테마 UI 숨김.
- 신규 유저 기본 테마 자동 보유.
- 홈을 단일 미야 + 적용 테마로 단순화(다중 아티스트 Pager 제거, 온보딩 제거).
- **Firestore 시드 스크립트**로 `themes`/`voices`/`codes` 초기 데이터 세팅.
- 미사용 Room 캐시(`ArtistDao`/`VoiceAssetDao` 등) 제거.

### Out of scope (이번 구현에서 제외)
- **코드 은폐의 서버 강제**(Firestore 보안 규칙, Cloud Function 코드 검증) — 아래 §8 후속 작업으로만 명시. 이번엔 "UI에서 숨김 + 클라이언트 코드 검증"까지.
- 실제 결제/인앱결제 (해당 개념 자체가 제거됨).
- 방송 알림 예약, 프로필 화면 등 별개 로드맵 항목.

## 3. 데이터 모델

### 3.1 Firestore

```
themes/{themeId}                 # 기존 streamers 문서를 테마로 승격
  name: String
  mainImage: String
  fontType: String               # "GOTHIC" | "DEFAULT"
  primary: String                # "#RRGGBB"
  secondary: String
  lightTheme: { background, surfaceA, onSurfaceA, surfaceB, onSurfaceB, neutral }
  darkTheme:  { ... }
  isDefault: Boolean             # 정확히 1개만 true (신규 유저 자동 보유)
  order: Int                     # 갤러리 노출/드롭 순서
  unlockMethod: "free" | "code"  # free=받기 버튼, code=코드로만

voices/{voiceId}
  themeId: String                # (기존 artistId 값 재사용)
  name: String
  audioUrl: String

codes/{code}                     # 신규 — 코드 개방용
  themeId: String
  active: Boolean

users/{uid}
  displayName, email, photoUrl   # 유지
  unlockedThemeIds: [String]     # followedArtistIds 대체
  appliedThemeId: String         # 현재 적용 테마(교차기기 동기화)
  # 제거: followedArtistIds, purchasedVoiceIds
```

### 3.2 판정 규칙
- **테마 개방 판정**: `themeId ∈ unlockedThemeIds` **또는** `isDefault == true` → 개방됨.
- **목소리 사용 가능 판정**: `voice.themeId`가 개방된 테마 → 알람에 사용 가능.
- **갤러리 노출 판정**: `unlockMethod == "free"` **또는** 이미 개방된 테마만 노출. `unlockMethod == "code"` 이면서 미개방인 테마는 목록에서 완전히 제외(존재를 모름).

### 3.3 Room (로컬)
- `AlarmEntity`, `StreamScheduleEntity`, `DDayEntity`는 유지.
- 미사용 로컬 캐시(`ArtistDao`/`ArtistEntity`/`VoiceAssetDao`/`VoiceAssetEntity`)를 **제거**한다(읽기 경로가 Firestore 스냅샷이라 무방). DB 버전 bump(현재 7 → 8), `fallbackToDestructiveMigration`으로 자동 처리.

## 4. 도메인 / 리포지토리 리네이밍

- `Artist` → **`Theme`**: `id, name, imageUrl, primaryHex, isDefault, unlockMethod, isUnlocked`
- `ArtistRepository` → **`ThemeRepository`**:
  - `getVisibleThemesWithState(): Flow<List<Theme>>` — 갤러리용(노출 판정 적용)
  - `getUnlockedThemes(): Flow<List<Theme>>`
  - `unlockTheme(themeId: String)` — 무료 받기(unlockedThemeIds에 추가)
  - `redeemCode(code: String): Result<Theme>` — `codes/{code}` 조회 → active면 themeId 개방
- `VoiceRepository`:
  - `getVoicesByTheme(themeId): Flow<List<VoiceAsset>>`
  - `getAllUsableVoices(): Flow<List<VoiceAsset>>` — 개방된 모든 테마의 목소리
  - `downloadAndStoreVoice`, `getVoiceBytes` — **기존 다운로드/AES 암호화/메모리 재생 로직 그대로 유지**
  - 제거: `setPurchased`, `getPurchasedVoicesByArtist`, purchased 관련
- `ThemeManager`:
  - `observeStreamerTheme(id)` → **`observeTheme(themeId)`** — `themes/{themeId}` 문서 관찰
  - 적용 테마 id는 로컬 SharedPreferences + `users/{uid}.appliedThemeId` 미러. 앱 시작 시 appliedThemeId(없으면 기본 테마) 관찰.

## 5. 화면 흐름

- **로그인**: 성공 → 홈(온보딩 화면 제거).
- **홈**: 미야 + **현재 적용 테마** 콘텐츠. 다중 아티스트 Pager 제거. (D-Day/기념일/방송상태는 별도 로드맵, 여기선 구조만 단일화.)
- **테마 갤러리**(기존 Shop 위치):
  - free/개방된 테마만 그리드로 표시. 코드 미개방 테마는 안 보임.
  - 테마 카드 탭 → 상세 시트: 목소리 미리듣기 + 버튼 상태
    - 잠김 → **"무료로 받기"** → `unlockTheme`
    - 개방됨 → **"적용"** → appliedThemeId 변경
  - 우상단 등 중립 위치에 **"코드 입력"** 아이콘 — 어떤 테마가 있는지 암시하지 않음.
- **코드 입력**: 빈 입력창 다이얼로그 → `redeemCode` → 성공 시 해당 테마 개방·갤러리에 등장, 실패 시 "유효하지 않은 코드" 안내.
- **알람 편집 목소리 선택**: `getAllUsableVoices()`를 **테마별로 그룹핑**해 표시.

## 6. 삭제되는 것

- 코인/구매 UI("500 Coins"), `purchaseVoice`, `setPurchased`, `purchasedVoiceIds`.
- 온보딩 화면·ViewModel(`ui/onboarding/*`).
- 홈 다중 아티스트 Pager 및 `onPageChanged` 다중 인덱스 로직.
- 팔로우 개념(→ 개방으로 대체), `followedArtistIds`.
- 미사용 Room `ArtistDao`/`VoiceAssetDao` 및 엔티티.

## 7. 데이터 세팅 & 마이그레이션

초기 Firestore 데이터는 **시드 스크립트**로 세팅한다: `scripts/seed-firestore.mjs` (Node.js + firebase-admin, 서비스 계정 키 인증, 1회 실행).

스크립트가 하는 일:
1. 기본 테마 문서 생성(`isDefault: true`, `order: 0`, `unlockMethod: "free"`) — 기존 `streamers/nemuria_miya` 값 이식.
2. 예시 추가 테마 몇 개 등록(free + code 각 최소 1개), 한정 테마용 `codes/{code}` 문서 생성.
3. `voices` 각 문서에 `themeId` 부여(기존 `artistId` 값 재사용).
4. `merge` 방식으로 idempotent하게 작성 — 데이터 추가 후 재실행 가능.
5. 시드 데이터(테마/목소리/코드 목록)는 스크립트 상단 상수 or `scripts/seed-data.json`으로 분리해 편집 쉽게.

기타:
- 기존 유저 문서의 `followedArtistIds`/`purchasedVoiceIds`는 무시(신규 필드로 자연 대체).
- Room 로컬은 destructive migration으로 자동 초기화.
- 서비스 계정 키 파일은 커밋 금지(`.gitignore`에 추가).

## 8. 후속 작업 (코드 정식 도입 시 필수)

- **Firestore 보안 규칙**: `unlockMethod == "code"` 테마 문서는 `themeId ∈ 요청 유저의 unlockedThemeIds`일 때만 read 허용(진짜 은폐).
- **Cloud Function 코드 검증**: `codes` 컬렉션을 클라이언트 공개 없이 서버에서 검증·개방 처리(코드 무단 열람/브루트포스 방지).
- 이번 구현은 여기까지 가지 않으며, 클라이언트 필터 + 클라이언트 `redeemCode`까지만.

## 9. 검증

- **컴파일 게이트**: 각 태스크 종료 시 `./gradlew :app:compileDebugKotlin` 성공.
- **수동 시나리오**:
  1. 신규 유저 로그인 → 기본 테마 목소리로 알람 생성·발동.
  2. 갤러리에서 free 테마 "받기" → "적용" → 그 목소리로 알람 생성.
  3. 다른 테마 적용 중에도 앞서 받은 테마의 목소리가 알람 선택지에 보임.
  4. 코드 입력 → 코드 테마 개방·갤러리 등장. 미입력 상태에선 그 테마가 안 보임.
- 이 저장소엔 실질 유닛 테스트가 없으므로 TDD의 실패 테스트 단계는 컴파일 게이트 + 수동 시나리오로 대체.
