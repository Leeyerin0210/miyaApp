# 출시 체크리스트

작성일: 2026-07-31 / 대상: Google Play 첫 출시 (versionCode 1, versionName 1.0.0)

코드로 끝낼 수 있는 것은 끝냈다. 남은 것은 **키·문서·콘솔 설정처럼 사람이 값을 정해야 하는 일**뿐이다.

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

### 1-2. 문서 세 개와 문의 창구

`app/src/main/java/com/nemuria/miya/ui/settings/SettingsLinks.kt`의 상수가 비어 있다. 채우면 설정 화면의 해당 줄이 곧바로 동작한다. 비어 있는 동안에는 "아직 준비 중이에요"가 뜬다.

| 상수 | 필요한 것 |
|---|---|
| `PRIVACY_POLICY` | 개인정보처리방침 URL — **Play 등록 필수**. 콘솔에도 같은 주소를 넣는다 |
| `TERMS` | 이용약관 URL |
| `FAQ` | 자주 묻는 질문 URL |
| `INQUIRY` | 1:1 문의 폼 URL |
| `SUPPORT_EMAIL` | 문의용 메일 주소 |
| `ANALYTICS_INFO` | Analytics 수집 안내 문서 URL |

방침 문서를 쓸 때 필요한 "실제로 무엇을 수집하는가"는 아래 3절에 코드 기준으로 정리해 뒀다.

### 1-3. 계정 삭제 함수 배포

함수는 작성돼 있다(`functions/src/index.ts`의 `deleteAccount`). 배포만 하면 된다.

```bash
cd functions && npm run build
firebase deploy --only functions:deleteAccount
```

배포 전까지 설정 → 계정 → 계정 삭제는 실패 문구를 띄운다.

### 1-4. Play 콘솔에서 할 일

- **데이터 안전(Data safety) 양식** — 3절 참고
- **`USE_EXACT_ALARM` 권한 소명** — 알람 시계 앱은 승인 대상이지만 양식 작성이 필요하다
- **앱 아이콘·스크린샷·설명문**
- 앱 서명 등록, 콘텐츠 등급, 대상 연령

### 1-5. 보안 규칙 배포 + Storage 토큰 폐기

`firestore.rules`·`storage.rules`가 저장소 것과 실제 프로젝트에 올라간 것이 같은지 확인한다. 코드 전용 테마 은폐가 이 두 규칙에 걸려 있다.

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

---

## 2. 끝난 것 (검증 방법 포함)

| 항목 | 상태 | 확인 방법 |
|---|---|---|
| release 빌드 (R8 난독화·리소스 축소) | 통과 | `./gradlew :app:bundleRelease` |
| lint (전체 / 치명) | 오류 0 | `./gradlew :app:lintRelease` |
| 단위 테스트 | 123개 통과 | `./gradlew :app:testDebugUnitTest` |
| DB 마이그레이션 전략 | 정해짐 | 파괴적 폴백 제거, 스키마를 `app/schemas/`에 커밋 |
| 서명 설정 배관 | 준비됨 | `keystore.properties`만 채우면 동작 |
| 백업에서 민감 파일 제외 | 완료 | `backup_rules.xml`, `data_extraction_rules.xml` |
| 계정 삭제 서버 함수 | 작성됨 (배포 남음) | `functions/src/index.ts` |
| 광고 ID 권한 제거 | 완료 | 병합 매니페스트에 `gms.permission.AD_ID` 없음 |
| 앱 이름 / 버전 | 미야 / 1.0.0 | `aapt2 dump badging` |
| 스누즈 | 실기기 동작 확인 | 아래 3절 밖, 커밋 로그 참고 |
| 영상 알람 T11~T13 | 통과 (T12는 대리 검증) | `docs/DEVICE-QA.md`, 아래 기록 참고 |

**versionCode는 올릴 때마다 1씩 키운다.** 같은 값으로 두 번 올릴 수 없다.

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
로그인·실계정 데이터(테마 "기본 테마"의 영상 `테스트`·`테스트2`)로 돌렸다.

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

데이터 안전 양식과 방침 문서를 쓸 때 그대로 쓰면 된다.

### 서버로 나가는 것

| 데이터 | 어디에 | 언제 | 근거 |
|---|---|---|---|
| 이메일 주소 | Firebase Auth, Firestore `users/{uid}` | 회원가입·로그인 | 계정 식별 |
| 이름·프로필 사진 URL | Firestore `users/{uid}` | 구글 로그인 시 | 구글 계정에서 받음 |
| 사용자 ID(uid) | Firebase Auth | 계정 생성 시 | 모든 데이터의 키 |
| 적용 중인 테마 id | Firestore `users/{uid}.appliedThemeId` | 테마 적용 시 | 기기 간 동기화 |
| 개방한 테마 목록 | Firestore `users/{uid}/unlocks/*` | 테마를 받을 때 | 소유 판정 |
| 코드 입력 실패 시각 | Firestore `rateLimits/{uid}` | 코드 입력 실패 시 | 무차별 대입 차단. 성공하면 지움 |
| 앱 사용 이벤트 | Firebase Analytics | 앱 사용 중 | **설정에서 끌 수 있음** |

### 기기에만 있는 것 (서버로 나가지 않음)

- 알람 목록, 앱 설정(스누즈·볼륨·진동·자동 종료·다크 모드), 방해금지 시간 — Room DB
- 다운로드한 목소리·영상 — AES-256/GCM 암호화, 키는 Android Keystore
- 위 셋 모두 클라우드 백업과 기기 간 전송에서 제외

### 수집하지 않는 것

위치, 연락처, 사진, 마이크, 카메라, 광고 ID, 기기 식별자(Analytics 자동 수집 항목 제외).

### 삭제 경로

설정 → 계정 → 계정 삭제. `deleteAccount` 함수가 `users/{uid}` 문서와 하위 컬렉션, `rateLimits/{uid}`, 인증 계정을 지운다. **웹에서 접근 가능한 삭제 경로도 Play가 요구한다** — 방침 문서에 삭제 요청 방법(메일 주소 등)을 함께 적어야 한다.

---

## 4. 알아 두면 좋은 것 (막지는 않음)

- **`WAKE_LOCK`은 앱 매니페스트에서 뺐지만 최종 앱에는 남는다.** Firebase가 자체 매니페스트에 선언해 병합된다. 스토어 권한 목록에도 그대로 보인다.
- **`ACCESS_ADSERVICES_*`도 firebase-analytics가 끌고 온다.** 광고 ID 권한과 달리 이건 남겼다. 빼면 Analytics 동작에 영향이 갈 수 있어서다.
- **미뤄둔 알람은 재부팅해도 남지만, 한참 지난 것은 버린다.** 부팅에 걸린 시간만큼 늦은 것(5분 안쪽)은 켜지자마자 울리고, 그보다 오래된 것은 뜬금없이 울리지 않도록 버린다. 기준값은 `SnoozeRestore.LATE_GRACE_MILLIS`.
- **DB 스키마를 바꾸려면 이관을 써야 한다.** 파괴적 마이그레이션을 뺐으므로(2절 참고), 버전만 올리고 `MiyaDatabase.MIGRATIONS`를 비워 두면 앱이 켜질 때 예외로 죽는다. 조용히 알람이 지워지는 것보다 낫다는 판단이다. 절차는 `Database.kt`의 `MIGRATIONS` 주석에 적어 뒀다.
