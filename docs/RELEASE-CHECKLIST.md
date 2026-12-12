# 출시 체크리스트

작성일: 2026-07-31 / 대상: Google Play 첫 출시 (versionCode 1, versionName 1.0.0)

코드로 끝낼 수 있는 것은 끝냈다. 남은 것은 **키·문서·콘솔 설정처럼 사람이 값을 정해야 하는 일**뿐이다.

> **가장 먼저 할 것: 1-7(익명 인증 켜기).** 이게 꺼져 있으면 앱이 첫 화면에서
> 멈춰 아무것도 못 한다. 나머지는 그 뒤에 해도 된다.

---

## 1. 남은 일 (사람이 해야 함)

### 1-1. 업로드 키 만들기 — 이게 없으면 업로드 자체가 안 된다

빌드 설정은 준비돼 있다. 키스토어를 만들고 값만 채우면 `bundleRelease`가 서명된 AAB를 낸다.

```bash
# 프로젝트 루트에서
keytool -genkeypair -v -keystore upload-keystore.jks \
  -alias miya-upload -keyalg RSA -keysize 2048 -validity 10000

cp keystore.properties.example keystore.properties
# keystore.properties를 열어 비밀번호와 별칭을 채운다
```

`keystore.properties`와 `*.jks`는 `.gitignore`에 있다. **이 키를 잃어버리면 같은 앱으로 업데이트를 올릴 수 없다.** Play 앱 서명(Play App Signing)을 함께 등록해 두면 분실 시 구글을 통해 복구를 요청할 수 있다.

확인:

```bash
./gradlew :app:bundleRelease
unzip -l app/build/outputs/bundle/release/app-release.aab | grep "META-INF/.*\.RSA"
# 줄이 나오면 서명된 것이다
```

### 1-2. 문의 창구

`app/src/main/java/com/nemuria/miya/ui/settings/SettingsLinks.kt`의 상수 중 비어 있는 것을 채운다. 채우면 설정 화면의 해당 줄이 곧바로 동작한다. 비어 있는 동안에는 "아직 준비 중이에요"가 뜬다.

| 상수 | 필요한 것 | 상태 |
|---|---|---|
| `FAQ` | 자주 묻는 질문 URL | 비어 있음 |
| `INQUIRY` | 1:1 문의 폼 URL | 비어 있음 |
| `SUPPORT_EMAIL` | 문의용 메일 주소 | `nemuriamiya@gmail.com` (2026-12-09) |

**`SUPPORT_EMAIL`은 개인정보 보호책임자 연락처이기도 하다.** 처리 안내 화면에
"네무리아 미야 운영팀 · nemuriamiya@gmail.com"으로 적혀 있다. 그 메일함은 실제로
확인해야 한다 — 열람·삭제 요청에는 10일 안에 답해야 한다.

**처리방침은 웹 주소 대신 앱 안에 짧게 둔다(2026-12-09부터).** 예전에는 앱이 개인정보를
수집하지 않으므로 방침이 필요 없다고 봤다. 방송 알림을 FCM으로 보내면서 사정이 바뀌었다
— 알림을 켠 기기의 푸시 토큰을 우리 앱에 넣은 SDK가 Google로 보낸다. 토큰이 우리
서버로 오지는 않지만, 보수적으로 읽으면 Google이 수탁자가 되고 처리방침(§30)·위탁
공개(§26)·국외 이전 고지(§28의8)가 따라온다. FCM 토큰이 개인정보인지에 대한 공식 해석이
없는 회색지대라, 비용이 문구 몇 줄인 쪽을 택했다. **설정 > 정보 > 개인정보 처리방침**이 처리 항목·목적·보관·위탁과 국외 이전·거부
방법·보호책임자를 밝힌다. 판단 근거는 `docs/superpowers/specs/2026-12-09-chzzk-live-alarm-design.md` §7.
법률 자문을 받은 문구가 아니므로 정식 배포 전에 한 번 확인받는 것을 권한다.

**2026-12-12에 작성지침에 맞춘 처리방침과 이용약관으로 바꿨다.** 원본은 `docs/legal/` 하나이고
(작성 기준은 `docs/PRIVACY-POLICY-GUIDE.md`), 세 곳에 같은 문구로 나간다.

- 앱 첫 실행 화면: 이용약관 동의와 만 14세 확인(필수 체크 두 개), 처리방침은 링크
- 앱 설정 > 정보 > 이용약관 / 개인정보 처리방침 (빌드할 때 assets로 들어간다)
- 웹: 관리자 웹 Hosting의 `/privacy_policy.html`, `/terms_of_service.html` (관리자 웹을 빌드할 때
  `admin/vite.config.ts`의 legalPages가 만든다. 로그인 없이 열린다)

**웹 페이지는 Hosting을 배포해야 생긴다**(`npm --prefix admin run build` 뒤 `firebase deploy --only hosting`).
배포한 뒤 브라우저로 두 주소를 열어 확인하고, Play에 올린다면 그 주소를 개인정보처리방침 URL로 적는다.
처리방침 맨 위 주석의 "시행 전에 사실을 확인할 것"도 시행일(2026-12-14) 전에 확인한다.

이용약관·Analytics 안내 주소는 여전히 필요 없다. Play에 올리기로 방향이 바뀌면 방침을
웹 URL로 내야 한다 — 앱 안 화면 내용을 그대로 옮기면 된다. 데이터 표는 아래 3절에 코드
기준으로 정리해 뒀다.

### 1-3. 걷어낸 한정 테마의 흔적 정리

코드 전용 한정 테마와 그것을 받치던 서버 계층을 2026-12-02에 걷어냈다. 저장소에서는 끝났고,
**실제 Firebase 프로젝트에 남은 것**만 사람이 지우면 된다. 규칙이 이미 막고 있어서 남겨 둬도
새지는 않지만, 남긴 채로 두면 나중에 "이게 뭐였지"를 다시 알아내야 한다.

- **옛 Cloud Functions** — `redeemCode`·`deleteAccount`를 배포한 적이 있다면 내린다. 앱은
  더 이상 부르지 않는다. **Functions 자체는 다시 배포한다** — 방송 감지용 `pollChzzkLive`가
  생겼다(1-10). 지울 때 그것까지 지우지 않도록 이름을 지정한다.
  ```bash
  firebase functions:list
  firebase functions:delete redeemCode deleteAccount --region asia-northeast3
  ```
- **Firestore 컬렉션** — `codes`, `rateLimits`, `users`(하위 `unlocks` 포함). 콘솔에서
  컬렉션째 지운다. 규칙에서 빠졌으므로 관리자 웹으로는 못 지운다.
- **테마·목소리·영상 문서의 `unlockMethod` 필드** — 앱도 규칙도 더 이상 읽지 않는다.
  지우지 않아도 동작은 같다. 다만 예전에 `code`였던 테마는 이제 **모두에게 보인다** —
  아직 공개하면 안 되는 것이 있으면 관리자 웹에서 **공개 상태 → 작업 중**으로 돌린다.

### 1-4. Play 콘솔에서 할 일

- **데이터 안전(Data safety) 양식** — 3절 참고
- **`USE_EXACT_ALARM` 권한 소명** — 알람 시계 앱은 승인 대상이지만 양식 작성이 필요하다
- **앱 아이콘·스크린샷·설명문**
- 앱 서명 등록, 콘텐츠 등급, 대상 연령

### 1-5. 보안 규칙 배포 + Storage 토큰 폐기

`firestore.rules`·`storage.rules`가 저장소 것과 실제 프로젝트에 올라간 것이 같은지 확인한다. 옛 규칙이 올라가 있으면 앱이 테마 목록을 받지 못한다 — 옛 규칙은 `unlockMethod == 'free'`로 좁히지 않은 조회를 거부하는데, 지금 앱은 좁히지 않고 묻는다.

```bash
firebase deploy --only firestore:rules,storage
```

**Storage는 규칙 배포만으로 끝나지 않는다.** 예전에 발급된 `?token=` URL은 규칙을 우회하므로, 앱·어드민을 먼저 배포한 뒤 마지막에 토큰을 폐기해야 한다.

```bash
cd scripts && npm run revoke-tokens:dry   # 확인
cd scripts && npm run revoke-tokens       # 폐기
```

순서(앱 → 어드민 → 규칙 → 폐기)와 이유는 `scripts/README.md`에 적어 뒀다. 순서를 어기면 옛 버전 앱에서 목소리·이미지가 받아지지 않는다.

### 1-6. Storage 버킷 CORS — 폐기 전에 반드시

**토큰을 폐기하면 어드민은 CORS 없이는 아무 파일도 못 본다.** 토큰이 붙은 URL은
`<img src>`로 그냥 받아졌지만, 토큰을 없앤 뒤로 어드민은 SDK(`getBlob`)로 받는다.
그건 XHR이라 **버킷에 CORS 설정이 있어야 한다.** 없으면 브라우저가
`No 'Access-Control-Allow-Origin' header`로 막고, 화면에는 이미지가 그냥 안 뜬다.

```bash
gsutil cors set cors.json gs://miya-app-42753.firebasestorage.app
gsutil cors get gs://miya-app-42753.firebasestorage.app   # 확인
```

`cors.json`은 저장소 루트에 있다. **오리진 목록에 어드민이 실제로 서비스되는 주소가
다 들어 있어야 한다** — 커스텀 도메인을 붙이면 여기도 함께 고친다. 로컬 개발
서버(5173·5174)도 넣어 뒀다.

이 설정은 2026-08-24에 처음 넣었다. 그전까지 버킷에는 CORS가 아예 없었고, 그래서
`StorageImage`를 도입한 뒤로 어드민의 D-Day·공지 썸네일이 계속 보이지 않았다.
규칙 테스트와 앱으로만 검증했기 때문에 드러나지 않았다 — **어드민 변경은 브라우저에서
직접 봐야 한다.**

### 1-7. 익명 세션 걷어내기 (2026-12-12)

**2026-12-12부터 앱은 익명 세션을 만들지 않는다.** 잠기지 않은 콘텐츠는 보안 규칙이 누구에게나
열어 두고, 로그인하지 않은 이용자에게는 세션이 없다(APP-OVERVIEW §2.1). 예전에는 콘솔에서
익명 인증을 켜야 앱이 열렸다.

남은 할 일:

1. **규칙을 앱보다 먼저 배포한다.** 새 앱은 세션 없이 읽으므로, 옛 규칙(`request.auth != null`)이
   남아 있으면 테마도 목소리도 못 받는다. 옛 앱은 익명 세션을 계속 만들고, 열린 규칙에서도 그대로 읽힌다.
   ```bash
   firebase deploy --only firestore:rules,storage
   ```
2. 옛 앱이 모두 새 버전으로 바뀌면 콘솔 → Authentication → Sign-in method에서 **익명(Anonymous)을 끈다.**
   출시 전이라 옛 앱이 테스트 기기에만 있다면 바로 꺼도 된다.
3. Authentication 사용자 목록에 남은 **익명 사용자를 지운다.** 처리방침은 익명 식별자를 처리하지
   않는다고 적으므로 남겨 둘 이유가 없다. 구글·이메일 공급자로 만든 옛 계정도 이메일이 들어 있으니 함께 지운다.

---

### 1-8. 테마·보이스팩 분리 반영 (2026-12-02)

테마는 이미지·색·글꼴만, 목소리·영상은 새 `voicePacks` 컬렉션이 맡도록 나눴다.
서버 반영은 **이 순서**로 한다. 순서가 어긋나면 앱의 보이스팩 탭과 알람 음성 목록이 빈다.

1. 규칙 배포: `firebase deploy --only firestore:rules,storage` (`voicePacks`·`appConfig`·`releases` 경로가 열린다)
2. 데이터 이관: `cd scripts && npm run migrate-voice-packs` 로 미리 본 뒤 `npm run migrate-voice-packs -- --apply`
3. 어드민 배포: `cd admin && npm run build && firebase deploy --only hosting` — 옛 어드민은 `themeId`로 쓰므로 이관 직후 바로 올린다

이관 뒤에는 그 전 빌드의 앱에서 목소리가 보이지 않는다(출시 전이라 테스트 기기만 해당).

### 1-9. 앱 안 업데이트 배포 방법

스토어 없이 APK로 배포한다. 어드민의 **앱 업데이트** 화면에서 릴리스 서명 APK와
versionCode·versionName을 올리면, 앱이 켜질 때 안내창을 띄우고 받아서 설치한다.

- versionCode는 `app/build.gradle.kts`와 같아야 한다. 앱이 받은 파일의 버전·해시를 대조해 다르면 설치하지 않는다.
- 늘 같은 업로드 키로 서명한다. 키가 다르면 안드로이드가 설치를 거절한다.
- 유저는 처음 한 번 "출처를 알 수 없는 앱 설치"를 미야에게 허용해야 한다(안내창이 설정으로 보낸다).
- Play에 올리기로 바뀌면 이 기능은 Play 정책(자체 업데이트 금지)에 걸린다. 그때는 Play In-App Updates로 바꾼다.

### 1-10. 방송 알림 서버 배포 (2026-12-09)

방송 알림은 이제 편성표 정각 예약이 아니라 **실제 방송 시작**을 보고 울린다. 감지는 Cloud
Function `pollChzzkLive`(asia-northeast3, 1분마다, Asia/Seoul)가 하고, 꺼짐→켜짐을 보면 FCM
토픽 `miya_live`로 데이터 메시지를 보낸다. 상태는 Firestore `liveStatus/miya`에 남고 홈
LIVE 배지가 그것을 읽는다. **이 순서**로 한다. 앱을 먼저 내보내면 서버가 아무것도 보내지
않으므로, 업데이트한 유저는 방송 알림을 하나도 받지 못한다(정각 예약은 업데이트와 함께
지워진다).

1. **Blaze 요금제로 바꾼다.** Cloud Functions 배포와 예약 실행(Cloud Scheduler), 외부 API
   호출이 모두 Blaze에서만 된다. 1분 간격이면 한 달 약 4만 3천 번 실행이라 많지 않지만
   결제 수단은 걸어야 한다. 예산 알림을 같이 걸어 두면 안심이다.
2. **채널 ID를 넣는다.** `firebase functions:config`는 쓰지 않는다 — 폐지되는 방식이고
   함수 코드가 읽지도 않는다. 대신 `functions/.env`에 둔다. `.env.example`을 복사하면 미야 채널 값이 들어 있다.
   ```bash
   cp functions/.env.example functions/.env
   # CHZZK_CHANNEL_ID=0954dd30ea5bb7e75a551b876f9de917
   ```
3. **규칙과 Functions를 함께 배포한다.** `liveStatus` 읽기 규칙이 있어야 배지가 뜬다.
   ```bash
   firebase deploy --only firestore:rules,functions
   ```
   배포 뒤 1~2분 지나 콘솔에서 `liveStatus/miya`가 생기고 `checkedAt`이 1분마다 바뀌는지
   본다. **첫 실행은 알림을 보내지 않는다** — 배포 순간 이미 방송 중이어도 그 방송은 알리지
   않는다. 지난 상태를 모르는 채로 보내면 오래된 방송을 새 방송처럼 알리기 때문이다.
   **배지를 확인하려고 콘솔에서 `liveStatus/miya`를 손으로 고칠 때는 미야가 방송하지 않을
   때 `status`를 `OPEN`으로 바꾸는 것만 한다**(다음 조회가 1분 안에 CLOSE로 되돌리고 알리지
   않는다). **방송 중에 `CLOSE`로 바꾸면 다음 조회가 새 방송으로 보고 구독자 전원에게 알림을
   보낸다.** OPEN/CLOSE가 아닌 값은 서버가 첫 조회처럼 다뤄 알리지 않는다.
4. **Cloud Monitoring에서 `pollChzzkLive` 오류 알림을 건다.** 치지직 API가 바뀌거나 막히면
   함수는 상태를 건드리지 않고 경고 로그만 남긴다(`chzzk fetch failed`, WARNING). 유저
   화면에는 LIVE 배지가 조용히 사라지는 것뿐이라, 알림이 없으면 아무도 모른다. **알림
   기준은 WARNING 이상으로 잡는다** — ERROR로 잡으면 FCM 전송 실패만 걸리고 정작 조회
   실패는 놓친다. 일시적인 경고 한두 번은 정상이므로 로그 기반 지표(함수 이름 =
   `pollChzzkLive`, 심각도 WARNING 이상)에 "10분 동안 5회 이상" 같은 문턱을 걸어 둔다.
5. **앱을 배포한다**(1-9). 업데이트한 앱은 업데이트 직후와 앱을 켤 때마다(프로세스 시작,
   재부팅 포함) `BroadcastAlarmScheduler.sync()`가 돌아 남아 있던 편성표 정각 예약을 한 번 지우고,
   방송 알림을 켜 둔 유저라면 토픽을 구독한다. 편성표 화면을 열 필요가 없다.

### 1-11. 치지직 로그인·구독자 테마 배포 (2026-12-10)

**이 순서로 한다.** 앞 단계가 비면 뒤 단계가 조용히 안 된다(특히 3~6). 이 배포는 앱 공개 전에
끝내고, 10번의 시험을 통과한 뒤에 앱을 낸다. **법률 검토를 받은 문구가 아니다** — 앱 안 처리
방침(`InfoSettingsScreen.PrivacyInfoScreen`)은 정식 배포 전에 한 번 확인받는 것을 권한다.

0. **(출시 전 필수) 장기 미사용 회원 정리 함수를 만든다.** 설계(spec §8)는 1년 넘게 쓰지 않은
   회원을 지우기로 했지만 **함수가 아직 없다.** 처리방침은 그래서 "내 기록 지우기 전까지
   보관"이라고만 적었고 자동 삭제를 약속하지 않는다. 함수를 만들면(`lastSeenAt` 기준, `members`
   문서와 Auth 사용자 삭제) 처리방침의 보관 문구와 `APP-OVERVIEW` §2.1을 함께 고친다. 늦어도
   **공개 1년 뒤**까지는 있어야 하고, 만들지 않을 거라면 처리방침의 보유 문구는 지금 그대로 둔다.
1. **치지직 개발자 센터에 앱을 두 개 등록한다.** 하나로 합치면 팬 로그인 동의 화면에 "내 채널
   구독자 조회"가 떠서 거부감을 주고, 리디렉션 URL도 하나뿐이라 콜백이 서로 덮는다.
   | 앱 | 권한 | 리디렉션 URL |
   |---|---|---|
   | 팬용 | 유저 정보 조회만 | `https://asia-northeast3-miya-app-42753.cloudfunctions.net/chzzkAuthCallback` |
   | 미야용 | 유저 정보 + 구독자 + 팔로워 조회 | `chzzkStreamerCallback`의 배포 URL(보통 `https://asia-northeast3-miya-app-42753.cloudfunctions.net/chzzkStreamerCallback`) |

   각 앱의 Client ID와 Client Secret을 받아 둔다. 미야용 리디렉션이 팬 로그인으로 덮이면
   동기화가 조용히 깨진다.
2. **비밀 값 세 개를 Secret Manager에 넣는다.**
   ```bash
   firebase functions:secrets:set CHZZK_FAN_CLIENT_SECRET
   firebase functions:secrets:set CHZZK_STREAMER_CLIENT_SECRET
   openssl rand -base64 32          # 32바이트 키가 나온다
   firebase functions:secrets:set TOKEN_ENC_KEY   # 위 값을 붙여 넣는다
   ```
   `TOKEN_ENC_KEY`는 **미야 토큰을 암호화하는 키(AES-256-GCM)** 이다. 잃거나 바꾸면 저장된 미야
   토큰을 못 읽어 다시 연동해야 한다. 미야 토큰 자체는 Firestore `private/chzzkStreamer`에 암호화돼
   있다(일회용 Refresh Token을 트랜잭션 리스로 갱신해야 해서 Secret Manager가 아니라 Firestore에
   둔다 — `APP-OVERVIEW` §6).
3. **`functions/.env`를 채운다.**
   ```bash
   cp functions/.env.example functions/.env
   ```
   | 키 | 값 |
   |---|---|
   | `CHZZK_CHANNEL_ID` | 예제에 들어 있는 미야 채널 id |
   | `CHZZK_FAN_CLIENT_ID` | 팬용 앱의 Client ID |
   | `CHZZK_STREAMER_CLIENT_ID` | 미야용 앱의 Client ID |
   | `CHZZK_STREAMER_REDIRECT_URI` | 1번에 등록한 미야용 리디렉션 URL과 **똑같이** |
   | `ADMIN_WEB_URL` | 관리자 웹 주소(끝에 `/` 없이). 예: `https://miya-admin.web.app` |
4. **앱에 팬용 Client ID를 넣는다.** `gradle.properties`(또는 `-P`)에 `chzzkFanClientId=<팬용 Client ID>`.
   `BuildConfig.CHZZK_FAN_CLIENT_ID`로 들어간다. 비어 있으면 로그인 버튼이 동작하지 않는다.
   Client ID는 비밀이 아니지만 `gradle.properties`가 저장소에 올라가는 파일이면 로컬
   `~/.gradle/gradle.properties`에 둔다.
5. **Functions 실행 서비스 계정에 `roles/iam.serviceAccountTokenCreator`를 준다.**
   `createCustomToken`이 이 권한 없이는 `redeemLoginTicket`에서 실패한다. IAM에서 Functions
   런타임 서비스 계정(2세대 기본값은 Compute Engine 기본 서비스 계정)에 **자기 자신에 대한**
   서비스 계정 토큰 생성자 역할을 준다.
   ```bash
   gcloud iam service-accounts add-iam-policy-binding <런타임 서비스 계정 이메일> \
     --member="serviceAccount:<런타임 서비스 계정 이메일>" \
     --role="roles/iam.serviceAccountTokenCreator"
   ```
6. **Firestore TTL 정책 두 개.** 콘솔 Firestore > TTL(또는 gcloud)에서 컬렉션 그룹
   `loginTickets`의 `expiresAt`, `streamerLinkStates`의 `expiresAt`에 건다. 안 걸면 만료된
   문서가 쌓일 뿐 동작은 한다(함수가 만료를 직접 검사한다).
7. **Storage 버킷 CORS에 관리자 웹 주소가 있는지 본다.** 표지 자동 생성이 `getBlob`(XHR)으로
   원본을 받으므로 CORS가 없으면 실패한다(1-6, `cors.json`). 새 관리자 주소를 쓴다면 추가한다.
   ```bash
   gcloud storage buckets update gs://<버킷> --cors-file=cors.json
   ```
8. **규칙·Storage 규칙·Functions를 함께 배포한다.**
   ```bash
   firebase deploy --only firestore:rules,storage,functions
   ```
   규칙만 먼저 나가고 함수가 늦으면 로그인이 안 되고, 함수만 먼저 나가면 잠금이 서버에서 안
   걸린다. 한 번에 낸다. 이어서 **관리자 웹을 배포한다**(`cd admin && npm run build`, 이어서
   `firebase deploy --only hosting`).
9. **관리자 웹 `/chzzk`에서 미야 계정을 연동한다.** 미야 본인의 치지직 계정으로 인증한다.
   연동 상태·토큰 만료까지 남은 날·마지막 동기화 시각이 보여야 한다.
10. **운영자 권한으로 끝까지 시험한다**(spec §10-2). 앱에서 치지직 로그인 → 관리자 웹에서 그
    회원에게 `grantSubMonth`로 N개월 권한 부여 → 앱에서 "지금 확인" → 잠긴 테마·목소리가 열림
    → 그 목소리로 알람을 만들어 울려 봄 → 권한 회수 → "지금 확인" → 다시 잠김 → 같은 알람이
    **기본 알람음으로** 울림. 구독을 열 수 있는 테스트 채널이 있으면 실제 구독으로도 한다.
    "내 기록 지우기" 뒤 Firestore에서 `members/{uid}`가 사라지는지도 본다.
    **주의:** 실제 구독으로 시험하다가 구독을 해지해서 채널 구독자가 0명이 되면, 동기화가 일부러
    멈춘다("구독자 목록이 비었는데 구독 회원이 있다" 오류). 치지직이 실수로 빈 목록을 줘서 모두
    잠기는 것을 막는 장치다. 연동·스코프가 정상인데 구독자가 정말 0명이면 Firestore 콘솔에서 그
    회원 문서의 `subscribed`를 `false`로 직접 고친다(관리자 웹에는 이 도구가 없다).
11. **Cloud Monitoring 로그 기반 알림 네 개를 건다.** 조회 실패는 사용자 화면에 조용히
    잠금이 풀리지 않는 것으로만 드러나서, 알림이 없으면 아무도 모른다.
    | 로그 문구(함수 로그에 이 문구가 있으면) | 의미 | 조치 |
    |---|---|---|
    | `streamer token refresh failed` | 미야 토큰 갱신 실패(ERROR) | 30일 안에 관리자 웹에서 다시 연동 |
    | `subscriber sync stale` | 구독자·팔로워 동기화가 24시간 넘게 멈춤(ERROR) | 치지직 장애인지, 미야 토큰이 죽었는지 확인 |
    | `follower sync stale` | 팔로워 동기화가 오래 멈춤(ERROR) | 구독자 동기화와 같게 확인. 팔로우 날짜 갱신만 멈추므로 급하지는 않다 |
    | `streamer token commit failed after refresh; relink required` | 갱신은 됐는데 새 토큰 저장에 실패 — **옛 토큰은 이미 죽었다** | 곧바로 관리자 웹에서 다시 연동 |

    네 문구 모두 심각도 ERROR다. 알림 채널은 운영팀 메일(`nemuriamiya@gmail.com`).

**알려진 한계(출시 판단에 필요)**: 클레임은 최대 1시간 늦게 반영된다("지금 확인"으로 강제).
알람이 울릴 때의 잠금 판정은 기기에 캐시된 구독 상태를 쓴다. 구독 `month`가 누적인지 연속인지는
미야 채널 구독을 연 뒤 실제 값으로 확인한다. 커스텀 스킴 딥링크는 앱의 진위를 증명하지 못한다
(PKCE 결합이 가로채기는 막지만 악의적 앱이 자기 로그인을 시작하는 것은 못 막는다). 이 버전을
처음 실행하는 기존 유저의 날짜 카운터는 그날부터 다시 센다.

## 2. 끝난 것 (검증 방법 포함)

| 항목 | 상태 | 확인 방법 |
|---|---|---|
| release 빌드 (R8 난독화·리소스 축소) | 통과 | `./gradlew :app:bundleRelease` |
| lint (전체 / 치명) | 오류 0 | `./gradlew :app:lintRelease` |
| 단위 테스트 | 266개 통과 | `./gradlew :app:testDebugUnitTest` |
| 서버·규칙·관리자 웹 테스트 | functions 162 · 규칙 65 · admin 144개 통과 (2026-12-10) | `cd functions && npm test` / `cd tests && npm test` / `cd admin && npm test` |
| DB 마이그레이션 전략 | 정해짐 | 파괴적 폴백 제거, 스키마를 `app/schemas/`에 커밋 |
| 서명 설정 배관 | 준비됨 | `keystore.properties`만 채우면 동작 |
| 백업에서 민감 파일 제외 | 완료 | `backup_rules.xml`, `data_extraction_rules.xml` |
| 광고 ID 권한 제거 | 완료 | 병합 매니페스트에 `gms.permission.AD_ID`·`ACCESS_ADSERVICES_*` 없음 |
| 앱 이름 / 버전 | 미야 / 1.0.0 | `aapt2 dump badging` |
| 스누즈 | 실기기 동작 확인 | 아래 3절 밖, 커밋 로그 참고 |
| 영상 알람 T11~T13 | 통과 (T12는 대리 검증) | `docs/DEVICE-QA.md`, 아래 기록 참고 |

**versionCode는 올릴 때마다 1씩 키운다.** 같은 값으로 두 번 올릴 수 없다.

**DB 13 → 14 이관은 기기에서 확인했다**(Pixel_9a 에뮬레이터 · SDK 37, 계측 테스트 2개 실패 0).
수집 동의 열을 지우는 이관이고(`Database.MIGRATION_13_14`), 테이블을 새로 만들어 옮겨 담는
방식이라 옮기다 빠뜨린 열이 있으면 유저가 정해 둔 설정이 기본값으로 돌아간다. 테스트가
값을 하나하나 대조한다(`migrate13To14_수집_동의_열만_사라지고_나머지는_그대로다`).

```bash
./gradlew :app:connectedDebugAndroidTest
```

### 영상 변경분 QA 기록 (2026-08-24)

기기: **Pixel_9a 에뮬레이터 · Android 17 (SDK 37) · 페이지 크기 16384**. 16KB 페이지
기기라 `fix: 16KB 페이지 크기 기기를 지원한다`가 이 기기에서 함께 확인됐다 — 앱이
설치·실행되고 영상이 디코딩된다.

| 케이스 | 결과 | 근거 |
|---|---|---|
| T11 가로 영상이 찌그러지지 않는다 | 통과 | 화면 1080×2424에 `SurfaceView 0,0-4309,2424`. 4309/2424 = 1.7776 ≈ 16:9라 비율이 지켜졌고, 높이가 화면과 같아 검은 띠가 없다. 늘렸다면 정확히 1080×2424였을 것이다 |
| T11 초점 clamp | 통과 | 초점을 왼쪽 끝으로 두면 보이는 구간이 왼쪽으로 옮겨가고 **왼쪽에 검은 띠가 생기지 않는다** |
| T12 접고 펴도 이어진다 | **대리 검증** | 아래 참고 |
| T13 30초 초과 자르기 | 통과 | 36초 원본이 업로드된 뒤 `mvhd duration=30267`(30.267초), `avc1` 1280×720 + `mp4a`, 박스 크기 합계가 파일 크기와 일치하는 정상 MP4 |

**T12는 실제로 접어 보지 못했다.** 폴더블 AVD가 접힘 전환을 재현하지 못한다. 대신
같은 `configChanges` 선언(`screenSize|smallestScreenSize|screenLayout|orientation`)이
걸리는 **회전**으로 확인했다 — 재생 중 회전했을 때 DecorView와 SurfaceView의 인스턴스
해시가 그대로였다(`f674d50`, `de925ab`). 액티비티가 재생성되지 않았다는 뜻이고, 크롭은
`4309×2424 → 2424×1364`로 새 비율에 맞게 다시 계산됐다. **경첩·자세(posture) 경로는
여전히 확인되지 않았으므로, 실물 폴더블이 생기면 T12를 다시 돌려야 한다.**

`focusY`는 가로 영상에서 항상 버려진다(`VideoCrop.offsetFor`). 사양이며 버그가 아니다 —
자세한 사정은 `docs/DEVICE-QA.md`의 T13 절에 적어 뒀다.

### 알람 화면·저장 변경분 QA 기록 (2026-08-26)

기기: **Pixel_9a AVD / Android 17 / 1080×2424 / 16KB 페이지 이미지**(`sdk_gphone16k_x86_64`).
실계정 데이터(테마 "기본 테마"의 영상 `테스트`·`테스트2`)로 돌렸다. **이 회차는 로그인이
있던 시절의 기록이다** — 알람·영상 경로는 인증 방식과 무관하므로 결과는 그대로 유효하다.

`docs/DEVICE-QA.md`의 **T14~T18을 돌렸다. T1~T13은 이번에 돌리지 않았다** —
재부팅·스누즈 존속처럼 실시간이 오래 걸리는 케이스는 그대로 남아 있다.

| 케이스 | 결과 | 근거 |
|---|---|---|
| T14 자동 종료가 영상 알람도 멈춘다 | 통과 | 04:47:00 울림(포커스 `AlarmActivity`, 오디오 트랙 active) → 자동 종료 1분 뒤 04:48:22에 포커스가 `MainActivity`로 돌아오고 **활성 트랙 0개**. 옛 동작이면 화면과 영상이 남는다 |
| T14 알림에서 끄기 | 통과 | 알림의 "알람 끄기" 탭 → 활성 트랙 0, 미야 알림 0건, `dumpsys activity`에 **AlarmActivity 인스턴스 0개** |
| T15 다음 알람이 화면을 인계받는다 | 통과 | 영상 알람 둘(04:58 `테스트2` → 04:59 `테스트`). 04:59:00 수신과 함께 **두 번째 영상 파일의 mtime이 04:59로 갱신**(= 그 영상을 새로 복호화·재생), 활성 트랙은 1개로 유지 |
| T16 영상 알람이 알람 볼륨을 따른다 | 통과 | 볼륨 18로 두고 영상 알람 재생 중 `dumpsys media.audio_flinger`의 미야 트랙이 **L/R = −15 dB**, usage=4(ALARM). 20·log₁₀(0.18) = −14.9 dB와 일치(다른 앱 트랙은 −6 dB). 옛 동작이면 0 dB |
| T17 받다 만 파일이 남지 않는다 | 통과 | 다운로드 중 `<id>.enc.<uuid>.part`(12바이트 = 먼저 쓰인 IV)가 잡혔고, 끝난 뒤에는 `.part` 없이 `.enc`(16.2MB)+`.meta`만 남았다 |
| T17 망가진 파일이 스스로 고쳐진다 | 통과 | `.enc`를 23바이트 쓰레기로 덮어쓰자 목록은 "준비됨"으로 보였고(옛 실패 모드), 알람이 울리자 **⏰ 레이아웃 + 알람음 폴백**이 나고 그 `.enc`·`.meta`가 **삭제**됐다 |
| T18 DB 이관(12→13) | 통과 | 기기에서 `connectedDebugAndroidTest` 실행 — `migrate12To13_유저의_알람과_설정이_그대로_남는다` 포함 2건 통과. 앱 DB를 꺼내 보면 `user_version=13`, `videoLimitMb=300` |
| T18 한도 초과 시 오래된 것부터 | 통과 | 40MB 더미 셋(마지막 사용 8/1·8/15·8/25) + 알람이 쓰는 16.2MB = 135.5MB에서 한도를 100MB로 낮추자 **가장 오래된 것 하나만** 지워져 95.5MB. 알람이 쓰는 영상은 남았다 |
| T18 "영상 삭제" 버튼 | 통과 | 더미 둘만 지우고 알람이 쓰는 영상은 남겨 95.5MB → 15.5MB |

QA 중에 확인된, 고치지 않은 동작 하나 — **알람 두 개가 1분 차로 겹치면** 앞 알람의 영상이
계속 재생되는 채로 뒤 알람의 소리가 함께 난다(미야 오디오 트랙 2개 active). 끄기 한 번에
둘 다 멈추므로 막다른 곳은 아니지만, 겹치는 동안은 소리가 두 겹이다.

---

## 3. 이 앱이 실제로 다루는 데이터 (코드 기준)

**로그인하지 않은 유저의 개인정보는 우리 서버에 없다. 치지직으로 로그인한 유저는 `members/{uid}`
한 문서가 생긴다**(2026-12-10~). Analytics는 의존성에서 걷어냈다. 방송 알림을 켠 유저에 한해
FCM 토큰이 생기고 Google로 가지만, 우리 서버로는 오지 않는다. 로그인은 서비스 제공에 필요한
처리라 별도 동의 없이 로그인 화면과 앱 안 처리방침(1-2)에서 알린다.

이것은 **지금 기능의 상태이지 넘으면 안 되는 선이 아니다**(2026-12-09 정정). 처리방침을
피하려던 진짜 이유는 운영자(미야)의 실명·전화번호를 드러내지 않는 것이었고, 처리방침을
"네무리아 미야 운영팀 · nemuriamiya@gmail.com"으로 내면서 해결됐다. 식별정보를 저장하는
기능을 더할 때 함께 해야 할 일은 아래 "식별정보를 저장하게 되면"에 적었다.

### 서버로 나가는 것

| 데이터 | 어디에 | 언제 | 근거 |
|---|---|---|---|
| FCM 등록 토큰 + FCM SDK가 붙이는 기기 정보 | **Google**(FCM). 우리 서버로는 오지 않는다 | 방송 알림을 켤 때만. 끄면 구독 해제·`deleteToken()` | 토픽 `miya_live` 구독. 자동 초기화를 매니페스트에서 꺼 두어 알림을 켜기 전에는 토큰이 없다. `onNewToken`은 비어 있다 |
| 치지직 채널 id, 구독 여부·개월 수·티어, 팔로우 날짜, 동기화·가입·마지막 사용 시각, 운영자 권한(개월·기한·사유), 클레임 값 | **Google(Firebase)** `members/{uid}` | **치지직으로 로그인한 유저만** | 구독자 전용 테마 잠금, 날짜 카운터. 닉네임과 구독자·팔로워 목록 원본은 저장하지 않는다. 지우는 길은 "내 기록 지우기"(`deleteMyData`). 정보 출처는 네이버 치지직 |
| 미야의 치지직 토큰 | Firestore `private/chzzkStreamer`(AES-256-GCM, 키는 Secret Manager `TOKEN_ENC_KEY`) | 운영자가 관리자 웹에서 연동할 때 | 구독자·팔로워 조회. 앱으로 내려가지 않고 규칙상 아무도 못 읽는다 |

**로그인하지 않으면 위 표의 첫 줄(방송 알림을 켠 경우)뿐이다.** 2026-12-12부터 익명 세션을 만들지 않는다. 앱은 Firestore에 직접 쓰는 문서가 하나도 없다 — 서버에서 읽기만 하고, 로그인 정보는 서버 함수가
쓴다.
`liveStatus/miya`는 미야의 방송 상태 하나뿐이고 유저별 내용이 없다. 방송 알림을 켠 유저 목록도 우리에게
없다 — 토픽 구독자는 FCM이 관리하고, 메시지는 구독자 전원에게 똑같이 간다. 방송 시작
알림은 유저가 직접 켠 서비스 알림이라 광고성 정보가 아니다. **이 토픽으로 굿즈·후원 같은
홍보를 보내면 광고성 정보가 되어**(정보통신망법 §50) 별도 동의·"(광고)" 표기·야간 동의가
필요해진다 — 보내지 않는다.

예전에는 더 있었다. `users/{uid}`에 이메일·이름·사진(로그인 시절), 적용 중인 테마 id,
개방한 테마 목록(`unlocks`), 코드 입력 실패 시각(`rateLimits/{uid}`)을 썼고 Firebase
Analytics가 사용 이벤트를 보냈다. 로그인·Analytics를 걷어내고 한정 테마까지 없앤
2026-12-02 작업에서 모두 빠졌다.

### 기기에만 있는 것 (서버로 나가지 않음)

- 날짜 기준(`miya_date_anchor`), 구독 상태 캐시(`miya_entitlement`), 로그인 진행 값·마지막 확인 시각(`miya_login`) — SharedPreferences

- 알람 목록, 앱 설정(스누즈·볼륨·진동·자동 종료·다크 모드), 방해금지 시간 — Room DB
- 다운로드한 목소리·영상 — AES-256/GCM 암호화, 키는 Android Keystore
- 위 셋 모두 클라우드 백업과 기기 간 전송에서 제외

### 수집하지 않는 것

이메일, 이름, 프로필 사진, 위치, 연락처, 사진, 마이크, 카메라, 광고 ID, 앱 사용
이벤트(Analytics). 기기 식별자는 우리가 받지 않는다(FCM 토큰은 위 표대로 Google에만 간다).

최종 병합 매니페스트의 권한으로도 확인된다 — `AD_ID`와 `ACCESS_ADSERVICES_*`가 모두
사라졌다(Analytics가 끌고 들어오던 것들이다).

```bash
./gradlew :app:assembleRelease
# app/build/intermediates/merged_manifest/release/.../AndroidManifest.xml 의 권한 목록 확인
```

### 삭제 경로

**로그인한 유저는 설정 > 계정 > "내 기록 지우기"(`deleteMyData`)로 `members/{uid}`와 Auth 사용자를 지운다.** 로그아웃만으로는 서버 기록이 남는다. 로그인하지 않은 유저는 서버에 지울 것이 없다. (예전의 "설정 > 내 데이터"와 `deleteAccount`는 한정 테마와 함께 걷어냈다.) 기기에 있는 것은 앱을 삭제하면
함께 사라지고, 받아 둔 목소리·영상만 지우려면 설정 > 저장 공간에서 한다.

익명 계정 자체는 Firebase Auth에 쌓인다. 아무 데이터에도 묶이지 않은 난수라 개인정보는
아니지만, 정리하고 싶으면 Auth를 일괄로 지우는 스크립트를 따로 만들어야 한다 — 콘솔의
"30일 지난 익명 계정 자동 정리"는 **생성일 기준**이라 지금 쓰는 유저의 세션까지 끊는다.

### 식별정보를 저장하게 되면

아래 기능은 우리 서버에 사람을 알아볼 수 있는 기록을 남긴다. **더해도 된다** — 다만
그 순간 우리가 개인정보파일을 운용하게 되므로, 기능과 **같은 배포에** 다음을 함께 낸다.

해당하는 기능:

- ~~치지직 로그인~~ — 2026-12-10에 더했다(채널 id만, 닉네임 없음). 아래 "함께 해야 할 일"은 1-11과 앱 안 처리방침에 반영했다. 출석 기록은 더하지 않았다
- 사연·편지 보내기, 앱 안 문의 폼 (닉네임·이메일 입력)
- **FCM 토큰을 우리 서버에 저장**(개인별 푸시, 토큰 등록 API 따위). 토픽 구독만 쓰는
  지금 방식은 여기 해당하지 않는다
- 크래시 리포팅, Analytics 재도입
- 후원·굿즈 (전자상거래법까지 따라온다 — 이것만은 판매자 정보 공개 의무가 있어 실명 문제가 다시 생긴다)

함께 해야 할 일:

1. **처리방침을 제대로 쓴다.** 처리 항목·목적·보유 기간·파기 방법, 제3자 제공·위탁(Firebase,
   치지직), 국외 이전, 이용자 권리와 행사 방법, 안전성 확보 조치, 보호책임자. 보호책임자는
   지금처럼 "네무리아 미야 운영팀 · nemuriamiya@gmail.com"으로 쓴다 — 실명·전화번호는 필요 없다.
   스토어에 올리면 웹 주소로도 둔다.
2. **근거를 나눈다.** 기능을 쓰는 데 꼭 필요한 것(로그인 식별자 등)은 서비스 제공에 필요한
   처리로 보고 별도 동의 없이 안내만 한다(개인정보 보호법 §15①4). 꼭 필요하지 않은 것은
   켜고 끌 수 있게 하고 따로 동의를 받는다.
3. **지울 길을 만든다.** 로그아웃과 별개로 "내 기록 지우기(탈퇴)"가 앱 안에 있어야 한다.
   서버 기록을 실제로 지우는 함수까지.
4. **최소로 저장한다.** 치지직 채널 id처럼 기능에 필요한 것만. 미야 쪽 치지직 토큰처럼
   서버가 들고 있는 비밀은 Secret Manager에 두고 앱으로 내려보내지 않는다.

판단 근거와 2026-12-09 논의는 `docs/superpowers/specs/2026-12-09-chzzk-live-alarm-design.md` §7.
이 정리는 법률 검토를 받은 것이 아니다.

## 4. 알아 두면 좋은 것 (막지는 않음)

- **`WAKE_LOCK`은 앱 매니페스트에서 뺐지만 최종 앱에는 남는다.** Firebase가 자체 매니페스트에 선언해 병합된다. 스토어 권한 목록에도 그대로 보인다.
- **`ACCESS_ADSERVICES_*`는 이제 없다.** firebase-analytics가 끌고 오던 것이고, 그 의존성을 걷어내면서 함께 사라졌다. `AD_ID` 제거 선언(`tools:node="remove"`)은 남겨 뒀다 — 어떤 의존성이 다시 끌고 들어오는 것을 막는 빗장이다.
- **미뤄둔 알람은 재부팅해도 남지만, 한참 지난 것은 버린다.** 부팅에 걸린 시간만큼 늦은 것(5분 안쪽)은 켜지자마자 울리고, 그보다 오래된 것은 뜬금없이 울리지 않도록 버린다. 기준값은 `SnoozeRestore.LATE_GRACE_MILLIS`.
- **DB 스키마를 바꾸려면 이관을 써야 한다.** 파괴적 마이그레이션을 뺐으므로(2절 참고), 버전만 올리고 `MiyaDatabase.MIGRATIONS`를 비워 두면 앱이 켜질 때 예외로 죽는다. 조용히 알람이 지워지는 것보다 낫다는 판단이다. 절차는 `Database.kt`의 `MIGRATIONS` 주석에 적어 뒀다.
