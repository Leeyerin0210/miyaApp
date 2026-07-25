# 숨김 테마 서버 은폐

작성일: 2026-07-25

## 배경

코드로만 열리는 한정 테마는 **코드를 모르는 유저에게 존재 자체가 보이지 않아야 한다**는 것이 제품 정책이다. 지금은 이 정책이 앱 UI에서만 지켜지고 서버에서는 전혀 지켜지지 않는다.

세 층이 동시에 뚫려 있다.

**1. 테마 목록이 전부 공개다.** `ThemeRepositoryImpl.kt:31`이 `themes` 컬렉션 전체를 실시간 구독하고, 숨김 여부는 `:76`에서 클라이언트가 거른다. 규칙은 `allow read: if true`라 로그인조차 필요 없다. Firestore REST로 컬렉션을 긁으면 숨김 테마의 이름·이미지 URL·색이 그대로 나온다.

**2. 코드를 열거할 수 있다.** `codes/{code}`는 문서 ID가 코드 자체인데 규칙이 `allow read: if request.auth != null`이다. Firestore에서 `read`는 `get`과 `list`를 모두 포함하므로, 로그인만 하면 발급된 코드 전체를 목록으로 조회할 수 있다.

**3. 개방이 클라이언트 권한이다.** `unlockTheme()`(`:106`)은 `users/{uid}.unlockedThemeIds`에 `arrayUnion`으로 직접 쓰고, 규칙은 자기 문서 write를 무조건 허용한다. 코드 검증이 서버에 전혀 없어서 **themeId만 알면 코드 없이 스스로 개방**할 수 있다.

2번을 막아도 3번이 남고, 3번을 막아도 1번으로 themeId가 샌다. 세 층을 함께 닫아야 정책이 성립한다.

### 기존 구조에서 온 제약

**앱이 컬렉션 전체를 구독한다.** `themes`(`ThemeRepositoryImpl.kt:31`), `voices`(`VoiceRepositoryImpl.kt:37`), `videos`(`VideoRepositoryImpl.kt:40`) 모두 컬렉션 전체를 실시간 구독하고 클라이언트에서 거른다. 보안 규칙으로 문서를 가리려면 **규칙이 검증할 수 있는 형태의 쿼리**로 전환해야 한다. 이 개편은 피할 수 없다.

**Cloud Functions를 쓰고 있지 않다.** `firebase.json`에 `functions` 블록이 없다. 도입하려면 Blaze(종량제) 요금제 전환이 필요하다.

**아직 배포 전이다.** 실유저의 개방 기록이 없으므로 데이터 마이그레이션 경로를 만들지 않아도 된다.

## 결정 사항

1. **은폐 수준은 "메타데이터까지 완전 은폐"다.** 코드를 모르면 테마 문서도, 그 테마의 목소리·영상 문서도 Firestore에서 아예 읽히지 않는다.
2. **개방 검증은 Cloud Function이 한다.** Blaze 전환을 감수한다. 보안 규칙만으로도 가능하지만, 코드 대입 공격에 대한 속도 제한을 걸 수 있는 것이 Function을 고른 이유다.
3. **무료 테마 개방은 Function을 거치지 않는다(하이브리드).** 규칙이 `unlockMethod == 'free'`를 검증하고 클라이언트가 직접 쓴다. 흔한 경로에 콜드스타트 지연을 붙이지 않기 위해서다. 이 경로로 숨김 테마를 열 수는 없다.
4. **개방 기록을 배열에서 서브컬렉션으로 옮긴다.** `users/{uid}.unlockedThemeIds` → `users/{uid}/unlocks/{themeId}`. 규칙이 `exists()`로 개방 여부를 판정할 수 있어야 하기 때문이다.
5. **Storage 파일 은폐는 범위 밖이다.** 아래 "남는 위험" 참고.
6. **보이스 전용 테마(보이스팩)는 별도 스펙이다.** 은폐는 `unlockMethod` 축, 보이스팩은 테마 종류 축이라 서로 직교한다. 규칙도 Function도 테마 종류를 보지 않는다.

## 설계

### 층 구성

| 층 | 책임 |
|---|---|
| Cloud Function | 코드 검증과 숨김 테마 개방. 숨김 테마의 유일한 개방 경로. |
| 보안 규칙 | 읽기 은폐. 개방 기록 위조 차단. 무료 테마 개방 검증. |
| 앱 | 컬렉션 전체 구독 → 규칙이 검증 가능한 쿼리로 전환. |

### 데이터 모델

```
themes/{themeId}
    unlockMethod: "free" | "code"     ← 반드시 존재해야 함 (아래 불변식)
    (나머지 기존 그대로)

codes/{code}                          ← 클라이언트 접근 전면 차단
    themeId, active

users/{uid}
    (unlockedThemeIds 필드 제거)
    unlocks/{themeId}                 ← 신설. 문서 하나가 개방 하나
        unlockedAt: Timestamp
        via: "free" | "code"

rateLimits/{uid}                      ← 신설. Function 전용, 클라이언트 접근 전면 차단
```

**데이터 불변식**: 모든 `themes` 문서에 `unlockMethod`가 있어야 한다. 지금 앱은 필드가 없으면 FREE로 간주하지만(`ThemeRepositoryImpl.kt:46`), 새 규칙에서는 필드가 없는 문서가 `unlockMethod == 'free'` 목록 쿼리에 잡히지 않아 **갤러리에서 조용히 사라진다**. 관리자 웹이 항상 이 필드를 쓰도록 보장하고, 기존 문서는 미배포이므로 시드로 정규화한다.

### 보안 규칙

```
function isAdmin() { ... 기존 그대로 ... }

function isUnlocked(themeId) {
  return request.auth != null &&
    exists(/databases/$(database)/documents/users/$(request.auth.uid)/unlocks/$(themeId));
}

function isFreeTheme(themeId) {
  return get(/databases/$(database)/documents/themes/$(themeId)).data.unlockMethod != 'code';
}

match /themes/{themeId} {
  allow get:   if isAdmin() || resource.data.unlockMethod != 'code' || isUnlocked(themeId);
  allow list:  if isAdmin() || resource.data.unlockMethod == 'free';
  allow write: if isAdmin();
}

match /voices/{voiceId} {
  allow read:  if isAdmin()
    || isFreeTheme(resource.data.themeId) || isUnlocked(resource.data.themeId);
  allow write: if isAdmin();
}

match /videos/{videoId} { /* voices와 동일 */ }

match /codes/{code}      { allow read, write: if isAdmin(); }
match /rateLimits/{uid}  { allow read, write: if false; }

match /users/{uid} {
  allow read, write: if request.auth != null && request.auth.uid == uid;

  match /unlocks/{themeId} {
    allow read:   if request.auth != null && request.auth.uid == uid;
    allow create: if request.auth != null && request.auth.uid == uid && isFreeTheme(themeId);
    allow update, delete: if false;
  }
}
```

Function은 admin SDK로 동작하므로 이 규칙을 우회한다. `unlocks`의 `update`/`delete`를 아무에게도 열지 않는 것이 그래서 안전하다.

**`get`과 `list`를 나눈 이유.** Firestore는 목록 쿼리에서 "이 쿼리가 규칙을 위반하는 문서를 반환할 수 있는가"를 판정해 **쿼리 전체를 거부**한다. 따라서 앱은 반드시 `where("unlockMethod","==","free")`로 물어야 하고, 개방된 숨김 테마는 목록이 아니라 문서 단위 `get`으로 따로 가져와야 한다.

**실시간 리스너의 함정.** 규칙이 다른 문서(`unlocks`)에 의존하면, 개방이 일어난 순간 이미 떠 있는 리스너는 자동으로 갱신되지 않고 조건이 어긋나면 `PERMISSION_DENIED`로 끊긴다. 그래서 앱은 `unlocks` 스냅샷을 상위 소스로 두고 **개방 목록이 바뀌면 하위 리스너를 다시 붙이는** 구조로 짠다(`combine` → `flatMapLatest`).

**비용**: 규칙 안의 `get()`/`exists()`는 각각 문서 읽기로 과금된다. 목소리 목록 조회 시 문서 수만큼 발생하지만 이 앱 규모(테마당 목소리 수 개)에서는 무시할 수준이다.

### Cloud Function

저장소 루트에 `functions/` 신설. TypeScript, Functions v2, 런타임 Node 22. 리전은 **`asia-northeast3`(서울)** 로 고정하고 안드로이드 클라이언트도 같은 리전을 명시한다 — 명시하지 않으면 `us-central1`로 붙어 함수를 찾지 못한다.

함수는 하나다.

```ts
redeemCode({ code: string })
  → { themeId, name, imageUrl, primaryHex }
```

처리 순서:

1. 미인증이면 `unauthenticated`.
2. 속도 제한 확인 (아래).
3. `codes/{code}` 조회. 문서 없음 / `active != true` / `themeId` 없음 → **전부 동일한 에러** (`invalid-argument`, "유효하지 않은 코드입니다"). 존재 여부나 비활성 여부가 구분되면 그 자체가 힌트가 되므로 응답을 하나로 합친다.
4. `users/{uid}/unlocks/{themeId}` 생성 (`{ unlockedAt, via: 'code' }`). **이미 있으면 성공 처리**한다 — 같은 코드를 두 번 넣어도 에러 대신 열린 상태가 되는 편이 자연스럽다.
5. 테마 문서를 읽어 이름·이미지·색을 응답에 실어 보낸다. 개방 직후엔 앱이 직접 읽을 수도 있지만, 리스너 재구독이 끝나기 전에 성공 다이얼로그를 띄워야 해서 함수가 직접 주는 편이 레이스가 없다.

**속도 제한.** `rateLimits/{uid}` 문서에 실패 시각을 기록하고 트랜잭션으로 원자적으로 판정한다. **분당 5회, 시간당 20회 실패**를 넘으면 `resource-exhausted`("잠시 후 다시 시도해 주세요"). 성공한 시도는 카운트하지 않는다. 이로써 무작위 대입이 시간당 20회로 묶여, 10자리 코드에 대해 현실적인 공격이 성립하지 않는다.

### 앱 변경

**`ThemeRepositoryImpl`** — `allThemesShared`(`:31`)를 폐기하고 세 스트림으로 나눈다.

```
unlocksShared      : users/{uid}/unlocks 스냅샷 → Set<themeId>
                     (기존 unlockedIdsFlow 헬퍼 재사용 — uid 전환 처리 로직이 이미 옳다)
freeThemesShared   : themes.whereEqualTo("unlockMethod","free").snapshots()
unlockedHiddenFlow : unlocksShared.flatMapLatest { ids →
                       free 목록에 없는 id마다 themes/{id} 문서 리스너를 붙여 merge }
```

숨김 테마를 문서 단위 리스너로 붙이는 이유는 두 가지다. 목록 쿼리로는 규칙상 가져올 수 없고, `flatMapLatest`가 개방 변화 시 하위 리스너를 다시 붙여 위의 `PERMISSION_DENIED` 끊김을 구조적으로 피한다.

- `getVisibleThemesWithState()` = free ∪ 개방된 숨김. 클라이언트 필터(`:76`)는 **삭제**한다 — 이제 서버가 보내지 않는다.
- `getUnlockedThemes()` = 위 합집합 중 `isDefault || id ∈ unlocks`.
- `unlockTheme()` = `users/{uid}/unlocks/{themeId}` 문서 생성. `arrayUnion` 쓰기(`:106`) 제거.
- `redeemCode()` = Firestore 직접 조회(`:123`) 제거, `redeemCode` 함수 호출로 교체.
- `getThemeVoices()`(`:87`) = 전체 구독 + 클라 필터 → `whereEqualTo("themeId", …)`.

**`VoiceRepositoryImpl.getAllVoices()`** — `voices` 컬렉션 전체를 흘려보내는데(`:37`), 새 규칙에서는 숨김 테마 목소리가 섞여 있어 **쿼리 자체가 거부된다**. 접근 가능한 테마 id 목록을 상위 소스로 두고 `whereIn("themeId", ids)`로 바꾼다. `whereIn`은 값 30개 제한이 있으므로 테마가 30개를 넘으면 30개씩 나눠 질의하고 합친다. `VideoRepositoryImpl`(`:40`)도 동일하다.

**연쇄 영향**: 알람 목소리 선택 화면과 프로필의 알림 목소리 드롭다운이 `getAllVoices()`를 쓰므로 개방 목록 변화가 그대로 흐른다. 의도한 동작이라 UI 수정은 없다. 이미 알람에 지정해둔 목소리의 테마가 나중에 비활성화되면 그 목소리를 읽지 못하는데, 알람에는 이미 시스템 음원 폴백 경로가 있어 추가 작업 없이 안전하다.

**실패 처리**: 함수 호출은 네트워크 실패·콜드스타트 타임아웃이 가능하다. `CodeRedeemDialog`가 "유효하지 않은 코드"와 "지금 연결이 안 됩니다"를 구분해 보여준다. 지금은 모든 예외가 하나의 `Result.failure`로 뭉뚱그려져 있다(`:148`).

**의존성**: `libs.versions.toml`에 `firebase-functions-ktx` 추가 (BoM 33.9.0이 이미 있어 버전 지정 불필요), `app/build.gradle.kts`에 한 줄.

### 관리자 웹

1. **`unlockMethod` 항상 기록.** 편집 화면에 "개방 방식: 무료 / 코드 전용" 선택을 노출하고 저장 시 항상 쓴다. 기본값은 무료. 위의 데이터 불변식을 지키기 위한 것이다.
2. **코드 자동 생성.** `handleIssueCode()`(`ThemeEditPage.tsx:155`)가 지금은 관리자가 타이핑한 문자열을 그대로 문서 ID로 쓴다. 암호학적 난수로 **10자리 코드를 생성**하는 버튼을 기본 경로로 두고 수동 입력은 보조로 남긴다. 혼동 문자(0/O, 1/I/l)를 뺀 문자셋을 쓰고 발급 후 복사 버튼을 붙인다.
3. **코드 목록과 비활성화.** `codes`가 관리자 전용이 되어 관리자 웹이 유일한 조회 창구다. 테마 편집 화면에 그 테마의 발급 코드 목록과 `active` 토글을 노출한다. 유출된 코드를 즉시 죽일 수단이 지금은 없다.

**배포 절차**: `firebase deploy --only firestore:rules,functions`가 새 기준이 된다. `admin/README.md`에 Functions 항목과 Blaze 전환 안내를 추가한다.

## 검증

### 규칙 테스트 (신설)

`@firebase/rules-unit-testing` + 에뮬레이터. 지금 저장소엔 규칙 테스트가 전혀 없는데, 규칙은 한 줄만 틀려도 조용히 열리거나 조용히 앱을 망가뜨리므로 이번 작업의 핵심 안전망이다.

| # | 시나리오 | 기대 |
|---|---|---|
| 1 | 비인증이 `themes` 전체 목록 조회 | 거부 |
| 2 | 비인증이 `unlockMethod == 'free'`로 조회 | 허용 |
| 3 | 인증·미개방 유저가 숨김 테마 문서 `get` | 거부 |
| 4 | 인증·개방 유저가 같은 문서 `get` | 허용 |
| 5 | 일반 유저가 `codes` 읽기 (get·list 모두) | 거부 |
| 6 | 무료 테마로 `unlocks` 생성 | 허용 |
| 7 | **코드 전용 테마로 `unlocks` 생성** | **거부** |
| 8 | `unlocks` 수정·삭제 | 거부 |
| 9 | 미개방 숨김 테마의 `voices` 읽기 | 거부 |
| 10 | 일반 유저가 `rateLimits` 접근 | 거부 |

7번이 이 설계 전체가 성립하는지를 판정하는 케이스다.

### 그 외

- **Function**: 코드 검증·속도 제한 판정을 순수 함수로 분리해 단위 테스트한다(이 저장소가 이미 쓰는 방식 — `ColorParsingTest`, `UnlockedThemeIdsTest`). 나머지는 에뮬레이터에서 확인한다.
- **앱**: 저장소가 Firestore에 직접 묶여 단위 테스트가 어렵다. 테마 합집합·개방 판정을 순수 함수로 뽑아 테스트하고, 나머지는 `:app:compileDebugKotlin` + 수동 확인으로 간다.
- **최종 수동 검증**: 로그인하지 않은 상태에서 Firestore REST로 `themes` 컬렉션을 긁어 숨김 테마가 응답에 없음을 눈으로 확인한다. 목표에 대한 유일한 직접 증거다.

## 남는 위험

- **Storage 파일은 여전히 공개다.** `storage.rules`가 전부 `allow read: if true`다. 다만 파일 URL은 Firestore 문서에만 담겨 있어 문서가 가려지면 URL도 함께 가려진다. URL이 다른 경로로 유출되면 방어가 없다. 이번 범위 밖으로 두기로 한 항목이다.
- 이미 개방한 유저가 스크린샷 등으로 유출하는 것은 기술로 막을 수 없다.
- 콜드스타트로 코드 입력 첫 시도가 수 초 걸릴 수 있다.
- Blaze 전환에 따른 과금이 발생한다. 이 앱 규모에서는 무료 할당량 안에 들 가능성이 높지만 0원 보장은 사라진다.
