# 관리자용 웹 앱(/admin) + D-Day Firestore 연동 설계

날짜: 2026-07-21
범위: 신규 `/admin` 웹 프로젝트(Vite + React + TS) + Android 앱의 D-Day 데이터를 Firestore로 이전 +
Firestore/Storage 보안 규칙 신설

## 배경

지금까지 미야앱이 쓰는 Firestore 데이터(`themes`, `voices`, `schedules`)는 전부 Firebase Console에서
수동으로 입력해왔다. 테마의 메인 이미지를 바꾸려면 Storage에 파일을 올리고 Firestore 문서 필드를 손으로
채워야 하는데, 이 작업을 반복할 관리자용 도구가 없다는 게 논의 중 나온 가장 큰 문제로 확인됐다.

네이티브 앱보다 웹으로 관리자 도구를 만들기로 했다 — 관리자가 결국 PC에서 이미지 업로드·텍스트 입력
같은 CRUD 작업을 하게 되므로, 앱스토어 배포 없이 바로 수정·배포할 수 있고 데스크탑 입력에 유리한 웹이
적합하다.

추가로, 홈 화면의 D-Day 카드(`HomeDefaults.kt`)는 Firestore를 전혀 쓰지 않고 앱 코드에 하드코딩돼
있었다(해당 파일 주석에 "추후 서버 연동 시 이 값을 원격 데이터로 교체" 라고 이미 명시돼 있었음).
관리자 웹에서 D-Day까지 다루려면 Android 앱도 Firestore를 읽도록 함께 고쳐야 해서, 이번 작업 범위에
포함했다.

## 확정 사항 (Q&A)

- 관리자 웹 v1 범위: 테마/목소리, 방송 스케줄, D-Day/기념일 3개 도메인 모두 포함.
- 인증: 새 계정 체계를 만들지 않고, 기존 Firebase Auth 이메일/비밀번호 로그인을 재사용. 단일
  관리자(본인)만 허용.
- 코드 위치: 이 레포(`miyaApp`) 안에 `/admin` 디렉토리로 신설 (완전히 별도 레포로 만들지 않음).
- 기술 스택: Vite + React + TypeScript (SPA). SSR/SEO가 필요 없는 로그인 뒤 내부 도구라 Next.js보다
  가볍게 감.
- D-Day는 이번 작업에 함께 포함(Android 쪽 Firestore 연동 변경까지 포함).

## Firestore 스키마

### 기존 컬렉션 (변경 없음, 그대로 재사용)

**`themes/{themeId}`** — `ThemeManager.kt:56-77`, `ThemeRepositoryImpl.kt:29-49`가 읽는 필드:
- `name` (string)
- `mainImage` (string, URL)
- `fontType` (string, `"GOTHIC"` | `"DEFAULT"`)
- `primary`, `secondary` (string, hex)
- `lightTheme`, `darkTheme` (map: `background`, `surfaceA`, `onSurfaceA`, `surfaceB`, `onSurfaceB`, 전부 hex string)
- `unlockMethod` (string, `"code"` 또는 없음=free)
- `isDefault` (bool)
- `order` (number, 갤러리 정렬 순서)

**`voices/{voiceId}`** — `ThemeRepositoryImpl.kt:84-98`:
- `themeId` (string, 소속 테마 문서 ID)
- `name` (string)
- `audioUrl` (string, URL)

**`schedules/{scheduleId}`** — `ScheduleRepositoryImpl.refreshSchedules()`:
- `date` (string, `"yyyy-MM-dd"`, 필수)
- `startTime` (string, `"HH:mm"`, 선택 — 없으면 휴방)
- `title` (string, 필수)
- `description` (string, 선택)
- `category` (string, 선택)

**`codes/{code}`** — `ThemeRepositoryImpl.redeemCode()`. 관리자 웹 v1에서는 읽기/생성만 지원(코드 발급
UI), 상세 관리 화면은 범위 밖.
- `active` (bool)
- `themeId` (string)

### 신규 컬렉션

**`ddays/{ddayId}`**:
- `emoji` (string)
- `title` (string)
- `date` (string, `"yyyy-MM-dd"` — 매년 반복이어도 최초 기준일의 연/월/일을 그대로 저장. 기존
  `HomeDDay.date: LocalDate` + `repeatsYearly` 조합과 동일한 의미)
- `repeatsYearly` (bool)
- `mainImage` (string, URL)
- `order` (number, 카드 정렬 순서. 홈 화면은 정렬 후 상위 2개만 노출)

**신규 `admins/{uid}`** (보안 규칙 전용, 앱에서 읽지 않음):
- 문서 존재 자체가 "이 uid는 관리자"를 의미. 필드 없이 빈 문서(`{}`)로 충분.

## Android 앱 변경 (D-Day → Firestore)

### 1. `domain/model/Models.kt`

`HomeDDay`는 `ui/home/HomeDefaults.kt`에 있던 로컬 전용 데이터 클래스였는데, Firestore를 오가는 도메인
모델이 필요하므로 `domain/model/Models.kt`로 옮기고 `imageRes: Int` → `imageUrl: String?`으로 바꾼다:

```kotlin
data class DDay(
    val id: String = "",
    val emoji: String,
    val title: String,
    val date: LocalDate,
    val repeatsYearly: Boolean,
    val imageUrl: String? = null,
    val order: Int = 0,
)
```

### 2. `domain/repository/DDayRepository.kt` (신규)

```kotlin
package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.DDay
import kotlinx.coroutines.flow.Flow

interface DDayRepository {
    fun getDDays(): Flow<List<DDay>>
}
```

### 3. `data/repository/DDayRepositoryImpl.kt` (신규)

`ThemeRepositoryImpl`과 같은 패턴(Room 없이 Firestore snapshot Flow 직접 노출, `shareIn` 불필요 — 화면
하나에서만 구독):

```kotlin
package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.domain.model.DDay
import com.nemuria.miya.domain.repository.DDayRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class DDayRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
) : DDayRepository {
    override fun getDDays(): Flow<List<DDay>> =
        firestore.collection("ddays")
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE }
                    .mapNotNull { doc ->
                        val dateStr = doc.getString("date") ?: return@mapNotNull null
                        DDay(
                            id = doc.id,
                            emoji = doc.getString("emoji") ?: "",
                            title = doc.getString("title") ?: "",
                            date = LocalDate.parse(dateStr),
                            repeatsYearly = doc.getBoolean("repeatsYearly") ?: false,
                            imageUrl = doc.getString("mainImage"),
                            order = (doc.getLong("order") ?: 0L).toInt(),
                        )
                    }
            }
}
```

### 4. `di/AppModule.kt`의 `RepositoryModule`

`app/src/main/java/com/nemuria/miya/di/AppModule.kt:31-67`의 `RepositoryModule` 안,
`bindThemeRepository`(46-48행) 바로 아래에 같은 패턴으로 추가:

```kotlin
    @Binds
    @Singleton
    abstract fun bindDDayRepository(
        ddayRepositoryImpl: DDayRepositoryImpl,
    ): DDayRepository
```

파일 상단 import 목록에 `com.nemuria.miya.data.repository.DDayRepositoryImpl`,
`com.nemuria.miya.domain.repository.DDayRepository` 추가.

### 5. `ui/home/HomeDefaults.kt`

`HomeDDay` data class와 `DDAYS` 목록을 삭제한다. `MEETING_START_DATE`, `selectNextBroadcast()`는
그대로 둔다(D-Day와 무관).

### 6. `ui/home/HomeViewModel.kt`

- 생성자에 `private val ddayRepository: DDayRepository` 추가.
- `HomeDDayUi.imageRes: Int` → `imageUrl: String?`로 변경.
- `init` 블록의 "함께한 날 / D-DAY (로컬 고정값, 추후 서버 연동)" 섹션(현재 68-76행)을 Firestore 구독으로
  교체:

```kotlin
viewModelScope.launch {
    ddayRepository.getDDays().collectLatest { ddays ->
        val today = dateTimeProvider.nowLocalDate()
        _uiState.update { it.copy(ddays = ddays.mapNotNull { d -> d.toUi(today) }) }
    }
}
```

- `HomeDDay.toUi()` 확장 함수의 파라미터 타입을 `HomeDDay`(로컬 데이터 클래스) 대신
  `com.nemuria.miya.domain.model.DDay`로, `imageRes = imageRes` 대신 `imageUrl = imageUrl`로 변경.
- `daysSinceMeeting`/`meetingStartText` 초기화는 `HomeDefaults.MEETING_START_DATE` 그대로 유지(별도
  `init` 블록으로 분리해도 되고, 기존 블록에서 D-Day 관련 줄만 빼도 됨).

### 7. `ui/home/HomeScreen.kt`

- `DDayCard`(현재 324-362행 부근)의 `painterResource(id = dday.imageRes)` (356행)를 Coil
  `AsyncImage(model = dday.imageUrl, contentDescription = null, ...)`로 교체 — 이 파일 상단에서 이미
  `mainImageUrl`을 `AsyncImage`로 그리고 있으므로 (111-113행) 같은 패턴을 재사용한다.
- `ScheduleContentPreview`/`HomeScreenPreview`류의 프리뷰에서 `HomeDDayUi(..., R.drawable.img_dday_birthday)`
  로 쓰던 부분(374-376행)을 `imageUrl = null`(또는 아무 문자열)로 바꾼다 — 프리뷰는 네트워크 이미지를
  실제로 못 띄우므로 빈 이미지로 보여도 무방.

### 8. `img_dday_birthday.xml` / `img_dday_live.xml`

더 이상 코드에서 참조하지 않게 되므로 삭제한다(리소스 자체는 이제 Storage의 실제 이미지 파일로
대체됨).

## Firebase 보안 규칙 (신규 파일, 레포 루트)

### `firebase.json`

```json
{
  "firestore": {
    "rules": "firestore.rules"
  },
  "storage": {
    "rules": "storage.rules"
  },
  "hosting": {
    "site": "miya-admin",
    "public": "admin/dist",
    "ignore": ["firebase.json", "**/.*", "**/node_modules/**"],
    "rewrites": [
      { "source": "**", "destination": "/index.html" }
    ]
  }
}
```

`hosting.site`는 Firebase 프로젝트(`miya-app-42753`)에 Hosting 사이트를 하나 더 만들어 지정한다
(기본 사이트와 분리해 관리자 페이지 전용 URL을 갖도록). 구현 시 `firebase hosting:sites:create
miya-admin` 실행 필요 — 정확한 사이트 이름은 배포 단계에서 확정.

### `firestore.rules`

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function isAdmin() {
      return request.auth != null &&
        exists(/databases/$(database)/documents/admins/$(request.auth.uid));
    }

    match /themes/{themeId} {
      allow read: if true;
      allow write: if isAdmin();
    }
    match /voices/{voiceId} {
      allow read: if true;
      allow write: if isAdmin();
    }
    match /schedules/{scheduleId} {
      allow read: if true;
      allow write: if isAdmin();
    }
    match /ddays/{ddayId} {
      allow read: if true;
      allow write: if isAdmin();
    }
    match /codes/{code} {
      allow read: if request.auth != null;
      allow write: if isAdmin();
    }
    match /admins/{uid} {
      allow read: if request.auth != null && request.auth.uid == uid;
      allow write: if false; // 콘솔에서만 수동 추가
    }
    match /users/{uid} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

(`users` 규칙은 기존 앱이 `unlockedThemeIds`/`appliedThemeId`를 본인 문서에 읽고 쓰는 동작을 그대로
보장하기 위해 포함 — 지금까지 규칙 파일이 없었으므로 기존 동작 기준으로 새로 정의.)

### `storage.rules`

```
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /themes/{allPaths=**} {
      allow read: if true;
      allow write: if request.auth != null &&
        firestore.exists(/databases/(default)/documents/admins/$(request.auth.uid));
    }
    match /voices/{allPaths=**} {
      allow read: if true;
      allow write: if request.auth != null &&
        firestore.exists(/databases/(default)/documents/admins/$(request.auth.uid));
    }
    match /ddays/{allPaths=**} {
      allow read: if true;
      allow write: if request.auth != null &&
        firestore.exists(/databases/(default)/documents/admins/$(request.auth.uid));
    }
  }
}
```

업로드 경로 컨벤션: `themes/{themeId}/main.<ext>`, `voices/{voiceId}/audio.<ext>`,
`ddays/{ddayId}/main.<ext>` — 문서 ID를 파일 경로에 포함시켜 덮어쓰기가 자연스럽게 되도록 한다.

### 배포 방법

Firebase CLI(`firebase-tools`)가 이 레포에 아직 없으므로, 구현 시 `admin/package.json`의 devDependency로
추가하거나 전역 설치 후 `firebase deploy --only firestore:rules,storage:rules,hosting:miya-admin`으로
배포한다. 실제 `firebase deploy` 실행은 Firebase 프로젝트에 대한 쓰기 권한이 필요한 되돌리기 어려운
작업이므로, 구현 완료 후 사용자 확인을 받고 실행한다.

## 웹 관리자 앱 (`/admin`)

### 디렉토리 구조

```
admin/
├─ src/
│  ├─ firebase.ts              # Auth/Firestore/Storage 초기화
│  ├─ main.tsx
│  ├─ App.tsx                  # 로그인 게이트 + 라우팅
│  ├─ auth/
│  │  └─ LoginPage.tsx
│  ├─ themes/
│  │  ├─ ThemeListPage.tsx
│  │  ├─ ThemeEditPage.tsx     # 색상/이미지/폰트/언락 방식 입력 + 소속 목소리 목록
│  │  └─ VoiceEditDialog.tsx
│  ├─ schedules/
│  │  └─ SchedulesPage.tsx     # 날짜별 목록 + 추가/수정 폼
│  ├─ ddays/
│  │  └─ DDaysPage.tsx
│  └─ components/              # 공용 폼 입력, 파일 업로더, 색상 피커 등
├─ index.html
├─ vite.config.ts
├─ tsconfig.json
└─ package.json
```

### 인증 (`App.tsx`, `auth/LoginPage.tsx`)

- `firebase.ts`에서 기존 앱과 같은 Firebase 프로젝트(`miya-app-42753`)를 가리키는 웹 SDK 설정(Firebase
  Console → 프로젝트 설정 → 웹 앱 추가에서 발급되는 `firebaseConfig` 객체)을 사용한다. 이 값은 공개돼도
  안전한 클라이언트 식별자이므로 `admin/src/firebase.ts`에 커밋해도 무방(보안은 Firestore/Storage
  규칙이 담당).
- `onAuthStateChanged`로 로그인 상태를 구독. 미로그인 시 `LoginPage`(이메일/비밀번호 입력 폼,
  `signInWithEmailAndPassword`)만 렌더링, 로그인 시 라우팅된 화면을 렌더링.
- 관리자 권한 자체는 규칙에서 걸러지므로(비관리자 계정으로 로그인해도 쓰기 요청이 Firestore에서
  거부됨), 클라이언트 쪽에서 role 체크 UI를 따로 만들지 않는다 — 실패한 쓰기 요청은 에러 토스트로
  노출.

### 테마/목소리 (`themes/ThemeListPage.tsx`, `ThemeEditPage.tsx`)

- 목록: `themes` 컬렉션을 `order` 기준 정렬해 카드 그리드로 표시(이름, primary 색상 스와치, 썸네일).
  "새 테마" 버튼.
- 상세/편집: 폼 필드 — name(text), order(number), isDefault(checkbox), unlockMethod(select: free/code),
  fontType(select: GOTHIC/DEFAULT), primary/secondary(색상 피커, hex 텍스트 입력 겸용),
  lightTheme/darkTheme 5개 필드씩(색상 피커), mainImage(파일 업로드 → Storage `themes/{id}/main.<ext>`
  업로드 후 반환된 `downloadURL`을 `mainImage` 필드에 저장).
- 저장 시 `setDoc(doc(db, 'themes', id), {...}, { merge: true })`. 신규 생성은 `addDoc` 또는
  `doc(collection(db,'themes'))`로 ID 미리 생성 후 `setDoc`.
- 같은 화면 하단에 그 테마의 `voices` 목록(이름 + 재생 가능한 오디오 플레이어) + "목소리 추가"(이름 입력
  + 오디오 파일 업로드 → Storage `voices/{voiceId}/audio.<ext>` → `voices` 문서 생성, `themeId`는 현재
  테마 ID로 고정).

### 스케줄 (`schedules/SchedulesPage.tsx`)

- 달력 없이 날짜 오름차순 리스트(테이블 또는 카드 리스트)로 표시 — 관리자 도구라 화려한 캘린더 UI보다
  빠른 입력이 우선.
- 행마다 date, startTime(비어있으면 "휴방"으로 표시), title, category, description, 수정/삭제 버튼.
- "일정 추가" 폼: date(date input), startTime(선택, time input — 비워두면 휴방 취급), title, category,
  description.
- Firestore 쓰기: `addDoc(collection(db,'schedules'), {...})` / `updateDoc` / `deleteDoc`.

### D-Day (`ddays/DDaysPage.tsx`)

- 리스트: order 순 정렬, 각 항목 emoji+title+date+repeatsYearly 배지+썸네일, 수정/삭제.
- 폼: emoji(text, 이모지 하나), title, date(date input), repeatsYearly(checkbox), order(number),
  mainImage(파일 업로드 → Storage `ddays/{id}/main.<ext>`).

### 공용 컴포넌트

- `components/ImageUploader.tsx`: 파일 선택 → Storage 업로드 → 진행률 표시 → 업로드 완료 시
  `downloadURL` 콜백. 테마/D-Day 양쪽에서 재사용.
- `components/ColorPickerField.tsx`: hex 텍스트 입력 + `<input type="color">` 동기화.

## 영향받지 않는 부분

- `schedules`/`themes`/`voices` 컬렉션의 기존 필드 구조·앱 쪽 파싱 로직은 전혀 바꾸지 않는다(웹
  admin이 같은 스키마로 쓰기만 함).
- 홈 화면의 "다음 방송", 테마 색상 적용(`ThemeManager`), 목소리 잠금/해제 로직은 변경 없음.

## 테스트 범위

- **Android**: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`. `HomeScreenPreview` 등
  `@Preview`가 `imageUrl` 타입 변경 후에도 컴파일되는지 확인. 에뮬레이터에서 `ddays` 컬렉션에 문서가
  없을 때 D-Day 섹션이 자동으로 숨겨지는지(`if (uiState.ddays.isNotEmpty())` 가드 그대로 유지) 확인.
- **웹 admin**: 이 레포엔 아직 JS/TS 테스트 인프라가 없으므로 자동 테스트는 추가하지 않는다(Android
  쪽과 동일한 관행 — 컴파일/빌드 성공 + 수동 시나리오 확인으로 검증). `npm run build`(`tsc` +
  `vite build`) 성공을 최소 게이트로 삼는다.
- **수동 확인**(로컬 `npm run dev` + Firebase 프로젝트 연결 상태에서): 로그인 성공/실패, 테마 생성 후
  Android 앱(또는 홈 화면)에 반영되는지, 이미지 업로드 후 Storage에 실제로 올라가는지, 스케줄
  추가/삭제가 Android `ScheduleScreen`에 반영되는지, D-Day 추가가 Android 홈 화면 D-Day 카드에
  반영되는지.
- **배포**는 사용자 확인 후 별도로 실행(위 "배포 방법" 절 참고) — 이 스펙/플랜 자체의 완료 조건에는
  포함하지 않고, 구현 완료 후 별도로 물어본다.
