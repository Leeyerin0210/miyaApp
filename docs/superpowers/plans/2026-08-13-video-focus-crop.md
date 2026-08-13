# 영상 알람 초점 크롭과 30초 자르기 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 가로 영상이 찌그러지지 않게 초점 기준으로 잘라 채우고, 30초 넘는 영상은 업로드 시점에 실제로 잘라서 올린다.

**Architecture:** 어드민이 영상마다 초점 한 점(`focusX`/`focusY`, 0~1 비율)을 찍어 Firestore에 저장한다. 앱은 영상을 받을 때 그 값을 `.enc` 옆 `.meta` 사이드카에 함께 적어 두고, 알람 시점에 네트워크 없이 읽어 `SurfaceView`를 화면보다 크게 배치한 뒤 부모가 잘라낸다. 30초 초과 영상은 어드민에서 `ffmpeg.wasm` 스트림 복사로 잘라 올리므로, 앱에 올라오는 파일은 항상 30초 이하다.

**Tech Stack:** Kotlin / Jetpack Compose / MediaPlayer + SurfaceView (앱), React 19 + TypeScript + Vite (어드민), `@ffmpeg/ffmpeg` 단일 스레드 (자르기), JUnit4 (앱 테스트), vitest (어드민 테스트)

## Global Constraints

- **설계 문서:** `docs/superpowers/specs/2026-08-13-video-focus-crop-design.md`. 어긋나면 스펙이 기준이다.
- **주석과 커밋 메시지는 한국어.** 기존 코드 스타일을 따른다 — 무엇을 하는지가 아니라 **왜 그런지**를 적는다.
- **커밋 메시지 형식:** `<type>: <한국어 현재형 서술>` (예: `feat: 영상을 초점 기준으로 잘라 채운다`). 본문 끝에 `Co-Authored-By: Claude Opus 5 <noreply@anthropic.com>`.
- **minSdk 26**, compileSdk/targetSdk 36. 버전 분기가 필요 없다.
- **`VideoAlarmLimits.MAX_DURATION_SEC = 30`과 `MAX_BYTES = 20MB`는 바꾸지 않는다.** 어드민이 30초 이하로 잘라 올리므로 기존 검사가 그대로 유효하다.
- **`VideoRepositoryImpl.kt:104-110`(길이 거부), `AlarmVideoSection.kt:106`(안내 문구), `VideoAlarmLimitsTest`를 수정하지 않는다.** 이 셋을 건드리려는 충동이 들면 스펙의 "자르기로 바꾸면서 없어진 것"을 다시 읽을 것.
- **초점 기본값은 `0.5, 0.5`.** 필드·파일이 없거나 깨졌을 때 항상 이 값으로 떨어진다. 백필하지 않는다.
- **가늠자 비율은 9:22** (펼친 플립). 이름 붙인 상수 하나로 둔다.
- **앱 테스트 실행:** `./gradlew :app:testDebugUnitTest`
- **어드민 테스트 실행:** `admin` 디렉토리에서 `npm test`
- **어드민 타입 검사:** `admin` 디렉토리에서 `npm run build`

## File Structure

**앱 (새로 만듦)**

| 파일 | 책임 |
|---|---|
| `app/src/main/java/com/nemuria/miya/ui/alarm/VideoCrop.kt` | cover 배치 계산. 안드로이드 의존 없는 순수 함수 |
| `app/src/main/java/com/nemuria/miya/domain/model/VideoPlaybackMeta.kt` | `.meta` 직렬화·파싱. 순수 함수 |
| `app/src/test/java/com/nemuria/miya/ui/alarm/VideoCropTest.kt` | 배치 계산 테스트 |
| `app/src/test/java/com/nemuria/miya/domain/model/VideoPlaybackMetaTest.kt` | `.meta` 파싱 테스트 |

**앱 (수정)**

| 파일 | 무엇을 |
|---|---|
| `domain/model/Models.kt:112-119` | `VideoAsset`에 `focusX`·`focusY` 추가 |
| `domain/repository/VideoRepository.kt` | `getVideoPlayback` 추가 |
| `data/repository/VideoRepositoryImpl.kt` | 문서 매핑, `.meta` 쓰기·읽기·갱신, `.enc`와 함께 삭제 |
| `ui/alarm/AlarmVideoPlayer.kt` | 초점을 받아 크롭 배치 |
| `ui/alarm/AlarmActivity.kt` | 초점을 읽어 플레이어에 전달 |
| `app/src/main/AndroidManifest.xml:49-54` | `configChanges` |

**어드민 (새로 만듦)**

| 파일 | 책임 |
|---|---|
| `admin/src/videoFocus.ts` | 초점 좌표 변환·가늠자 계산·자르기 판정. 순수 함수 |
| `admin/src/videoFocus.test.ts` | 위 테스트 |
| `admin/src/videoTrim.ts` | `ffmpeg.wasm` 자르기. 브라우저 전용 |
| `admin/src/components/VideoFocusModal.tsx` | 초점 편집 모달 |
| `admin/src/components/VideoTrimModal.tsx` | 시작 지점 선택 모달 |

**어드민 (수정)**

| 파일 | 무엇을 |
|---|---|
| `admin/src/components/VideoUploader.tsx` | 30초 초과 시 자르기 경유 |
| `admin/src/themes/ThemeEditPage.tsx` | `VideoDoc`에 초점 필드, `[편집]` 버튼, 모달 연결 |
| `admin/src/index.css` | 모달 스타일 |

**문서**

| 파일 | 무엇을 |
|---|---|
| `docs/DEVICE-QA.md` | T11~T13 추가 |

---

### Task 1: 크롭 배치 계산

앱에서 가장 안쪽 조각이다. 안드로이드 의존이 없어 JVM 테스트로 완전히 고정된다.

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/alarm/VideoCrop.kt`
- Test: `app/src/test/java/com/nemuria/miya/ui/alarm/VideoCropTest.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `data class VideoPlacement(val width: Int, val height: Int, val offsetX: Int, val offsetY: Int)`, `fun placeVideo(videoWidth: Int, videoHeight: Int, screenWidth: Int, screenHeight: Int, focusX: Float, focusY: Float): VideoPlacement`

- [ ] **Step 1: 실패하는 테스트를 쓴다**

`app/src/test/java/com/nemuria/miya/ui/alarm/VideoCropTest.kt`:

```kotlin
package com.nemuria.miya.ui.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoCropTest {

    @Test
    fun `가로 영상을 세로 화면에 채우면 좌우가 잘린다`() {
        // 1600×800(2:1) 영상을 400×800(1:2) 화면에. 세로를 맞추면 배율 1.0.
        val placement = placeVideo(1600, 800, 400, 800, 0.5f, 0.5f)

        assertEquals(1600, placement.width)
        assertEquals(800, placement.height)
        // 초점(폭의 절반=800)이 화면 중앙(200)에 오도록 밀면 -600.
        assertEquals(-600, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `초점을 왼쪽 끝에 찍어도 왼쪽에 여백이 생기지 않는다`() {
        val placement = placeVideo(1600, 800, 400, 800, 0f, 0.5f)

        // 초점을 그대로 중앙에 두면 offsetX가 +200이 되어 왼쪽이 비어 버린다.
        // 0으로 밀어붙여 화면을 계속 덮는다.
        assertEquals(0, placement.offsetX)
    }

    @Test
    fun `초점을 오른쪽 끝에 찍어도 오른쪽에 여백이 생기지 않는다`() {
        val placement = placeVideo(1600, 800, 400, 800, 1f, 0.5f)

        // 표시폭 1600, 화면폭 400이므로 가장 왼쪽으로 밀 수 있는 값은 -1200.
        assertEquals(-1200, placement.offsetX)
    }

    @Test
    fun `초점을 옮기면 그만큼 따라 움직인다`() {
        val placement = placeVideo(1600, 800, 400, 800, 0.25f, 0.5f)

        // 초점 위치 = 0.25 × 1600 = 400. 화면 중앙 200에 오려면 -200.
        assertEquals(-200, placement.offsetX)
    }

    @Test
    fun `세로 영상을 가로 화면에 채우면 위아래가 잘린다`() {
        // 펼친 폴드(4:3에 가까운 800×600)에 세로 영상.
        val placement = placeVideo(800, 1600, 800, 600, 0.5f, 0.5f)

        assertEquals(800, placement.width)
        assertEquals(1600, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(-500, placement.offsetY)
    }

    @Test
    fun `비율이 같으면 밀지 않는다`() {
        val placement = placeVideo(800, 1600, 400, 800, 0.5f, 0.5f)

        assertEquals(400, placement.width)
        assertEquals(800, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `영상 크기를 모르면 화면을 그대로 채운다`() {
        // MediaPlayer가 아직 크기를 알려 주지 않은 상태. 크롭을 포기하고
        // 재생을 지킨다 — 알람이 안 울리는 것이 최악이다.
        val placement = placeVideo(0, 0, 400, 800, 0.5f, 0.5f)

        assertEquals(400, placement.width)
        assertEquals(800, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `범위를 벗어난 초점은 범위 안으로 당긴다`() {
        val low = placeVideo(1600, 800, 400, 800, -3f, 0.5f)
        val high = placeVideo(1600, 800, 400, 800, 4f, 0.5f)

        assertEquals(placeVideo(1600, 800, 400, 800, 0f, 0.5f).offsetX, low.offsetX)
        assertEquals(placeVideo(1600, 800, 400, 800, 1f, 0.5f).offsetX, high.offsetX)
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인한다**

실행: `./gradlew :app:testDebugUnitTest --tests "*VideoCropTest*"`
예상: 컴파일 실패 — `placeVideo` / `VideoPlacement` 를 찾을 수 없다

- [ ] **Step 3: 최소 구현을 쓴다**

`app/src/main/java/com/nemuria/miya/ui/alarm/VideoCrop.kt`:

```kotlin
package com.nemuria.miya.ui.alarm

/**
 * 영상을 화면에 놓는 자리. 모두 픽셀이다.
 *
 * [offsetX]·[offsetY]는 화면 좌상단 기준으로 밀 거리이며 0 이하다 —
 * 영상이 화면보다 크고, 밀어서 어느 부분을 보일지 정하기 때문이다.
 */
data class VideoPlacement(
    val width: Int,
    val height: Int,
    val offsetX: Int,
    val offsetY: Int,
)

/**
 * 영상을 화면에 꽉 채우되(cover) 초점이 가능한 한 중앙에 오도록 놓는다.
 *
 * 늘리지 않는다. 종횡비를 지킨 채 화면을 덮을 만큼 키우고, 넘치는 부분은
 * 호출자가 잘라낸다. 어느 부분이 남을지를 초점이 정한다.
 *
 * 초점은 "가능한 한 중앙에"이지 "무조건 중앙"이 아니다. 가장자리에 찍힌
 * 초점을 곧이곧대로 중앙에 두면 반대쪽에 검은 여백이 생기므로, 화면을 계속
 * 덮는 범위 안으로 당긴다.
 *
 * 영상 크기를 아직 모르면(0 이하) 화면을 그대로 채운다. 크롭을 포기하더라도
 * 재생은 지킨다 — 알람이 조용히 지나가는 것이 최악이다.
 */
fun placeVideo(
    videoWidth: Int,
    videoHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
    focusX: Float,
    focusY: Float,
): VideoPlacement {
    if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
        return VideoPlacement(screenWidth, screenHeight, 0, 0)
    }

    val scale = maxOf(
        screenWidth.toFloat() / videoWidth,
        screenHeight.toFloat() / videoHeight,
    )
    val width = Math.round(videoWidth * scale)
    val height = Math.round(videoHeight * scale)

    return VideoPlacement(
        width = width,
        height = height,
        offsetX = offsetFor(screenWidth, width, focusX),
        offsetY = offsetFor(screenHeight, height, focusY),
    )
}

/**
 * 한 축의 밀 거리.
 *
 * 최솟값을 [minOf]로 한 번 더 감싸는 이유는 반올림 때문이다. 표시 크기가
 * 화면과 같아지는 경계에서 1픽셀 모자라면 범위가 뒤집혀 [coerceIn]이 던진다.
 */
private fun offsetFor(screenSize: Int, displaySize: Int, focus: Float): Int {
    val centered = Math.round(screenSize / 2f - focus.coerceIn(0f, 1f) * displaySize)
    return centered.coerceIn(minOf(screenSize - displaySize, 0), 0)
}
```

- [ ] **Step 4: 테스트가 통과하는지 확인한다**

실행: `./gradlew :app:testDebugUnitTest --tests "*VideoCropTest*"`
예상: PASS (8개)

- [ ] **Step 5: 커밋한다**

```bash
git add app/src/main/java/com/nemuria/miya/ui/alarm/VideoCrop.kt app/src/test/java/com/nemuria/miya/ui/alarm/VideoCropTest.kt
git commit -m "feat: 영상을 초점 기준으로 화면에 채우는 배치를 계산한다"
```

---

### Task 2: `.meta` 사이드카 직렬화

알람 시점에는 네트워크가 없다. 초점을 기기에 적어 두는 형식을 먼저 고정한다.

`VideoAlarmLimits.kt`와 같이 `domain/model`에 둔다. `VideoRepository`(도메인)가 이 타입을 쓰므로 데이터 레이어에 두면 의존이 역전된다.

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/domain/model/VideoPlaybackMeta.kt`
- Test: `app/src/test/java/com/nemuria/miya/domain/model/VideoPlaybackMetaTest.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `data class VideoPlayback(val focusX: Float, val focusY: Float)`, `val DEFAULT_PLAYBACK: VideoPlayback`, `fun formatPlaybackMeta(playback: VideoPlayback): String`, `fun parsePlaybackMeta(raw: String?): VideoPlayback`

- [ ] **Step 1: 실패하는 테스트를 쓴다**

`app/src/test/java/com/nemuria/miya/domain/model/VideoPlaybackMetaTest.kt`:

```kotlin
package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPlaybackMetaTest {

    @Test
    fun `쓴 값을 그대로 읽는다`() {
        val playback = VideoPlayback(0.42f, 0.31f)

        assertEquals(playback, parsePlaybackMeta(formatPlaybackMeta(playback)))
    }

    @Test
    fun `파일이 없으면 가운데다`() {
        // 이 기능이 생기기 전에 받아 둔 영상. 백필하지 않고 기본값으로 읽는다.
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta(null))
    }

    @Test
    fun `빈 문자열도 가운데다`() {
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta(""))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("   "))
    }

    @Test
    fun `깨진 내용은 가운데로 떨어진다`() {
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("이건 숫자가 아니다"))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("0.5"))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("0.5,"))
    }

    @Test
    fun `범위를 벗어난 값은 범위 안으로 당긴다`() {
        assertEquals(VideoPlayback(0f, 1f), parsePlaybackMeta("-2,7"))
    }

    @Test
    fun `앞뒤 공백과 줄바꿈을 견딘다`() {
        assertEquals(VideoPlayback(0.25f, 0.75f), parsePlaybackMeta(" 0.25 , 0.75 \n"))
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인한다**

실행: `./gradlew :app:testDebugUnitTest --tests "*VideoPlaybackMetaTest*"`
예상: 컴파일 실패 — `VideoPlayback` / `parsePlaybackMeta` 를 찾을 수 없다

- [ ] **Step 3: 최소 구현을 쓴다**

`app/src/main/java/com/nemuria/miya/domain/model/VideoPlaybackMeta.kt`:

```kotlin
package com.nemuria.miya.domain.model

/**
 * 재생에 필요한 값. 문서가 아니라 기기에서 읽는다.
 *
 * 알람이 울릴 때 AlarmActivity는 Firestore를 보지 않는다. 영상을 미리 받아
 * 두는 이유가 그것이므로, 초점도 파일 옆에 함께 적어 두어야 한다.
 */
data class VideoPlayback(val focusX: Float, val focusY: Float)

/** 초점을 모를 때는 가운데. 이 기능이 생기기 전에 받아 둔 영상이 여기로 온다. */
val DEFAULT_PLAYBACK = VideoPlayback(0.5f, 0.5f)

/**
 * `.meta` 파일 내용을 만든다.
 *
 * 값이 둘뿐이라 JSON을 쓰지 않는다. 쉼표로 나눈 한 줄이면 충분하고,
 * 파싱 실패가 곧 기본값이라 형식이 틀려도 알람은 계속 울린다.
 */
fun formatPlaybackMeta(playback: VideoPlayback): String =
    "${playback.focusX},${playback.focusY}"

/**
 * `.meta` 파일 내용을 읽는다. 어떤 이유로든 읽지 못하면 [DEFAULT_PLAYBACK].
 *
 * 던지지 않는다. 이 값은 알람이 울리는 길목에서 쓰이므로, 깨진 파일 하나가
 * 알람을 막아서는 안 된다.
 */
fun parsePlaybackMeta(raw: String?): VideoPlayback {
    val parts = raw?.split(",") ?: return DEFAULT_PLAYBACK
    if (parts.size != 2) return DEFAULT_PLAYBACK

    val x = parts[0].trim().toFloatOrNull() ?: return DEFAULT_PLAYBACK
    val y = parts[1].trim().toFloatOrNull() ?: return DEFAULT_PLAYBACK

    return VideoPlayback(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}
```

- [ ] **Step 4: 테스트가 통과하는지 확인한다**

실행: `./gradlew :app:testDebugUnitTest --tests "*VideoPlaybackMetaTest*"`
예상: PASS (6개)

- [ ] **Step 5: 커밋한다**

```bash
git add app/src/main/java/com/nemuria/miya/domain/model/VideoPlaybackMeta.kt app/src/test/java/com/nemuria/miya/domain/model/VideoPlaybackMetaTest.kt
git commit -m "feat: 영상 초점을 기기에 적어 두는 형식을 정한다"
```

---

### Task 3: 저장소가 초점을 읽고 쓰게 한다

문서에서 초점을 읽어 `VideoAsset`에 싣고, `.enc`를 쓸 때 `.meta`도 쓰고, 목록을 볼 때마다 갱신한다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt:112-119`
- Modify: `app/src/main/java/com/nemuria/miya/domain/repository/VideoRepository.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/VideoRepositoryImpl.kt`

**Interfaces:**
- Consumes: Task 2의 `VideoPlayback`, `DEFAULT_PLAYBACK`, `formatPlaybackMeta`, `parsePlaybackMeta`
- Produces: `VideoAsset.focusX: Float`, `VideoAsset.focusY: Float` (기본 `0.5f`), `suspend fun VideoRepository.getVideoPlayback(videoId: String): VideoPlayback`

- [ ] **Step 1: `VideoAsset`에 초점을 더한다**

`Models.kt`의 `VideoAsset`을 바꾼다:

```kotlin
/** 알람이 울릴 때 전체화면으로 재생되는 영상. 목소리와 같은 방식으로 암호화 보관된다. */
data class VideoAsset(
    val id: String,
    val themeId: String,
    val name: String,
    val videoUrl: String,
    val durationSec: Int,
    /** 화면에 채울 때 가운데에 둘 지점. 영상 크기 기준 0~1 비율. */
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val isDownloaded: Boolean = false,
)
```

- [ ] **Step 2: 저장소 인터페이스에 조회를 더한다**

`domain/repository/VideoRepository.kt`에 추가한다. `import com.nemuria.miya.domain.model.VideoPlayback` 이 필요하다:

```kotlin
    /**
     * 재생에 필요한 값을 기기에서 읽는다.
     *
     * 알람 시점에는 네트워크가 없다고 봐야 하므로 Firestore를 보지 않는다.
     * 적어 둔 것이 없으면 가운데로 떨어진다.
     */
    suspend fun getVideoPlayback(videoId: String): VideoPlayback
```

- [ ] **Step 3: 구현을 채운다**

`VideoRepositoryImpl.kt`를 네 군데 고친다.

**(1) 문서 매핑** — `videosForThemes` 안의 `VideoAsset(...)` 에 두 줄을 더한다:

```kotlin
                        durationSec = (doc.getLong("durationSec") ?: 0L).toInt(),
                        focusX = (doc.getDouble("focusX") ?: 0.5).toFloat(),
                        focusY = (doc.getDouble("focusY") ?: 0.5).toFloat(),
                        isDownloaded = File(videoDir, "${doc.id}.enc").exists(),
```

**(2) `.meta` 파일 헬퍼** — `videoDir` 아래에 더한다:

```kotlin
    private fun metaFile(videoId: String) = File(videoDir, "$videoId.meta")

    /** 초점을 파일 옆에 적어 둔다. 실패해도 재생을 막지 않는다 — 가운데로 떨어질 뿐이다. */
    private fun writeMeta(video: VideoAsset) {
        runCatching {
            metaFile(video.id).writeText(
                formatPlaybackMeta(VideoPlayback(video.focusX, video.focusY)),
            )
        }
    }
```

**(3) 다운로드와 삭제** — `downloadAndStoreVideo`에서 성공 직전에 `.meta`를 쓰고, `.enc`를 지우는 두 자리에서 `.meta`도 지운다:

```kotlin
                if (!VideoAlarmLimits.isSizeAllowed(encryptedFile.length())) {
                    encryptedFile.delete()
                    metaFile(video.id).delete()
                    return@withContext Result.failure(
                        IllegalArgumentException("영상이 너무 큽니다 (최대 20MB)."),
                    )
                }
                writeMeta(video)
                Result.success(Unit)
            } catch (e: Exception) {
                encryptedFile.delete()
                metaFile(video.id).delete()
                Result.failure(e)
            }
```

`.enc`가 이미 있어 일찍 반환하는 자리(`if (encryptedFile.exists())`)에서도 `.meta`를 맞춰 둔다:

```kotlin
            val encryptedFile = File(videoDir, "${video.id}.enc")
            if (encryptedFile.exists()) {
                // 파일은 그대로여도 초점은 그사이 바뀌었을 수 있다.
                writeMeta(video)
                return@withContext Result.success(Unit)
            }
```

**(4) 조회와 갱신** — 클래스 끝에 조회를 더하고, 공유 흐름에 갱신을 얹는다:

```kotlin
    override suspend fun getVideoPlayback(videoId: String): VideoPlayback =
        withContext(Dispatchers.IO) {
            parsePlaybackMeta(runCatching { metaFile(videoId).readText() }.getOrNull())
        }
```

`accessibleVideosShared`의 `shareIn` 앞에 `onEach`를 넣는다:

```kotlin
        }.onEach { videos ->
            // 미야가 초점을 고쳐도 이미 받아 둔 기기에는 옛 값이 남는다. 목록을
            // 보는 김에 맞춰 둔다 — 이미 도는 구독이라 조회가 늘지 않는다.
            withContext(Dispatchers.IO) {
                videos.filter { it.isDownloaded }.forEach { writeMeta(it) }
            }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
```

`kotlinx.coroutines.flow.onEach`와 `com.nemuria.miya.domain.model.VideoPlayback`·`formatPlaybackMeta`·`parsePlaybackMeta` import를 더한다.

- [ ] **Step 4: 컴파일과 기존 테스트를 확인한다**

실행: `./gradlew :app:testDebugUnitTest`
예상: PASS. `VideoAlarmLimitsTest`를 포함해 기존 테스트가 하나도 깨지지 않아야 한다 — 깨졌다면 30초 상한을 건드린 것이므로 되돌린다.

- [ ] **Step 5: 커밋한다**

```bash
git add app/src/main/java/com/nemuria/miya/domain/model/Models.kt app/src/main/java/com/nemuria/miya/domain/repository/VideoRepository.kt app/src/main/java/com/nemuria/miya/data/repository/VideoRepositoryImpl.kt
git commit -m "feat: 영상 초점을 문서에서 읽어 기기에 적어 둔다"
```

---

### Task 4: 알람 화면이 초점대로 잘라 채운다

앱 쪽 눈에 보이는 변화다. 여기까지 하면 찌그러짐이 사라진다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmVideoPlayer.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmActivity.kt:109-130`
- Modify: `app/src/main/AndroidManifest.xml:49-54`

**Interfaces:**
- Consumes: Task 1의 `placeVideo`·`VideoPlacement`, Task 2의 `VideoPlayback`·`DEFAULT_PLAYBACK`, Task 3의 `getVideoPlayback`
- Produces: `AlarmVideoPlayer(videoBytes, playback, onStarted, onFailed, modifier)` — 세 번째가 아니라 **두 번째** 인자로 `playback: VideoPlayback`이 들어간다

- [ ] **Step 1: 플레이어가 초점을 받아 배치하게 고친다**

`AlarmVideoPlayer.kt` 전체를 아래로 바꾼다:

```kotlin
package com.nemuria.miya.ui.alarm

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.nemuria.miya.domain.model.VideoPlayback

/**
 * 복호화된 영상 바이트를 전체화면으로 재생한다.
 *
 * 소리도 여기서 함께 난다 — 서비스가 오디오를, 화면이 영상을 따로 재생하면
 * 두 플레이어가 어긋나 입모양이 맞지 않기 때문이다. 대신 화면이 뜨지 않는
 * 경우를 서비스의 [com.nemuria.miya.service.VideoPlaybackWatchdog]가 감시한다.
 *
 * 영상은 늘리지 않는다. 종횡비를 지킨 채 화면을 덮을 만큼 키우고 넘치는 부분을
 * 잘라내며, 어느 부분이 남을지를 [playback]의 초점이 정한다. 화면 크기가 바뀌면
 * (접기·펴기·회전) 다시 계산되므로 폴더블에서도 비율이 맞는다.
 *
 * 재생이 시작되면 [onStarted], 어떤 이유로든 실패하면 [onFailed]를 부른다.
 * 호출자는 이를 서비스에 전달해야 한다.
 */
@Composable
fun AlarmVideoPlayer(
    videoBytes: ByteArray,
    playback: VideoPlayback,
    onStarted: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var screenSize by remember { mutableStateOf(0 to 0) }
    var videoSize by remember { mutableStateOf(0 to 0) }

    val placement = placeVideo(
        videoWidth = videoSize.first,
        videoHeight = videoSize.second,
        screenWidth = screenSize.first,
        screenHeight = screenSize.second,
        focusX = playback.focusX,
        focusY = playback.focusY,
    )

    // 계산은 픽셀로 하고 배치 직전에 한 번만 Dp로 옮긴다. 중간에 단위를 섞으면
    // 밀도가 다른 기기에서 어긋난다.
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { screenSize = it.width to it.height },
    ) {
        AndroidView(
            modifier = with(density) {
                Modifier
                    .requiredSize(placement.width.toDp(), placement.height.toDp())
                    .offset(placement.offsetX.toDp(), placement.offsetY.toDp())
            },
            factory = { context ->
                SurfaceView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    holder.addCallback(
                        object : SurfaceHolder.Callback {
                            private var player: MediaPlayer? = null

                            override fun surfaceCreated(holder: SurfaceHolder) {
                                player = runCatching {
                                    MediaPlayer().apply {
                                        setAudioAttributes(
                                            AudioAttributes.Builder()
                                                .setUsage(AudioAttributes.USAGE_ALARM)
                                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                                .build(),
                                        )
                                        setDataSource(ByteArrayMediaDataSource(videoBytes))
                                        setDisplay(holder)
                                        // 파일 자체가 30초 이하라 전체 반복이 곧 원하는 동작이다.
                                        isLooping = true
                                        setOnVideoSizeChangedListener { _, width, height ->
                                            videoSize = width to height
                                        }
                                        setOnPreparedListener {
                                            it.start()
                                            onStarted()
                                        }
                                        setOnErrorListener { _, _, _ ->
                                            onFailed()
                                            true
                                        }
                                        prepareAsync()
                                    }
                                }.getOrElse {
                                    onFailed()
                                    null
                                }
                            }

                            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) = Unit

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                player?.runCatching {
                                    if (isPlaying) stop()
                                    release()
                                }
                                player = null
                            }
                        },
                    )
                }
            },
        )
    }
}
```

- [ ] **Step 2: 알람 화면이 초점을 읽어 넘기게 한다**

`AlarmActivity.kt`에서 `videoBytes`를 선언하는 자리 옆에 초점을 더한다:

```kotlin
                var videoBytes by remember { mutableStateOf<ByteArray?>(null) }
                var videoPlayback by remember { mutableStateOf(DEFAULT_PLAYBACK) }
                var videoRejected by remember { mutableStateOf(false) }
```

`LaunchedEffect(videoId)` 안에서 바이트를 얻은 뒤 초점도 읽는다:

```kotlin
                    } else {
                        videoPlayback = videoRepository.getVideoPlayback(videoId)
                        videoBytes = bytes
                    }
```

`AlarmVideoPlayer`를 부르는 자리에 `playback`을 넘긴다:

```kotlin
                    AlarmVideoPlayer(
                        videoBytes = bytes,
                        playback = videoPlayback,
                        onStarted = { ... },
                        onFailed = { ... },
                    )
```

`import com.nemuria.miya.domain.model.DEFAULT_PLAYBACK` 를 더한다. 기존 호출부의 인자 이름과 순서는 그대로 두고 `playback`만 끼워 넣는다.

- [ ] **Step 3: 접고 펴도 액티비티가 살아 있게 한다**

`AndroidManifest.xml`의 `AlarmActivity`에 한 줄을 더한다:

```xml
        <activity
            android:name=".ui.alarm.AlarmActivity"
            android:exported="false"
            android:showWhenLocked="true"
            android:turnScreenOn="true"
            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation"
            android:launchMode="singleInstance" />
```

- [ ] **Step 4: 빌드와 테스트를 확인한다**

실행: `./gradlew :app:assembleDebug :app:testDebugUnitTest`
예상: BUILD SUCCESSFUL, 테스트 전부 PASS

- [ ] **Step 5: 커밋한다**

```bash
git add app/src/main/java/com/nemuria/miya/ui/alarm/AlarmVideoPlayer.kt app/src/main/java/com/nemuria/miya/ui/alarm/AlarmActivity.kt app/src/main/AndroidManifest.xml
git commit -m "feat: 알람 영상을 늘리지 않고 초점 기준으로 잘라 채운다"
```

---

### Task 5: 어드민 초점 계산

어드민 쪽 가장 안쪽 조각. `imageResize.ts`처럼 판정만 순수 함수로 떼어 테스트한다.

**Files:**
- Create: `admin/src/videoFocus.ts`
- Test: `admin/src/videoFocus.test.ts`

**Interfaces:**
- Consumes: 없음
- Produces: `NARROWEST_ASPECT: number`, `MAX_DURATION_SEC: number`, `interface Focus { x: number; y: number }`, `interface Rect { x: number; y: number; width: number; height: number }`, `fun toFocus(clickX, clickY, elementWidth, elementHeight): Focus`, `fun guideRect(videoWidth, videoHeight, focus): Rect`, `fun needsTrim(durationSec): boolean`, `fun maxTrimStartSec(durationSec): number`

- [ ] **Step 1: 실패하는 테스트를 쓴다**

`admin/src/videoFocus.test.ts`:

```typescript
import { describe, expect, test } from 'vitest'
import {
  guideRect,
  maxTrimStartSec,
  needsTrim,
  toFocus,
  MAX_DURATION_SEC,
  NARROWEST_ASPECT,
} from './videoFocus'

describe('toFocus', () => {
  test('클릭 좌표를 0~1 비율로 옮긴다', () => {
    expect(toFocus(100, 50, 400, 200)).toEqual({ x: 0.25, y: 0.25 })
  })

  test('가운데는 0.5다', () => {
    expect(toFocus(200, 100, 400, 200)).toEqual({ x: 0.5, y: 0.5 })
  })

  test('요소 밖을 클릭해도 범위 안으로 당긴다', () => {
    expect(toFocus(-40, 300, 400, 200)).toEqual({ x: 0, y: 1 })
  })

  test('크기가 0이면 가운데로 떨어진다', () => {
    // 아직 렌더되지 않은 요소. 0으로 나누지 않는다.
    expect(toFocus(10, 10, 0, 0)).toEqual({ x: 0.5, y: 0.5 })
  })
})

describe('guideRect', () => {
  test('가로 영상에서는 세로 전체를 쓰고 좌우가 좁아진다', () => {
    // 1600×800 영상에 9:22 창. 높이 800을 다 쓰면 폭은 800×(9/22) = 327.27.
    const rect = guideRect(1600, 800, { x: 0.5, y: 0.5 })

    expect(rect.height).toBe(800)
    expect(rect.width).toBeCloseTo(327.27, 1)
    // 가운데 초점이면 좌우가 같게 남는다.
    expect(rect.x).toBeCloseTo((1600 - 327.27) / 2, 1)
    expect(rect.y).toBe(0)
  })

  test('초점을 왼쪽 끝에 찍으면 창이 왼쪽에 붙는다', () => {
    const rect = guideRect(1600, 800, { x: 0, y: 0.5 })

    expect(rect.x).toBe(0)
  })

  test('초점을 오른쪽 끝에 찍으면 창이 오른쪽에 붙는다', () => {
    const rect = guideRect(1600, 800, { x: 1, y: 0.5 })

    expect(rect.x).toBeCloseTo(1600 - 327.27, 1)
  })

  test('영상이 창보다 세로로 길면 폭 전체를 쓰고 위아래가 좁아진다', () => {
    // 400×2000 영상은 9:22(=0.409)보다 좁다(0.2). 폭을 다 쓰고 높이가 줄어든다.
    const rect = guideRect(400, 2000, { x: 0.5, y: 0.5 })

    expect(rect.width).toBe(400)
    expect(rect.height).toBeCloseTo(400 / NARROWEST_ASPECT, 1)
    expect(rect.x).toBe(0)
  })

  test('크기가 0이면 빈 사각형이다', () => {
    expect(guideRect(0, 0, { x: 0.5, y: 0.5 })).toEqual({ x: 0, y: 0, width: 0, height: 0 })
  })
})

describe('needsTrim', () => {
  test('상한 이하면 자르지 않는다', () => {
    expect(needsTrim(MAX_DURATION_SEC)).toBe(false)
    expect(needsTrim(1)).toBe(false)
  })

  test('상한을 넘으면 자른다', () => {
    expect(needsTrim(MAX_DURATION_SEC + 1)).toBe(true)
  })
})

describe('maxTrimStartSec', () => {
  test('끝에서 30초를 남길 수 있는 지점까지다', () => {
    expect(maxTrimStartSec(50)).toBe(20)
  })

  test('자를 필요가 없으면 0이다', () => {
    expect(maxTrimStartSec(20)).toBe(0)
    expect(maxTrimStartSec(30)).toBe(0)
  })
})
```

- [ ] **Step 2: 테스트가 실패하는지 확인한다**

실행: `admin` 디렉토리에서 `npm test`
예상: FAIL — `./videoFocus` 를 찾을 수 없다

- [ ] **Step 3: 최소 구현을 쓴다**

`admin/src/videoFocus.ts`:

```typescript
/**
 * 알람 영상의 초점과 자르기 판정.
 *
 * 앱은 영상을 늘리지 않고 화면을 덮을 만큼 키운 뒤 잘라낸다. 어느 부분이
 * 남을지를 여기서 고르는 초점이 정한다.
 *
 * 판정 부분만 순수 함수로 떼어 둔 이유는 단위 테스트를 위해서다. 실제 자르기는
 * ffmpeg.wasm에 기대므로 브라우저에서만 돈다(videoTrim.ts).
 */

/** 앱의 VideoAlarmLimits.MAX_DURATION_SEC와 같은 값이어야 한다. */
export const MAX_DURATION_SEC = 30

/**
 * 가늠자로 쓸 가장 세로로 긴 기기 비율(폭/높이). 펼친 플립이 9:22쯤이다.
 * 여기서 잘리지 않으면 다른 기기에서도 잘리지 않는다.
 */
export const NARROWEST_ASPECT = 9 / 22

export interface Focus {
  x: number
  y: number
}

export interface Rect {
  x: number
  y: number
  width: number
  height: number
}

const clamp01 = (value: number) => Math.min(1, Math.max(0, value))

/**
 * 미리보기 안의 클릭 좌표를 0~1 비율로 옮긴다.
 *
 * 비율로 두는 이유는 미리보기 크기와 실제 영상 크기가 다르기 때문이다.
 * 요소가 아직 렌더되지 않아 크기가 0이면 가운데로 떨어진다.
 */
export function toFocus(
  clickX: number,
  clickY: number,
  elementWidth: number,
  elementHeight: number,
): Focus {
  if (elementWidth <= 0 || elementHeight <= 0) return { x: 0.5, y: 0.5 }
  return {
    x: clamp01(clickX / elementWidth),
    y: clamp01(clickY / elementHeight),
  }
}

/**
 * 가장 좁은 기기에서 실제로 보일 범위. 미리보기 위에 겹쳐 그린다.
 *
 * 앱의 placeVideo와 같은 규칙이다 — 창을 초점에 맞추되, 영상 밖으로 나가지
 * 않도록 안쪽으로 당긴다. 그래서 가장자리에 초점을 찍으면 창이 변에 붙는다.
 */
export function guideRect(videoWidth: number, videoHeight: number, focus: Focus): Rect {
  if (videoWidth <= 0 || videoHeight <= 0) return { x: 0, y: 0, width: 0, height: 0 }

  // 창을 영상 안에 넣는 가장 큰 크기. 영상이 창보다 가로로 넓으면 높이가,
  // 세로로 길면 폭이 한계가 된다.
  const width = Math.min(videoWidth, videoHeight * NARROWEST_ASPECT)
  const height = Math.min(videoHeight, videoWidth / NARROWEST_ASPECT)

  return {
    x: Math.min(Math.max(focus.x * videoWidth - width / 2, 0), videoWidth - width),
    y: Math.min(Math.max(focus.y * videoHeight - height / 2, 0), videoHeight - height),
    width,
    height,
  }
}

/** 자르기가 필요한 길이인가. */
export function needsTrim(durationSec: number): boolean {
  return durationSec > MAX_DURATION_SEC
}

/** 시작 지점 슬라이더의 최댓값. 여기서 시작해도 30초가 남는다. */
export function maxTrimStartSec(durationSec: number): number {
  return Math.max(0, Math.floor(durationSec - MAX_DURATION_SEC))
}
```

- [ ] **Step 4: 테스트가 통과하는지 확인한다**

실행: `admin` 디렉토리에서 `npm test`
예상: PASS

- [ ] **Step 5: 커밋한다**

```bash
git add admin/src/videoFocus.ts admin/src/videoFocus.test.ts
git commit -m "feat: 영상 초점과 자르기 판정을 계산한다"
```

---

### Task 6: ffmpeg.wasm 자르기

무거운 WASM은 `wasm-vips`와 같이 필요한 순간에만 동적으로 가져온다.

**Files:**
- Create: `admin/src/videoTrim.ts`
- Modify: `admin/package.json`

**Interfaces:**
- Consumes: Task 5의 `MAX_DURATION_SEC`
- Produces: `async function trimVideo(file: File, startSec: number): Promise<File>`

- [ ] **Step 1: 의존성을 더한다**

`admin` 디렉토리에서:

```bash
npm install @ffmpeg/ffmpeg@^0.12.15 @ffmpeg/util@^0.12.2 @ffmpeg/core@^0.12.10
```

`@ffmpeg/core-mt`가 아니라 `@ffmpeg/core`다. `firebase.json`의 hosting에 COOP/COEP 헤더가 없어 `SharedArrayBuffer`를 쓸 수 없다.

- [ ] **Step 2: 자르기를 구현한다**

`admin/src/videoTrim.ts`:

```typescript
/**
 * 30초를 넘는 알람 영상을 잘라 낸다.
 *
 * 앱은 재생 시 파일 전체를 메모리에서 복호화하므로 용량이 곧 RAM이다(20MB).
 * 그래서 긴 영상은 시작 지점만 기록하고 넘기는 것으로는 부족하다 — 파일 자체를
 * 줄여야 길이와 용량이 함께 풀린다.
 *
 * 재인코딩하지 않는다. 스트림 복사로 컨테이너만 다시 묶으므로 화질이 그대로이고
 * WASM에서도 빠르다. 대신 컷이 키프레임에 맞춰져 시작 지점이 몇 초 어긋날 수
 * 있는데, 알람 영상에는 문제되지 않는 수준이다.
 *
 * ffmpeg은 수 MB짜리 WASM이라 짧은 영상 하나 올릴 때도 받게 두면 안 된다.
 * 이 모듈 전체를 호출자가 동적으로 가져오고(VideoUploader), WASM 자체는 load()
 * 시점에 받는다. imageResize.ts가 wasm-vips를 다루는 방식과 같다.
 */
import { FFmpeg } from '@ffmpeg/ffmpeg'
import { fetchFile } from '@ffmpeg/util'
// 코어를 URL로 가져와 우리 번들에 넣는다. load()를 빈손으로 부르면 unpkg CDN에서
// 받는데, 설치한 버전과 어긋날 수 있고 네트워크가 없으면 아예 실패한다.
// ?url은 파일을 에셋으로 내보내고 경로만 돌려주므로 번들이 커지지 않는다.
import coreURL from '@ffmpeg/core/dist/esm/ffmpeg-core.js?url'
import wasmURL from '@ffmpeg/core/dist/esm/ffmpeg-core.wasm?url'
import { MAX_DURATION_SEC } from './videoFocus'

/** 확장자를 유지한다. 컨테이너를 바꾸면 스트림 복사가 깨질 수 있다. */
function extensionOf(name: string): string {
  const ext = name.split('.').pop()
  return ext && ext !== name ? ext.toLowerCase() : 'mp4'
}

export async function trimVideo(file: File, startSec: number): Promise<File> {
  const ffmpeg = new FFmpeg()
  await ffmpeg.load({ coreURL, wasmURL })

  const ext = extensionOf(file.name)
  const input = `input.${ext}`
  const output = `output.${ext}`

  try {
    await ffmpeg.writeFile(input, await fetchFile(file))
    await ffmpeg.exec([
      // -ss를 -i 앞에 두어 입력 단계에서 빠르게 탐색한다.
      '-ss', String(startSec),
      '-i', input,
      '-t', String(MAX_DURATION_SEC),
      '-c', 'copy',
      // 잘라낸 앞부분 때문에 타임스탬프가 음수로 시작하면 재생이 어긋난다.
      '-avoid_negative_ts', 'make_zero',
      output,
    ])

    const data = await ffmpeg.readFile(output)
    // readFile은 Uint8Array를 돌려주는데 ArrayBufferLike를 물고 있어 그대로
    // File에 넣을 수 없다. ArrayBuffer를 확실히 쥔 사본으로 옮긴다.
    const bytes = data as Uint8Array
    const copy = new Uint8Array(bytes.byteLength)
    copy.set(bytes)

    return new File([copy.buffer], file.name, { type: file.type || `video/${ext}` })
  } finally {
    ffmpeg.terminate()
  }
}
```

- [ ] **Step 3: 타입 검사를 확인한다**

실행: `admin` 디렉토리에서 `npm run build`
예상: 성공.

두 가지가 실패 원인이 될 수 있다.

1. **`?url` import의 타입이 없다** — `admin/src/vite-env.d.ts`(없으면 만든다)에 `/// <reference types="vite/client" />` 가 있는지 본다.
2. **코어 경로가 틀렸다** — `ls admin/node_modules/@ffmpeg/core/dist/esm/` 로 실제 파일명을 확인하고 맞춘다. 0.12.x는 `ffmpeg-core.js`와 `ffmpeg-core.wasm`이다.
3. **`readFile` 반환 타입** — `@ffmpeg/ffmpeg`은 `FileData`를 준다. 위의 `as Uint8Array` 캐스팅이 남아 있어야 한다.

- [ ] **Step 4: 실제로 잘리는지 브라우저에서 확인한다**

이 작업에서 가장 위험한 조각이다. 타입만 맞고 런타임에 실패하는 경우가 흔하므로 여기서 반드시 눈으로 본다.

실행: `admin` 디렉토리에서 `npm run dev`

브라우저 콘솔에서:

```js
const { trimVideo } = await import('/src/videoTrim.ts')
// 파일 입력을 하나 만들어 1분 이상 영상을 고른 뒤:
const input = document.createElement('input')
input.type = 'file'
input.onchange = async () => {
  const out = await trimVideo(input.files[0], 10)
  console.log(input.files[0].size, '->', out.size)
}
input.click()
```

확인:
- 콘솔에 CDN(unpkg.com) 요청이 **없어야 한다.** 있으면 `coreURL`/`wasmURL`이 안 먹은 것이다
- 결과 크기가 원본보다 뚜렷하게 작다
- 몇 초 안에 끝난다. 수십 초가 걸리면 `-c copy`가 아니라 재인코딩으로 떨어진 것이다

- [ ] **Step 5: 기존 테스트가 깨지지 않았는지 확인한다**

실행: `admin` 디렉토리에서 `npm test`
예상: PASS. `videoTrim.ts`는 브라우저 전용이라 테스트하지 않는다.

- [ ] **Step 6: 커밋한다**

```bash
git add admin/package.json admin/package-lock.json admin/src/videoTrim.ts
git commit -m "feat: 30초를 넘는 영상을 브라우저에서 잘라 낸다"
```

---

### Task 7: 업로더가 자르기를 거친다

**Files:**
- Modify: `admin/src/components/VideoUploader.tsx`
- Create: `admin/src/components/VideoTrimModal.tsx`
- Modify: `admin/src/index.css`

**Interfaces:**
- Consumes: Task 5의 `needsTrim`·`maxTrimStartSec`·`MAX_DURATION_SEC`, Task 6의 `trimVideo`
- Produces: `VideoTrimModal({ file, durationSec, onConfirm, onCancel })` — `onConfirm(startSec: number)`

- [ ] **Step 1: 모달 스타일을 더한다**

`admin/src/index.css` 끝에:

```css
/* 영상 편집 모달. 초점 찍기와 시작 지점 고르기가 함께 쓴다. */
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 100;
}

.modal {
  background: var(--surface, #fff);
  border-radius: 16px;
  padding: 20px;
  max-width: min(720px, 92vw);
  max-height: 92vh;
  overflow: auto;
}

.modal-actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
  margin-top: 16px;
}

/* 미리보기와 겹쳐 그리는 것들의 기준점. */
.video-stage {
  position: relative;
  line-height: 0;
}

.video-stage video {
  max-width: 100%;
  max-height: 60vh;
}
```

`--surface` 변수가 없으면 `#fff`로 떨어진다. 기존 변수명이 다르면 그것을 쓴다.

- [ ] **Step 2: 시작 지점 모달을 만든다**

`admin/src/components/VideoTrimModal.tsx`:

```tsx
import { useEffect, useMemo, useRef, useState } from 'react'
import { MAX_DURATION_SEC, maxTrimStartSec } from '../videoFocus'

interface VideoTrimModalProps {
  file: File
  durationSec: number
  onConfirm: (startSec: number) => void
  onCancel: () => void
}

/**
 * 30초를 넘는 영상에서 남길 구간의 시작 지점을 고른다.
 *
 * 슬라이더를 움직이면 미리보기가 그 지점으로 옮겨 가, 어떤 장면부터 시작하는지
 * 보고 정할 수 있다.
 */
export function VideoTrimModal({ file, durationSec, onConfirm, onCancel }: VideoTrimModalProps) {
  const [startSec, setStartSec] = useState(0)
  const videoRef = useRef<HTMLVideoElement>(null)
  const url = useMemo(() => URL.createObjectURL(file), [file])

  useEffect(() => () => URL.revokeObjectURL(url), [url])

  useEffect(() => {
    if (videoRef.current) videoRef.current.currentTime = startSec
  }, [startSec])

  const maxStart = maxTrimStartSec(durationSec)

  return (
    <div className="modal-backdrop" onClick={onCancel}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <h3>어디부터 {MAX_DURATION_SEC}초를 남길까요?</h3>
        <p className="hint">
          원본이 {Math.round(durationSec)}초입니다. 고른 지점부터 {MAX_DURATION_SEC}초만 올라갑니다.
        </p>
        <div className="video-stage">
          <video ref={videoRef} src={url} muted playsInline />
        </div>
        <label>
          시작 {startSec}초 ~ {Math.min(startSec + MAX_DURATION_SEC, Math.round(durationSec))}초
          <input
            type="range"
            min={0}
            max={maxStart}
            step={1}
            value={startSec}
            onChange={(e) => setStartSec(Number(e.target.value))}
          />
        </label>
        <div className="modal-actions">
          <button className="btn" onClick={onCancel}>취소</button>
          <button className="btn btn--primary" onClick={() => onConfirm(startSec)}>
            자르고 올리기
          </button>
        </div>
      </div>
    </div>
  )
}
```

- [ ] **Step 3: 업로더가 모달을 거치게 고친다**

`VideoUploader.tsx`를 고친다. `MAX_DURATION_SEC`·`MAX_BYTES` 지역 선언을 지우고 `videoFocus`에서 가져온다. 길이 거부를 자르기로 바꾼다.

```tsx
import { useState, type ChangeEvent } from 'react'
import { ref, uploadBytes } from 'firebase/storage'
import { storage, STORAGE_CACHE_CONTROL } from '../firebase'
import { buildStorageUrl } from '../storageUrl'
import { MAX_DURATION_SEC, needsTrim } from '../videoFocus'
import { VideoTrimModal } from './VideoTrimModal'

export const MAX_BYTES = 20 * 1024 * 1024

interface VideoUploaderProps {
  storagePath: string
  currentUrl?: string
  onUploaded: (url: string, durationSec: number) => void
}

/** 파일에서 재생 길이(초)를 읽는다. 메타데이터를 못 읽으면 reject. */
function readDuration(file: File): Promise<number> {
  return new Promise((resolve, reject) => {
    const el = document.createElement('video')
    el.preload = 'metadata'
    const url = URL.createObjectURL(file)
    el.onloadedmetadata = () => {
      URL.revokeObjectURL(url)
      resolve(Math.ceil(el.duration))
    }
    el.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('영상 정보를 읽지 못했습니다.'))
    }
    el.src = url
  })
}

/**
 * 알람 영상 업로드.
 *
 * 앱은 재생 시 파일 전체를 메모리에서 복호화하므로 용량이 곧 RAM 사용량이다.
 * 상한을 넘는 파일은 여기서 막는다 — 앱에도 같은 검사가 있지만, 올린 뒤에
 * 알람이 조용히 폴백되는 것보다 업로드 시점에 거부하는 편이 낫다.
 *
 * 길이는 거부하지 않고 자른다. 30초를 넘으면 어디부터 남길지 물은 뒤 그만큼만
 * 잘라 올린다. 그래서 올라간 파일은 항상 30초 이하이고, 앱의 길이 검사는
 * 그대로 유효하다.
 */
export function VideoUploader({ storagePath, currentUrl, onUploaded }: VideoUploaderProps) {
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState<{ file: File; durationSec: number } | null>(null)

  async function upload(file: File, durationSec: number) {
    setUploading(true)
    try {
      if (file.size > MAX_BYTES) {
        setError(`영상이 너무 큽니다 (${(file.size / 1024 / 1024).toFixed(1)}MB / 최대 20MB)`)
        return
      }
      const ext = file.name.split('.').pop()
      const fileRef = ref(storage, `${storagePath}.${ext}`)
      await uploadBytes(fileRef, file, {
        cacheControl: STORAGE_CACHE_CONTROL,
        ...(file.type ? { contentType: file.type } : {}),
      })
      // 토큰을 발급하지 않는다(buildStorageUrl 참고).
      onUploaded(buildStorageUrl(fileRef), durationSec)
    } catch (err) {
      setError(err instanceof Error ? err.message : '업로드에 실패했습니다.')
    } finally {
      setUploading(false)
    }
  }

  async function handleChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    setError(null)

    let durationSec: number
    try {
      durationSec = await readDuration(file)
    } catch (err) {
      setError(err instanceof Error ? err.message : '영상 정보를 읽지 못했습니다.')
      return
    }

    // 자를 필요가 없으면 WASM을 부르지 않는다. 짧은 영상만 올릴 때는 받지 않는다.
    if (!needsTrim(durationSec)) {
      await upload(file, durationSec)
      return
    }
    setPending({ file, durationSec })
  }

  async function handleTrimConfirm(startSec: number) {
    const target = pending
    setPending(null)
    if (!target) return

    setUploading(true)
    try {
      // 여기서 처음 가져온다. 짧은 영상만 올리는 동안에는 ffmpeg을 받지 않는다.
      const { trimVideo } = await import('../videoTrim')
      const trimmed = await trimVideo(target.file, startSec)
      setUploading(false)
      await upload(trimmed, MAX_DURATION_SEC)
    } catch {
      setUploading(false)
      setError('영상을 자르지 못했습니다. 30초 이내로 잘라서 올려 주세요.')
    }
  }

  return (
    <div className="uploader">
      <span className={`btn btn--sm uploader-btn${uploading ? ' is-busy' : ''}`}>
        {uploading ? '올리는 중' : currentUrl ? '교체' : '영상 올리기'}
        <input type="file" accept="video/*" onChange={handleChange} disabled={uploading} />
      </span>
      {error && <span className="error-text">{error}</span>}
      {pending && (
        <VideoTrimModal
          file={pending.file}
          durationSec={pending.durationSec}
          onConfirm={handleTrimConfirm}
          onCancel={() => setPending(null)}
        />
      )}
    </div>
  )
}
```

- [ ] **Step 4: 타입 검사와 테스트를 확인한다**

실행: `admin` 디렉토리에서 `npm run build && npm test`
예상: 둘 다 성공. `MAX_DURATION_SEC`를 `VideoUploader`에서 import하던 다른 파일이 있으면 `videoFocus`로 옮긴다 — `npm run build`가 잡아 준다.

- [ ] **Step 5: 커밋한다**

```bash
git add admin/src/components/VideoUploader.tsx admin/src/components/VideoTrimModal.tsx admin/src/index.css
git commit -m "feat: 30초를 넘는 영상은 거부하지 않고 잘라서 올린다"
```

---

### Task 8: 초점 편집 모달

**Files:**
- Create: `admin/src/components/VideoFocusModal.tsx`
- Modify: `admin/src/themes/ThemeEditPage.tsx:36-42, 178-199, 410-424`

**Interfaces:**
- Consumes: Task 5의 `toFocus`·`guideRect`·`Focus`
- Produces: `VideoFocusModal({ videoUrl, focus, onSave, onCancel })` — `onSave(focus: Focus)`

- [ ] **Step 1: 초점 모달을 만든다**

`admin/src/components/VideoFocusModal.tsx`:

```tsx
import { useRef, useState, type MouseEvent } from 'react'
import { guideRect, toFocus, type Focus } from '../videoFocus'

interface VideoFocusModalProps {
  videoUrl: string
  focus: Focus
  onSave: (focus: Focus) => void
  onCancel: () => void
}

/**
 * 영상에서 화면 가운데에 둘 지점을 고른다.
 *
 * 앱은 영상을 늘리지 않고 잘라 채우므로, 기기 비율에 따라 좌우나 위아래가
 * 잘린다. 여기서 찍은 점이 가능한 한 가운데에 오도록 잘린다.
 *
 * 겹쳐 그리는 사각형은 가장 세로로 긴 기기에서 보일 범위다. 거기서 잘리지
 * 않으면 다른 기기에서도 잘리지 않는다.
 */
export function VideoFocusModal({ videoUrl, focus, onSave, onCancel }: VideoFocusModalProps) {
  const [current, setCurrent] = useState<Focus>(focus)
  const [size, setSize] = useState({ width: 0, height: 0 })
  const stageRef = useRef<HTMLDivElement>(null)

  function handleClick(e: MouseEvent<HTMLDivElement>) {
    const box = stageRef.current?.getBoundingClientRect()
    if (!box) return
    setCurrent(toFocus(e.clientX - box.left, e.clientY - box.top, box.width, box.height))
  }

  // 미리보기 크기 기준으로 겹쳐 그린다. 영상 원본 크기가 아니라 화면에 보이는
  // 크기를 쓰는 이유는 CSS 좌표와 맞춰야 하기 때문이다.
  const guide = guideRect(size.width, size.height, current)

  return (
    <div className="modal-backdrop" onClick={onCancel}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <h3>가운데에 둘 지점을 찍어 주세요</h3>
        <p className="hint">
          네모가 가장 세로로 긴 기기에서 보이는 범위입니다. 얼굴이 그 안에 들어오게 찍으세요.
        </p>
        <div
          className="video-stage"
          ref={stageRef}
          onClick={handleClick}
          style={{ cursor: 'crosshair', display: 'inline-block' }}
        >
          <video
            src={videoUrl}
            muted
            playsInline
            onLoadedMetadata={(e) => {
              const el = e.currentTarget
              setSize({ width: el.clientWidth, height: el.clientHeight })
            }}
          />
          {size.width > 0 && (
            <>
              <div
                style={{
                  position: 'absolute',
                  left: guide.x,
                  top: guide.y,
                  width: guide.width,
                  height: guide.height,
                  border: '2px solid rgba(255,255,255,0.9)',
                  boxShadow: '0 0 0 9999px rgba(0,0,0,0.4)',
                  pointerEvents: 'none',
                }}
              />
              <div
                style={{
                  position: 'absolute',
                  left: current.x * size.width - 6,
                  top: current.y * size.height - 6,
                  width: 12,
                  height: 12,
                  borderRadius: '50%',
                  background: '#fff',
                  border: '2px solid #000',
                  pointerEvents: 'none',
                }}
              />
            </>
          )}
        </div>
        <div className="modal-actions">
          <button className="btn" onClick={onCancel}>취소</button>
          <button className="btn btn--primary" onClick={() => onSave(current)}>저장</button>
        </div>
      </div>
    </div>
  )
}
```

- [ ] **Step 2: 목록에 편집 버튼을 붙인다**

`ThemeEditPage.tsx`에서:

**(1) `VideoDoc`에 초점을 더한다** (36-42행):

```typescript
interface VideoDoc {
  id: string
  themeId: string
  name: string
  videoUrl: string
  durationSec: number
  focusX?: number
  focusY?: number
}
```

**(2) 편집 중인 영상 상태를 더한다** — 다른 `useState` 옆에:

```typescript
  const [focusEditing, setFocusEditing] = useState<VideoDoc | null>(null)
```

**(3) 저장 핸들러를 더한다** — `handleVideoUploaded` 옆에:

```typescript
  /** 초점을 문서에 쓴다. 앱은 영상을 받을 때 이 값을 기기에 복사해 둔다. */
  async function handleSaveFocus(videoId: string, focus: { x: number; y: number }) {
    await setDoc(doc(db, 'videos', videoId), { focusX: focus.x, focusY: focus.y }, { merge: true })
    setVideos((prev) =>
      prev.map((v) => (v.id === videoId ? { ...v, focusX: focus.x, focusY: focus.y } : v)),
    )
    setFocusEditing(null)
    showToast('초점을 저장했습니다')
  }
```

**(4) 버튼과 모달을 붙인다** — `VideoUploader` 앞에 버튼을 넣고(415행 근처), 영상 목록 `</div>` 뒤에 모달을 둔다:

```tsx
                    <button
                      className="btn btn--sm"
                      onClick={() => setFocusEditing(video)}
                      disabled={!video.videoUrl}
                    >
                      편집
                    </button>
                    <VideoUploader ... />
```

목록 전체를 감싸는 `</section>` 직전에:

```tsx
            {focusEditing && (
              <VideoFocusModal
                videoUrl={focusEditing.videoUrl}
                focus={{ x: focusEditing.focusX ?? 0.5, y: focusEditing.focusY ?? 0.5 }}
                onSave={(focus) => handleSaveFocus(focusEditing.id, focus)}
                onCancel={() => setFocusEditing(null)}
              />
            )}
```

`import { VideoFocusModal } from '../components/VideoFocusModal'` 를 더한다.

**(5) 새 영상에도 초점 기본값을 넣는다** — `handleAddVideo`의 `addDoc`에:

```typescript
    await addDoc(collection(db, 'videos'), {
      themeId,
      unlockMethod: theme.unlockMethod,
      name: newVideoName.trim(),
      videoUrl: '',
      durationSec: 0,
      focusX: 0.5,
      focusY: 0.5,
    })
```

- [ ] **Step 3: 타입 검사와 테스트를 확인한다**

실행: `admin` 디렉토리에서 `npm run build && npm test`
예상: 둘 다 성공

- [ ] **Step 4: 화면에서 확인한다**

실행: `admin` 디렉토리에서 `npm run dev`
확인:
1. 테마 편집 화면에서 영상이 있는 줄의 `[편집]`을 누르면 모달이 뜬다
2. 미리보기 위에 반투명 네모가 보이고, 클릭하면 점과 네모가 따라 움직인다
3. 초점을 왼쪽 끝에 찍으면 네모가 왼쪽 변에 붙고 더는 나가지 않는다
4. 저장하면 토스트가 뜨고, 모달을 다시 열면 찍은 자리가 유지된다

- [ ] **Step 5: 커밋한다**

```bash
git add admin/src/components/VideoFocusModal.tsx admin/src/themes/ThemeEditPage.tsx
git commit -m "feat: 어드민에서 영상 초점을 찍어 저장한다"
```

---

### Task 9: 기기 QA 절차

크롭 모양과 폴드 전환은 유닛 테스트로 잡히지 않는다. 확인 절차를 남긴다.

**Files:**
- Modify: `docs/DEVICE-QA.md`

**Interfaces:**
- Consumes: Task 1~8 전부
- Produces: 없음

- [ ] **Step 1: 케이스를 더한다**

`docs/DEVICE-QA.md`의 `### T10` 절 뒤, `---` 앞에 넣는다:

````markdown
### T11. 가로 영상이 찌그러지지 않는다 ★ 이번 변경의 핵심

예전에는 `SurfaceView`를 화면에 맞춰 늘려서 16:9 영상이 세로로 길쭉해졌다.

1. 관리자 웹에서 **가로 영상**(16:9 이상)을 올리고 초점을 얼굴에 찍는다.
2. 그 영상을 쓰는 알람을 만들고 울린다.

**통과** — 얼굴 비율이 정상이고, 찍은 지점이 화면 가운데 근처에 온다. 좌우가
잘려 나가되 위아래에 검은 띠가 없다.
**실패 징후** — 얼굴이 옆으로 눌리거나 세로로 늘어난다 / 위아래에 검은 띠가 생긴다.

초점을 영상 **왼쪽 끝**에 찍어 한 번 더 본다. 왼쪽에 검은 띠가 생기면 clamp가
빠진 것이다.

### T12. 접고 펴도 영상이 이어진다

`configChanges`가 없으면 액티비티가 재생성되어 영상이 처음으로 돌아간다.
폴더블에서만 볼 수 있다.

1. 영상 알람을 편 상태에서 울린다.
2. 재생 중에 기기를 **접는다.** 다시 **편다.**

**통과** — 영상이 끊기지 않고 이어지며, 각 화면 비율에 맞게 잘리는 폭만 달라진다.
**실패 징후** — 접는 순간 영상이 처음부터 다시 시작한다 / 잠깐 검게 깜빡인다.

### T13. 30초를 넘는 영상이 잘려서 올라간다

1. 관리자 웹에서 **1분 이상** 영상을 고른다.
2. 시작 지점 모달에서 슬라이더를 옮겨 보고 "자르고 올리기"를 누른다.
3. 앱에서 그 영상을 알람에 넣는다.

**통과** — 업로드가 되고 목록에 30초로 표시된다. 알람에서 고른 지점부터 재생되며
30초 뒤 처음으로 돌아가 반복한다.
**실패 징후** — "영상이 너무 깁니다"로 거부된다(옛 동작) / 자른 뒤에도 20MB를
넘어 거부된다(원본 비트레이트가 높은 경우로, 이때는 정상 동작이다).

초점을 고친 뒤 **앱을 다시 켜고** 알람을 울려 새 초점이 반영되는지도 본다.
`.meta`는 영상 목록을 볼 때 갱신되므로 홈 화면을 한 번 거쳐야 한다.
````

- [ ] **Step 2: 3절의 안내를 맞춘다**

`## 3. 결과 기록` 의 첫 문장에서 `T1~T10`을 `T1~T13`으로 고친다.

- [ ] **Step 3: 커밋한다**

```bash
git add docs/DEVICE-QA.md
git commit -m "docs: 영상 크롭과 자르기의 기기 확인 절차를 남긴다"
```

---

## 마무리 확인

모든 작업을 끝낸 뒤 한 번에 확인한다.

- [ ] `./gradlew :app:testDebugUnitTest` — 전부 PASS
- [ ] `./gradlew :app:assembleDebug` — BUILD SUCCESSFUL
- [ ] `admin` 에서 `npm run build && npm test && npm run lint` — 전부 성공
- [ ] `git log --oneline main..HEAD` — 9개 커밋이 순서대로 있다
- [ ] `VideoAlarmLimits.kt`·`VideoAlarmLimitsTest.kt`·`AlarmVideoSection.kt`가 **바뀌지 않았는지** `git diff main --stat` 으로 확인한다. 바뀌었다면 30초 상한을 건드린 것이므로 되돌린다
- [ ] `docs/DEVICE-QA.md` T11~T13을 실제 기기에서 돌린다. 폴더블이 없으면 T12는 남겨 두고 그 사실을 기록한다
