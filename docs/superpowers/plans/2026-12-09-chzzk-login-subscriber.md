# 치지직 로그인과 구독자 전용 테마 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 팬이 치지직으로 로그인(선택)하면 누적 구독 개월수에 따라 구독자 전용 테마·보이스팩이 열리고, 홈 날짜 카운터를 자기 날짜로 센다.

**Architecture:** Cloud Functions가 치지직 OAuth를 받아 Firebase 커스텀 토큰(uid `chzzk_{channelId}`)으로 바꾸고, 미야 토큰으로 구독자·팔로워 목록을 주기적으로 받아 회원 문서와 커스텀 클레임 `subMonth`를 갱신한다. 잠금은 Storage 규칙이 파일 메타데이터 `minSubMonth`와 클레임을 비교해 지키고, 앱은 같은 클레임으로 화면·알람을 판정한다.

**Tech Stack:** Firebase Functions v2 (TypeScript, vitest), Firestore/Storage rules (`@firebase/rules-unit-testing`, `node --test`), Android Kotlin/Compose/Hilt/Room, `firebase-functions-ktx`(신규), admin 웹 React/Vite/vitest.

**Spec:** `docs/superpowers/specs/2026-12-09-chzzk-login-subscriber-design.md`

## Global Constraints

- 커스텀 토큰 uid: `chzzk_{channelId}`. 클레임 키: `subMonth`(Int). 클레임 값 = `max(실제 subMonth, 만료되지 않은 grantedSubMonth)`.
- Firestore: `members/{uid}` 필드 `channelId, subscribed, subMonth, tier, followDate, syncedAt, grantedSubMonth, grantedUntil, grantNote, createdAt, lastSeenAt, lastRefreshAt`. 닉네임·목록 원본은 저장하지 않는다.
- 테마·보이스팩 문서 필드 `minSubMonth`(Int, 없거나 0이면 공개). 잠긴 스킨은 `coverImage`(공개 미리보기) + `mainImage`(잠금).
- Storage 커스텀 메타데이터 키: `minSubMonth`(문자열 정수). 미리보기 표지에는 찍지 않는다.
- 판정식(서버·앱 공통): `minSubMonth <= 0 || subMonth >= minSubMonth`.
- 동기화 페이지 크기 50. 한 페이지라도 실패하면 그 회차 결과 전체를 버린다. 실패 시 잠그지 않는다.
- 스케줄: `syncSubscribers` 30분, `syncFollowers` 하루 1번, `refreshStreamerToken` 하루 1번(Asia/Seoul, asia-northeast3).
- `refreshNow` 스로틀: 전체 60초에 1번, 유저당 60초에 1번.
- 로그인 티켓: 일회용, 수명 5분. 딥링크 `miya://auth?ticket=…&state=…`.
- 치지직 앱 등록 2개: 팬용(`CHZZK_FAN_CLIENT_ID`/`CHZZK_FAN_CLIENT_SECRET`), 미야용(`CHZZK_STREAMER_CLIENT_ID`/`CHZZK_STREAMER_CLIENT_SECRET`). 비밀은 `defineSecret`.
- 미야 연동은 `users/me`의 `channelId`가 `CHZZK_CHANNEL_ID`와 같을 때만 받는다.
- 앱 문구 그대로: 로그인 버튼 "치지직으로 로그인", 잠김 표시 "구독 {N}개월부터", 날짜 카운터 "미야와 함께한", 팔로우 표시 "팔로우".
- 토큰·클라이언트 비밀은 로그에 남기지 않는다.
- 색은 `MiyaTheme.colors` 역할만. Room 스키마를 바꾸면 이관을 쓴다(파괴적 마이그레이션 없음).
- 빌드 환경: `export JAVA_HOME=/Users/yerin/Library/Java/JavaVirtualMachines/ms-21.0.7/Contents/Home ANDROID_HOME=$HOME/Library/Android/sdk`.

## Rulings (spec과 다르거나 spec이 비워 둔 것)

- **미야 토큰 저장소:** spec은 Secret Manager라 했으나, Refresh Token이 일회용이라 동시 갱신을 트랜잭션으로 한 번만 하게 해야 한다. Secret Manager에는 비교 후 쓰기가 없다. 그래서 Firestore `private/chzzkStreamer`(클라이언트 접근 전부 거부)에 두고, 토큰은 `defineSecret("TOKEN_ENC_KEY")`로 AES-256-GCM 암호화해 저장한다. 키는 Secret Manager에 남는다.
- **"기본 목소리":** 앱에 내장된 미야 목소리가 없다. 잠긴 목소리는 지금의 "목소리 없음" 대체 경로(시스템 알람음 → 진동)로 울린다. 알림 문구는 "구독이 끝나 일부 알람이 기본 알람음으로 울려요".
- **판정을 모를 때(오프라인·문서 캐시 없음):** 연다(잠그지 않는다).

## Review Focus

1. 구독자 목록 중간 페이지가 실패(5xx/타임아웃) → 그 회차는 아무 회원도 "구독 아님"으로 바꾸지 않는다. (Task 2·6 테스트)
2. 미야 토큰 갱신이 동시에 두 번 불림(스케줄 + "지금 확인") → 일회용 Refresh Token을 한 번만 쓴다. (Task 3 테스트)
3. 팬이 미야용 등록이 아닌 경로로 다른 계정을 연동하거나, 미야 연동 콜백에 미야가 아닌 계정이 들어옴 → 저장하지 않는다. (Task 5 테스트)
4. 구독이 끝난 뒤 잠긴 목소리를 쓰는 알람이 울림 → 알람은 울리고 소리만 대체된다. (Task 13 테스트)
5. 운영자 권한 만료일이 지남 → 클레임이 실제 구독 개월수로 내려간다. (Task 1 테스트)

---

## Functions

### Task 1: 구독 판정 순수 로직

**Files:**
- Create: `functions/src/subscription.ts`
- Test: `functions/src/subscription.test.ts`

**Interfaces:**
- Produces:
  - `type Subscriber = { channelId: string; month: number; tierNo: number | null }`
  - `type Follower = { channelId: string; createdDate: string }`
  - `type MemberSnapshot = { uid: string; channelId: string; subscribed: boolean; subMonth: number; tier: number | null; grantedSubMonth: number | null; grantedUntilMs: number | null; followDate: string | null }`
  - `effectiveSubMonth(m: Pick<MemberSnapshot,"subMonth"|"grantedSubMonth"|"grantedUntilMs">, nowMs: number): number`
  - `computeMemberUpdates(members: MemberSnapshot[], subs: Subscriber[], nowMs: number): Array<{ uid: string; subscribed: boolean; subMonth: number; tier: number | null; claim: number; claimChanged: boolean }>` — 목록에 없는 회원은 `subscribed=false, subMonth=0, tier=null`. `claimChanged`는 이전 `effectiveSubMonth`와 새 값이 다를 때.
  - `followDateUpdates(members: MemberSnapshot[], followers: Follower[]): Array<{ uid: string; followDate: string | null }>` — 값이 바뀐 회원만.

- [ ] **Step 1: 실패하는 테스트**

```ts
it("목록에 있는 회원은 개월수와 티어를 받는다", ...)        // month 3, tierNo 1 → subscribed true, subMonth 3, tier 1
it("목록에 없는 회원은 구독 아님이 된다", ...)               // subMonth 0, tier null
it("회원이 아닌 구독자는 무시한다", ...)                     // 결과 길이 = 회원 수
it("운영자 권한이 크면 클레임은 권한 값", ...)                 // sub 1, granted 3, until 미래 → claim 3
it("만료된 운영자 권한은 무시한다", ...)                      // granted 3, until 과거 → claim = subMonth
it("클레임이 그대로면 claimChanged=false", ...)
it("팔로우 날짜가 바뀐 회원만 돌려준다", ...)
it("팔로워 목록에서 빠진 회원은 followDate null", ...)
```

- [ ] **Step 2:** `cd functions && npx vitest run src/subscription.test.ts` → FAIL(모듈 없음)
- [ ] **Step 3:** 구현.
- [ ] **Step 4:** 같은 명령 → PASS
- [ ] **Step 5:** 커밋 `feat(functions): 구독 판정과 회원 갱신 계산을 더한다`

### Task 2: 치지직 Open API 클라이언트

**Files:**
- Create: `functions/src/chzzkOpen.ts`
- Test: `functions/src/chzzkOpen.test.ts`

**Interfaces:**
- Consumes: Task 1 `Subscriber`, `Follower`.
- Produces (모두 `fetchImpl = fetch` 주입, 기본 주소 `https://openapi.chzzk.naver.com`):
  - `exchangeCode(p: { clientId; clientSecret; code; state }, fetchImpl?): Promise<TokenPair>` — `POST /auth/v1/token`, `grantType: "authorization_code"`.
  - `refreshTokens(p: { clientId; clientSecret; refreshToken }, fetchImpl?): Promise<TokenPair>` — `grantType: "refresh_token"`.
  - `type TokenPair = { accessToken: string; refreshToken: string; expiresAtMs: number }` (`expiresIn`은 문자열 초).
  - `getMe(accessToken, fetchImpl?): Promise<{ channelId: string; channelName: string }>` — `GET /open/v1/users/me`.
  - `listAll<T>(path: "/open/v1/channels/subscribers" | "/open/v1/channels/followers", accessToken, map: (raw) => T, fetchImpl?, maxPages = 2000): Promise<T[]>` — `size=50`, `page`를 0부터. 받은 개수가 50 미만이면 끝. 한 페이지라도 실패하면 throw(부분 결과를 돌려주지 않는다).
  - 실패는 `ChzzkApiError(status, code)`로 던진다. 401은 `code = "INVALID_TOKEN"`.

- [ ] **Step 1: 실패하는 테스트**

```ts
it("코드 교환 결과의 expiresIn 문자열을 만료 시각으로 바꾼다", ...)
it("구독자 목록을 50개씩 넘기다 50 미만에서 멈춘다", ...)      // 50,50,7 → 107개, 호출 3번
it("중간 페이지가 실패하면 부분 결과 없이 던진다", ...)        // 50, 500 → throw
it("maxPages를 넘으면 던진다", ...)
it("401은 INVALID_TOKEN으로 던진다", ...)
it("요청에 Authorization: Bearer 토큰을 싣는다", ...)
```

- [ ] **Step 2:** `npx vitest run src/chzzkOpen.test.ts` → FAIL
- [ ] **Step 3:** 구현. 응답 봉투는 `{ code, message, content }`로 가정하고 목록은 `content.data`. 형태가 다르면 throw.
- [ ] **Step 4:** PASS
- [ ] **Step 5:** 커밋 `feat(functions): 치지직 Open API 클라이언트를 더한다`

### Task 3: 미야 토큰 보관과 단일 갱신

**Files:**
- Create: `functions/src/streamerToken.ts`, `functions/src/tokenCrypto.ts`
- Test: `functions/src/streamerToken.test.ts`, `functions/src/tokenCrypto.test.ts`

**Interfaces:**
- Produces:
  - `encryptToken(plain: string, keyB64: string): string`, `decryptToken(sealed: string, keyB64: string): string` — AES-256-GCM, 결과 `base64(iv|tag|ct)`.
  - `type StreamerTokenDeps = { runTransaction<T>(fn: (tx: { read(): Promise<StoredToken | null>; write(t: StoredToken): void }) => Promise<T>): Promise<T>; refresh(refreshToken: string): Promise<TokenPair>; now(): number; key: string }`
  - `type StoredToken = { access: string; refresh: string; expiresAtMs: number; refreshedAtMs: number }` (access/refresh는 암호화된 값)
  - `getStreamerAccessToken(deps, { minValidMs = 3_600_000 }): Promise<string>` — 남은 시간이 `minValidMs` 이상이면 그대로. 아니면 **트랜잭션 안에서 다시 읽고** 여전히 부족할 때만 갱신·저장. 저장이 없으면 `StreamerNotLinkedError`.
  - `forceRefresh(deps): Promise<void>` — 스케줄용, 트랜잭션 안에서 갱신.
  - 문서 위치: `private/chzzkStreamer` (Task 4 규칙이 클라이언트 접근을 막는다).

- [ ] **Step 1: 실패하는 테스트**

```ts
it("암호화한 토큰을 같은 키로 되돌린다", ...)
it("다른 키로는 복호화가 실패한다", ...)
it("남은 시간이 충분하면 갱신하지 않는다", ...)
it("부족하면 한 번 갱신하고 새 토큰을 저장한다", ...)
it("동시에 두 번 불려도 refresh는 한 번만 부른다", ...)   // 직렬화된 가짜 트랜잭션, 두 번째는 갱신된 값을 읽는다
it("연동 전이면 StreamerNotLinkedError", ...)
```

- [ ] **Step 2:** FAIL 확인 → **Step 3:** 구현 → **Step 4:** PASS
- [ ] **Step 5:** 커밋 `feat(functions): 미야 치지직 토큰을 암호화해 두고 한 번만 갱신한다`

### Task 4: 팬 로그인 (콜백 → 티켓 → 커스텀 토큰) + Firestore 규칙

**Files:**
- Create: `functions/src/fanLogin.ts`, `functions/src/fanLogin.test.ts`
- Modify: `functions/src/index.ts`(export), `functions/.env.example`, `firestore.rules`, `tests/rules.test.mjs`

**Interfaces:**
- Consumes: Task 2 `exchangeCode`, `getMe`.
- Produces:
  - HTTPS `chzzkAuthCallback`(GET `?code&state`): 코드 교환 → `getMe` → 티켓(32바이트 난수 hex)을 `loginTickets/{ticket}` `{ channelId, expiresAt: now+5분 }`로 저장 → `302 miya://auth?ticket=…&state=…`. 실패 시 `302 miya://auth?error=login_failed&state=…`. 치지직 토큰은 버린다(저장 안 함).
  - callable `redeemLoginTicket({ ticket }) → { customToken: string }`: 트랜잭션으로 티켓을 읽고 지운다. 없거나 만료면 `not-found`. `members/chzzk_{channelId}`가 없으면 `createdAt` 포함 생성, 있으면 `lastSeenAt` 갱신. 현재 `effectiveSubMonth`로 클레임을 맞춘 뒤 `createCustomToken(uid, { subMonth })`.
  - 순수 함수 `handleCallback(deps, query): Promise<string /*redirect URL*/>`, `redeem(deps, ticket): Promise<string>`로 나누어 테스트한다.
- 규칙(`firestore.rules`):
  - `members/{uid}`: read `request.auth.uid == uid || isAdmin()`, write `false`.
  - `loginTickets/{id}`, `private/{id}`: read, write `false`.
  - `syncStatus/{id}`: read `isAdmin()`, write `false`.

- [ ] **Step 1: 실패하는 테스트**

```ts
it("콜백은 티켓을 저장하고 state를 그대로 돌려 딥링크로 보낸다", ...)
it("코드 교환이 실패하면 error=login_failed로 보낸다", ...)
it("티켓은 한 번만 쓸 수 있다", ...)
it("5분 지난 티켓은 not-found", ...)
it("처음 온 회원은 members 문서를 만든다", ...)
it("커스텀 토큰 클레임에 현재 subMonth를 싣는다", ...)
```

```js
// tests/rules.test.mjs
it("자기 members 문서는 읽는다", ...)
it("남의 members 문서는 못 읽는다", ...)
it("members는 본인도 쓸 수 없다", ...)
it("loginTickets·private는 관리자도 못 읽는다", ...)
it("syncStatus는 관리자만 읽는다", ...)
```

- [ ] **Step 2:** `cd functions && npx vitest run src/fanLogin.test.ts` → FAIL; 규칙 테스트는 `cd tests && npm test` → 새 케이스 FAIL
- [ ] **Step 3:** 구현. `.env.example`에 `CHZZK_FAN_CLIENT_ID=`, `CHZZK_STREAMER_CLIENT_ID=` 추가.
- [ ] **Step 4:** 두 명령 PASS
- [ ] **Step 5:** 커밋 `feat(functions): 치지직 로그인을 Firebase 커스텀 토큰으로 바꾼다`

### Task 5: 미야 연동 + 토큰 정기 갱신

**Files:**
- Create: `functions/src/streamerLink.ts`, `functions/src/streamerLink.test.ts`
- Modify: `functions/src/index.ts`

**Interfaces:**
- Consumes: Task 2 `exchangeCode`, `getMe`; Task 3 `encryptToken`, `forceRefresh`.
- Produces:
  - callable `startStreamerLink() → { url: string }` (관리자만: `admins/{uid}` 존재). `streamerLinkStates/{state}` `{ adminUid, expiresAt: now+10분 }` 저장 후 `https://chzzk.naver.com/account-interlock?clientId={STREAMER}&redirectUri={콜백}&state={state}` 반환.
  - HTTPS `chzzkStreamerCallback`: state 확인(일회용) → 코드 교환 → `getMe().channelId === CHZZK_CHANNEL_ID`일 때만 `private/chzzkStreamer` 저장(암호화) + `syncStatus/streamer` `{ linkedAt, expiresAt(refresh 기준 +30일) }` → 관리자 웹 `/chzzk?linked=1`로 302. 다른 계정이면 저장하지 않고 `/chzzk?error=wrong_account`.
  - 스케줄 `refreshStreamerToken`(매일 04:00 KST): `forceRefresh` → `syncStatus/streamer.refreshedAt`. 실패 시 `logger.error("streamer token refresh failed", { code })`.
  - `streamerLinkStates/{id}` 규칙: read/write `false`.

- [ ] **Step 1: 실패하는 테스트**

```ts
it("관리자가 아니면 permission-denied", ...)
it("미야 채널이 아닌 계정은 저장하지 않고 wrong_account로 보낸다", ...)
it("모르는 state는 거절한다", ...)
it("미야 계정이면 암호화해 저장하고 syncStatus를 남긴다", ...)
it("정기 갱신이 실패하면 error 로그를 남긴다", ...)
```

- [ ] **Step 2:** FAIL → **Step 3:** 구현(규칙 한 줄 + 규칙 테스트 한 건 포함) → **Step 4:** PASS
- [ ] **Step 5:** 커밋 `feat(functions): 관리자 웹에서 미야 치지직 계정을 연동한다`

### Task 6: 동기화·지금 확인·운영자 권한·기록 지우기

**Files:**
- Create: `functions/src/memberSync.ts`, `functions/src/memberSync.test.ts`
- Modify: `functions/src/index.ts`

**Interfaces:**
- Consumes: Task 1 전부, Task 2 `listAll`, Task 3 `getStreamerAccessToken`.
- Produces:
  - `runSubscriberSync(deps): Promise<{ members: number; subscribers: number }>` — 토큰 → `listAll(subscribers)` → 회원 전체 읽기 → `computeMemberUpdates` → 바뀐 회원만 문서 갱신(`syncedAt`), `claimChanged`면 `setCustomUserClaims(uid, { subMonth: claim })` → `syncStatus/streamer.lastSubscriberSyncAt`. 목록 실패 시 아무것도 쓰지 않고 `logger.warn` 후 throw.
  - `runFollowerSync(deps)`: 같은 방식, `followDate`만.
  - 스케줄 `syncSubscribers`(30분), `syncFollowers`(매일 05:00 KST).
  - callable `refreshNow() → { subMonth: number; subscribed: boolean; syncedAt: number }`: 로그인 필수(`chzzk_` uid). 유저당 60초(`members.lastRefreshAt`), 전체 60초(`syncStatus/streamer.lastSubscriberSyncAt`) 안이면 동기화 없이 현재 값 반환.
  - callable `grantSubMonth({ uid, months, untilMs, note })`(관리자만). `months=0`이면 회수. 저장 후 클레임 재계산.
  - callable `deleteMyData()`: `members/{uid}` 삭제 → `deleteUser(uid)`.
  - 알림 조건 로그: 동기화 시 `syncedAt`이 24시간 넘게 갱신되지 않았으면 `logger.error("subscriber sync stale")`.

- [ ] **Step 1: 실패하는 테스트**

```ts
it("목록을 못 받으면 회원 문서와 클레임을 건드리지 않는다", ...)   // Review Focus 1
it("구독이 끝난 회원은 클레임이 0으로 내려간다", ...)
it("클레임이 그대로인 회원은 setCustomUserClaims를 부르지 않는다", ...)
it("refreshNow는 60초 안에 다시 부르면 동기화하지 않는다", ...)
it("익명 세션은 refreshNow를 부를 수 없다", ...)
it("grantSubMonth는 관리자만, 저장 후 클레임을 다시 맞춘다", ...)
it("deleteMyData는 문서와 Auth 사용자를 지운다", ...)
```

- [ ] **Step 2:** FAIL → **Step 3:** 구현 → **Step 4:** `cd functions && npm test && npm run build` PASS
- [ ] **Step 5:** 커밋 `feat(functions): 구독자·팔로워를 회원과 맞추고 지금 확인·권한·삭제를 더한다`

### Task 7: Storage 잠금 규칙

**Files:**
- Modify: `storage.rules`, `tests/storage-rules.test.mjs`

**Interfaces:**
- `themes/{themeId}/{file=**}`, `voices/{voiceId}/{file=**}`, `videos/{videoId}/{file=**}` read:
  `request.auth != null && (unlocked() || isAdmin())` — `unlocked()`는 `resource.metadata == null || !('minSubMonth' in resource.metadata) || int(resource.metadata.minSubMonth) <= 0 || (request.auth.token.subMonth is int && request.auth.token.subMonth >= int(resource.metadata.minSubMonth))`.
- 쓰기 규칙은 그대로(관리자). 파일 위 주석을 이번 방식으로 고쳐 쓴다(Firestore 조회 없이 클레임으로 판정하는 이유).

- [ ] **Step 1: 실패하는 테스트** (`authenticatedContext(uid, { subMonth })`, 업로드 시 `customMetadata: { minSubMonth: "3" }`)

```js
it("메타데이터 없는 파일은 로그인만 하면 읽는다", ...)
it("구독 3개월 파일을 subMonth 3은 읽는다", ...)
it("subMonth 2는 못 읽는다", ...)
it("클레임 없는 익명 세션은 못 읽는다", ...)
it("관리자는 잠긴 파일도 읽는다", ...)
```

- [ ] **Step 2:** `cd tests && npm test` → 새 케이스 FAIL
- [ ] **Step 3:** 규칙 구현 → **Step 4:** PASS
- [ ] **Step 5:** 커밋 `feat(rules): 구독 개월수 메타데이터로 파일을 잠근다`

## 관리자 웹

### Task 8: 테마·보이스팩의 "구독 N개월부터"와 파일 메타데이터

**Files:**
- Create: `admin/src/subscriberLock.ts`, `admin/src/subscriberLock.test.ts`
- Modify: `admin/src/themes/types.ts`, `admin/src/themes/ThemeEditPage.tsx`, `admin/src/voicepacks/types.ts`, `admin/src/voicepacks/VoicePackEditPage.tsx`, `admin/src/imageResize.ts`

**Interfaces:**
- Produces:
  - `normalizeMinSubMonth(input: string): number | null` — 빈칸·0 → null, 1~120 정수만.
  - `lockMetadata(min: number | null): { customMetadata: Record<string, string | null> }` — null이면 `minSubMonth: null`(지움).
  - `makePreviewCover(file: Blob): Promise<Blob>` (`imageResize.ts`) — 긴 변 480px, 블러 12px, WebP.
- 동작: 편집 화면에 "구독 N개월부터" 입력(비우면 모두 공개). 저장 시 문서에 `minSubMonth` 기록 → 테마면 `themes/{id}/main`, 팩이면 소속 `voices/*`, `videos/*` 파일 전부에 `updateMetadata(lockMetadata(min))`. 잠긴 스킨에 메인 이미지를 올리면 `themes/{id}/cover`를 자동 생성해 `coverImage`에 기록. "표지 직접 올리기"로 교체 가능.
- 메타데이터 갱신 중 일부가 실패하면 실패한 파일 수를 토스트로 알리고 "다시 적용" 버튼을 남긴다(문서와 파일이 어긋난 채 끝나지 않게).

- [ ] **Step 1: 실패하는 테스트**

```ts
it("빈칸과 0은 공개(null)", ...)
it("음수·소수·121 이상은 거절한다", ...)
it("null이면 minSubMonth 메타데이터를 지운다", ...)
it("미리보기 표지의 긴 변은 480px", ...)
```

- [ ] **Step 2:** `cd admin && npx vitest run src/subscriberLock.test.ts` → FAIL → **Step 3:** 구현 → **Step 4:** `npm test && npm run build` PASS
- [ ] **Step 5:** 커밋 `feat(admin): 테마·보이스팩에 구독 개월수 잠금과 미리보기 표지를 더한다`

### Task 9: 치지직 연동·회원 권한 화면

**Files:**
- Create: `admin/src/chzzk/ChzzkPage.tsx`, `admin/src/chzzk/MembersPage.tsx`, `admin/src/chzzk/format.ts`, `admin/src/chzzk/format.test.ts`
- Modify: `admin/src/App.tsx`, `admin/src/components/NavBar.tsx`

**Interfaces:**
- Consumes: Task 5 `startStreamerLink`, Task 6 `grantSubMonth`, `syncStatus/streamer`, `members`.
- 라우트 `/chzzk`(연동 상태: 연동 여부, Refresh 만료까지 남은 날, 마지막 갱신·동기화 시각, 회원 수·구독 회원 수, "미야 계정 연동" 버튼, `?linked=1`/`?error=wrong_account` 안내), `/members`(치지직 id로 검색, 실제/권한/유효 개월수, 권한 주기: 개월·만료일·사유, 회수).
- `format.ts`: `daysUntil(ms, now): number`, `describeGrant(m): string` (예: "3개월 · 2026-12-31까지 · 시험용").

- [ ] **Step 1:** `format.test.ts` — `it("만료가 지난 권한은 '만료됨'", ...)`, `it("남은 날은 올림", ...)` → FAIL
- [ ] **Step 2:** 구현 → `npm test && npm run build` PASS
- [ ] **Step 3:** 커밋 `feat(admin): 치지직 연동 상태와 회원 권한 주기 화면을 더한다`

## 앱

### Task 10: 잠금 모델과 권한 상태

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/domain/model/SubscriberLock.kt`, `app/src/main/java/com/nemuria/miya/data/repository/EntitlementRepository.kt`
- Modify: `domain/model/Models.kt`(Theme: `minSubMonth: Int = 0`, `coverUrl: String? = null`; VoicePack: `minSubMonth: Int = 0`), `data/repository/AccessibleThemes.kt`(`toTheme`), `data/repository/VoicePackRepositoryImpl.kt`, `di/AppModule.kt`, `gradle/libs.versions.toml`, `app/build.gradle.kts`(`firebase-functions-ktx`)
- Test: `app/src/test/java/com/nemuria/miya/domain/model/SubscriberLockTest.kt`

**Interfaces:**
- Produces:
  - `object SubscriberLock { fun isUnlocked(minSubMonth: Int, subMonth: Int?): Boolean }` — `minSubMonth <= 0`이면 true, `subMonth == null`이면 false(익명).
  - `data class Entitlement(val signedIn: Boolean, val subMonth: Int?, val channelId: String?)`
  - `@Singleton class EntitlementRepository { val entitlement: StateFlow<Entitlement>; suspend fun refreshClaims(force: Boolean) }` — `FirebaseAuth.IdTokenListener`로 `claims["subMonth"]`를 읽는다. uid가 `chzzk_`로 시작할 때만 `signedIn`. 오프라인이면 캐시된 토큰의 클레임을 쓴다.
  - `fun Theme.galleryImageUrl(): String? = coverUrl ?: imageUrl`

- [ ] **Step 1: 실패하는 테스트**

```kotlin
@Test fun `공개 테마는 익명도 열린다`()            // isUnlocked(0, null) == true
@Test fun `잠긴 테마는 익명에게 닫힌다`()          // isUnlocked(3, null) == false
@Test fun `개월수가 같으면 열린다`()                // isUnlocked(3, 3) == true
@Test fun `개월수가 모자라면 닫힌다`()              // isUnlocked(3, 2) == false
@Test fun `표지가 없으면 메인 이미지를 쓴다`()
```

- [ ] **Step 2:** `./gradlew :app:testDebugUnitTest --tests '*SubscriberLockTest'` → FAIL → **Step 3:** 구현 → **Step 4:** PASS
- [ ] **Step 5:** 커밋 `feat: 구독 잠금 판정과 권한 상태를 더한다`

### Task 11: 치지직 로그인 흐름과 설정 > 계정

**Files:**
- Create: `data/repository/ChzzkLoginRepository.kt`, `domain/model/LoginLink.kt`, `ui/settings/AccountSettingsScreen.kt`
- Modify: `AndroidManifest.xml`(MainActivity에 `miya://auth` 인텐트 필터, `launchMode="singleTop"`), `MainActivity.kt`(`onNewIntent`·시작 인텐트 전달), `ui/settings/SettingsHost.kt`(`SettingsRoute.ACCOUNT`), `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, `ui/ChzzkLinks.kt`(`CHZZK_FAN_CLIENT_ID`, 콜백 URL 상수)
- Test: `app/src/test/java/com/nemuria/miya/domain/model/LoginLinkTest.kt`

**Interfaces:**
- Consumes: Task 4 `redeemLoginTicket`, Task 6 `refreshNow`, `deleteMyData`; Task 10 `EntitlementRepository`.
- Produces:
  - `object LoginLink { fun authorizeUrl(clientId: String, redirectUri: String, state: String): String; fun parseCallback(uri: Uri-like String): LoginCallback }`, `sealed interface LoginCallback { data class Ticket(val ticket: String, val state: String); data class Failed(val state: String?); data object NotOurs }`
  - `ChzzkLoginRepository`: `fun start(context)`(난수 state를 prefs에 저장 후 ACTION_VIEW), `suspend fun complete(cb: LoginCallback): Result<Unit>`(state 일치 확인 → `redeemLoginTicket` → `signInWithCustomToken` → `refreshClaims(force = true)`), `suspend fun logout()`(signOut → `ensureSignedIn()`로 익명 복귀), `suspend fun deleteMyData()`, `suspend fun refreshNow(): Result<RefreshResult>`, `fun observeMember(): Flow<MemberUi?>`(`members/{uid}`).
- 계정 화면(spec §5.1): 로그인 전 "치지직으로 로그인" 버튼. 로그인 후 닉네임(기기에만 저장), "구독 N개월째" / "구독 중이 아니에요", 마지막 확인 시각, "지금 확인", "로그아웃", "내 기록 지우기"(확인 다이얼로그). 로그인 화면 안내 한 줄: "치지직 채널 id와 구독 정보를 저장해요. 설정에서 언제든 지울 수 있어요."

- [ ] **Step 1: 실패하는 테스트**

```kotlin
@Test fun `인증 주소에 clientId redirectUri state가 들어간다`()
@Test fun `티켓 콜백을 읽는다`()
@Test fun `error 콜백은 Failed`()
@Test fun `다른 스킴은 NotOurs`()
```

- [ ] **Step 2:** FAIL → **Step 3:** 구현 → **Step 4:** `./gradlew :app:testDebugUnitTest :app:assembleDebug` PASS
- [ ] **Step 5:** 커밋 `feat: 치지직으로 로그인하고 설정에서 계정을 관리한다`

### Task 12: 갤러리 잠금 표시와 스킨·목소리 사용 제한

**Files:**
- Create: `ui/shop/LockedThemeSheet.kt`
- Modify: `ui/shop/ShopScreen.kt`, `ui/shop/ShopViewModel.kt`, `ui/theme/ThemeManager.kt`, 목소리 고르는 화면(`ui/alarm/` 안 목소리 선택부)

**Interfaces:**
- Consumes: Task 10 `SubscriberLock`, `EntitlementRepository`, `galleryImageUrl()`; Task 11 `ChzzkLoginRepository.start`, `refreshNow`.
- 갤러리 카드: `galleryImageUrl()`, 잠긴 항목에 자물쇠 + "구독 {N}개월부터".
- 잠긴 항목을 누르면 `LockedThemeSheet` — 세 상태(spec §5.2): 로그인 안 함 / 구독 아님(치지직 채널 열기 + "구독했는데 안 열려요 → 지금 확인") / 개월수 부족("구독 {N}개월부터 열려요 (지금 {M}개월째)").
- 잠긴 스킨은 "적용" 불가. `ThemeManager`: 적용 중인 테마가 잠기면 기본 테마로 되돌린다(entitlement 변화 구독).
- 잠긴 보이스팩의 목소리·영상은 알람 편집에서 고를 수 없다(자물쇠 표시).
- 순수 판정 `fun lockState(minSubMonth: Int, e: Entitlement): LockState`(`Open | NeedLogin | NeedSubscription | NeedMonths(required, current)`)를 `SubscriberLock.kt`에 더하고 테스트한다.

- [ ] **Step 1: 실패하는 테스트** — `LockStateTest`: 네 상태 각각 1건 → FAIL
- [ ] **Step 2:** 구현 → `./gradlew :app:testDebugUnitTest :app:assembleDebug` PASS
- [ ] **Step 3:** 커밋 `feat: 갤러리에 구독자 잠금을 보여 주고 잠긴 스킨·목소리 사용을 막는다`

### Task 13: 알람 대체 재생과 구독 종료 안내

**Files:**
- Create: `util/LockedVoiceGuard.kt`
- Modify: `service/AlarmService.kt`(`requestAudioFocusAndPlay`, 영상 실행부), `MainActivity.kt` 또는 홈(안내 다이얼로그)
- Test: `app/src/test/java/com/nemuria/miya/util/LockedVoiceGuardTest.kt`

**Interfaces:**
- Consumes: Task 10.
- Produces:
  - `class LockedVoiceGuard { suspend fun isPlayable(voiceId: String): Boolean; suspend fun isVideoPlayable(videoId: String): Boolean }` — 목소리/영상 문서의 팩 `minSubMonth`(Firestore 캐시)와 현재 클레임으로 판정. 팩 정보를 모르면 true.
  - 순수 함수 `fun playableDecision(packMinSubMonth: Int?, subMonth: Int?): Boolean` (null 팩 정보 → true).
  - `AlarmService`: 잠긴 목소리면 `getVoiceBytes`를 건너뛰고 `playSystemAlarmSound()`. 잠긴 영상이면 영상 없이 소리만.
  - 안내: 앱 시작 시 이전 `subMonth`(prefs)보다 내려갔고 잠긴 목소리·영상을 쓰는 켜진 알람이 있으면 한 번 "구독이 끝나 일부 알람이 기본 알람음으로 울려요" 다이얼로그.

- [ ] **Step 1: 실패하는 테스트**

```kotlin
@Test fun `팩 정보를 모르면 재생한다`()
@Test fun `잠긴 팩이고 구독이 모자라면 재생하지 않는다`()   // Review Focus 4
@Test fun `공개 팩은 익명도 재생한다`()
```

- [ ] **Step 2:** FAIL → **Step 3:** 구현 → **Step 4:** PASS + `assembleDebug`
- [ ] **Step 5:** 커밋 `feat: 구독이 끝난 목소리 대신 기본 알람음으로 울린다`

### Task 14: 홈 날짜 카운터

**Files:**
- Create: `domain/model/DateAnchor.kt`, `data/local/DateAnchorStore.kt`, `ui/home/DateAnchorSheet.kt`
- Modify: `ui/home/HomeViewModel.kt`, `ui/home/HomeScreen.kt`, `ui/home/HomeDefaults.kt`(`MEETING_START_DATE` 제거)
- Test: `app/src/test/java/com/nemuria/miya/domain/model/DateAnchorTest.kt`

**Interfaces:**
- Produces:
  - `enum class DateSource { FIRST_RUN, FOLLOW, CUSTOM }`, `data class DateAnchor(val date: LocalDate, val source: DateSource)`
  - `fun resolveAnchor(firstRun: LocalDate, custom: LocalDate?, useFollow: Boolean, followDate: LocalDate?): DateAnchor` — `custom` 우선, 그다음 `useFollow && followDate != null`, 아니면 첫 실행일.
  - `fun shouldOfferFollow(custom: LocalDate?, useFollow: Boolean, followDate: LocalDate?, alreadyAsked: Boolean): Boolean` — 직접 고른 날짜가 없고, 팔로우 날짜가 있고, 아직 안 물었을 때만.
  - `DateAnchorStore`(SharedPreferences `miya_date_anchor`): `firstRunDate`(없으면 오늘로 기록), `customDate`, `useFollow`, `followOfferAsked`. 백업 제외 목록에 추가.
  - 팔로우 날짜는 `members/{uid}.followDate`(ISO 문자열, KST 날짜로 변환).
- 화면: "미야와 함께한 / N일째" 그대로, 날짜 줄 옆 표시 — FOLLOW: 하트 아이콘 + "팔로우", CUSTOM: 연필 아이콘, FIRST_RUN: 없음. 날짜 줄 탭 → `DateAnchorSheet`("팔로우 날짜 쓰기"(가능할 때) / "날짜 직접 고르기").

- [ ] **Step 1: 실패하는 테스트**

```kotlin
@Test fun `아무것도 없으면 첫 실행일`()
@Test fun `직접 고른 날짜가 팔로우보다 우선`()
@Test fun `팔로우를 쓰기로 했으면 팔로우 날짜`()
@Test fun `직접 고른 날짜가 있으면 팔로우 제안을 하지 않는다`()
@Test fun `이미 물었으면 다시 묻지 않는다`()
```

- [ ] **Step 2:** FAIL → **Step 3:** 구현 → **Step 4:** PASS + `assembleDebug`
- [ ] **Step 5:** 커밋 `feat: 홈 날짜 카운터를 팬의 날짜로 세고 출처를 표시한다`

### Task 15: 처리방침·문서·배포 절차·전체 검증

**Files:**
- Modify: `ui/settings/InfoSettingsScreen.kt`, `docs/APP-OVERVIEW.md`, `docs/RELEASE-CHECKLIST.md`, `functions/.env.example`, `firebase.json`(새 함수 리전 확인)

**Interfaces:** 없음(문서·문구).
- 처리방침(spec §8): 처리 항목(로그인한 사람만: 치지직 채널 id, 구독 여부·개월 수·티어, 팔로우 날짜, 가입·마지막 사용 시각), 목적, 보유(삭제 전까지, 1년 미사용 시 정리), 위탁·국외 이전(Google), 정보 출처(네이버 치지직), 권리 행사(앱 "내 기록 지우기", 이메일), 보호책임자 "네무리아 미야 운영팀 · nemuriamiya@gmail.com". 첫 문장 "이 앱은 이름·연락처 같은 개인정보를 저희 서버에 저장하지 않습니다."를 사실에 맞게 고친다.
- RELEASE-CHECKLIST에 배포 순서: 치지직 앱 2개 등록(리디렉션 URL = 두 콜백 함수 주소) → `firebase functions:secrets:set` 4개(FAN/STREAMER CLIENT_SECRET, TOKEN_ENC_KEY 32바이트 base64) → `.env` → `firebase deploy --only firestore:rules,storage,functions` → 관리자 웹 `/chzzk`에서 미야 연동 → 운영자 권한으로 시험(spec §10-2) → Cloud Monitoring 알림(`streamer token refresh failed`, `subscriber sync stale`).
- APP-OVERVIEW: §2.1 로그인(선택), §2.3 갤러리 잠금, 홈 날짜 카운터, 서버 함수 목록, 알려진 한계(클레임 반영 최대 1시간, `month` 의미 미확인).

- [ ] **Step 1:** 문서·문구 수정
- [ ] **Step 2:** 전체 검증 — `cd functions && npm test && npm run build`; `cd tests && npm test`; `cd admin && npm test && npm run build`; `./gradlew :app:testDebugUnitTest :app:assembleDebug`. 모두 통과.
- [ ] **Step 3:** 커밋 `docs: 치지직 로그인과 구독자 테마에 맞춰 처리방침과 배포 절차를 고친다`
