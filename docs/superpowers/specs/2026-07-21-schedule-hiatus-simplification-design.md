# 휴방 표시를 방송 카드와 시각적으로 분리 (모든 날 = 방송일 or 휴방일)

날짜: 2026-07-21
범위: `ScheduleScreen.kt` — 휴방(시간 미정) 항목의 표시 방식 단순화

## 배경

[[2026-07-20-schedule-onlyou-redesign-design]]에서 `startTime`을 nullable로 바꿔 휴방/시간 미정
활동을 방송과 같은 화면에 넣었다. 하지만 구현된 `ScheduleItem` 카드가 방송이든 휴방이든 동일한
카드 UI(그라데이션 테두리, `CategoryTag` 뱃지, 큰 타이틀 텍스트)를 재사용해서, 사용자가 훑어볼 때
방송 일정과 휴방 안내를 혼동하기 쉽다는 피드백이 나왔다.

논의 과정에서 "모든 날은 방송일 아니면 휴방일이다"라는 더 단순한 프레임으로 재정리했다: 날짜별로
"일정이 아예 없는 빈 상태"라는 제3의 상태를 두지 않고, 그 날에 시간이 정해진 방송이 하나라도 있으면
**방송일**, 없으면 **휴방일**로 이분한다. 휴방일은 카드 UI를 아예 쓰지 않고 텍스트 한 줄로만 표시해
방송 카드와 구조적으로 다르게 만든다.

## 확정 사항 (Q&A)

- 적용 범위: 타임라인 카드, 주간/월간 캘린더 점 표시, 다가오는 일정 섹션 — 셋 다 대상.
- 휴방일 선택 시 화면: 카드 없이 텍스트 한 줄만. 명시적 휴방 데이터(해당 날짜의 `startTime == null`
  문서)가 있으면 `"${category ?: "휴방"} · ${title}"` (예: "휴방 · 오늘은 개인 일정 날이에요"), 없으면
  고정 문구 `"휴방이에요"`.
- 기존 `EmptyDayState`("이 날은 예정된 소식이 없어요")는 제거 — 그 상태 자체가 더 이상 존재하지 않음
  (방송 없는 날은 전부 휴방으로 취급).
- 캘린더 점 표시(`WeekStrip`/`MonthCalendar`)는 `startTime != null`인 날짜만 카운트 — 휴방일은 점이
  안 켜짐.
- "다가오는 일정" 섹션은 `startTime != null` 항목만 포함 — 휴방은 제외.
- `SelectedDateHeader`의 "N개" 배지는 방송일에만 표시, 개수는 `timedSchedules.size` 기준. 휴방일은
  배지 자체를 숨김.

## UI 계층 변경 (`ScheduleScreen.kt`)

### 1. `ScheduleContent`의 날짜 판정 로직

```kotlin
val schedulesOnSelectedDate = schedules.filter { it.date == selectedDate }
val timedSchedules = schedulesOnSelectedDate.filter { it.startTime != null }.sortedBy { it.startTime }
val hiatusSchedule = schedulesOnSelectedDate.firstOrNull { it.startTime == null }
val isHiatusDay = timedSchedules.isEmpty()
```

- 시간이 정해진 항목이 하나라도 있으면 방송일로 간주하고, 같은 날 휴방 문서가 있어도(비정상 데이터)
  무시한다 — 방송이 있으면 그날은 방송일이라는 이분법을 그대로 지킨다.
- `untimedSchedules` 리스트 순회 로직은 제거하고 `hiatusSchedule` 단일 값으로 대체한다(휴방 문서가
  여러 개 있어도 첫 번째만 사용 — 화면엔 텍스트 한 줄만 나오므로).

### 2. 타임라인 렌더링

```kotlin
if (isHiatusDay) {
    item { HiatusLine(schedule = hiatusSchedule) }
} else {
    items(timedSchedules, key = { it.id }) { schedule -> ScheduleItem(schedule = schedule) }
}
```

- `HiatusLine`: 새 컴포저블. 카드/배경/테두리 없이 `Text` 한 줄만, 뉴트럴 톤(`colors.neutral`) 색상,
  기존 `SectionLabel`이나 `CategoryTag`처럼 눈에 띄는 강조 스타일은 쓰지 않는다.
  - `hiatusSchedule != null`: `"${hiatusSchedule.category ?: "휴방"} · ${hiatusSchedule.title}"`
  - `hiatusSchedule == null`: `"휴방이에요"`
- `EmptyDayState` 컴포저블과 그 호출부는 삭제한다(도달 불가능한 상태가 됨).
- "시간 미정" `SectionLabel` 호출부는 삭제한다. `SectionLabel` 컴포저블 자체는 다른 용도로 쓰이지
  않으면 같이 삭제.

### 3. `SelectedDateHeader`

- `scheduleCount` 파라미터에 `timedSchedules.size`를 넘기도록 호출부 변경(현재는
  `schedulesOnSelectedDate.size`).
- 컴포저블 내부 로직(`scheduleCount > 0`일 때만 배지 표시)은 그대로 — 방송이 없으면 자동으로 배지가
  숨겨진다.

### 4. 캘린더 점 표시

```kotlin
val scheduleDatesInWeek = weekDays.filter { day -> schedules.any { it.date == day && it.startTime != null } }.toSet()
val scheduleDatesInMonth = monthDays.filter { day -> schedules.any { it.date == day && it.startTime != null } }.toSet()
```

### 5. 다가오는 일정 섹션

```kotlin
val upcoming = schedules
    .filter { it.startTime != null && it.date.isAfter(selectedDate) && it.date.isBefore(selectedDate.plusDays(8)) }
    .sortedBy { it.startTime }
    .take(3)
```

- 정렬 기준에서 `it.startTime ?: LocalTime.MAX` fallback이 필요 없어진다(전부 non-null이므로
  `sortedBy { it.startTime }`로 단순화).
- `UpcomingItem`의 `timeText = schedule.startTime?.format(TimeFormatter) ?: "시간 미정"` 중 `?:` 분기도
  더 이상 도달하지 않지만, `StreamSchedule.startTime`이 타입상 여전히 nullable이라 컴파일러 요구사항
  때문에 코드는 남긴다(굳이 non-null 단언으로 바꿀 필요 없음).

## 영향받지 않는 부분

- `StreamSchedule` 도메인 모델, Room/Firestore 스키마는 변경 없음(startTime nullable 구조 유지).
- `ScheduleViewModel.generateSampleSchedules()`의 기존 휴방 샘플(`sample_5`)은 그대로 유효 — 명시적
  휴방 데이터가 있는 날 시나리오를 보여준다.
- 홈 화면의 "다음 방송" 계산 로직(startTime nullable 대응, 기존에 이미 수정됨)은 이 작업과 무관.

## 테스트 범위

- 컴파일 성공(`./gradlew :app:compileDebugKotlin`)
- `@Preview`(`ScheduleContentPreview`)에 다음 케이스가 보이도록 목업 데이터 조정:
  - 방송일(시간 있는 카드 1개 이상)
  - 명시적 휴방 데이터가 있는 휴방일 (`"휴방 · 오늘은 개인 일정 날이에요"` 텍스트)
  - 휴방 데이터가 전혀 없는 휴방일 (`"휴방이에요"` 텍스트) — 목업에 스케쥴이 아예 없는 날짜를 하나
    추가해서 확인
- 에뮬레이터 수동 확인: 방송일 ↔ 휴방일 전환 시 카드/텍스트 전환, 캘린더 점이 방송일에만 켜지는지,
  다가오는 일정에 휴방이 안 섞이는지, "N개" 배지가 휴방일엔 안 뜨는지
