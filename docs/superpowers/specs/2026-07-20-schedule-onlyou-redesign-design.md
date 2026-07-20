# 스케쥴표 화면을 onlyou 캘린더 인터랙션으로 재구성 + 시간 미정 일정 지원

날짜: 2026-07-20
범위: `ScheduleScreen.kt` UI/인터랙션 재구성(onlyou 프로젝트 참고) + 방송 없는 날 활동("시간 미정" 일정)을
지원하기 위한 도메인/로컬DB/Firestore 스키마 확장

## 배경

현재 `ScheduleScreen`은 앞으로 7일치를 한 번에 세로로 나열하는 읽기 전용 리스트다. 사용자가 별도
프로젝트 `onlyou-ai-alarm`의 스케쥴표 UI(주간 스트립 ↔ 월간 캘린더 토글, 선택 날짜 타임라인, 다가오는
일정 섹션)를 참고해서 이 화면을 다시 만들고 싶어했다.

onlyou 쪽 스케쥴표는 AI 채팅 세션에서 파싱한 일정을 유저가 직접 추가/수정/삭제하는 풀 CRUD 캘린더지만,
이 앱(miyaApp)의 스케쥴표는 스트리머(미야)의 방송 일정을 팬이 "보기만" 하는 화면이라 성격이 다르다.
브레인스토밍 결과 onlyou에서 가져오는 범위는 **보여주는 UI/인터랙션**으로 한정하고, AI 배지·추가
버튼·추가/수정 바텀시트 같은 CRUD 관련 요소는 제외하기로 확정했다.

추가로, 논의 중 "방송 없는 날 미야가 뭘 하는지도 넣고 싶다"는 요구가 나왔다. 지금 `StreamSchedule`은
`startTime`이 필수값이라 방송이 없는 날엔 완전히 빈 상태로만 보인다. onlyou에도 시간 있는 일정/시간
미정 일정을 나눠 보여주는 패턴이 이미 있어서, `startTime`을 nullable로 바꿔 "시간 미정" 일정(휴방
안내, 미야의 일상 등)을 같은 화면에 자연스럽게 포함하기로 했다. 현재 Firestore `schedules` 컬렉션에는
실제 데이터가 없고 로컬 샘플만 쓰는 상태라 스키마를 바꿔도 마이그레이션 부담이 없다.

## 확정 사항 (Q&A)

- onlyou에서 가져오는 범위: 보여주는 UI/인터랙션만. 데이터는 지금처럼 Firestore에서 읽기 전용으로
  가져온다. 추가/수정/삭제 기능은 만들지 않는다.
- 주간 스트립 ↔ 월간 캘린더 토글까지 포함한다 (onlyou와 동일하게, 위/아래 스와이프로 확장·축소).
- 방송 없는 날 활동("시간 미정" 일정)을 이번 작업에 함께 포함한다.
- Firestore `schedules` 컬렉션에 기존 실제 데이터 없음 → 스키마 변경에 마이그레이션 불필요.

## 데이터 계층 변경

### `StreamSchedule` (domain/model/Models.kt)

```kotlin
data class StreamSchedule(
    val id: String = "",
    val date: java.time.LocalDate,
    val startTime: java.time.LocalTime?,   // null = 시간 미정 활동(휴방 안내, 일상 등)
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val isAlarmEnabled: Boolean = false,
)
```

`startTime`이 `LocalTime` → `LocalTime?`로 바뀌는 것 외 필드 구조는 그대로. "시간 미정 활동"은 별도
타입 플래그 없이 `startTime == null`로만 구분한다 — `category`/`title`을 자유롭게 써서 "휴방", "일상"
등을 표현(예: `category = "휴방"`, `title = "오늘은 개인 일정 날!"`).

### `StreamScheduleEntity` (data/local/Entities.kt)

`startTime: LocalTime` → `startTime: LocalTime?`. Room의 `LocalTime` TypeConverter는 nullable 컬럼도
그대로 동작한다(null이면 컨버터 호출 자체가 스킵됨).

### Room DB 버전

`MiyaDatabase` version `9` → `10`. `DatabaseModule.kt`에 이미 `fallbackToDestructiveMigration()`이
설정돼 있어 별도 마이그레이션 스크립트 없이 버전만 올리면 된다(로컬 캐시가 초기화되지만, 앱 시작 시
`refreshSchedules()`가 Firestore에서 다시 채운다).

### Firestore `schedules` 컬렉션 스키마

지금은 문서 하나에 `startTime`(Timestamp, 날짜+시간 결합)만 있고 여기서 `date`/`startTime`을 파생시킨다.
이 방식은 시간 미정 문서를 표현할 수 없고(필드 자체가 없어야 하는데, `orderBy("startTime")` 쿼리가
그 필드 없는 문서를 통째로 걸러버림), 그래서 필드를 분리한다:

- `date`: string, `"yyyy-MM-dd"` — 필수, 항상 존재
- `startTime`: string, `"HH:mm"` — 선택. 없으면 시간 미정 활동
- `title`: string — 필수
- `description`: string — 선택
- `category`: string — 선택

### `ScheduleRepositoryImpl.refreshSchedules()`

- 쿼리를 `.orderBy("startTime")` → `.orderBy("date")`로 변경 (시간 미정 문서도 반드시 포함되도록).
- 파싱 로직 변경:
  ```kotlin
  val dateStr = doc.getString("date") ?: return@mapNotNull null
  val date = LocalDate.parse(dateStr)
  val startTime = doc.getString("startTime")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
  ```
- 나머지(`title`/`description`/`category`) 파싱은 기존과 동일.

### `ScheduleViewModel.generateSampleSchedules()`

기존 4개 샘플에 시간 미정 샘플 1개를 추가해서 새 UI가 바로 보이게 한다:

```kotlin
StreamSchedule(
    id = "sample_5",
    date = today.plusDays(1),
    startTime = null,
    title = "오늘은 개인 일정 날이에요",
    category = "휴방",
    description = "다음 방송에서 만나요!",
)
```

## UI 계층 (`ScheduleScreen.kt` 재작성)

기존 파일 시그니처(`ScheduleScreen(viewModel, onBack)`, `ScheduleContent(schedules, onBack)`)는 유지하고
내부 구현만 재작성한다.

### 1. 캘린더 영역 (`WeekStrip` ↔ `MonthCalendar` 토글)

onlyou의 `WeekStrip`/`MonthCalendar`/드래그 제스처 로직을 그대로 이식하되 색상은 `MiyaTheme.colors`
(연갈색 primary, 그레이 계열)로, 요일 라벨은 이미 있는 한국어 패턴을 따른다.

- 기본은 `WeekStrip`(월~일 7일, 선택 날짜 하이라이트, 일정 있는 날 점 표시).
- 캘린더 영역을 위로 스와이프하거나 화살표 아이콘을 탭하면 `MonthCalendar`(월간 그리드)로 확장,
  아래로 스와이프/탭하면 다시 축소.
- 좌우 스와이프로 주/월 이동.
- 로컬 상태(`remember`): `selectedDate`, `weekOffset`, `monthOffset`, `isCalendarExpanded` — onlyou와
  동일하게 순수 UI 상태로 관리, ViewModel에 올리지 않는다.

### 2. 선택된 날짜 헤더

"7월 15일 (수)" 형식 + 그 날 일정 개수 뱃지(1개 이상일 때만 표시).

### 3. 타임라인 리스트

`schedules.filter { it.date == selectedDate }`로 필터링 후:

- `startTime == null`인 항목들 먼저 "시간 미정" 소제목 아래 표시.
- `startTime != null`인 항목들을 시간순 정렬해 그 아래 표시.
- 카드 UI는 기존 `ScheduleItem`을 재사용하되, `startTime`이 null이면 시간 텍스트 대신 `category`
  뱃지(예: "휴방")만 강조 표시.
- 둘 다 없으면(그 날 일정 전무) 빈 상태 문구 — onlyou의 "채팅하면 AI가~" 대신 팬 시점 문구로 교체
  (예: "이 날은 예정된 소식이 없어요").

### 4. 다가오는 일정 섹션

선택 날짜 이후 8일 이내, 최대 3개. onlyou의 `UpcomingItem` 컴팩트 스타일을 참고해 새로 작성(시간
미정 항목은 시간 자리에 `category` 텍스트 표시).

### 5. 제외 항목

onlyou 원본에 있는 다음 요소는 이번 스코프에서 만들지 않는다: "AI 관리하는 일정" 배지, `AiBriefingCard`,
추가(+) 버튼, 추가/수정 `AddScheduleBottomSheet`, 스와이프 삭제, 인터넷 연결 체크/스낵바(오프라인 안내).

## 테스트 범위

이 저장소는 Compose UI 테스트 인프라가 없다(기존 관행). 검증은:
- 컴파일 성공(`./gradlew :app:compileDebugKotlin`)
- `@Preview`(`ScheduleContentPreview`)에 시간 미정 목업 데이터 추가해서 확인
- 에뮬레이터 수동 확인: 주간 ↔ 월간 토글, 좌우 스와이프로 주/월 이동, 날짜 선택 시 타임라인 갱신,
  시간 미정 섹션 렌더링, 빈 날짜 상태, 다가오는 일정 섹션
