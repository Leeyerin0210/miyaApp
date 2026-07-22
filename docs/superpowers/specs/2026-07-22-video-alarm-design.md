# 동영상 알람

작성일: 2026-07-22

## 배경

지금 알람은 미야가 녹음한 목소리를 재생한다. 여기에 **미야가 올린 영상을 전체화면으로 재생하는 알람**을 추가한다. 영상은 목소리와 마찬가지로 테마별로 개방되는 상업 콘텐츠다.

기존 목소리 파이프라인은 이렇게 보호되고 있다.

```
Firestore voices/{id}.audioUrl → 다운로드 → AES-256/GCM 암호화
  → files/voices/{id}.enc → 재생 시에만 메모리 ByteArray로 복호화
  → MediaPlayer + MediaDataSource
```

평문 파일은 디스크에 만들지 않고, 키는 Android Keystore에 있으며(`VoiceEncryptionUtil`), 루팅 기기는 시스템 알람음으로 폴백한다(`AlarmService.kt:104`). 영상도 같은 보호를 받아야 한다.

### 기존 구조에서 온 제약

**재생 주체.** 오디오는 `AlarmService`(포그라운드 서비스)가 소유한다. 영상은 `Surface`가 필요해 Activity만 그릴 수 있다.

**AlarmActivity는 뜬다는 보장이 없다.** 알림의 `fullScreenIntent`로 실행되는데(`AlarmService.kt:250`), Android 14+는 전체화면 인텐트 권한을 제한하고 방해금지 설정이나 제조사 정책에 따라 헤드업 알림으로 끝날 수 있다. 지금 알람의 신뢰성은 전적으로 Service의 오디오가 떠받치고 있다.

## 결정 사항

1. **영상은 미야가 올리는 테마별 개방 콘텐츠다.** 유저 갤러리 영상이 아니다.
2. **Activity가 영상과 소리를 모두 재생한다.** 립싱크를 위해서다. 대신 무음 알람을 막는 워치독을 둔다.
3. **기존 `.enc` 암호화를 그대로 재사용하고 길이·용량에 상한을 둔다.** 청크 스트리밍 복호화는 만들지 않는다.
4. **한 알람은 목소리 또는 영상 하나만 갖는다.**
5. **상한은 30초 / 20MB.**

## 설계

### 데이터 모델

```kotlin
data class VideoAsset(
    val id: String,
    val themeId: String,
    val name: String,
    val videoUrl: String,
    val durationSec: Int,
    val isDownloaded: Boolean = false,
)

data class MiyaAlarm(
    // ...기존 필드
    val voiceId: String = "default_voice",
    val videoId: String? = null,   // null이 아니면 영상 알람
)
```

목소리와 영상의 배타 관계는 `videoId`의 null 여부로 표현한다. 별도 enum을 두지 않는다.

### Room

`AlarmEntity`에 `videoId: String?` 컬럼을 추가하고 DB 버전을 10 → 11로 올린다.

**마이그레이션은 작성하지 않는다.** `DatabaseModule.kt:34`의 `fallbackToDestructiveMigration()`이 기존 테이블을 지우고 다시 만든다. **아직 첫 배포 전이라 날아갈 유저 데이터가 없다는 전제**에 기댄 결정이다. 배포 이후에는 같은 방법을 쓰면 안 된다 — 유저의 알람이 전부 사라진다.

### 콘텐츠 파이프라인

`voices`와 대칭으로 `videos` 컬렉션을 만든다.

```
Firestore videos/{id}
  ├ themeId, name, videoUrl, durationSec
  ▼
VideoRepository.downloadAndStoreVideo()   ← 알람 저장 시점
  ▼
files/videos/{id}.enc   (AES-256/GCM)
  ▼
VideoRepository.getVideoBytes()           ← 알람이 울릴 때만
  ▼
ByteArray → MediaDataSource → MediaPlayer + SurfaceView
```

`VideoRepositoryImpl`은 `VoiceRepositoryImpl`과 같은 모양이며 디렉토리만 `files/videos/`로 다르다.

**다운로드는 알람을 저장하는 시점에 끝낸다.** 알람이 울리는 순간 20MB를 받게 두면 네트워크가 없거나 느릴 때 알람이 실패한다.

### 암호화 유틸 이름 변경

`VoiceEncryptionUtil`은 스트림 단위로 동작해 영상에도 그대로 쓸 수 있다. 목소리 전용이 아니게 되었으므로 `MediaEncryptionUtil`로 이름을 바꾼다.

**Keystore 별칭 `miya_voice_key`는 그대로 둔다.** 이름을 같이 바꾸면 이미 받아 둔 모든 목소리가 복호화 불가가 된다. 클래스명만 바꾸고 별칭은 유지한다는 사실을 코드 주석으로 남긴다.

### 재생 구조

```
AlarmService.onStartCommand
  ├ startForeground + 진동
  ├ 알림(fullScreenIntent) → AlarmActivity 실행 시도
  └ videoId != null 이면 워치독 5초 시작
                    │
                    ▼
        AlarmActivity: 복호화 → MediaPlayer + SurfaceView
                    │
        ┌───────────┴───────────┐
        ▼                       ▼
  onPrepared                 실패/상한 초과
  ACTION_VIDEO_STARTED       ACTION_VIDEO_FAILED
        │                       │
  워치독 취소              즉시 폴백 재생
                                │
        워치독 5초 만료 ────────┘
                    ▼
            playSystemAlarmSound()
```

Activity → Service 통신은 기존 `ACTION_STOP_ALARM`과 같은 방식으로 Intent action을 쓴다. 새로 추가할 액션은 `ACTION_VIDEO_STARTED`, `ACTION_VIDEO_FAILED` 둘이다.

`videoId`가 null인 알람은 지금 동작 그대로다 — Service가 즉시 목소리를 재생하고 워치독은 돌지 않는다.

루팅 기기는 목소리와 동일하게 영상을 재생하지 않고 시스템 알람음으로 간다.

### 상한과 폴백

상한은 **30초 / 20MB**다. 두 곳에서 검사한다.

- **관리자 웹 업로드 시** — `<video>` 엘리먼트의 `loadedmetadata`로 길이를, `File.size`로 용량을 확인하고 초과하면 업로드를 막는다.
- **앱에서 재생 직전** — 복호화 결과가 20MB를 넘으면 재생하지 않고 폴백한다. 관리자 검증을 우회한 문서에 대한 방어다.

폴백이 필요한 경우는 이렇다.

| 상황 | 처리 |
|---|---|
| `.enc` 파일 없음 | `ACTION_VIDEO_FAILED` → 시스템 알람음 |
| 복호화 실패(위변조) | `ACTION_VIDEO_FAILED` → 시스템 알람음 |
| 복호화 결과가 상한 초과 | `ACTION_VIDEO_FAILED` → 시스템 알람음 |
| MediaPlayer 오류 | `ACTION_VIDEO_FAILED` → 시스템 알람음 |
| Activity가 안 뜸 | 워치독 만료 → 시스템 알람음 |
| 루팅 기기 | 영상 재생 안 함 → 시스템 알람음 |

어느 경우에도 알람은 반드시 소리를 낸다.

### UI

**알람 편집** — 소리 선택 영역을 "목소리 / 영상" 탭으로 나눈다. 영상 탭은 개방된 테마의 영상만 보여준다. 고른 쪽만 저장되며, 영상을 고르면 `videoId`가 채워지고 목소리를 고르면 `videoId`가 null이 된다. 영상 선택 시 다운로드 진행 상태를 보여주고, 다운로드가 끝나야 저장할 수 있다.

**알람 화면** — 영상이 화면을 가득 채우고, 그 위에 알람 끄기 버튼만 오버레이한다. 영상이 끝나면 처음부터 반복한다.

### 관리자 웹

`videos` 컬렉션 관리 화면을 테마 편집 페이지에 추가한다. 목소리 섹션과 같은 자리, 같은 모양이다. 업로드 시 위의 상한을 검증한다.

`storage.rules`에 `videos/` 경로를, `firestore.rules`에 `videos` 컬렉션을 추가한다. 규칙은 `voices`와 동일하다 — 읽기는 공개, 쓰기는 관리자만.

## 테스트

암호화와 미디어 재생은 기기에 의존해 JVM 단위 테스트로 다루기 어렵다. 순수 로직만 분리해 테스트한다.

- **상한 검증** — 길이·용량 경계값에서 통과/거부가 갈리는지
- **재생 경로 선택** — `videoId` 유무에 따라 영상 경로와 목소리 경로가 갈리는지
- **워치독 상태 전이** — 시작 → `VIDEO_STARTED` 수신 시 취소, 미수신 시 만료 후 폴백

재생 자체와 잠금화면 위 전체화면 동작은 실기기로 확인한다.

## 범위 밖

- 청크 단위 스트리밍 복호화. 30초 상한 안에서는 필요 없다.
- 영상과 목소리를 동시에 지정하는 이중 폴백. 한 알람은 하나만 갖는다.
- 유저가 자기 갤러리 영상을 알람으로 쓰는 기능.
