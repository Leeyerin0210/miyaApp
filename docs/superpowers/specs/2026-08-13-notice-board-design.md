# 공지

작성일: 2026-08-13

## 배경

미야가 유저에게 알릴 것이 생겼을 때 지금은 방법이 없다. 방송 일정은 `schedules`로, 기념일은 `ddays`로 각각 올릴 수 있지만, "이번 업데이트에서 영상 알람이 추가됐어요" 같은 글을 실을 자리가 앱에 없다.

공지를 넣을 자리로는 홈의 D-Day 두 장 중 **오른쪽**을 쓴다. 그 자리는 이미 눈이 가는 곳이고, 카드 모양을 거의 그대로 물려받으면 새 규칙을 하나도 만들지 않아도 된다.

### 기존 구조에서 온 제약

**`schedules`·`ddays`가 정확한 선례다.** 둘 다 Firestore 컬렉션 하나에 어드민만 쓰고 누구나 읽는다. 앱은 스냅샷을 Flow로 받아 그대로 그린다(`DDayRepositoryImpl`). Room 캐시가 없고, 공지도 같은 성격이라 만들지 않는다.

**비탭 전체화면의 선례는 `ScheduleScreen`이다.** 홈 카드에서 들어가고 `onBack`으로 나온다. `MainActivity`의 `when (screen)`에 갈래 하나를 더하는 것이 전부다.

**어드민 작성 화면의 선례는 `DDaysPage`다.** 폼과 목록이 한 화면에 있고, 이미지는 문서를 쓰기 전에 ID를 미리 뽑아 그 경로에 올린다 — 예전에 `new`라는 고정 경로에 올려서 새 항목이 앞 항목의 이미지를 덮어쓰던 일이 있었다.

## 결정 사항

1. **오른쪽 카드는 항상 공지가 차지한다.** 조건부로 나타났다 사라지면 유저가 공지를 어디서 보는지 헷갈린다. 대신 D-Day는 하나만 보인다 — 그 값을 치르고 자리를 고정한다.
2. **읽음 상태를 다루지 않는다.** 안 읽은 표시도, 배지도 없다. 유저별 읽음 기록을 어디에도 남기지 않으므로 저장소도 규칙도 늘어나지 않는다.
3. **본문은 목록에서 그 자리에 펼친다.** 상세 화면을 따로 두지 않는다. 화면이 하나라 네비게이션이 늘지 않고, 접어 두면 목록을 훑어볼 수 있다.
4. **공지는 제목·본문·시각·고정·이미지를 갖는다.** 숨김이나 초안은 두지 않는다 — 쓰면 곧 공개다.
5. **정렬은 고정 먼저, 그다음 최신순.** 앱에서 정렬하므로 Firestore 복합 색인을 만들지 않는다. 공지 수가 수백 개가 될 물건이 아니다.

## 설계

### 데이터

`notices` 컬렉션. 문서 하나가 공지 하나다.

| 필드 | 타입 | 뜻 |
|---|---|---|
| `title` | string | 제목 |
| `body` | string | 본문. 줄바꿈을 그대로 살린다 |
| `createdAt` | timestamp | 작성 시각. 어드민이 `serverTimestamp()`로 넣는다 |
| `pinned` | boolean | 맨 위 고정 |
| `mainImage` | string | 이미지 URL. 없으면 빈 문자열 |

```kotlin
data class Notice(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: java.time.Instant,
    val pinned: Boolean = false,
    val imageUrl: String? = null,
)
```

`createdAt`이 없는 문서는 목록에서 버린다. 시각이 없으면 정렬할 수 없고, 그런 문서는 어드민을 거치지 않고 만들어진 것이다.

### 정렬

순수 함수로 뺀다. 이 레포가 판정을 테스트하는 방식이다.

```kotlin
/**
 * 고정된 것을 먼저, 그 안에서 최신순.
 *
 * Firestore에 맡기면 pinned와 createdAt을 함께 거는 복합 색인이 필요하다.
 * 공지는 수백 개가 될 물건이 아니라 받아서 정렬하는 편이 싸다.
 */
fun sortNotices(notices: List<Notice>): List<Notice>
```

### 규칙

`ddays`와 같다. 새 판정을 만들지 않는다.

```
// firestore.rules
match /notices/{noticeId} {
  allow read: if true;
  allow write: if isAdmin();
}

// storage.rules
match /notices/{noticeId}/{file=**} {
  allow read: if request.auth != null;
  allow write: if isAdmin();
}
```

Storage만 로그인을 요구하는 것도 `ddays`와 같다 — 앱은 로그인 뒤에만 홈을 그린다.

`storage.rules`의 맨 아래 `allow read, write: if false`가 걸리지 않은 경로를 모두 막으므로, 이 블록을 빠뜨리면 이미지가 열리지 않는 쪽으로 실패한다. 조용히 열리지 않는다.

### 앱 구조

```
domain/model/Notice.kt                    모델 + sortNotices
domain/repository/Repositories.kt         NoticeRepository 추가
data/repository/NoticeRepositoryImpl.kt   스냅샷 → Flow<List<Notice>>
ui/notice/NoticeScreen.kt                 아코디언 목록
ui/notice/NoticeViewModel.kt
```

`NoticeRepositoryImpl`은 `DDayRepositoryImpl`을 그대로 따른다. Hilt 바인딩도 같은 모듈에 한 줄 더한다.

### 공지 화면

`MiyaTopBar(title = "공지", onBack = ...)` 아래에 목록. 각 줄은 `SoftCard`.

- **접힌 상태** — 제목 한 줄, 오른쪽에 날짜. 고정된 공지는 제목 앞에 📌
- **펼친 상태** — 그 아래 이미지(있으면)와 본문
- 펼침은 화면이 들고 있는 로컬 상태다. 어디에도 저장하지 않는다
- 여러 개를 동시에 펼칠 수 있다. 하나만 열리게 막을 이유가 없다

공지가 없으면 `아직 공지가 없어요`를 가운데에 둔다.

`MainActivity`의 `when (screen)`에 갈래를 더한다.

```kotlin
"notice" -> NoticeScreen(onBack = { currentScreen = "home" })
```

### 홈 카드

`HomeUiState`에 `latestNotice: NoticeCardUi?`를 더한다. `NoticeCardUi`는 화면이 쓸 것만 담는다 — 제목과 날짜 문자열.

D-Day 줄을 바꾼다.

```kotlin
// 전: uiState.ddays.take(2).forEach { DDayCard(...) }
// 후: 왼쪽에 ddays.firstOrNull(), 오른쪽에 NoticeCard 고정
```

`NoticeCard`는 `DDayCard`의 뼈대를 물려받는다.

- `SoftCard(contentPadding = 16.dp)`
- 제목 `minLines = 2, maxLines = 2` — 옆 카드와 높이를 맞추려면 줄 수가 고정이어야 한다
- 제목의 `LineBreak`(`Strategy.Simple`, `WordBreak.Phrase`)와 `localeList("ko-KR")`를 그대로 가져온다. 이게 없으면 한국어 제목이 글자 단위로 쪼개져 옆 카드와 나란히 놨을 때 티가 난다
- `style`은 반드시 `LocalTextStyle.current.copy(...)`로 만든다. 새 `TextStyle`을 넘기면 테마가 깔아 둔 글꼴까지 날아가 그 줄만 다른 폰트로 나온다
- D-N 자리에는 `보러가기 >`

D-Day 섹션은 지금 `ddays.isNotEmpty()`일 때만 그려진다. 공지 카드는 항상 있어야 하므로 이 조건을 없앤다. 기념일이 하나도 없으면 왼쪽을 비우고 공지만 오른쪽에 둔다.

섹션 제목은 `D-DAY`인데 이제 공지가 섞이므로 지운다. 두 카드 다 자기가 무엇인지 안에 적고 있다.

### 오류 처리

| 상황 | 처리 |
|---|---|
| `createdAt` 없는 문서 | 목록에서 버린다. 정렬할 수 없다 |
| 공지 0개 | 화면은 안내 문구, 홈 카드는 `아직 공지가 없어요`(눌리지 않음) |
| 이미지 URL이 깨짐 | 이미지 자리를 비우고 본문만 보인다. `StorageImage`가 이미 그렇게 동작한다 |
| Firestore 읽기 실패 | 빈 목록으로 떨어진다. `DDayRepositoryImpl`과 같다 |

### 어드민

`admin/src/notices/NoticesPage.tsx`. `DDaysPage`를 따른다.

- 폼: 제목, 본문(여러 줄), 고정 체크, 이미지
- 목록: 고정 먼저 최신순, 각 줄에 수정·삭제
- `onSnapshot`으로 실시간 반영
- 이미지는 문서 ID를 미리 뽑아 `notices/{id}/main.{확장자}`에 올린다
- 교체·삭제 시 `deleteStorageFileIfUnused`
- `App.tsx`에 라우트, `NavBar`에 `공지` 추가

`createdAt`은 새로 만들 때만 `serverTimestamp()`로 넣는다. 수정할 때 건드리면 글을 고칠 때마다 맨 위로 올라온다.

## 테스트

**앱 단위 테스트**

- `sortNotices` — 고정이 먼저인지, 고정끼리도 최신순인지, 고정이 없을 때, 빈 목록

**규칙 테스트** (`tests/rules.test.mjs`)

- 비인증도 공지를 읽을 수 있다
- 일반 유저는 공지를 쓸 수 없다
- 관리자는 쓸 수 있다

**프리뷰**

- 공지 줄 — 접힘 / 펼침 / 고정 / 이미지 있음
- 공지 화면 — 목록 / 비어 있음
- 홈 공지 카드 — 공지 있음 / 없음

**기기 확인**

홈에서 카드 두 장의 높이가 어긋나지 않는지. 제목 줄 수가 다를 때 티가 나는 자리라 프리뷰로도 보이지만 실제 글자로 한 번 봐야 한다.

## 범위 밖

- **읽음 표시와 배지.** 유저별 상태를 남기지 않기로 했다.
- **푸시 알림.** 공지를 올려도 알림이 가지 않는다. 필요해지면 그때 Functions로 붙인다.
- **본문 서식.** 굵게·링크 없이 줄바꿈만 살린 평문이다.
- **이미지 여러 장.** 한 장만 붙는다.
