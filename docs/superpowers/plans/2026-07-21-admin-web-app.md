# 관리자 웹 앱 + D-Day Firestore 연동 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Firestore 데이터(테마/목소리/스케줄/D-Day)를 Firebase Console 수작업 없이 관리할 수 있는
웹 관리자 앱(`/admin`, Vite+React+TS)을 만들고, 지금 Android 코드에 하드코딩된 D-Day 카드를
Firestore `ddays` 컬렉션에서 읽어오도록 전환한다.

**Architecture:** Android 쪽은 기존 `ThemeRepositoryImpl` 패턴(Room 없이 Firestore snapshot Flow 직접
노출)을 그대로 따라 `DDayRepository`를 추가하고 `HomeViewModel`/`HomeScreen`이 이를 구독하도록 배선한다.
웹 admin은 Firebase Web SDK(모듈러 v9+)를 브라우저에서 직접 호출하는 순수 클라이언트 SPA로, 서버 코드
없이 Firestore/Storage 보안 규칙으로만 쓰기 권한을 통제한다.

**Tech Stack:** (Android 쪽) Kotlin, Jetpack Compose, Hilt, Firebase Firestore. (웹 쪽) Vite, React 18,
TypeScript, react-router-dom, firebase(JS SDK), 순수 CSS(디자인 시스템 라이브러리 없음).

## Global Constraints

- 참조 스펙: `docs/superpowers/specs/2026-07-21-admin-web-app-design.md`
- 이 레포는 웹 쪽 자동 테스트 인프라가 없음 → 웹 검증은 `npm run build`(tsc + vite build) 성공 +
  수동 시나리오로 대체(Android와 동일한 관행). Android 쪽은 기존처럼
  `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`.
- **이 세션엔 Firebase CLI가 설치/로그인돼 있지 않고, Firebase Console에 새 Web 앱을 등록해 발급받는
  `firebaseConfig` 값도 에이전트가 대신 발급받을 수 없다.** 그래서 `admin/src/firebase.ts`는 실제 값을
  하드코딩하지 않고 `import.meta.env.VITE_*` 환경변수를 읽도록 작성하고, `.env.local`(gitignore 대상)에
  사용자가 직접 값을 채우게 한다. `firebase deploy`, Firebase Console에서 `admins/{uid}` 문서 생성,
  Web 앱 등록은 전부 이 플랜의 마지막 태스크에서 "사용자가 직접 해야 하는 일"로 명시하고, 에이전트는
  실행하지 않는다.
- 기존 Firestore 스키마(`themes`/`voices`/`schedules` 필드명)는 절대 변경하지 않는다 — 웹 admin은 같은
  스키마로 쓰기만 한다.

---

## Phase A — Android: D-Day를 Firestore로 이전

### Task 1: `DDay` 도메인 모델 + `DDayRepository`

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt` (파일 끝에 추가)
- Create: `app/src/main/java/com/nemuria/miya/domain/repository/DDayRepository.kt`
- Create: `app/src/main/java/com/nemuria/miya/data/repository/DDayRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/AppModule.kt:1-22` (import), `:31-67` (`RepositoryModule`)

**Interfaces:**
- Produces: `DDay(id, emoji, title, date: LocalDate, repeatsYearly, imageUrl: String?, order: Int)`,
  `DDayRepository.getDDays(): Flow<List<DDay>>` — Task 2가 소비한다.

- [ ] **Step 1: `Models.kt`에 `DDay` 추가**

`app/src/main/java/com/nemuria/miya/domain/model/Models.kt` 파일 끝(98행, `VoiceAsset` 뒤)에 추가:

```kotlin

data class DDay(
    val id: String = "",
    val emoji: String,
    val title: String,
    val date: java.time.LocalDate,
    val repeatsYearly: Boolean,
    val imageUrl: String? = null,
    val order: Int = 0,
)
```

- [ ] **Step 2: `DDayRepository` 인터페이스 생성**

`app/src/main/java/com/nemuria/miya/domain/repository/DDayRepository.kt`:

```kotlin
package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.DDay
import kotlinx.coroutines.flow.Flow

interface DDayRepository {
    fun getDDays(): Flow<List<DDay>>
}
```

- [ ] **Step 3: `DDayRepositoryImpl` 생성**

`app/src/main/java/com/nemuria/miya/data/repository/DDayRepositoryImpl.kt`:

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

- [ ] **Step 4: DI 바인딩 추가**

`app/src/main/java/com/nemuria/miya/di/AppModule.kt`의 import 목록(3-10행)에 추가:

```kotlin
import com.nemuria.miya.data.repository.DDayRepositoryImpl
import com.nemuria.miya.domain.repository.DDayRepository
```

`RepositoryModule`의 `bindThemeRepository`(46-48행) 바로 아래에 추가:

```kotlin

    @Binds
    @Singleton
    abstract fun bindDDayRepository(
        ddayRepositoryImpl: DDayRepositoryImpl,
    ): DDayRepository
```

- [ ] **Step 5: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL` (아직 아무도 `DDayRepository`를 쓰지 않으므로 unused-but-compiles 상태)

- [ ] **Step 6: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/domain/model/Models.kt \
        app/src/main/java/com/nemuria/miya/domain/repository/DDayRepository.kt \
        app/src/main/java/com/nemuria/miya/data/repository/DDayRepositoryImpl.kt \
        app/src/main/java/com/nemuria/miya/di/AppModule.kt
git commit -m "feat: DDay 도메인 모델과 Firestore 기반 DDayRepository 추가"
```

---

### Task 2: `HomeViewModel`/`HomeScreen`/`HomeDefaults`를 Firestore D-Day로 배선

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt`
- Delete: `app/src/main/res/drawable/img_dday_birthday.xml`, `app/src/main/res/drawable/img_dday_live.xml`

**Interfaces:**
- Consumes: Task 1의 `DDayRepository.getDDays(): Flow<List<DDay>>`
- Produces: `HomeDDayUi(emoji, title, dateText, daysLeft, imageUrl: String?)` — 필드명이
  `imageRes: Int` → `imageUrl: String?`로 바뀜(기존 시그니처 변경, 이 태스크 안에서 전부 맞춰야 컴파일됨)

- [ ] **Step 1: `HomeViewModel.kt` 수정**

생성자에 `DDayRepository` 추가. 현재:

```kotlin
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {
```

다음으로 교체:

```kotlin
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
    private val ddayRepository: DDayRepository,
) : ViewModel() {
```

`HomeDDayUi` data class(31-37행)의 현재 코드:

```kotlin
data class HomeDDayUi(
    val emoji: String,
    val title: String,
    val dateText: String, // "2025.08.15 (금)"
    val daysLeft: Long,
    val imageRes: Int,
)
```

다음으로 교체:

```kotlin
data class HomeDDayUi(
    val emoji: String,
    val title: String,
    val dateText: String, // "2025.08.15 (금)"
    val daysLeft: Long,
    val imageUrl: String?,
)
```

`init` 블록의 "함께한 날 / D-DAY (로컬 고정값, 추후 서버 연동)" 부분(현재 68-76행)의 코드:

```kotlin
        // 함께한 날 / D-DAY (로컬 고정값, 추후 서버 연동)
        val today: LocalDate = dateTimeProvider.nowLocalDate()
        _uiState.update {
            it.copy(
                daysSinceMeeting = DDayCalculator.getDaysSince(HomeDefaults.MEETING_START_DATE, today),
                meetingStartText = HomeDefaults.MEETING_START_DATE.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
                ddays = HomeDefaults.DDAYS.mapNotNull { dday -> dday.toUi(today) },
            )
        }
```

다음으로 교체:

```kotlin
        // 함께한 날 (로컬 고정값)
        val today: LocalDate = dateTimeProvider.nowLocalDate()
        _uiState.update {
            it.copy(
                daysSinceMeeting = DDayCalculator.getDaysSince(HomeDefaults.MEETING_START_DATE, today),
                meetingStartText = HomeDefaults.MEETING_START_DATE.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
            )
        }

        // D-DAY 카드 목록 (Firestore ddays 컬렉션)
        viewModelScope.launch {
            ddayRepository.getDDays().collectLatest { ddays ->
                val now = dateTimeProvider.nowLocalDate()
                _uiState.update { it.copy(ddays = ddays.mapNotNull { d -> d.toUi(now) }) }
            }
        }
```

`private fun HomeDDay.toUi(today: LocalDate): HomeDDayUi?` 확장 함수(현재 110-124행)의 코드:

```kotlin
    private fun HomeDDay.toUi(today: LocalDate): HomeDDayUi? {
        val daysLeft = if (repeatsYearly) {
            DDayCalculator.getDaysUntil(date, today)
        } else {
            java.time.temporal.ChronoUnit.DAYS.between(today, date)
        }
        if (daysLeft < 0) return null // 지난 일회성 이벤트는 숨김
        return HomeDDayUi(
            emoji = emoji,
            title = title,
            dateText = "${date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))} (${date.dayOfWeek.koreanShort()})",
            daysLeft = daysLeft,
            imageRes = imageRes,
        )
    }
```

다음으로 교체:

```kotlin
    private fun DDay.toUi(today: LocalDate): HomeDDayUi? {
        val daysLeft = if (repeatsYearly) {
            DDayCalculator.getDaysUntil(date, today)
        } else {
            java.time.temporal.ChronoUnit.DAYS.between(today, date)
        }
        if (daysLeft < 0) return null // 지난 일회성 이벤트는 숨김
        return HomeDDayUi(
            emoji = emoji,
            title = title,
            dateText = "${date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))} (${date.dayOfWeek.koreanShort()})",
            daysLeft = daysLeft,
            imageUrl = imageUrl,
        )
    }
```

import 목록(1-23행)에 추가:

```kotlin
import com.nemuria.miya.domain.model.DDay
import com.nemuria.miya.domain.repository.DDayRepository
```

- [ ] **Step 2: `HomeDefaults.kt`에서 D-Day 관련 코드 삭제**

`app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt`에서 `DDAYS` 프로퍼티(현재 파일의
"D-DAY 카드 목록" 부분)와 파일 하단의 `data class HomeDDay(...)` 전체를 삭제한다. `MEETING_START_DATE`와
`selectNextBroadcast()`는 그대로 둔다. import 목록에서 `androidx.annotation.DrawableRes`,
`com.nemuria.miya.R`도 더 이상 안 쓰이면 같이 지운다(파일 안에 다른 `R.` 참조가 없는지 확인 후 제거).

- [ ] **Step 3: `HomeScreen.kt`의 `DDayCard`를 `AsyncImage`로 교체**

`app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt:355-359`의 현재 코드:

```kotlin
            Image(
                painter = painterResource(id = dday.imageRes),
                contentDescription = null,
                modifier = Modifier.size(52.dp),
            )
```

다음으로 교체:

```kotlin
            AsyncImage(
                model = dday.imageUrl,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
            )
```

- [ ] **Step 4: 프리뷰 데이터 수정**

`HomeScreen.kt:374-377`의 현재 코드:

```kotlin
                ddays = listOf(
                    HomeDDayUi("🎂", "미야 생일", "2025.08.15 (금)", 32, R.drawable.img_dday_birthday),
                    HomeDDayUi("🎤", "3D 라이브", "2025.09.21 (일)", 69, R.drawable.img_dday_live),
                ),
```

다음으로 교체:

```kotlin
                ddays = listOf(
                    HomeDDayUi("🎂", "미야 생일", "2025.08.15 (금)", 32, null),
                    HomeDDayUi("🎤", "3D 라이브", "2025.09.21 (일)", 69, null),
                ),
```

- [ ] **Step 5: 이제 안 쓰는 import 정리**

`HomeScreen.kt`에서 `androidx.compose.foundation.Image`, `androidx.compose.ui.res.painterResource`,
`com.nemuria.miya.R` import를 지운다(파일 전체에 다른 용도로 남아있는 참조가 없는지
`grep -n "R\.\|painterResource\|Image("`로 재확인 후 제거).

- [ ] **Step 6: 안 쓰는 drawable 삭제**

```bash
git rm app/src/main/res/drawable/img_dday_birthday.xml app/src/main/res/drawable/img_dday_live.xml
```

- [ ] **Step 7: 컴파일 + 테스트 확인**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 8: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt \
        app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt \
        app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt
git commit -m "feat: 홈 화면 D-Day 카드를 Firestore ddays 컬렉션으로 전환"
```

---

## Phase B — Firebase 보안 규칙

### Task 3: `firebase.json` / `firestore.rules` / `storage.rules`

**Files:**
- Create: `firebase.json` (레포 루트)
- Create: `firestore.rules` (레포 루트)
- Create: `storage.rules` (레포 루트)

**Interfaces:** 없음(설정 파일). Phase C의 웹 admin이 이 규칙을 전제로 쓰기 요청을 보낸다.

- [ ] **Step 1: `firestore.rules` 작성**

레포 루트에 `firestore.rules`:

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
      allow write: if false;
    }
    match /users/{uid} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

- [ ] **Step 2: `storage.rules` 작성**

레포 루트에 `storage.rules`:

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

- [ ] **Step 3: `firebase.json` 작성**

레포 루트에 `firebase.json`:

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

- [ ] **Step 4: 커밋**

```bash
git add firebase.json firestore.rules storage.rules
git commit -m "feat: Firestore/Storage 보안 규칙 및 Firebase Hosting 설정 추가"
```

(이 규칙들은 Task 12에서 사용자가 직접 `firebase deploy`로 배포하기 전까진 실제 프로젝트에 적용되지
않는다 — 파일만 레포에 커밋해두는 단계.)

---

## Phase C — 웹 admin 스캐폴드 + 인증

### Task 4: Vite+React+TS 프로젝트 생성, 의존성, Firebase 클라이언트 초기화

**Files:**
- Create: `admin/` 전체(Vite 스캐폴드 산출물)
- Create: `admin/src/firebase.ts`
- Create: `admin/.env.example`
- Modify: `admin/.gitignore` (Vite 기본 생성분에 `*.local`이 이미 포함되지만 재확인)

**Interfaces:**
- Produces: `admin/src/firebase.ts`가 export하는 `auth`, `db`, `storage` (Firebase Auth/Firestore/Storage
  인스턴스) — Task 5 이후 모든 화면이 이 세 값을 import해서 쓴다.

- [ ] **Step 1: Vite 프로젝트 생성**

레포 루트에서:

```bash
npm create vite@latest admin -- --template react-ts
cd admin
npm install
npm install firebase react-router-dom
```

- [ ] **Step 2: `admin/src/firebase.ts` 작성**

```typescript
import { initializeApp } from 'firebase/app'
import { getAuth } from 'firebase/auth'
import { getFirestore } from 'firebase/firestore'
import { getStorage } from 'firebase/storage'

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
}

const app = initializeApp(firebaseConfig)

export const auth = getAuth(app)
export const db = getFirestore(app)
export const storage = getStorage(app)
```

- [ ] **Step 3: `admin/.env.example` 작성**

```
VITE_FIREBASE_API_KEY=
VITE_FIREBASE_AUTH_DOMAIN=
VITE_FIREBASE_PROJECT_ID=miya-app-42753
VITE_FIREBASE_STORAGE_BUCKET=miya-app-42753.firebasestorage.app
VITE_FIREBASE_MESSAGING_SENDER_ID=40295201716
VITE_FIREBASE_APP_ID=
```

(`projectId`/`storageBucket`/`messagingSenderId`는 `app/google-services.json`의 값과 동일하게
미리 채워둠 — `apiKey`/`authDomain`/`appId`는 Firebase Console에서 Web 앱을 등록해야만 나오는 값이라
비워둠. Task 12에서 사용자가 직접 채운다.)

- [ ] **Step 4: `admin/.gitignore` 확인**

Vite 템플릿이 기본 생성하는 `.gitignore`에 `*.local`, `node_modules`, `dist`가 포함돼 있는지 확인한다
(포함돼 있으면 별도 수정 불필요 — `.env.local` 같은 실제 키 파일이 커밋되지 않도록 하는 게 목적).

- [ ] **Step 5: 빌드 확인**

Run: `cd admin && npm run build`
Expected: 성공 (이 시점엔 `firebaseConfig` 값이 비어 있어도 `import.meta.env.*`는 빌드 타임에 정적
치환되는 문자열이라 `tsc`/`vite build` 자체는 통과한다 — 런타임에 실제 Firebase 프로젝트로 접속하는
것과는 별개).

- [ ] **Step 6: 커밋**

```bash
git add admin/
git commit -m "feat: 관리자 웹 앱(Vite+React+TS) 스캐폴드 및 Firebase 클라이언트 초기화"
```

---

### Task 5: 인증 게이트 (`LoginPage`, `App.tsx`, 공용 레이아웃)

**Files:**
- Create: `admin/src/auth/LoginPage.tsx`
- Create: `admin/src/components/NavBar.tsx`
- Modify: `admin/src/App.tsx`
- Modify: `admin/src/App.css` (또는 `admin/src/index.css` — Vite 템플릿이 생성한 스타일 파일 위치에 맞춰
  최소한의 레이아웃 스타일 추가)

**Interfaces:**
- Consumes: Task 4의 `auth` (from `../firebase`)
- Produces: `App.tsx`가 로그인 상태에 따라 라우팅 트리를 렌더링 — Task 6~8의 각 페이지 컴포넌트가
  이 라우팅에 등록된다.

- [ ] **Step 1: `admin/src/auth/LoginPage.tsx` 작성**

```tsx
import { useState, FormEvent } from 'react'
import { signInWithEmailAndPassword } from 'firebase/auth'
import { auth } from '../firebase'

export function LoginPage() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setLoading(true)
    try {
      await signInWithEmailAndPassword(auth, email, password)
    } catch (err) {
      setError('로그인 실패: 이메일/비밀번호를 확인해주세요.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="login-page">
      <form onSubmit={handleSubmit} className="login-form">
        <h1>미야 관리자</h1>
        <input
          type="email"
          placeholder="이메일"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          required
        />
        <input
          type="password"
          placeholder="비밀번호"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
        />
        {error && <p className="error-text">{error}</p>}
        <button type="submit" disabled={loading}>
          {loading ? '로그인 중...' : '로그인'}
        </button>
      </form>
    </div>
  )
}
```

- [ ] **Step 2: `admin/src/components/NavBar.tsx` 작성**

```tsx
import { NavLink } from 'react-router-dom'
import { signOut } from 'firebase/auth'
import { auth } from '../firebase'

export function NavBar() {
  return (
    <nav className="navbar">
      <NavLink to="/themes">테마/목소리</NavLink>
      <NavLink to="/schedules">스케줄</NavLink>
      <NavLink to="/ddays">D-Day</NavLink>
      <button onClick={() => signOut(auth)}>로그아웃</button>
    </nav>
  )
}
```

- [ ] **Step 3: `admin/src/App.tsx` 작성**

Vite가 생성한 기본 `App.tsx` 내용을 전부 지우고 다음으로 교체:

```tsx
import { useEffect, useState } from 'react'
import { onAuthStateChanged, User } from 'firebase/auth'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { auth } from './firebase'
import { LoginPage } from './auth/LoginPage'
import { NavBar } from './components/NavBar'
import { ThemeListPage } from './themes/ThemeListPage'
import { ThemeEditPage } from './themes/ThemeEditPage'
import { SchedulesPage } from './schedules/SchedulesPage'
import { DDaysPage } from './ddays/DDaysPage'

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [checked, setChecked] = useState(false)

  useEffect(() => {
    return onAuthStateChanged(auth, (u) => {
      setUser(u)
      setChecked(true)
    })
  }, [])

  if (!checked) return null
  if (!user) return <LoginPage />

  return (
    <BrowserRouter>
      <NavBar />
      <main className="page-content">
        <Routes>
          <Route path="/" element={<Navigate to="/themes" replace />} />
          <Route path="/themes" element={<ThemeListPage />} />
          <Route path="/themes/:themeId" element={<ThemeEditPage />} />
          <Route path="/themes/new" element={<ThemeEditPage />} />
          <Route path="/schedules" element={<SchedulesPage />} />
          <Route path="/ddays" element={<DDaysPage />} />
        </Routes>
      </main>
    </BrowserRouter>
  )
}
```

- [ ] **Step 4: 최소 레이아웃 스타일**

Vite react-ts 템플릿은 기본적으로 `src/App.css`, `src/index.css`를 생성한다. `src/App.css`의 기존
내용을 전부 지우고 다음으로 교체(장식보다 가독성 우선의 최소 스타일):

```css
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
}
.login-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 320px;
}
.login-form input,
.login-form button {
  padding: 10px 12px;
  font-size: 14px;
}
.error-text {
  color: #c0392b;
  font-size: 13px;
}
.navbar {
  display: flex;
  gap: 16px;
  align-items: center;
  padding: 12px 20px;
  border-bottom: 1px solid #ddd;
}
.navbar a {
  text-decoration: none;
  color: #333;
}
.navbar a.active {
  font-weight: bold;
  color: #000;
}
.page-content {
  padding: 20px;
  max-width: 960px;
  margin: 0 auto;
}
.form-grid {
  display: grid;
  gap: 10px;
  max-width: 480px;
}
.form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
  color: #444;
}
.item-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.item-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px;
  border: 1px solid #eee;
  border-radius: 8px;
}
.item-row img {
  width: 40px;
  height: 40px;
  object-fit: cover;
  border-radius: 6px;
}
```

`src/main.tsx`(Vite 기본 생성 파일)가 `./index.css`와 `./App.css`를 모두 import하고 있는지 확인하고,
없다면 `import './App.css'`를 추가한다.

- [ ] **Step 5: 임시 스텁 페이지로 빌드만 먼저 확인**

Task 6~8의 실제 페이지 컴포넌트가 아직 없으므로, 이 스텝에서만 임시로 `admin/src/themes/ThemeListPage.tsx`,
`admin/src/themes/ThemeEditPage.tsx`, `admin/src/schedules/SchedulesPage.tsx`,
`admin/src/ddays/DDaysPage.tsx`에 각각 아래와 같은 최소 스텁을 만들어 `npm run build`가 통과하는지만
확인한다(Task 6~8에서 진짜 구현으로 덮어씀):

```tsx
export function ThemeListPage() { return <div>TODO</div> }
```

(파일명/함수명만 각 페이지에 맞게: `ThemeEditPage`, `SchedulesPage`, `DDaysPage`)

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 6: 커밋**

```bash
git add admin/
git commit -m "feat: 관리자 웹 로그인 게이트 + 라우팅 뼈대 추가"
```

---

## Phase D — 웹 admin 데이터 화면

### Task 6: 공용 컴포넌트 (`ImageUploader`, `ColorPickerField`)

**Files:**
- Create: `admin/src/components/ImageUploader.tsx`
- Create: `admin/src/components/ColorPickerField.tsx`

**Interfaces:**
- Produces: `ImageUploader({ storagePath, currentUrl, onUploaded }: { storagePath: string; currentUrl?: string; onUploaded: (url: string) => void })`,
  `ColorPickerField({ label, value, onChange }: { label: string; value: string; onChange: (hex: string) => void })`
  — Task 7~9가 이 두 컴포넌트를 import해서 쓴다.

- [ ] **Step 1: `ImageUploader.tsx` 작성**

```tsx
import { useState, ChangeEvent } from 'react'
import { ref, uploadBytes, getDownloadURL } from 'firebase/storage'
import { storage } from '../firebase'

interface ImageUploaderProps {
  storagePath: string // 예: "themes/theme123/main"
  currentUrl?: string
  onUploaded: (url: string) => void
  accept?: string // 예: "audio/*" — 목소리 오디오 업로드에도 이 컴포넌트를 재사용하기 위함
}

export function ImageUploader({ storagePath, currentUrl, onUploaded, accept = 'image/*' }: ImageUploaderProps) {
  const [uploading, setUploading] = useState(false)

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true)
    try {
      const ext = file.name.split('.').pop()
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      await uploadBytes(fileRef, file)
      const url = await getDownloadURL(fileRef)
      onUploaded(url)
    } finally {
      setUploading(false)
    }
  }

  return (
    <div>
      {currentUrl && <img src={currentUrl} alt="" style={{ width: 80, height: 80, objectFit: 'cover' }} />}
      <input type="file" accept={accept} onChange={handleChange} disabled={uploading} />
      {uploading && <span> 업로드 중...</span>}
    </div>
  )
}
```

- [ ] **Step 2: `ColorPickerField.tsx` 작성**

```tsx
interface ColorPickerFieldProps {
  label: string
  value: string
  onChange: (hex: string) => void
}

export function ColorPickerField({ label, value, onChange }: ColorPickerFieldProps) {
  return (
    <label>
      {label}
      <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
        <input type="color" value={value || '#000000'} onChange={(e) => onChange(e.target.value)} />
        <input type="text" value={value} onChange={(e) => onChange(e.target.value)} placeholder="#C5A059" />
      </div>
    </label>
  )
}
```

- [ ] **Step 3: 빌드 확인**

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 4: 커밋**

```bash
git add admin/src/components/
git commit -m "feat: 관리자 웹 공용 이미지 업로더/색상 선택 컴포넌트 추가"
```

---

### Task 7: 테마/목소리 관리 화면

**Files:**
- Modify: `admin/src/themes/ThemeListPage.tsx` (Task 5의 스텁을 실제 구현으로 교체)
- Modify: `admin/src/themes/ThemeEditPage.tsx` (Task 5의 스텁을 실제 구현으로 교체)
- Create: `admin/src/themes/types.ts`

**Interfaces:**
- Consumes: Task 4의 `db`, `storage`; Task 6의 `ImageUploader`, `ColorPickerField`
- Produces: 없음(리프 화면)

- [ ] **Step 1: `admin/src/themes/types.ts` 작성**

```typescript
export interface ThemeModeColors {
  background: string
  surfaceA: string
  onSurfaceA: string
  surfaceB: string
  onSurfaceB: string
}

export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primary: string
  secondary: string
  lightTheme: ThemeModeColors
  darkTheme: ThemeModeColors
  unlockMethod?: 'code'
  isDefault: boolean
  order: number
}

export const EMPTY_MODE_COLORS: ThemeModeColors = {
  background: '#FFFFFF',
  surfaceA: '#F5F5F5',
  onSurfaceA: '#1A1A1A',
  surfaceB: '#FFF0F0',
  onSurfaceB: '#800101',
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  fontType: 'DEFAULT',
  primary: '#C5A059',
  secondary: '#800101',
  lightTheme: EMPTY_MODE_COLORS,
  darkTheme: EMPTY_MODE_COLORS,
  isDefault: false,
  order: 0,
}
```

- [ ] **Step 2: `admin/src/themes/ThemeListPage.tsx` 작성**

```tsx
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { collection, onSnapshot, orderBy, query } from 'firebase/firestore'
import { db } from '../firebase'
import { ThemeDoc } from './types'

export function ThemeListPage() {
  const [themes, setThemes] = useState<ThemeDoc[]>([])

  useEffect(() => {
    const q = query(collection(db, 'themes'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setThemes(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ThemeDoc)))
    })
  }, [])

  return (
    <div>
      <h1>테마/목소리</h1>
      <Link to="/themes/new">+ 새 테마</Link>
      <div className="item-list">
        {themes.map((theme) => (
          <Link key={theme.id} to={`/themes/${theme.id}`} className="item-row">
            {theme.mainImage && <img src={theme.mainImage} alt="" />}
            <span style={{ width: 16, height: 16, background: theme.primary, borderRadius: 4 }} />
            <span>{theme.name}</span>
            <span style={{ color: '#888', fontSize: 12 }}>order {theme.order}</span>
          </Link>
        ))}
      </div>
    </div>
  )
}
```

- [ ] **Step 3: `admin/src/themes/ThemeEditPage.tsx` 작성**

```tsx
import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  addDoc,
  query,
  setDoc,
  where,
} from 'firebase/firestore'
import { db } from '../firebase'
import { ImageUploader } from '../components/ImageUploader'
import { ColorPickerField } from '../components/ColorPickerField'
import { EMPTY_THEME, ThemeDoc } from './types'

interface VoiceDoc {
  id: string
  themeId: string
  name: string
  audioUrl: string
}

export function ThemeEditPage() {
  const { themeId } = useParams()
  const isNew = !themeId
  const navigate = useNavigate()
  const [theme, setTheme] = useState<Omit<ThemeDoc, 'id'>>(EMPTY_THEME)
  const [voices, setVoices] = useState<VoiceDoc[]>([])
  const [newVoiceName, setNewVoiceName] = useState('')

  useEffect(() => {
    if (!themeId) return
    getDoc(doc(db, 'themes', themeId)).then((snap) => {
      if (snap.exists()) setTheme(snap.data() as Omit<ThemeDoc, 'id'>)
    })
    const q = query(collection(db, 'voices'), where('themeId', '==', themeId))
    getDocs(q).then((snap) => {
      setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
    })
  }, [themeId])

  async function handleSave() {
    if (isNew) {
      const created = await addDoc(collection(db, 'themes'), theme)
      navigate(`/themes/${created.id}`)
    } else {
      await setDoc(doc(db, 'themes', themeId!), theme, { merge: true })
      navigate('/themes')
    }
  }

  async function handleDelete() {
    if (!themeId) return
    if (!confirm('이 테마를 삭제할까요?')) return
    await deleteDoc(doc(db, 'themes', themeId))
    navigate('/themes')
  }

  async function handleAddVoice() {
    if (!themeId || !newVoiceName.trim()) return
    await addDoc(collection(db, 'voices'), {
      themeId,
      name: newVoiceName.trim(),
      audioUrl: '',
    })
    setNewVoiceName('')
    const q = query(collection(db, 'voices'), where('themeId', '==', themeId))
    const snap = await getDocs(q)
    setVoices(snap.docs.map((d) => ({ id: d.id, ...d.data() } as VoiceDoc)))
  }

  async function handleVoiceAudioUploaded(voiceId: string, url: string) {
    await setDoc(doc(db, 'voices', voiceId), { audioUrl: url }, { merge: true })
    setVoices((prev) => prev.map((v) => (v.id === voiceId ? { ...v, audioUrl: url } : v)))
  }

  async function handleDeleteVoice(voiceId: string) {
    if (!confirm('이 목소리를 삭제할까요?')) return
    await deleteDoc(doc(db, 'voices', voiceId))
    setVoices((prev) => prev.filter((v) => v.id !== voiceId))
  }

  return (
    <div>
      <h1>{isNew ? '새 테마' : theme.name || '테마 편집'}</h1>
      <div className="form-grid">
        <label>
          이름
          <input value={theme.name} onChange={(e) => setTheme({ ...theme, name: e.target.value })} />
        </label>
        <label>
          정렬 순서
          <input
            type="number"
            value={theme.order}
            onChange={(e) => setTheme({ ...theme, order: Number(e.target.value) })}
          />
        </label>
        <label>
          <input
            type="checkbox"
            checked={theme.isDefault}
            onChange={(e) => setTheme({ ...theme, isDefault: e.target.checked })}
          />
          기본 테마
        </label>
        <label>
          언락 방식
          <select
            value={theme.unlockMethod ?? 'free'}
            onChange={(e) =>
              setTheme({ ...theme, unlockMethod: e.target.value === 'code' ? 'code' : undefined })
            }
          >
            <option value="free">무료</option>
            <option value="code">코드 필요</option>
          </select>
        </label>
        <label>
          폰트
          <select
            value={theme.fontType}
            onChange={(e) => setTheme({ ...theme, fontType: e.target.value as 'GOTHIC' | 'DEFAULT' })}
          >
            <option value="DEFAULT">Pretendard</option>
            <option value="GOTHIC">고딕</option>
          </select>
        </label>
        <ColorPickerField
          label="Primary"
          value={theme.primary}
          onChange={(hex) => setTheme({ ...theme, primary: hex })}
        />
        <ColorPickerField
          label="Secondary"
          value={theme.secondary}
          onChange={(hex) => setTheme({ ...theme, secondary: hex })}
        />
        {(['background', 'surfaceA', 'onSurfaceA', 'surfaceB', 'onSurfaceB'] as const).map((key) => (
          <ColorPickerField
            key={`light-${key}`}
            label={`Light · ${key}`}
            value={theme.lightTheme[key]}
            onChange={(hex) => setTheme({ ...theme, lightTheme: { ...theme.lightTheme, [key]: hex } })}
          />
        ))}
        {(['background', 'surfaceA', 'onSurfaceA', 'surfaceB', 'onSurfaceB'] as const).map((key) => (
          <ColorPickerField
            key={`dark-${key}`}
            label={`Dark · ${key}`}
            value={theme.darkTheme[key]}
            onChange={(hex) => setTheme({ ...theme, darkTheme: { ...theme.darkTheme, [key]: hex } })}
          />
        ))}
        <label>
          메인 이미지
          <ImageUploader
            storagePath={`themes/${themeId ?? 'new'}/main`}
            currentUrl={theme.mainImage}
            onUploaded={(url) => setTheme({ ...theme, mainImage: url })}
          />
        </label>
      </div>
      <div style={{ marginTop: 16, display: 'flex', gap: 8 }}>
        <button onClick={handleSave}>저장</button>
        {!isNew && <button onClick={handleDelete}>삭제</button>}
      </div>

      {!isNew && (
        <section style={{ marginTop: 32 }}>
          <h2>목소리</h2>
          <div className="item-list">
            {voices.map((voice) => (
              <div key={voice.id} className="item-row">
                <span>{voice.name}</span>
                {voice.audioUrl ? (
                  <audio controls src={voice.audioUrl} style={{ height: 32 }} />
                ) : (
                  <ImageUploader
                    storagePath={`voices/${voice.id}/audio`}
                    onUploaded={(url) => handleVoiceAudioUploaded(voice.id, url)}
                    accept="audio/*"
                  />
                )}
                <button onClick={() => handleDeleteVoice(voice.id)}>삭제</button>
              </div>
            ))}
          </div>
          <div style={{ marginTop: 8, display: 'flex', gap: 8 }}>
            <input
              placeholder="새 목소리 이름"
              value={newVoiceName}
              onChange={(e) => setNewVoiceName(e.target.value)}
            />
            <button onClick={handleAddVoice}>추가</button>
          </div>
        </section>
      )}
    </div>
  )
}
```

- [ ] **Step 4: 코드 발급 UI 추가 (`unlockMethod === 'code'`인 테마 전용)**

`ThemeEditPage.tsx`에 코드 발급 상태/핸들러 추가. `import`에 `where` 대신(이미 있음) `setDoc`은 이미
import돼 있으므로 그대로 쓰고, 컴포넌트 최상단 상태 선언부(`const [newVoiceName, setNewVoiceName] = useState('')` 아래)에 추가:

```tsx
  const [newCode, setNewCode] = useState('')
```

`handleAddVoice` 함수 아래에 핸들러 추가:

```tsx
  async function handleIssueCode() {
    if (!themeId || !newCode.trim()) return
    await setDoc(doc(db, 'codes', newCode.trim()), { active: true, themeId })
    setNewCode('')
    alert(`코드 "${newCode.trim()}" 발급 완료`)
  }
```

`return` 블록의 "목소리" `<section>` 바로 아래(같은 `!isNew &&` 블록이 끝나기 전, `</section>` 다음)에
코드 발급 섹션 추가 — `{!isNew && (` 블록을 다음과 같이 확장:

```tsx
      {!isNew && (
        <>
          <section style={{ marginTop: 32 }}>
            <h2>목소리</h2>
            <div className="item-list">
              {voices.map((voice) => (
                <div key={voice.id} className="item-row">
                  <span>{voice.name}</span>
                  {voice.audioUrl ? (
                    <audio controls src={voice.audioUrl} style={{ height: 32 }} />
                  ) : (
                    <ImageUploader
                      storagePath={`voices/${voice.id}/audio`}
                      onUploaded={(url) => handleVoiceAudioUploaded(voice.id, url)}
                      accept="audio/*"
                    />
                  )}
                  <button onClick={() => handleDeleteVoice(voice.id)}>삭제</button>
                </div>
              ))}
            </div>
            <div style={{ marginTop: 8, display: 'flex', gap: 8 }}>
              <input
                placeholder="새 목소리 이름"
                value={newVoiceName}
                onChange={(e) => setNewVoiceName(e.target.value)}
              />
              <button onClick={handleAddVoice}>추가</button>
            </div>
          </section>

          {theme.unlockMethod === 'code' && (
            <section style={{ marginTop: 32 }}>
              <h2>언락 코드 발급</h2>
              <div style={{ display: 'flex', gap: 8 }}>
                <input
                  placeholder="새 코드 문자열"
                  value={newCode}
                  onChange={(e) => setNewCode(e.target.value)}
                />
                <button onClick={handleIssueCode}>발급</button>
              </div>
            </section>
          )}
        </>
      )}
```

(이 블록이 Step 3에서 작성한 `{!isNew && ( <section>...목소리...</section> )}` 전체를 대체한다 —
`<section>`을 `<>...</>`로 감싸고 그 안에 목소리 섹션과 코드 발급 섹션을 나란히 둔다.)

- [ ] **Step 5: 빌드 확인**

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 6: 커밋**

```bash
git add admin/src/themes/ admin/src/components/ImageUploader.tsx
git commit -m "feat: 관리자 웹 테마/목소리 관리 화면 구현"
```

---

### Task 8: 스케줄 관리 화면

**Files:**
- Modify: `admin/src/schedules/SchedulesPage.tsx` (Task 5의 스텁을 실제 구현으로 교체)

**Interfaces:**
- Consumes: Task 4의 `db`

- [ ] **Step 1: `admin/src/schedules/SchedulesPage.tsx` 작성**

```tsx
import { FormEvent, useEffect, useState } from 'react'
import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'

interface ScheduleDoc {
  id: string
  date: string
  startTime?: string
  title: string
  description?: string
  category?: string
}

const EMPTY_FORM = { date: '', startTime: '', title: '', description: '', category: '' }

export function SchedulesPage() {
  const [schedules, setSchedules] = useState<ScheduleDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)

  useEffect(() => {
    const q = query(collection(db, 'schedules'), orderBy('date'))
    return onSnapshot(q, (snapshot) => {
      setSchedules(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as ScheduleDoc)))
    })
  }, [])

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const payload = {
      date: form.date,
      title: form.title,
      description: form.description || null,
      category: form.category || null,
      startTime: form.startTime || null,
    }
    if (editingId) {
      await updateDoc(doc(db, 'schedules', editingId), payload)
    } else {
      await addDoc(collection(db, 'schedules'), payload)
    }
    setForm(EMPTY_FORM)
    setEditingId(null)
  }

  function startEdit(schedule: ScheduleDoc) {
    setEditingId(schedule.id)
    setForm({
      date: schedule.date,
      startTime: schedule.startTime ?? '',
      title: schedule.title,
      description: schedule.description ?? '',
      category: schedule.category ?? '',
    })
  }

  async function handleDelete(id: string) {
    if (!confirm('이 일정을 삭제할까요?')) return
    await deleteDoc(doc(db, 'schedules', id))
  }

  return (
    <div>
      <h1>방송 스케줄</h1>
      <form onSubmit={handleSubmit} className="form-grid">
        <label>
          날짜
          <input type="date" value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} required />
        </label>
        <label>
          시간 (비우면 휴방)
          <input type="time" value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })} />
        </label>
        <label>
          제목
          <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
        </label>
        <label>
          카테고리
          <input value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} />
        </label>
        <label>
          설명
          <input value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </label>
        <button type="submit">{editingId ? '수정 저장' : '일정 추가'}</button>
      </form>

      <div className="item-list" style={{ marginTop: 24 }}>
        {schedules.map((schedule) => (
          <div key={schedule.id} className="item-row">
            <span>{schedule.date}</span>
            <span>{schedule.startTime ?? '휴방'}</span>
            <span style={{ flex: 1 }}>{schedule.title}</span>
            <button onClick={() => startEdit(schedule)}>수정</button>
            <button onClick={() => handleDelete(schedule.id)}>삭제</button>
          </div>
        ))}
      </div>
    </div>
  )
}
```

- [ ] **Step 2: 빌드 확인**

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 3: 커밋**

```bash
git add admin/src/schedules/
git commit -m "feat: 관리자 웹 방송 스케줄 관리 화면 구현"
```

---

### Task 9: D-Day 관리 화면

**Files:**
- Modify: `admin/src/ddays/DDaysPage.tsx` (Task 5의 스텁을 실제 구현으로 교체)

**Interfaces:**
- Consumes: Task 4의 `db`; Task 6의 `ImageUploader`

- [ ] **Step 1: `admin/src/ddays/DDaysPage.tsx` 작성**

```tsx
import { FormEvent, useEffect, useState } from 'react'
import { addDoc, collection, deleteDoc, doc, onSnapshot, orderBy, query, updateDoc } from 'firebase/firestore'
import { db } from '../firebase'
import { ImageUploader } from '../components/ImageUploader'

interface DDayDoc {
  id: string
  emoji: string
  title: string
  date: string
  repeatsYearly: boolean
  mainImage?: string
  order: number
}

const EMPTY_FORM = { emoji: '', title: '', date: '', repeatsYearly: false, order: 0, mainImage: '' }

export function DDaysPage() {
  const [ddays, setDDays] = useState<DDayDoc[]>([])
  const [form, setForm] = useState(EMPTY_FORM)
  const [editingId, setEditingId] = useState<string | null>(null)

  useEffect(() => {
    const q = query(collection(db, 'ddays'), orderBy('order'))
    return onSnapshot(q, (snapshot) => {
      setDDays(snapshot.docs.map((d) => ({ id: d.id, ...d.data() } as DDayDoc)))
    })
  }, [])

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const payload = {
      emoji: form.emoji,
      title: form.title,
      date: form.date,
      repeatsYearly: form.repeatsYearly,
      order: form.order,
      mainImage: form.mainImage || null,
    }
    if (editingId) {
      await updateDoc(doc(db, 'ddays', editingId), payload)
    } else {
      await addDoc(collection(db, 'ddays'), payload)
    }
    setForm(EMPTY_FORM)
    setEditingId(null)
  }

  function startEdit(dday: DDayDoc) {
    setEditingId(dday.id)
    setForm({
      emoji: dday.emoji,
      title: dday.title,
      date: dday.date,
      repeatsYearly: dday.repeatsYearly,
      order: dday.order,
      mainImage: dday.mainImage ?? '',
    })
  }

  async function handleDelete(id: string) {
    if (!confirm('이 D-Day를 삭제할까요?')) return
    await deleteDoc(doc(db, 'ddays', id))
  }

  return (
    <div>
      <h1>D-Day</h1>
      <form onSubmit={handleSubmit} className="form-grid">
        <label>
          이모지
          <input value={form.emoji} onChange={(e) => setForm({ ...form, emoji: e.target.value })} required />
        </label>
        <label>
          제목
          <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
        </label>
        <label>
          날짜
          <input type="date" value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} required />
        </label>
        <label>
          <input
            type="checkbox"
            checked={form.repeatsYearly}
            onChange={(e) => setForm({ ...form, repeatsYearly: e.target.checked })}
          />
          매년 반복
        </label>
        <label>
          정렬 순서
          <input type="number" value={form.order} onChange={(e) => setForm({ ...form, order: Number(e.target.value) })} />
        </label>
        <label>
          이미지
          <ImageUploader
            storagePath={`ddays/${editingId ?? 'new'}/main`}
            currentUrl={form.mainImage}
            onUploaded={(url) => setForm({ ...form, mainImage: url })}
          />
        </label>
        <button type="submit">{editingId ? '수정 저장' : 'D-Day 추가'}</button>
      </form>

      <div className="item-list" style={{ marginTop: 24 }}>
        {ddays.map((dday) => (
          <div key={dday.id} className="item-row">
            {dday.mainImage && <img src={dday.mainImage} alt="" />}
            <span>{dday.emoji}</span>
            <span style={{ flex: 1 }}>{dday.title}</span>
            <span>{dday.date}</span>
            {dday.repeatsYearly && <span>매년</span>}
            <button onClick={() => startEdit(dday)}>수정</button>
            <button onClick={() => handleDelete(dday.id)}>삭제</button>
          </div>
        ))}
      </div>
    </div>
  )
}
```

- [ ] **Step 2: 빌드 확인**

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 3: 커밋**

```bash
git add admin/src/ddays/
git commit -m "feat: 관리자 웹 D-Day 관리 화면 구현"
```

---

## Phase E — 마무리

### Task 10: 전체 빌드 재확인 + 배포/설정 안내 문서

**Files:**
- Create: `admin/README.md`

**Interfaces:** 없음(마무리 태스크)

- [ ] **Step 1: Android 전체 재확인**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 2: 웹 admin 전체 재확인**

Run: `cd admin && npm run build`
Expected: 성공

- [ ] **Step 3: `admin/README.md` 작성 (사용자가 직접 해야 하는 수동 설정 단계 안내)**

```markdown
# 미야 관리자 웹

Firestore(`themes`/`voices`/`schedules`/`ddays`) 데이터를 관리하는 내부 도구.

## 최초 설정 (1회, 직접 해야 함)

1. **Firebase Console → 프로젝트 설정(miya-app-42753) → 일반 → 앱 추가 → 웹** 으로 Web 앱을 등록하고,
   발급되는 `firebaseConfig` 값을 복사한다.
2. `admin/.env.local` 파일을 만들고(`admin/.env.example` 참고), 1번에서 받은 값을 채운다. 이 파일은
   `.gitignore`에 걸려 있어 커밋되지 않는다.
3. **Firebase Console → Firestore Database → `admins` 컬렉션**에 문서를 하나 만든다. 문서 ID는 관리자로
   쓸 계정의 Firebase Auth UID(Authentication 탭에서 확인 가능), 필드는 없어도 된다(빈 문서).
4. Firebase CLI 설치 및 로그인: `npm install -g firebase-tools`, `firebase login`.
5. 보안 규칙 + 호스팅 배포:
   ```bash
   firebase deploy --only firestore:rules,storage:rules
   firebase hosting:sites:create miya-admin   # 최초 1회만
   cd admin && npm run build && cd ..
   firebase deploy --only hosting:miya-admin
   ```

## 로컬 개발

```bash
cd admin
npm install
npm run dev
```
```

- [ ] **Step 4: 커밋**

```bash
git add admin/README.md
git commit -m "docs: 관리자 웹 최초 설정 가이드 추가"
```

- [ ] **Step 5: 사용자에게 알리기**

구현 완료 후, 다음을 사용자에게 명확히 전달한다(에이전트가 대신 할 수 없는 일):
- Firebase Console에서 Web 앱 등록 → `admin/.env.local` 채우기
- `admins/{uid}` 문서 생성
- `firebase login` + `firebase deploy` 실행

이 단계들을 완료해야 관리자 웹이 실제로 로그인·데이터 쓰기가 가능해진다. 그 전까지는 코드는 완성돼
있지만 로컬에서 `npm run dev`로 띄워도 Firebase 연결이 안 된 상태(빈 `firebaseConfig`)라 로그인이 되지
않는다.
