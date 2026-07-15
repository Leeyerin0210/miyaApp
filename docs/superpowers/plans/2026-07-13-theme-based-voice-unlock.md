# 테마 기반 목소리 개방 시스템 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 미야(단일 아티스트)의 여러 비주얼 테마를 유저가 무료 "받기"/코드로 개방하고, 개방된 테마의 목소리를 적용 테마와 무관하게 알람에 사용하도록 앱을 재구성한다.

**Architecture:** Kotlin + Jetpack Compose(MVVM) + Hilt DI + Firebase(Auth/Firestore) 안드로이드 앱. `MainActivity`가 문자열 상태(`currentScreen`)로 화면을 직접 전환하는 커스텀 네비게이션. 기존 "아티스트/팔로우/구매" 도메인을 "테마/개방"으로 리네이밍하고 코인/구매 레이어를 제거한다. 별도 Node.js 시드 스크립트로 Firestore 초기 데이터를 세팅한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Firebase Auth/Firestore, Room(SQLite), Coil, Node.js(firebase-admin, 시드 스크립트 전용)

## Global Constraints

- 이 저장소엔 실질 유닛 테스트가 없다. TDD의 "실패 테스트 작성" 단계 대신 **각 태스크 종료 시 `./gradlew :app:compileDebugKotlin` 컴파일 성공**으로 검증을 대체한다(기존 온보딩 제거 계획과 동일 관례).
- 기존 파일별 코드 스타일(4-space indent, trailing comma 혼재)을 각 파일 기존 스타일대로 유지한다.
- 기본 테마 문서 ID는 기존 값을 재사용해 **`nemuria_miya`** 로 고정한다. 코드 상수 `DEFAULT_THEME_ID = "nemuria_miya"`. 이 테마는 `unlockedThemeIds`에 없어도 항상 개방된 것으로 취급한다.
- Firestore 컬렉션명: `themes`, `voices`, `codes`, `users`. 유저 문서 필드: `unlockedThemeIds`(List<String>), `appliedThemeId`(String), 기존 `displayName/email/photoUrl` 유지. `followedArtistIds`/`purchasedVoiceIds`는 더 이상 쓰지 않는다.
- 각 태스크 경계에서 프로젝트가 컴파일되어야 한다(빌드가 깨진 채 커밋 금지).

---

### Task 1: Firestore 시드 스크립트

**Files:**
- Create: `scripts/package.json`
- Create: `scripts/seed-data.json`
- Create: `scripts/seed-firestore.mjs`
- Create: `scripts/README.md`
- Modify: `.gitignore`

**Interfaces:**
- Consumes: 없음 (앱 코드와 독립. Firestore만 씀)
- Produces: `themes`/`voices`/`codes` 컬렉션 초기 문서. 앱 태스크와 병렬 진행 가능.

- [ ] **Step 1: `scripts/package.json` 생성**

```json
{
  "name": "miya-seed",
  "version": "1.0.0",
  "private": true,
  "type": "module",
  "scripts": {
    "seed": "node seed-firestore.mjs"
  },
  "dependencies": {
    "firebase-admin": "^12.0.0"
  }
}
```

- [ ] **Step 2: `scripts/seed-data.json` 생성 (편집하기 쉬운 시드 데이터)**

```json
{
  "themes": [
    {
      "id": "nemuria_miya",
      "name": "네무리아 미야",
      "mainImage": "https://REPLACE_ME/miya_main.png",
      "fontType": "GOTHIC",
      "primary": "#C5A059",
      "secondary": "#800101",
      "lightTheme": { "background": "#FFFFFF", "surfaceA": "#F5F5F5", "onSurfaceA": "#1A1A1A", "surfaceB": "#FFF0F0", "onSurfaceB": "#800101" },
      "darkTheme": { "background": "#121212", "surfaceA": "#1E1E1E", "onSurfaceA": "#F5F5DC", "surfaceB": "#2A1A1A", "onSurfaceB": "#C5A059" },
      "isDefault": true,
      "order": 0,
      "unlockMethod": "free"
    },
    {
      "id": "miya_halloween",
      "name": "미야 · 할로윈",
      "mainImage": "https://REPLACE_ME/miya_halloween.png",
      "fontType": "GOTHIC",
      "primary": "#E8770F",
      "secondary": "#5B2A86",
      "lightTheme": { "background": "#FFF8F0", "surfaceA": "#FBEFE0", "onSurfaceA": "#2A1A0A", "surfaceB": "#F3E0FF", "onSurfaceB": "#5B2A86" },
      "darkTheme": { "background": "#160D08", "surfaceA": "#241509", "onSurfaceA": "#F5E6D0", "surfaceB": "#2A1636", "onSurfaceB": "#E8770F" },
      "isDefault": false,
      "order": 1,
      "unlockMethod": "free"
    },
    {
      "id": "miya_secret_gift",
      "name": "미야 · 시크릿 기프트",
      "mainImage": "https://REPLACE_ME/miya_secret.png",
      "fontType": "GOTHIC",
      "primary": "#00C2A8",
      "secondary": "#0077B6",
      "lightTheme": { "background": "#F0FFFD", "surfaceA": "#E0FBF6", "onSurfaceA": "#062A25", "surfaceB": "#E0F2FF", "onSurfaceB": "#0077B6" },
      "darkTheme": { "background": "#06120F", "surfaceA": "#0A2019", "onSurfaceA": "#D0F5EC", "surfaceB": "#0A1E2A", "onSurfaceB": "#00C2A8" },
      "isDefault": false,
      "order": 2,
      "unlockMethod": "code"
    }
  ],
  "voices": [
    { "id": "miya_default_gentle", "themeId": "nemuria_miya", "name": "잔잔한 아침", "audioUrl": "https://REPLACE_ME/voices/default_gentle.mp3" },
    { "id": "miya_default_energetic", "themeId": "nemuria_miya", "name": "활기찬 기상", "audioUrl": "https://REPLACE_ME/voices/default_energetic.mp3" },
    { "id": "miya_hw_spooky", "themeId": "miya_halloween", "name": "으스스한 인사", "audioUrl": "https://REPLACE_ME/voices/hw_spooky.mp3" },
    { "id": "miya_secret_special", "themeId": "miya_secret_gift", "name": "비밀 메시지", "audioUrl": "https://REPLACE_ME/voices/secret_special.mp3" }
  ],
  "codes": [
    { "code": "MIYA-SECRET-2026", "themeId": "miya_secret_gift", "active": true }
  ]
}
```

- [ ] **Step 3: `scripts/seed-firestore.mjs` 생성**

```javascript
// Firestore 시드 스크립트 (1회 실행, idempotent)
// 사용법: scripts/README.md 참고
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp, cert } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));

const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS
  || join(__dirname, "service-account.json");
const serviceAccount = JSON.parse(readFileSync(keyPath, "utf8"));
const seed = JSON.parse(readFileSync(join(__dirname, "seed-data.json"), "utf8"));

initializeApp({ credential: cert(serviceAccount) });
const db = getFirestore();

async function run() {
  const batch = db.batch();

  for (const theme of seed.themes) {
    const { id, ...data } = theme;
    batch.set(db.collection("themes").doc(id), data, { merge: true });
  }
  for (const voice of seed.voices) {
    const { id, ...data } = voice;
    batch.set(db.collection("voices").doc(id), data, { merge: true });
  }
  for (const codeDoc of seed.codes) {
    const { code, ...data } = codeDoc;
    batch.set(db.collection("codes").doc(code), data, { merge: true });
  }

  await batch.commit();
  console.log(
    `Seeded ${seed.themes.length} themes, ${seed.voices.length} voices, ${seed.codes.length} codes.`,
  );
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
```

- [ ] **Step 4: `scripts/README.md` 생성**

```markdown
# Firestore 시드 스크립트

## 준비
1. Firebase 콘솔 → 프로젝트 설정 → 서비스 계정 → 새 비공개 키 생성.
2. 받은 JSON을 `scripts/service-account.json`으로 저장 (커밋 금지, .gitignore 처리됨).
3. `seed-data.json`의 `REPLACE_ME` URL(mainImage/audioUrl)을 실제 Storage URL로 교체.

## 실행
```
cd scripts
npm install
npm run seed
```

`merge` 방식이라 여러 번 실행해도 안전하다. 테마/목소리/코드를 추가하려면 `seed-data.json`에 항목을 넣고 다시 실행한다.
```

- [ ] **Step 5: `.gitignore`에 서비스 계정 키와 node_modules 추가**

`.gitignore` 파일 끝에 아래 3줄을 추가한다:

```
scripts/service-account.json
scripts/node_modules/
scripts/package-lock.json
```

- [ ] **Step 6: 스크립트 문법 검증**

Run: `node --check scripts/seed-firestore.mjs`
Expected: 출력 없음(문법 OK). 종료 코드 0.

- [ ] **Step 7: Commit**

```bash
git add scripts .gitignore
git commit -m "feat: Firestore 시드 스크립트 추가 (themes/voices/codes)"
```

---

### Task 2: 온보딩 제거 및 MainActivity 진입 플로우 단순화

**Files:**
- Delete: `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingScreen.kt`
- Delete: `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `MainActivity.currentScreen`에서 `"onboarding"`, `"auth_check"` 제거. 로그인 유저는 앱 시작 시 바로 `"home"`.

- [ ] **Step 1: 온보딩 디렉터리 삭제**

두 파일을 삭제한다: `ui/onboarding/OnboardingScreen.kt`, `ui/onboarding/OnboardingViewModel.kt`.

- [ ] **Step 2: MainActivity.kt에서 auth_check/onboarding 분기 제거**

`MainActivity.kt`에서 다음을 수정한다.

(a) import 정리 — 아래 두 import 줄을 삭제한다(더 이상 Firestore/await를 MainActivity에서 안 씀):
```kotlin
import kotlinx.coroutines.tasks.await
```

(b) `startDestination` 을 교체한다:
```kotlin
                val startDestination = if (auth.currentUser != null) "auth_check" else "login"
```
→
```kotlin
                val startDestination = if (auth.currentUser != null) "home" else "login"
```

(c) `when (screen)` 안의 `"auth_check" -> { ... }` 블록 전체(약 27줄, `CircularProgressIndicator` + Firestore `followedArtistIds` 조회 로직)를 통째로 삭제한다.

(d) `when (screen)` 안의 `"onboarding" -> { ... }` 블록 전체를 삭제한다:
```kotlin
                                "onboarding" -> {
                                    com.nemuria.miya.ui.onboarding.OnboardingScreen(
                                        onOnboardingComplete = { currentScreen = "home" },
                                    )
                                }
```

(e) 하단 바 노출 조건에서 `onboarding`/`auth_check` 참조를 제거한다:
```kotlin
                    if (!isEditingAlarm && currentScreen != "schedule" && currentScreen != "login" && currentScreen != "auth_check" &&
                        currentScreen != "onboarding"
                    ) {
```
→
```kotlin
                    if (!isEditingAlarm && currentScreen != "schedule" && currentScreen != "login") {
```

- [ ] **Step 3: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/nemuria/miya
git commit -m "refactor: 온보딩 화면 제거 및 진입 플로우 단순화"
```

---

### Task 3: 도메인/데이터/DI 리네이밍 (Artist→Theme, 구매 레이어 제거)

이 태스크는 타입/인터페이스를 한 번에 갈아엎으므로 여러 파일을 함께 수정해야 컴파일된다. 순서대로 전부 적용한 뒤 마지막에 컴파일한다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt`
- Modify: `app/src/main/java/com/nemuria/miya/domain/repository/Repositories.kt`
- Rename+Rewrite: `data/repository/ArtistRepositoryImpl.kt` → `data/repository/ThemeRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/VoiceRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/AppModule.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/theme/ThemeManager.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmEditPage.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`

**Interfaces:**
- Consumes: `ThemeRepository`, `VoiceRepository`(변경본), `ThemeManager`(변경본)
- Produces:
  - `domain.model.Theme(id, name, imageUrl, primaryHex, isDefault, unlockMethod, isUnlocked)`, `enum ThemeUnlockMethod { FREE, CODE }`
  - `domain.model.VoiceAsset(id, themeId, name, audioUrl, isDownloaded)` (isPurchased 제거)
  - `ThemeRepository`: `getVisibleThemesWithState(): Flow<List<Theme>>`, `getUnlockedThemes(): Flow<List<Theme>>`, `suspend unlockTheme(themeId: String)`, `suspend redeemCode(code: String): Result<Theme>`, `getThemeVoices(themeId: String): Flow<List<VoiceAsset>>`
  - `VoiceRepository`: `getAllVoices(): Flow<List<VoiceAsset>>`, `getVoicesByTheme(themeId: String): Flow<List<VoiceAsset>>`, `downloadAndStoreVoice`, `getVoiceBytes` (setPurchased/purchased 제거)
  - `ThemeManager`: `observeAppliedTheme()`, `suspend setAppliedTheme(themeId: String)`, `val appliedThemeId: StateFlow<String>`

- [ ] **Step 1: `domain/model/Models.kt` — Artist→Theme, VoiceAsset 수정**

`Artist` data class를 아래로 교체하고, 그 위 주석 블록(`// 아티스트 & 보이스 도메인 모델 ...`)은 유지하되 문구만 정리:

```kotlin
// =================================================================
// 테마 & 보이스 도메인 모델
// =================================================================

enum class ThemeUnlockMethod {
    FREE, // 갤러리에서 무료 "받기"
    CODE, // 코드 입력으로만 개방 (미개방 시 목록에서 숨김)
}

/**
 * 미야의 비주얼 테마.
 * [isUnlocked] 는 현재 유저의 개방 여부(기본 테마는 항상 true).
 */
data class Theme(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val primaryHex: String = "#C5A059",
    val isDefault: Boolean = false,
    val unlockMethod: ThemeUnlockMethod = ThemeUnlockMethod.FREE,
    val isUnlocked: Boolean = false,
)

/**
 * 테마에 소속된 목소리. 소속 테마가 개방되면 알람에 사용 가능.
 * [isDownloaded] 는 기기 내부에 암호화 파일이 있는지 여부.
 */
data class VoiceAsset(
    val id: String,
    val themeId: String,
    val name: String,
    val audioUrl: String,
    val isDownloaded: Boolean = false,
)
```

기존 `Artist`, 기존 `VoiceAsset`(isPurchased 포함) 정의는 삭제한다.

- [ ] **Step 2: `domain/repository/Repositories.kt` — 인터페이스 교체**

기존 `ArtistRepository`, `VoiceRepository` 인터페이스와 그 위 주석 블록을 아래로 교체한다(파일 상단 import에서 `Artist` 제거, `Theme` 추가):

import 수정:
```kotlin
import com.nemuria.miya.domain.model.Artist
```
→
```kotlin
import com.nemuria.miya.domain.model.Theme
```

인터페이스 교체:
```kotlin
// =================================================================
// 테마 & 보이스 Repository 인터페이스
// =================================================================

/**
 * 테마 개방 상태 관리 (Firebase Auth + Firestore).
 */
interface ThemeRepository {
    /** 갤러리 노출용: free이거나 이미 개방된 테마만. code 미개방 테마는 제외(숨김). */
    fun getVisibleThemesWithState(): Flow<List<Theme>>

    /** 기본 테마 포함, 현재 유저가 개방한 모든 테마. */
    fun getUnlockedThemes(): Flow<List<Theme>>

    /** 특정 테마의 목소리 목록. */
    fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>>

    /** 무료 "받기": unlockedThemeIds에 추가. */
    suspend fun unlockTheme(themeId: String)

    /** 코드 개방: codes/{code}가 active면 해당 테마 개방하고 Theme 반환. */
    suspend fun redeemCode(code: String): Result<Theme>
}

/**
 * 보이스 에셋 조회 및 암호화 파일 관리.
 */
interface VoiceRepository {
    fun getAllVoices(): Flow<List<VoiceAsset>>
    fun getVoicesByTheme(themeId: String): Flow<List<VoiceAsset>>

    /** 서버에서 다운로드하여 AES-256/GCM 암호화 저장. 이미 있으면 스킵. */
    suspend fun downloadAndStoreVoice(voice: VoiceAsset)

    /** 암호화 파일을 메모리에서 복호화. 실패 시 null. */
    suspend fun getVoiceBytes(voiceId: String): ByteArray?
}
```

`VoiceAsset` import가 이미 있는지 확인하고 없으면 추가:
```kotlin
import com.nemuria.miya.domain.model.VoiceAsset
```

- [ ] **Step 3: `ArtistRepositoryImpl.kt`를 `ThemeRepositoryImpl.kt`로 이름 변경 후 내용 교체**

파일을 `data/repository/ThemeRepositoryImpl.kt`로 rename하고 전체 내용을 아래로 교체:

```kotlin
package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeUnlockMethod
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ThemeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    @ApplicationScope private val appScope: CoroutineScope,
) : ThemeRepository {

    private val allThemesShared = firestore.collection("themes")
        .snapshots()
        .map { snapshot ->
            snapshot.documents
                .sortedBy { doc -> doc.getLong("order") ?: Long.MAX_VALUE } // 갤러리 노출 순서
                .map { doc ->
                    Theme(
                        id = doc.id,
                        name = doc.getString("name") ?: "미야",
                        imageUrl = doc.getString("mainImage"),
                        primaryHex = doc.getString("primary") ?: "#C5A059",
                        isDefault = doc.getBoolean("isDefault") ?: false,
                        unlockMethod = if (doc.getString("unlockMethod") == "code") {
                            ThemeUnlockMethod.CODE
                        } else {
                            ThemeUnlockMethod.FREE
                        },
                        isUnlocked = false,
                    )
                }
        }
        .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val unlockedIdsShared: Flow<Set<String>> by lazy {
        val uid = firebaseAuth.currentUser?.uid
            ?: return@lazy flowOf(emptySet())

        firestore.collection("users").document(uid)
            .snapshots()
            .map { doc ->
                @Suppress("UNCHECKED_CAST")
                ((doc.get("unlockedThemeIds") as? List<String>) ?: emptyList()).toSet()
            }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    }

    /** 기본 테마는 항상 개방된 것으로 취급. */
    private fun isUnlocked(theme: Theme, unlockedIds: Set<String>): Boolean =
        theme.isDefault || theme.id in unlockedIds

    override fun getVisibleThemesWithState(): Flow<List<Theme>> =
        allThemesShared.combine(unlockedIdsShared) { themes, unlockedIds ->
            themes
                .map { it.copy(isUnlocked = isUnlocked(it, unlockedIds)) }
                // code 테마는 개방 전엔 숨김
                .filter { it.unlockMethod == ThemeUnlockMethod.FREE || it.isUnlocked }
        }

    override fun getUnlockedThemes(): Flow<List<Theme>> =
        allThemesShared.combine(unlockedIdsShared) { themes, unlockedIds ->
            themes
                .filter { isUnlocked(it, unlockedIds) }
                .map { it.copy(isUnlocked = true) }
        }

    override fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>> =
        firestore.collection("voices")
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .filter { it.getString("themeId") == themeId }
                    .map { doc ->
                        VoiceAsset(
                            id = doc.id,
                            themeId = doc.getString("themeId") ?: "",
                            name = doc.getString("name") ?: "",
                            audioUrl = doc.getString("audioUrl") ?: "",
                        )
                    }
            }

    override suspend fun unlockTheme(themeId: String) {
        val uid = firebaseAuth.currentUser?.uid ?: return
        try {
            firestore.collection("users").document(uid).set(
                hashMapOf("unlockedThemeIds" to FieldValue.arrayUnion(themeId)),
                SetOptions.merge(),
            ).await()
        } catch (e: Exception) {
            // 상위(ViewModel)에서 재시도/알림 처리
        }
    }

    override suspend fun redeemCode(code: String): Result<Theme> {
        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
        return try {
            val codeDoc = firestore.collection("codes").document(code.trim()).get().await()
            val active = codeDoc.getBoolean("active") ?: false
            val themeId = codeDoc.getString("themeId")
            if (!codeDoc.exists() || !active || themeId.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("유효하지 않은 코드입니다."))
            }
            firestore.collection("users").document(uid).set(
                hashMapOf("unlockedThemeIds" to FieldValue.arrayUnion(themeId)),
                SetOptions.merge(),
            ).await()

            val themeDoc = firestore.collection("themes").document(themeId).get().await()
            Result.success(
                Theme(
                    id = themeId,
                    name = themeDoc.getString("name") ?: "미야",
                    imageUrl = themeDoc.getString("mainImage"),
                    primaryHex = themeDoc.getString("primary") ?: "#C5A059",
                    isDefault = themeDoc.getBoolean("isDefault") ?: false,
                    unlockMethod = ThemeUnlockMethod.CODE,
                    isUnlocked = true,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
```

- [ ] **Step 4: `VoiceRepositoryImpl.kt` 수정 — themeId, purchased 제거**

`VoiceRepositoryImpl.kt`에서:

(a) `allVoicesShared`의 `artistId`를 `themeId`로, `isPurchased` 제거:
```kotlin
    private val allVoicesShared = firestore.collection("voices")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                VoiceAsset(
                    id = doc.id,
                    themeId = doc.getString("themeId") ?: "",
                    name = doc.getString("name") ?: "",
                    audioUrl = doc.getString("audioUrl") ?: "",
                    isDownloaded = File(voiceDir, "${doc.id}.enc").exists()
                )
            }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
```

(b) `purchasedIdsShared` 프로퍼티 전체 삭제.

(c) 기존 `getVoicesByArtist`/`getAllPurchasedVoices`/`getPurchasedVoicesByArtist`/`upsertVoice`/`setPurchased`/`toEntity` 및 그 관련 메서드를 아래로 교체:
```kotlin
    override fun getAllVoices(): Flow<List<VoiceAsset>> = allVoicesShared

    override fun getVoicesByTheme(themeId: String): Flow<List<VoiceAsset>> =
        allVoicesShared.map { voices ->
            voices
                .filter { it.themeId == themeId }
                .map { it.copy(isDownloaded = File(voiceDir, "${it.id}.enc").exists()) }
        }
```

(d) 사용하지 않게 된 import 제거: `VoiceAssetDao`, `VoiceAssetEntity`, `FieldValue`, `SetOptions`, `combine`, `flowOf`, `firebaseAuth` 관련. 생성자에서 `voiceAssetDao`, `firebaseAuth` 파라미터 제거(단, `firebaseAuth`는 다른 곳에서 안 쓰면 제거). `downloadAndStoreVoice`, `getVoiceBytes`, `voiceDir`는 그대로 유지.

수정 후 생성자는 다음 형태가 된다:
```kotlin
class VoiceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryptionUtil: VoiceEncryptionUtil,
    private val firestore: FirebaseFirestore,
    @ApplicationScope private val appScope: CoroutineScope,
) : VoiceRepository {
```

- [ ] **Step 5: `di/AppModule.kt` — 바인딩 교체**

import 교체:
```kotlin
import com.nemuria.miya.data.repository.ArtistRepositoryImpl
```
→
```kotlin
import com.nemuria.miya.data.repository.ThemeRepositoryImpl
```
```kotlin
import com.nemuria.miya.domain.repository.ArtistRepository
```
→
```kotlin
import com.nemuria.miya.domain.repository.ThemeRepository
```

`bindArtistRepository`를 교체:
```kotlin
    @Binds
    @Singleton
    abstract fun bindThemeRepository(
        themeRepositoryImpl: ThemeRepositoryImpl,
    ): ThemeRepository
```

- [ ] **Step 6: `ui/theme/ThemeManager.kt` — 적용 테마 관찰 로직**

`themes` 컬렉션 + 적용 테마 id를 관찰하도록 수정한다. `companion object`에 상수 추가, 적용 테마 상태 추가, `observeStreamerTheme`→`observeAppliedTheme` 로 교체:

(a) import 추가:
```kotlin
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
```

(b) 생성자에 `FirebaseAuth` 주입:
```kotlin
    constructor(
        @ApplicationContext private val context: Context,
        private val firestore: FirebaseFirestore,
        private val firebaseAuth: FirebaseAuth,
    ) {
```

(c) 적용 테마 id 상태 + 스코프 추가(클래스 본문 상단, 기존 StateFlow들 옆):
```kotlin
        private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        private val _appliedThemeId = MutableStateFlow(
            prefs.getString(KEY_APPLIED_THEME, DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID,
        )
        val appliedThemeId: StateFlow<String> = _appliedThemeId.asStateFlow()
```

(d) `observeStreamerTheme(streamerId: String = "nemuria_miya")`를 `observeAppliedTheme()`로 교체하고, 문서 컬렉션을 `streamers`→`themes`, 문서 id를 `_appliedThemeId.value`로:
```kotlin
        fun observeAppliedTheme() {
            listenerRegistration?.remove()
            listenerRegistration = firestore
                .collection("themes")
                .document(_appliedThemeId.value)
                .addSnapshotListener { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    val fontTypeStr = doc.getString("fontType")
                    val mainImage = doc.getString("mainImage")
                    val primary = doc.getString("primary") ?: "#C5A059"
                    val secondary = doc.getString("secondary") ?: "#800101"
                    val lightMap = doc.get("lightTheme") as? Map<*, *>
                    val darkMap = doc.get("darkTheme") as? Map<*, *>
                    if (lightMap != null && darkMap != null) {
                        updateTheme(
                            StreamerTheme(
                                primaryHex = primary,
                                secondaryHex = secondary,
                                light = lightMap.toThemeModeColors(),
                                dark = darkMap.toThemeModeColors(),
                                fontType = fontTypeStr.toMiyaFontType(),
                                mainImageUrl = mainImage,
                            ),
                        )
                    }
                }
        }

        /** 갤러리에서 테마 "적용" 시 호출. 로컬 prefs + user 문서에 저장 후 재관찰. */
        suspend fun setAppliedTheme(themeId: String) {
            _appliedThemeId.value = themeId
            prefs.edit().putString(KEY_APPLIED_THEME, themeId).apply()
            observeAppliedTheme()
            val uid = firebaseAuth.currentUser?.uid ?: return
            runCatching {
                firestore.collection("users").document(uid).set(
                    hashMapOf("appliedThemeId" to themeId),
                    com.google.firebase.firestore.SetOptions.merge(),
                ).await()
            }
        }
```

(e) `stopObserveStreamerTheme()`는 이름 유지하되 호출부와 맞추기 위해 `stopObserveTheme()`로 rename하고 내용 유지.

(f) `companion object`에 상수 추가:
```kotlin
        companion object {
            const val DEFAULT_THEME_ID = "nemuria_miya"
            private const val PREFS_NAME = "miya_theme_cache"
            private const val KEY_FONT_TYPE = "fontType"
            private const val KEY_MAIN_IMAGE = "mainImage"
            private const val KEY_APPLIED_THEME = "appliedThemeId"
        }
```

(g) import에 `MutableStateFlow` 이미 있음(확인). 없으면 추가.

- [ ] **Step 7: `MainActivity.kt` — ThemeManager 호출부 rename**

`themeManager.observeStreamerTheme()` 2곳(LaunchedEffect 안, onStart 안)을 `themeManager.observeAppliedTheme()`로, `themeManager.stopObserveStreamerTheme()`(onStop)을 `themeManager.stopObserveTheme()`로 교체한다.

- [ ] **Step 8: `ui/home/HomeViewModel.kt` — Theme 타입으로 rename (구조는 Task 4에서)**

이 단계에서는 컴파일만 통과시키기 위해 타입/메서드명만 교체한다:
- import `com.nemuria.miya.domain.model.Artist` → `com.nemuria.miya.domain.model.Theme`
- import `ArtistRepository` → `ThemeRepository`, 생성자 파라미터 `artistRepository: ArtistRepository` → `themeRepository: ThemeRepository`
- `HomeUiState.followedArtists: List<Artist>` → `unlockedThemes: List<Theme>`
- `artistRepository.getFollowedArtists()` → `themeRepository.getUnlockedThemes()`
- 본문의 `artists`/`Artist` 참조를 `themes`/`Theme`로, `themeManager.observeStreamerTheme(artist.id)` → `themeManager.observeAppliedTheme()` (인자 없음)로 교체
- `isStreamOnline = artist.id == "nemuria_miya"` → `isStreamOnline = false` (실시간 상태는 별도 로드맵; 하드코딩 제거)

> 참고: Home의 다중 인덱스/더미 D-Day 로직은 Task 4에서 정리한다. 이 단계는 "컴파일되는 rename"까지만.

- [ ] **Step 9: `ui/home/HomeScreen.kt` — Theme 타입으로 rename**

- `HomeUiState.followedArtists` 참조 → `unlockedThemes`
- 파일 내 `artist`/`Artist` 지역 변수/타입 → `theme`/`Theme`
- Preview의 `followedArtists = listOf()` → `unlockedThemes = listOf()`

(구조 변경은 Task 4에서. 여기선 이름만 맞춰 컴파일 통과.)

- [ ] **Step 10: `ui/alarm/AlarmViewModel.kt` — themeVoicesMap 재구성**

- import `Artist` → `Theme`, `ArtistRepository` → `ThemeRepository`
- 생성자 `artistRepository: ArtistRepository` → `themeRepository: ThemeRepository`
- `artistVoicesMap`을 아래로 교체(개방된 테마의 목소리를 테마별로 그룹핑, 미다운로드분 자동 다운로드):

```kotlin
    /** 개방된 모든 테마의 목소리를 테마별로 그룹핑한 맵. */
    val themeVoicesMap: StateFlow<Map<Theme, List<VoiceAsset>>> = combine(
        themeRepository.getUnlockedThemes(),
        voiceRepository.getAllVoices()
    ) { themes, voices ->
        // 미다운로드 보이스 자동 다운로드
        val unlockedThemeIds = themes.map { it.id }.toSet()
        voices.filter { it.themeId in unlockedThemeIds && !it.isDownloaded }.forEach { voice ->
            viewModelScope.launch {
                kotlin.runCatching { voiceRepository.downloadAndStoreVoice(voice) }
            }
        }
        themes.associateWith { theme -> voices.filter { it.themeId == theme.id } }
            .filterValues { it.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
```

- [ ] **Step 11: `ui/alarm/AlarmScreen.kt` — 타입/파라미터 rename**

- import `Artist` → `Theme`
- `val artistVoicesMap by viewModel.artistVoicesMap.collectAsState()` → `val themeVoicesMap by viewModel.themeVoicesMap.collectAsState()`
- `AlarmContent(...)` 호출·정의의 `artistVoicesMap: Map<Artist, List<VoiceAsset>>` → `themeVoicesMap: Map<Theme, List<VoiceAsset>>` (호출 인자도 `themeVoicesMap = themeVoicesMap`)
- `AlarmEditPage(... artistVoicesMap = artistVoicesMap ...)` → `themeVoicesMap = themeVoicesMap`
- Preview의 `artistVoicesMap = emptyMap()` → `themeVoicesMap = emptyMap()`

- [ ] **Step 12: `ui/alarm/AlarmEditPage.kt` — 타입/파라미터 rename**

파일 내 `artistVoicesMap: Map<Artist, List<VoiceAsset>>` 파라미터명과 타입을 `themeVoicesMap: Map<Theme, List<VoiceAsset>>`로 전부 교체하고(함수 시그니처 3곳: `AlarmEditPage`, `AlarmVoiceSection`, `VoiceSelectionPage`), 본문의 `artistVoicesMap` 참조를 `themeVoicesMap`으로, `import ...Artist`를 `import ...Theme`로 교체한다. 그룹 반복부 `artistVoicesMap.forEach { (artist, voices) -> }`는 `themeVoicesMap.forEach { (theme, voices) -> }`로, 헤더에 `artist.name` 쓰던 곳은 `theme.name`으로 바꾼다. Preview의 `artistVoicesMap = emptyMap()` → `themeVoicesMap = emptyMap()`.

- [ ] **Step 13: `ui/shop/ShopViewModel.kt` — Theme/개방으로 rename, 구매 제거**

전체를 아래로 교체(갤러리 데이터 로직; UI 폴리싱은 Task 5):

```kotlin
package com.nemuria.miya.ui.shop

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val themes: List<Theme> = emptyList(),
    val filteredThemes: List<Theme> = emptyList(),
    val searchQuery: String = "",
    val selectedTheme: Theme? = null,
    val themeVoices: List<VoiceAsset> = emptyList(),
    val currentlyPlayingAssetId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val appliedThemeId: String = ThemeManager.DEFAULT_THEME_ID,
)

@HiltViewModel
class ShopViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val themeManager: ThemeManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState

    private var mediaPlayer: MediaPlayer? = null
    private var voiceJob: Job? = null

    init {
        mediaPlayer = MediaPlayer().apply {
            setOnPreparedListener {
                _uiState.update { it.copy(isBuffering = false, isPlaying = true) }
                start()
            }
            setOnCompletionListener {
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
            }
            setOnErrorListener { _, _, _ ->
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
                true
            }
        }

        viewModelScope.launch {
            themeRepository.getVisibleThemesWithState().collectLatest { themes ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedTheme?.let { sel -> themes.find { it.id == sel.id } }
                    state.copy(
                        themes = themes,
                        filteredThemes = filter(themes, state.searchQuery),
                        selectedTheme = updatedSelected ?: state.selectedTheme,
                    )
                }
            }
        }
        viewModelScope.launch {
            themeManager.appliedThemeId.collectLatest { id ->
                _uiState.update { it.copy(appliedThemeId = id) }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, filteredThemes = filter(it.themes, query)) }
    }

    private fun filter(themes: List<Theme>, query: String): List<Theme> {
        if (query.isBlank()) return themes
        return themes.filter { it.name.contains(query, ignoreCase = true) }
    }

    fun selectTheme(theme: Theme?) {
        stopVoice()
        if (theme == null) {
            voiceJob?.cancel()
            _uiState.update { it.copy(selectedTheme = null, themeVoices = emptyList()) }
            return
        }
        _uiState.update { it.copy(selectedTheme = theme) }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            themeRepository.getThemeVoices(theme.id).collectLatest { voices ->
                _uiState.update { it.copy(themeVoices = voices) }
            }
        }
    }

    fun unlockTheme(themeId: String) {
        viewModelScope.launch { themeRepository.unlockTheme(themeId) }
    }

    fun applyTheme(themeId: String) {
        viewModelScope.launch { themeManager.setAppliedTheme(themeId) }
    }

    fun playVoice(assetId: String, audioUrl: String) {
        val st = _uiState.value
        if (st.currentlyPlayingAssetId == assetId && (st.isPlaying || st.isBuffering)) {
            stopVoice(); return
        }
        stopVoice()
        if (audioUrl.isBlank()) return
        _uiState.update { it.copy(currentlyPlayingAssetId = assetId, isBuffering = true, isPlaying = false) }
        try {
            mediaPlayer?.apply { reset(); setDataSource(audioUrl); prepareAsync() }
        } catch (e: Exception) {
            _uiState.update { it.copy(currentlyPlayingAssetId = null, isBuffering = false, isPlaying = false) }
        }
    }

    fun stopVoice() {
        if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        mediaPlayer?.reset()
        _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
    }

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
```

- [ ] **Step 14: `ui/shop/ShopScreen.kt` — 컴파일 통과용 최소 수정**

이 단계에서는 새 `GalleryUiState`/VM API에 맞춰 컴파일만 통과시킨다(비주얼 폴리싱은 Task 5). 아래로 교체:
- `Artist` import → `Theme` import
- `ShopArtistCard(artist=...)`의 `artist: Artist` 파라미터 타입/이름을 `theme: Theme`로, `viewModel.selectArtist` → `viewModel.selectTheme`
- `ArtistDetailSheetContent`의 `artist: Artist` → `theme: Theme`, `voiceAssets` = `uiState.themeVoices`, `onToggleFollow` 제거, 대신 `onUnlock`/`onApply` 사용
- `VoiceAssetRow`에서 구매 버튼(`onPurchaseClick`, "500 Coins"/"PURCHASED") 블록 삭제, 재생 프리뷰만 남김
- 시트 하단 버튼: `theme.isUnlocked`이면 "적용"(`viewModel.applyTheme(theme.id)`), 아니면 "무료로 받기"(`viewModel.unlockTheme(theme.id)`)

> 구체 UI는 Task 5에서 완성하므로, 이 단계는 최소한으로 컴파일만 통과하면 된다. 버튼 텍스트/스타일은 임시로 두어도 무방(단 코드/문자열 placeholder 금지 — 실제 동작하는 버튼으로 작성).

- [ ] **Step 15: 전체 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL. (에러 발생 시 위 단계에서 놓친 `Artist`/`getFollowedArtists`/`getAllPurchasedVoices`/`observeStreamerTheme` 잔재를 찾아 rename.)

- [ ] **Step 16: Commit**

```bash
git add app/src/main/java/com/nemuria/miya
git commit -m "refactor: 아티스트/구매 → 테마/개방 도메인 리네이밍"
```

---

### Task 4: 홈 화면 단일 테마화 (Pager 제거)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `ThemeManager.appliedThemeId`, `ThemeManager.currentMainImageUrl`
- Produces: 홈은 단일 미야 뷰. `HomeUiState`에서 `unlockedThemes`/`currentIndex`/`onPageChanged` 제거.

- [ ] **Step 1: `HomeViewModel.kt` 재작성 (단일 뷰)**

```kotlin
package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.ui.theme.ThemeManager
import com.nemuria.miya.util.DDayCalculator
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val mainImageUrl: String? = null,
    val daysSinceMeeting: Long = 0,
    val upcomingAnniversary: String = "생일",
    val daysToAnniversary: Long = 0,
    val vtuberName: String = "미야",
    val isStreamOnline: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    init {
        // 적용 테마의 메인 이미지 반영
        viewModelScope.launch {
            themeManager.currentMainImageUrl.collectLatest { url ->
                _uiState.update { it.copy(mainImageUrl = url) }
            }
        }
        // D-Day 계산 (기념일 데이터는 추후 themes 문서 연동; 현재는 고정 기준일)
        val today: LocalDate = dateTimeProvider.nowLocalDate()
        val meetingDate = LocalDate.of(2024, 1, 1)
        _uiState.update {
            it.copy(
                daysSinceMeeting = DDayCalculator.getDaysSince(meetingDate, today),
                daysToAnniversary = DDayCalculator.getDaysUntil(LocalDate.of(today.year, 10, 15), today),
            )
        }
    }
}
```

> 참고: `isStreamOnline`/기념일 실데이터화는 별도 로드맵(홈 실시간 상태). 여기서는 Pager 제거와 단일 뷰 구조만 확정한다.

- [ ] **Step 2: `HomeScreen.kt` 재작성 (Pager 제거, 단일 이미지)**

`HomeScreen`/`HomeContent`에서 `HorizontalPager`, `rememberPagerState`, `onPageChanged`, `settledPage` 관련 로직을 제거하고 단일 이미지 박스로 교체한다. import에서 `androidx.compose.foundation.pager.*` 제거. 비주얼 영역을 아래로 교체:

```kotlin
        // 1. 버튜버 비주얼 영역 (단일 이미지)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp),
        ) {
            if (uiState.mainImageUrl != null) {
                AsyncImage(
                    model = uiState.mainImageUrl,
                    contentDescription = "Miya Main Image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(colors.surfaceA))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.background.copy(alpha = 0.3f),
                                colors.background,
                            ),
                            startY = 450f,
                        ),
                    ),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).padding(bottom = 20.dp),
            ) {
                Text(text = uiState.vtuberName, style = MaterialTheme.typography.displayLarge, color = colors.primary)
                Text(
                    text = if (uiState.isStreamOnline) "● LIVE NOW" else "OFFLINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (uiState.isStreamOnline) Color.Red else colors.neutral,
                )
            }
        }
```

`HomeContent`의 `onPageChanged` 파라미터를 제거하고, `HomeScreen`의 `HomeContent(...)` 호출에서도 제거한다. Preview의 `HomeUiState(...)`에서 `followedArtists` 인자를 제거하고 `mainImageUrl = null`을 넣는다.

- [ ] **Step 3: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home
git commit -m "refactor: 홈 화면 단일 테마 뷰로 단순화 (Pager 제거)"
```

---

### Task 5: 테마 갤러리 UX 완성 (받기/적용/코드 숨김)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/components/BottomBar.kt`

**Interfaces:**
- Consumes: `ShopViewModel`(GalleryUiState, `unlockTheme`, `applyTheme`, `selectTheme`, `playVoice`)
- Produces: 갤러리 화면. code 미개방 테마는 `getVisibleThemesWithState`에서 이미 제외되어 안 보임.

- [ ] **Step 1: `ShopScreen.kt` — 갤러리 상세 시트 버튼 상태 완성**

`ArtistDetailSheetContent`(→ `ThemeDetailSheetContent`로 이름 변경 권장) 하단 버튼을 테마 상태별로 렌더한다. 적용 여부는 `uiState.appliedThemeId == theme.id`로 판정. 핵심 버튼 블록:

```kotlin
        val isApplied = appliedThemeId == theme.id
        when {
            !theme.isUnlocked -> {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.width(160.dp).height(40.dp).clickable { onUnlock(theme.id) },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("무료로 받기", color = colors.background, fontWeight = FontWeight.Bold)
                    }
                }
            }
            isApplied -> {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.width(160.dp).height(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("적용 중", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.width(160.dp).height(40.dp).clickable { onApply(theme.id) },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("적용", color = colors.background, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
```

`ThemeDetailSheetContent`의 시그니처를 `theme: Theme, voiceAssets: List<VoiceAsset>, appliedThemeId: String, playingAssetId, isBuffering, isPlaying, onUnlock: (String)->Unit, onApply: (String)->Unit, onPlayVoice: (String,String)->Unit`로 정리하고, `ShopScreen`의 시트 호출부에서 `appliedThemeId = uiState.appliedThemeId`, `onUnlock = { viewModel.unlockTheme(it) }`, `onApply = { viewModel.applyTheme(it) }`를 전달한다. 상단 헤더 문구 "새로운 스트리머와..." → "새로운 테마와 목소리를 찾아보세요." 로 교체. `VoiceAssetRow`는 재생 프리뷰 + 목소리 이름만(구매 버튼 없음).

- [ ] **Step 2: 라우트명 `shop` → `gallery` 정리 (선택적 명료화)**

`MainActivity.kt`의 `when (screen)`에서 `"shop" -> { ShopScreen() }`을 `"gallery" -> { com.nemuria.miya.ui.shop.ShopScreen() }`로 변경한다.

`BottomBar.kt`의 `items`/`labels`를 교체:
```kotlin
    val items = listOf("home", "gallery", "alarm", "profile")
    val labels = listOf("Home", "테마", "Alarm", "Profile")
```

`MainActivity.kt`의 하단바 노출 조건(`currentScreen != "schedule" && currentScreen != "login"`)은 그대로 두면 gallery에서도 바가 보인다(의도된 동작).

- [ ] **Step 3: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/nemuria/miya
git commit -m "feat: 테마 갤러리 받기/적용 UI 및 코드 테마 숨김"
```

---

### Task 6: 코드 입력 개방 화면

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/shop/CodeRedeemDialog.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`

**Interfaces:**
- Consumes: `ThemeRepository.redeemCode`
- Produces: 갤러리 우상단 "코드 입력" 진입점 → 다이얼로그. 성공 시 테마 개방(갤러리에 자동 등장).

- [ ] **Step 1: `ShopViewModel.kt`에 코드 상태/로직 추가**

`GalleryUiState`에 필드 추가:
```kotlin
    val showCodeDialog: Boolean = false,
    val codeInput: String = "",
    val codeError: String? = null,
    val codeRedeeming: Boolean = false,
    val codeSuccessThemeName: String? = null,
```

메서드 추가:
```kotlin
    fun openCodeDialog() { _uiState.update { it.copy(showCodeDialog = true, codeInput = "", codeError = null, codeSuccessThemeName = null) } }
    fun closeCodeDialog() { _uiState.update { it.copy(showCodeDialog = false) } }
    fun onCodeInputChange(v: String) { _uiState.update { it.copy(codeInput = v, codeError = null) } }

    fun submitCode() {
        val code = _uiState.value.codeInput.trim()
        if (code.isBlank()) { _uiState.update { it.copy(codeError = "코드를 입력해 주세요.") }; return }
        _uiState.update { it.copy(codeRedeeming = true, codeError = null) }
        viewModelScope.launch {
            val result = themeRepository.redeemCode(code)
            result.onSuccess { theme ->
                _uiState.update { it.copy(codeRedeeming = false, codeSuccessThemeName = theme.name) }
            }.onFailure { e ->
                _uiState.update { it.copy(codeRedeeming = false, codeError = e.message ?: "개방에 실패했습니다.") }
            }
        }
    }
```

- [ ] **Step 2: `CodeRedeemDialog.kt` 생성**

```kotlin
package com.nemuria.miya.ui.shop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nemuria.miya.ui.theme.MiyaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeRedeemDialog(
    codeInput: String,
    error: String?,
    redeeming: Boolean,
    successThemeName: String?,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceA) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("코드 입력", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceA, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                if (successThemeName != null) {
                    Text("'$successThemeName' 테마가 개방되었습니다!", color = colors.primary)
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = colors.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Box(Modifier.fillMaxSize().clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                            Text("확인", color = colors.background, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = onInputChange,
                        singleLine = true,
                        placeholder = { Text("코드를 입력하세요", color = colors.onSurfaceA.copy(alpha = 0.4f)) },
                        isError = error != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = colors.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Box(
                            Modifier.fillMaxSize().clickable(enabled = !redeeming) { onSubmit() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (redeeming) {
                                CircularProgressIndicator(color = colors.background, strokeWidth = 2.dp, modifier = Modifier.height(20.dp))
                            } else {
                                Text("개방하기", color = colors.background, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 3: `ShopScreen.kt`에 진입점 + 다이얼로그 연결**

갤러리 헤더 Row 우측에 "코드 입력" 아이콘 버튼을 추가한다(어떤 테마가 있는지 암시하지 않는 중립 문구):
```kotlin
            IconButton(onClick = { viewModel.openCodeDialog() }) {
                Icon(Icons.Default.Add, contentDescription = "코드 입력", tint = colors.primary)
            }
```
그리고 `Scaffold` 본문 끝에:
```kotlin
        if (uiState.showCodeDialog) {
            CodeRedeemDialog(
                codeInput = uiState.codeInput,
                error = uiState.codeError,
                redeeming = uiState.codeRedeeming,
                successThemeName = uiState.codeSuccessThemeName,
                onInputChange = viewModel::onCodeInputChange,
                onSubmit = viewModel::submitCode,
                onDismiss = viewModel::closeCodeDialog,
            )
        }
```
필요한 import(`IconButton`, `Icons.Default.Add`)를 추가한다.

- [ ] **Step 4: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/shop
git commit -m "feat: 코드 입력으로 한정 테마 개방 다이얼로그"
```

---

### Task 7: 미사용 Room 캐시 제거

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Entities.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Database.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `ArtistEntity`/`ArtistDao`/`VoiceAssetEntity`/`VoiceAssetDao` 제거. DB 버전 8.

- [ ] **Step 1: 미사용 엔티티 삭제 (`Entities.kt`)**

`Entities.kt`에서 `ArtistEntity`, `VoiceAssetEntity` data class 정의와 관련 주석 블록(`// 아티스트 & 보이스 엔티티 ...`)을 삭제한다. `AlarmEntity`, `StreamScheduleEntity`, `DDayEntity`, `MiyaTypeConverters`는 유지한다.

> 확인: 이 두 엔티티가 다른 곳에서 참조되지 않는지 `grep -rn "ArtistEntity\|VoiceAssetEntity" app/src`로 확인 후 삭제. Task 3에서 `VoiceRepositoryImpl`의 참조는 이미 제거됨.

- [ ] **Step 2: DAO/엔티티 등록 제거 및 버전 bump (`Database.kt`)**

`ArtistDao`, `VoiceAssetDao` 인터페이스 정의와 그 위 주석 블록을 삭제한다. `@Database`의 `entities`에서 `ArtistEntity::class`, `VoiceAssetEntity::class`를 제거하고 `version = 7`을 `version = 8`로 올린다. `abstract fun artistDao()`, `abstract fun voiceAssetDao()`를 삭제한다.

수정 후 `@Database` 블록:
```kotlin
@Database(
    entities = [
        AlarmEntity::class,
        DDayEntity::class,
        StreamScheduleEntity::class,
    ],
    version = 8,
    exportSchema = false,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
}
```

- [ ] **Step 3: DI provider 제거 (`DatabaseModule.kt`)**

`provideArtistDao`, `provideVoiceAssetDao` provider와 관련 import(`ArtistDao`, `VoiceAssetDao`)를 삭제한다.

- [ ] **Step 4: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL. (실패 시 삭제한 DAO/Entity의 잔여 참조를 grep으로 찾아 제거.)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/data/local app/src/main/java/com/nemuria/miya/di
git commit -m "chore: 미사용 Room 아티스트/보이스 캐시 제거 (DB v8)"
```

---

### Task 8: 전체 빌드 및 수동 시나리오 검증

**Files:** 없음 (검증 전용)

- [ ] **Step 1: 전체 디버그 빌드**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: 시드 스크립트 실행 (실제 데이터 준비)**

`scripts/README.md`대로 서비스 계정 키 배치 + `seed-data.json`의 `REPLACE_ME` URL 교체 후:
```bash
cd scripts && npm install && npm run seed
```
Expected: `Seeded N themes, M voices, K codes.`

- [ ] **Step 3: 수동 시나리오 (기기/에뮬레이터)**

`google-services.json`이 `app/`에 있어야 Firebase가 동작한다(없으면 앱 로그인 단계에서 실패). 아래를 순서대로 확인:
1. 신규 유저 로그인 → 홈에 기본 테마(미야) 표시.
2. 알람 추가 → 목소리 선택 목록에 기본 테마 목소리가 보이고 선택·저장 → 알람 발동 시 해당 목소리 재생.
3. 갤러리 → free 테마 "무료로 받기" → "적용" → 홈/색상 변경 확인.
4. 알람 편집 → 방금 받은 테마의 목소리가 (적용 테마와 무관하게) 선택 목록에 보임.
5. 갤러리에 `code` 테마(miya_secret_gift)가 **안 보이는지** 확인 → 우상단 코드 입력 → `MIYA-SECRET-2026` → 개방 성공 → 갤러리에 등장.

- [ ] **Step 4: 최종 커밋 (필요 시 문서 갱신)**

README/GEMINI의 기능 설명이 실제와 어긋나면 이 시점에 정리 후 커밋. 없으면 스킵.
