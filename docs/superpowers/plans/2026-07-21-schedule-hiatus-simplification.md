# 휴방 표시 단순화 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `ScheduleScreen.kt`에서 휴방(시간 미정) 날짜를 방송 카드와 시각적으로 구분되는 텍스트 한 줄로만
표시하고, "모든 날은 방송일 아니면 휴방일"이라는 이분법을 캘린더 점 표시/다가오는 일정/배지 전반에
일관되게 적용한다.

**Architecture:** 단일 파일(`ScheduleScreen.kt`) 내에서 `ScheduleContent`의 날짜 판정 로직을
`timedSchedules.isEmpty()` 기준의 `isHiatusDay` 플래그로 재정리하고, 기존 `EmptyDayState`/
"시간 미정" `SectionLabel` 렌더링 경로를 새 `HiatusLine` 컴포저블로 대체한다. 캘린더 점 계산과
"다가오는 일정" 필터도 같은 기준(`startTime != null`)으로 통일한다.

**Tech Stack:** Kotlin, Jetpack Compose, Material3 (기존 스택 그대로, 신규 의존성 없음)

## Global Constraints

- 이 저장소는 Compose UI 테스트 인프라가 없음 → 검증은 `./gradlew :app:compileDebugKotlin` 컴파일
  성공과 `@Preview` 목업 확인으로 대체한다 (design doc 테스트 범위 절 그대로).
- `StreamSchedule` 도메인 모델, Room/Firestore 스키마는 변경하지 않는다.
- `ScheduleScreen.kt`의 기존 공개 시그니처(`ScheduleScreen(viewModel, onBack)`,
  `ScheduleContent(schedules, onBack)`)는 유지한다.
- 참조 스펙: `docs/superpowers/specs/2026-07-21-schedule-hiatus-simplification-design.md`

---

### Task 1: 날짜 판정 로직 재작성 (`ScheduleContent`)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:229-239` (변수 계산부)
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:284-289` (`SelectedDateHeader` 호출)

**Interfaces:**
- Consumes: `StreamSchedule.startTime: LocalTime?`, `StreamSchedule.date: LocalDate` (기존 모델, 변경 없음)
- Produces: `isHiatusDay: Boolean`, `hiatusSchedule: StreamSchedule?`, `timedSchedules: List<StreamSchedule>`
  — Task 2에서 그대로 소비한다.

- [x] **Step 1: 날짜별 계산 로직을 교체한다**

`ScheduleScreen.kt:229-239`의 현재 코드:

```kotlin
    val scheduleDatesInWeek = weekDays.filter { day -> schedules.any { it.date == day } }.toSet()
    val scheduleDatesInMonth = monthDays.filter { day -> schedules.any { it.date == day } }.toSet()

    val schedulesOnSelectedDate = schedules.filter { it.date == selectedDate }
    val untimedSchedules = schedulesOnSelectedDate.filter { it.startTime == null }
    val timedSchedules = schedulesOnSelectedDate.filter { it.startTime != null }.sortedBy { it.startTime }

    val upcoming = schedules
        .filter { it.date.isAfter(selectedDate) && it.date.isBefore(selectedDate.plusDays(8)) }
        .sortedWith(compareBy({ it.date }, { it.startTime ?: LocalTime.MAX }))
        .take(3)
```

다음으로 교체:

```kotlin
    val scheduleDatesInWeek = weekDays
        .filter { day -> schedules.any { it.date == day && it.startTime != null } }
        .toSet()
    val scheduleDatesInMonth = monthDays
        .filter { day -> schedules.any { it.date == day && it.startTime != null } }
        .toSet()

    val schedulesOnSelectedDate = schedules.filter { it.date == selectedDate }
    val timedSchedules = schedulesOnSelectedDate.filter { it.startTime != null }.sortedBy { it.startTime }
    val isHiatusDay = timedSchedules.isEmpty()
    val hiatusSchedule = schedulesOnSelectedDate.firstOrNull { it.startTime == null }

    val upcoming = schedules
        .filter { it.startTime != null && it.date.isAfter(selectedDate) && it.date.isBefore(selectedDate.plusDays(8)) }
        .sortedBy { it.startTime }
        .take(3)
```

- [x] **Step 2: `SelectedDateHeader` 호출부의 개수 기준을 방송 개수로 바꾼다**

`ScheduleScreen.kt:284-289`의 현재 코드:

```kotlin
                item {
                    SelectedDateHeader(
                        selectedDate = selectedDate,
                        scheduleCount = schedulesOnSelectedDate.size,
                    )
                }
```

다음으로 교체:

```kotlin
                item {
                    SelectedDateHeader(
                        selectedDate = selectedDate,
                        scheduleCount = timedSchedules.size,
                    )
                }
```

- [x] **Step 3: 컴파일 확인 (아직 `HiatusLine`이 없어 `untimedSchedules` 참조부는 Task 2에서 마저 고침)**

이 시점에는 `untimedSchedules`를 참조하던 아래쪽 렌더링 블록이 아직 남아있어 컴파일이 깨지는 게
정상이다 — Task 2에서 이어서 고친다. 별도 컴파일 확인 없이 다음 태스크로 진행한다.

- [x] **Step 4: 커밋하지 않고 진행**

Task 1과 Task 2는 같은 함수(`ScheduleContent`) 안에서 서로 의존하는 변경이라 중간 상태로 커밋하면
빌드가 깨진 채로 남는다. Task 2까지 마친 뒤 한 번에 커밋한다.

---

### Task 2: 휴방 텍스트 컴포저블 추가, 타임라인 렌더링 교체, 죽은 코드 제거

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:291-306` (LazyColumn 렌더링부)
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:712-733` (`SectionLabel` →
  `HiatusLine`로 교체)
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:799-826` (`EmptyDayState` 삭제)

**Interfaces:**
- Consumes: Task 1이 만든 `isHiatusDay: Boolean`, `hiatusSchedule: StreamSchedule?`,
  `timedSchedules: List<StreamSchedule>`
- Produces: `HiatusLine(schedule: StreamSchedule?)` 컴포저블 (Task 3에서 컴파일 검증 대상)

- [x] **Step 1: 타임라인 렌더링 블록을 교체한다**

`ScheduleScreen.kt:291-306`의 현재 코드:

```kotlin
                if (untimedSchedules.isNotEmpty()) {
                    item { SectionLabel(text = "시간 미정") }
                    items(untimedSchedules, key = { it.id }) { schedule ->
                        ScheduleItem(schedule = schedule)
                    }
                }

                if (timedSchedules.isNotEmpty()) {
                    items(timedSchedules, key = { it.id }) { schedule ->
                        ScheduleItem(schedule = schedule)
                    }
                }

                if (schedulesOnSelectedDate.isEmpty()) {
                    item { EmptyDayState() }
                }
```

다음으로 교체:

```kotlin
                if (isHiatusDay) {
                    item { HiatusLine(schedule = hiatusSchedule) }
                } else {
                    items(timedSchedules, key = { it.id }) { schedule ->
                        ScheduleItem(schedule = schedule)
                    }
                }
```

- [x] **Step 2: `SectionLabel` 컴포저블을 `HiatusLine`으로 교체한다**

`ScheduleScreen.kt:712-733`의 현재 코드:

```kotlin
@Composable
private fun SectionLabel(text: String) {
    val colors = MiyaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(colors.neutral),
        )
        Text(
            text = text,
            fontSize = 12.sp,
            color = colors.neutral,
            fontWeight = FontWeight.Medium,
        )
    }
}
```

다음으로 교체:

```kotlin
@Composable
private fun HiatusLine(schedule: StreamSchedule?) {
    val colors = MiyaTheme.colors
    val text = if (schedule != null) {
        "${schedule.category ?: "휴방"} · ${schedule.title}"
    } else {
        "휴방이에요"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.neutral,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}
```

(`SectionLabel`은 이 파일 내에서 이 위치 한 곳에서만 쓰이던 private 함수라 안전하게 교체 가능하다.)

- [x] **Step 3: `EmptyDayState` 컴포저블을 삭제한다**

`ScheduleScreen.kt:799-826`의 현재 코드 전체를 삭제한다:

```kotlin
@Composable
private fun EmptyDayState(modifier: Modifier = Modifier) {
    val colors = MiyaTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = colors.neutral.copy(alpha = 0.3f),
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = "이 날은 예정된 소식이 없어요",
                color = colors.neutral,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
```

Step 1에서 이미 `EmptyDayState()` 호출부를 없앴으므로, 이 함수 정의만 지우면 된다. (`Icons.Default.CalendarToday`
import는 `UpcomingItem`에서 계속 쓰이므로 그대로 둔다.)

- [x] **Step 4: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`

Expected: `BUILD SUCCESSFUL`. `untimedSchedules`/`EmptyDayState`/`SectionLabel` 미정의 참조 에러가
없어야 한다.

- [x] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt
git commit -m "$(cat <<'EOF'
refactor: 휴방일을 방송 카드 대신 텍스트 한 줄로 표시

방송 카드와 휴방 카드가 같은 스타일을 재사용해 혼동을 일으키는 문제를, "모든
날은 방송일 아니면 휴방일"이라는 이분법으로 재정리해 해결. 방송이 없는 날은
카드 없이 텍스트 한 줄(휴방 데이터 있으면 category·title, 없으면 고정 문구)만
보여주고, 캘린더 점 표시·다가오는 일정·개수 배지도 전부 "방송 있는 날" 기준으로
통일했다.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: Preview 목업 데이터 조정 및 최종 검증

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:892-930` (`ScheduleContentPreview`)

**Interfaces:**
- Consumes: Task 1·2가 만든 `ScheduleContent` 렌더링 경로 (변경 없음, 데이터만 조정)
- Produces: 없음 (최종 검증 태스크)

기존 목업은 방송 2개와 휴방 1개를 전부 같은 날짜(`LocalDate.now()`)에 몰아넣고 있었다. 새 로직에서는
그 날짜에 시간이 정해진 방송이 있으므로 방송일로 판정되어, 같은 날의 휴방 데이터(`id = "3"`)는 화면에
전혀 나타나지 않는다 (Task 1의 "방송이 있으면 그 날은 방송일" 규칙대로 의도된 동작). 휴방 텍스트가
실제로 보이는지 확인하려면 휴방 데이터를 다른 날짜로 옮겨야 한다.

- [x] **Step 1: 휴방 목업 항목의 날짜를 다음 날로 옮긴다**

`ScheduleScreen.kt:914-921`의 현재 코드:

```kotlin
        StreamSchedule(
            id = "3",
            date = LocalDate.now(),
            startTime = null,
            category = "휴방",
            title = "오늘은 개인 일정 날이에요",
            description = "다음 방송에서 만나요!",
        ),
```

다음으로 교체:

```kotlin
        StreamSchedule(
            id = "3",
            date = LocalDate.now().plusDays(1),
            startTime = null,
            category = "휴방",
            title = "오늘은 개인 일정 날이에요",
            description = "다음 방송에서 만나요!",
        ),
```

이제 목업 데이터는 오늘(방송 2개, 방송일 렌더링 확인용)과 내일(휴방 데이터 있음, "휴방 · 오늘은 개인
일정 날이에요" 텍스트 확인용)을 나눠서 커버한다. 모레 이후는 목업에 아무 데이터가 없으므로, 앱을
실행해 그 날짜를 선택하면 고정 문구("휴방이에요") 경로를 확인할 수 있다 — Step 3에서 함께 확인한다.

- [x] **Step 2: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`

Expected: `BUILD SUCCESSFUL`

- [x] **Step 3: 가능하면 에뮬레이터/디바이스에서 수동 확인**

연결된 에뮬레이터나 디바이스가 있으면(`adb devices`로 확인) 앱을 설치해 스케쥴 화면에서 다음을
확인한다:
- 오늘 날짜 선택 시 방송 카드 2개가 그대로 보이는지
- 내일 날짜 선택 시 카드 없이 "휴방 · 오늘은 개인 일정 날이에요" 텍스트만 보이는지
- 데이터가 전혀 없는 날짜 선택 시 "휴방이에요" 텍스트가 보이는지
- 주간/월간 캘린더에서 오늘 날짜에만 점이 켜지고 내일(휴방)에는 점이 안 켜지는지
- "다가오는 일정" 섹션에 내일의 휴방 항목이 섞여 나오지 않는지

연결된 디바이스가 없으면 이 스텝은 생략하고 컴파일 성공 + Preview 렌더링만으로 검증을 마친다(이
저장소의 기존 관행).

- [x] **Step 4: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt
git commit -m "$(cat <<'EOF'
test: 휴방 미리보기 목업을 별도 날짜로 분리

방송이 있는 날은 무조건 방송일로 판정되는 새 규칙 때문에, 방송·휴방 목업이
같은 날짜에 있으면 휴방 텍스트가 Preview에서 보이지 않던 문제를 수정.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```
