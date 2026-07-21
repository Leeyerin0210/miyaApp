# 스케쥴표 onlyou 캘린더 인터랙션 재구성 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `ScheduleScreen`을 onlyou 프로젝트의 주간/월간 캘린더 인터랙션으로 재구성하고, 방송 없는 날의 활동("시간 미정" 일정)을 표시할 수 있게 한다.

**Architecture:** `StreamSchedule.startTime`을 nullable로 바꿔 "시간 미정" 일정을 표현한다. 이 변경이 `HomeDefaults`, `AlarmViewModel`, `BroadcastAlarmScheduler` 세 곳의 컴파일을 깨뜨리므로 먼저 고친다. 그다음 Room DB(버전 bump)와 Firestore 스키마(`date`+선택적 `startTime` 분리)를 조정한다. 마지막으로 `ScheduleScreen.kt`를 주간 스트립 ↔ 월간 캘린더 토글 + 선택 날짜 타임라인 + 다가오는 일정 섹션으로 재작성한다. onlyou의 추가/수정/삭제 CRUD 기능은 가져오지 않는다(읽기 전용 유지).

**Tech Stack:** Kotlin, Jetpack Compose (Material3), Hilt, Room, Firebase Firestore, JUnit4(순수 함수 단위 테스트)

## Global Constraints

- Compose UI 테스트 인프라가 이 저장소에 없다 — 검증은 순수 함수(단위 테스트)는 JUnit으로, Compose 화면은 컴파일 성공 + 수동 시나리오 확인으로 한다 (기존 관행, `docs/superpowers/specs/2026-07-19-login-email-auth-design.md` 참고).
- Room `MiyaDatabase`는 `fallbackToDestructiveMigration()`이 이미 설정되어 있다(`DatabaseModule.kt`) — 스키마 변경 시 버전만 올리면 되고 별도 마이그레이션 스크립트는 불필요하다.
- Firestore `schedules` 컬렉션에는 현재 실제 데이터가 없다(샘플만 로컬 생성 중) — 스키마를 바꿔도 마이그레이션 부담이 없다.
- 새 컴포넌트 색상은 반드시 `MiyaTheme.colors`(background/surfaceA/onSurfaceA/surfaceB/onSurfaceB/primary/secondary/neutral)를 통해서만 참조한다 — 하드코딩된 hex 값 금지.

---

### Task 1: 도메인 모델 확장 — `StreamSchedule.startTime` nullable + `HomeDefaults.selectNextBroadcast` 수정

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt:25-33`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt:35-41`
- Test: `app/src/test/java/com/nemuria/miya/HomeDefaultsTest.kt`

**Interfaces:**
- Produces: `StreamSchedule.startTime: java.time.LocalTime?` (nullable — null이면 "시간 미정" 활동). `HomeDefaults.selectNextBroadcast(schedules: List<StreamSchedule>, now: LocalDateTime): StreamSchedule?` — 시그니처는 그대로지만, 이제 `startTime == null`인 일정은 항상 제외한다(보장: 반환값이 non-null이면 그 `startTime`도 항상 non-null).

`startTime`을 nullable로 바꾸는 순간 `HomeDefaults.kt`의 `LocalDateTime.of(it.date, it.startTime)` 호출이 타입 에러가 난다. Kotlin 타입 시스템 특성상 두 파일을 동시에 고쳐야 컴파일이 되므로, 아래 Step 1-2를 묶어서 진행한다.

- [ ] **Step 1: `StreamSchedule.startTime`을 nullable로 변경**

`app/src/main/java/com/nemuria/miya/domain/model/Models.kt`의 `StreamSchedule`을 아래로 교체:

```kotlin
data class StreamSchedule(
    val id: String = "",
    val date: java.time.LocalDate,
    val startTime: java.time.LocalTime?,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val isAlarmEnabled: Boolean = false,
)
```

- [ ] **Step 2: `HomeDefaults.selectNextBroadcast`가 시간 미정 일정을 제외하도록 수정**

`app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt`의 `selectNextBroadcast` 함수를 아래로 교체:

```kotlin
    fun selectNextBroadcast(
        schedules: List<StreamSchedule>,
        now: LocalDateTime,
    ): StreamSchedule? =
        schedules
            .mapNotNull { schedule ->
                val startTime = schedule.startTime ?: return@mapNotNull null
                schedule to LocalDateTime.of(schedule.date, startTime)
            }
            .filter { (_, dateTime) -> dateTime.isAfter(now) }
            .minByOrNull { (_, dateTime) -> dateTime }
            ?.first
```

- [ ] **Step 3: 시간 미정 일정 제외 동작에 대한 새 테스트 작성**

`app/src/test/java/com/nemuria/miya/HomeDefaultsTest.kt`의 마지막 `@Test` 함수 다음(클래스 닫는 `}` 이전)에 추가:

```kotlin

    @Test
    fun `selectNextBroadcast는 시간 미정 일정을 다음 방송 후보에서 제외한다`() {
        val now = LocalDateTime.of(2026, 7, 14, 12, 0)
        val schedules = listOf(
            schedule("untimed", LocalDate.of(2026, 7, 14), LocalTime.of(20, 0)).copy(startTime = null),
            schedule("timed", LocalDate.of(2026, 7, 15), LocalTime.of(20, 0)),
        )

        assertEquals("timed", HomeDefaults.selectNextBroadcast(schedules, now)?.id)
    }
```

- [ ] **Step 4: 테스트 실행해서 통과 확인**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.HomeDefaultsTest"`
Expected: `HomeDefaultsTest` 클래스의 테스트 4개(기존 3개 + 신규 1개) 모두 PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/domain/model/Models.kt app/src/main/java/com/nemuria/miya/ui/home/HomeDefaults.kt app/src/test/java/com/nemuria/miya/HomeDefaultsTest.kt
git commit -m "feat: StreamSchedule.startTime을 nullable로 확장해 시간 미정 일정 지원"
```

---

### Task 2: 다운스트림 컴파일 오류 수정 — `AlarmViewModel`, `HomeViewModel`, `BroadcastAlarmScheduler`

Task 1의 `startTime` nullable 변경으로 인해 `schedule.startTime`을 non-null처럼 쓰던 세 파일이 컴파일에 실패한다. 이 저장소엔 이 세 파일에 대한 기존 단위 테스트가 없으므로(ViewModel/Android 의존성 때문), 검증은 컴파일 성공으로 한다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt:126-139`
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmViewModel.kt:68-86`
- Modify: `app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt:44-64`

**Interfaces:**
- Consumes: `StreamSchedule.startTime: LocalTime?`, `HomeDefaults.selectNextBroadcast(...): StreamSchedule?` (Task 1에서 생성 — 반환값이 non-null이면 `startTime`도 항상 non-null이라는 보장을 안전하게 다시 확인하며 사용한다).
- Produces: 세 파일 모두 이전과 동일한 public 시그니처 유지 (`HomeViewModel.uiState`, `AlarmViewModel.nextBroadcast`, `BroadcastAlarmScheduler.sync()`) — 내부 로직만 null-safe하게 조정.

- [ ] **Step 1: `HomeViewModel.kt`의 `toUi()` 확장 함수를 nullable-safe로 수정**

`app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt:126-139`의 `private fun StreamSchedule.toUi(today: LocalDate): NextBroadcastUi` 전체를 아래로 교체 (반환 타입이 `NextBroadcastUi?`로 바뀐다 — 호출부인 89번 줄 `next?.toUi(dateTimeProvider.nowLocalDate())`는 이미 safe call이라 수정 불필요, `HomeUiState.nextBroadcast`도 이미 `NextBroadcastUi?`라 그대로 대입 가능):

```kotlin
    private fun StreamSchedule.toUi(today: LocalDate): NextBroadcastUi? {
        val time = startTime ?: return null
        val dayText = when (date) {
            today -> "오늘"
            today.plusDays(1) -> "내일"
            else -> "${date.monthValue}.${date.dayOfMonth} (${date.dayOfWeek.koreanShort()})"
        }
        val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        val ampm = if (time.hour < 12) "오전" else "오후"
        return NextBroadcastUi(
            dayText = dayText,
            timeText = "$ampm $hour12:${"%02d".format(time.minute)}",
            title = title,
        )
    }
```

- [ ] **Step 2: `AlarmViewModel.kt`의 `nextBroadcast` StateFlow를 nullable-safe로 수정**

`app/src/main/java/com/nemuria/miya/ui/alarm/AlarmViewModel.kt:68-86`의 `nextBroadcast` 프로퍼티 전체를 아래로 교체:

```kotlin
    val nextBroadcast: StateFlow<NextBroadcastAlarmUi?> = scheduleRepository.getAllSchedules()
        .map { schedules ->
            val now = dateTimeProvider.nowLDT()
            val next = HomeDefaults.selectNextBroadcast(schedules, now) ?: return@map null
            val startTime = next.startTime ?: return@map null
            val target = LocalDateTime.of(next.date, startTime)
            val hour12 = if (startTime.hour % 12 == 0) 12 else startTime.hour % 12
            val ampm = if (startTime.hour < 12) "오전" else "오후"
            NextBroadcastAlarmUi(
                dayText = when (next.date) {
                    now.toLocalDate() -> "오늘"
                    now.toLocalDate().plusDays(1) -> "내일"
                    else -> "${next.date.monthValue}.${next.date.dayOfMonth} (${next.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)})"
                },
                timeText = "$ampm $hour12:${"%02d".format(startTime.minute)}",
                countdownText = formatCountdown(target, now),
                category = next.category,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
```

- [ ] **Step 3: `BroadcastAlarmScheduler.kt`의 `sync()`가 시간 미정 일정을 건너뛰도록 수정**

`app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt:44-64`를 아래로 교체 (시간 미정 일정은 알람을 예약할 시각이 없으므로 건너뛴다. 기존에 `LocalDateTime.of`를 두 번 계산하던 것도 한 번으로 줄인다):

```kotlin
            val schedules = scheduleRepository.getAllSchedules().first()
            val upcoming = schedules.mapNotNull { schedule ->
                val startTime = schedule.startTime ?: return@mapNotNull null
                val dt = LocalDateTime.of(schedule.date, startTime)
                if (dt.isAfter(now) && dt.isBefore(horizon)) schedule to dt else null
            }

            val nextIds = mutableSetOf<String>()
            upcoming.forEach { (schedule, dt) ->
                if (DndChecker.isBlocked(dt, windows)) return@forEach

                val triggerAtMillis = dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                alarmScheduler.scheduleExact(
                    requestCode = requestCode(schedule.id),
                    triggerAtMillis = triggerAtMillis,
                    voiceId = settings.voiceId,
                    title = "미야 방송: ${schedule.title}",
                    isBroadcast = true,
                )
                nextIds.add(schedule.id)
            }
```

- [ ] **Step 4: 전체 프로젝트 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL (경고는 있어도 되지만 에러 없어야 함)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt app/src/main/java/com/nemuria/miya/ui/alarm/AlarmViewModel.kt app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt
git commit -m "fix: startTime nullable 변경에 따른 다음 방송 계산 로직 3곳 수정"
```

---

### Task 3: 로컬 DB + Firestore 스키마 변경

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Entities.kt:31-40`
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Database.kt:73`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/ScheduleRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt:51-88`

**Interfaces:**
- Consumes: `StreamSchedule.startTime: LocalTime?` (Task 1).
- Produces: `StreamScheduleEntity.startTime: LocalTime?`. `MiyaDatabase` 버전 10. Firestore `schedules` 문서 스키마 — `date`(string, `"yyyy-MM-dd"`, 필수) + `startTime`(string, `"HH:mm"`, 선택) + `title`/`description`/`category`(기존과 동일). `ScheduleViewModel`이 시간 미정 샘플 1개를 포함한 총 5개 샘플을 생성.

- [ ] **Step 1: `StreamScheduleEntity.startTime`을 nullable로 변경**

`app/src/main/java/com/nemuria/miya/data/local/Entities.kt:31-40`의 `StreamScheduleEntity`를 아래로 교체:

```kotlin
@Entity(tableName = "stream_schedules")
data class StreamScheduleEntity(
    @PrimaryKey val id: String,
    val date: LocalDate,
    val startTime: LocalTime?,
    val title: String,
    val description: String?,
    val category: String?,
    val isAlarmEnabled: Boolean,
)
```

- [ ] **Step 2: Room DB 버전 bump**

`app/src/main/java/com/nemuria/miya/data/local/Database.kt:73`에서 `version = 9,`를 `version = 10,`로 변경. (`DatabaseModule.kt`에 이미 `fallbackToDestructiveMigration()`이 설정돼 있어 마이그레이션 스크립트 작성은 불필요.)

- [ ] **Step 3: `ScheduleRepositoryImpl`의 Firestore 파싱 로직을 `date`+선택적 `startTime` 스키마로 변경**

`app/src/main/java/com/nemuria/miya/data/repository/ScheduleRepositoryImpl.kt` 파일 전체를 아래로 교체:

```kotlin
package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.nemuria.miya.data.local.StreamScheduleDao
import com.nemuria.miya.data.local.StreamScheduleEntity
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.domain.repository.ScheduleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

class ScheduleRepositoryImpl @Inject constructor(
    private val scheduleDao: StreamScheduleDao,
    private val firestore: FirebaseFirestore
) : ScheduleRepository {

    override fun getAllSchedules(): Flow<List<StreamSchedule>> {
        return scheduleDao.getAllSchedules().map { entities ->
            entities.map { it.toDomainModel() }
        }
    }

    override suspend fun refreshSchedules() {
        try {
            // Firestore에서 스케줄 컬렉션을 가져오고, 날짜순으로 정렬
            // (시간 미정 문서는 startTime 필드가 없을 수 있어 orderBy 기준을 date로 둔다)
            val snapshot = firestore.collection("schedules")
                .orderBy("date")
                .get()
                .await()

            val remoteSchedules = snapshot.documents.mapNotNull { doc ->
                val dateStr = doc.getString("date") ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@mapNotNull null
                val startTime = doc.getString("startTime")
                    ?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

                StreamScheduleEntity(
                    id = doc.id,
                    date = date,
                    startTime = startTime,
                    title = doc.getString("title") ?: "제목 없음",
                    description = doc.getString("description"),
                    category = doc.getString("category"),
                    isAlarmEnabled = false
                )
            }

            // 데이터 동기화: 원격 데이터로 로컬 DB를 업데이트
            // (참고: 여기서는 간단히 추가만 하지만, 실제로는 기존 중복 데이터를 처리하는 로직이 필요할 수 있습니다)
            remoteSchedules.forEach { 
                scheduleDao.insertSchedule(it) 
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun insertSchedule(schedule: StreamSchedule) {
        scheduleDao.insertSchedule(schedule.toEntity())
    }

    override suspend fun updateSchedule(schedule: StreamSchedule) {
        scheduleDao.updateSchedule(schedule.toEntity())
    }

    override suspend fun deleteSchedule(schedule: StreamSchedule) {
        scheduleDao.deleteSchedule(schedule.toEntity())
    }

    private fun StreamScheduleEntity.toDomainModel() = StreamSchedule(
        id = id,
        date = date,
        startTime = startTime,
        title = title,
        description = description,
        category = category,
        isAlarmEnabled = isAlarmEnabled
    )

    private fun StreamSchedule.toEntity() = StreamScheduleEntity(
        id = id,
        date = date,
        startTime = startTime,
        title = title,
        description = description,
        category = category,
        isAlarmEnabled = isAlarmEnabled
    )
}
```

- [ ] **Step 4: 샘플 데이터에 시간 미정 일정 1개 추가**

`app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt:51-88`의 `generateSampleSchedules` 함수를 아래로 교체 (기존 4개 샘플 뒤에 `sample_5`를 추가):

```kotlin
    private suspend fun generateSampleSchedules() {
        val today = LocalDate.now()
        val samples = listOf(
            StreamSchedule(
                id = "sample_1",
                date = today,
                startTime = LocalTime.of(20, 0),
                title = "오늘의 수다 방송",
                category = "Chatting",
                description = "새로운 기능 업데이트 소식!"
            ),
            StreamSchedule(
                id = "sample_2",
                date = today.plusDays(2),
                startTime = LocalTime.of(21, 0),
                title = "공포 게임 특집",
                category = "Horror Game",
                description = "절대 소리 지르지 않기 챌린지"
            ),
            StreamSchedule(
                id = "sample_3",
                date = today.plusDays(7),
                startTime = LocalTime.of(22, 0),
                title = "1주일 뒤 노래 방송",
                category = "Singing",
                description = "미리 예약해두는 특별 라이브"
            ),
            StreamSchedule(
                id = "sample_4",
                date = today.plusDays(10),
                startTime = LocalTime.of(19, 0),
                title = "다음 주말 대청소 방송",
                category = "Planning",
                description = "시청자들과 함께하는 방 청소"
            ),
            StreamSchedule(
                id = "sample_5",
                date = today.plusDays(1),
                startTime = null,
                title = "오늘은 개인 일정 날이에요",
                category = "휴방",
                description = "다음 방송에서 만나요!"
            )
        )
        samples.forEach { repository.insertSchedule(it) }
    }
```

- [ ] **Step 5: 전체 프로젝트 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/data/local/Entities.kt app/src/main/java/com/nemuria/miya/data/local/Database.kt app/src/main/java/com/nemuria/miya/data/repository/ScheduleRepositoryImpl.kt app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt
git commit -m "feat: 로컬 DB/Firestore 스키마를 date+선택적 startTime으로 확장, 시간 미정 샘플 추가"
```

---

### Task 4: `ScheduleScreen.kt` 재작성 — onlyou 스타일 캘린더 인터랙션

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt` (전체 교체)

**Interfaces:**
- Consumes: `StreamSchedule(id, date: LocalDate, startTime: LocalTime?, title, description?, category?, isAlarmEnabled)` (Task 1/3), `ScheduleViewModel.schedules: StateFlow<List<StreamSchedule>>` / `.isLoading: StateFlow<Boolean>` (변경 없음), `MiyaTheme.colors`, `GhanaText`, `GradientDivider` (기존 컴포넌트, 변경 없음).
- Produces: `ScheduleScreen(viewModel, onBack)` / `ScheduleContent(schedules, onBack)` — public 시그니처는 이전과 동일하게 유지.

**범위 밖(이번 작업에서 만들지 않음):** onlyou의 "AI 관리하는 일정" 배지, `AiBriefingCard`, 추가(+) 버튼, 추가/수정 바텀시트, 스와이프 삭제, 오프라인 스낵바.

- [ ] **Step 1: `ScheduleScreen.kt` 전체를 아래 내용으로 교체**

`app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt`:

```kotlin
package com.nemuria.miya.ui.schedule

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.ui.components.GhanaText
import com.nemuria.miya.ui.components.GradientDivider
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.PretendardTypography
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WeekDayLabels = listOf("월", "화", "수", "목", "금", "토", "일")
private val SelectedDateFormatter = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)
private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val schedules by viewModel.schedules.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    BackHandler(onBack = onBack)

    if (isLoading) {
        ScheduleSkeleton()
    } else {
        ScheduleContent(
            schedules = schedules,
            onBack = onBack,
        )
    }
}

@Composable
private fun ScheduleSkeleton() {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.33f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.secondary.copy(alpha = 0.15f), Color.Transparent),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 40.dp)
                .padding(horizontal = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(28.dp)
                    .background(colors.neutral.copy(alpha = 0.3f), RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(20.dp)
                    .background(colors.neutral.copy(alpha = 0.2f), RoundedCornerShape(4.dp)),
            )

            Spacer(Modifier.height(16.dp))
            GradientDivider(
                gradientColors = listOf(Color.Transparent, colors.neutral.copy(alpha = 0.3f), Color.Transparent),
                thickness = 2.dp,
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(24.dp),
                userScrollEnabled = false,
                contentPadding = PaddingValues(bottom = 140.dp),
            ) {
                items(7) {
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        Column(
                            modifier = Modifier.width(44.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .height(16.dp)
                                    .background(colors.neutral.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(colors.neutral.copy(alpha = 0.3f), RoundedCornerShape(4.dp)),
                            )
                        }
                        Spacer(Modifier.width(16.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .background(colors.neutral.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.4f)
                                    .height(12.dp)
                                    .background(colors.neutral.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleContent(
    schedules: List<StreamSchedule>,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var weekOffset by remember { mutableStateOf(0L) }
    var monthOffset by remember { mutableStateOf(0L) }
    var isCalendarExpanded by remember { mutableStateOf(false) }

    val baseMonday = remember(weekOffset) {
        val today = LocalDate.now()
        today.minusDays(today.dayOfWeek.value.toLong() - 1).plusWeeks(weekOffset)
    }
    val weekDays = (0..6).map { baseMonday.plusDays(it.toLong()) }

    val currentMonth = remember(monthOffset) { YearMonth.now().plusMonths(monthOffset) }
    val monthDays = remember(currentMonth) {
        val firstDayOfMonth = currentMonth.atDay(1)
        val startOffset = firstDayOfMonth.dayOfWeek.value - 1
        val daysInMonth = currentMonth.lengthOfMonth()
        val totalCells = startOffset + daysInMonth
        val weeks = if (totalCells % 7 == 0) totalCells / 7 else totalCells / 7 + 1
        (0 until weeks * 7).map { firstDayOfMonth.plusDays((it - startOffset).toLong()) }
    }

    val scheduleDatesInWeek = weekDays.filter { day -> schedules.any { it.date == day } }.toSet()
    val scheduleDatesInMonth = monthDays.filter { day -> schedules.any { it.date == day } }.toSet()

    val schedulesOnSelectedDate = schedules.filter { it.date == selectedDate }
    val untimedSchedules = schedulesOnSelectedDate.filter { it.startTime == null }
    val timedSchedules = schedulesOnSelectedDate.filter { it.startTime != null }.sortedBy { it.startTime }

    val upcoming = schedules
        .filter { it.date.isAfter(selectedDate) && it.date.isBefore(selectedDate.plusDays(8)) }
        .sortedWith(compareBy({ it.date }, { it.startTime ?: LocalTime.MAX }))
        .take(3)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 16.dp)
                .padding(horizontal = 16.dp),
        ) {
            ScheduleHeader(onBack = onBack)

            Spacer(Modifier.height(16.dp))

            CalendarArea(
                isExpanded = isCalendarExpanded,
                onToggleExpanded = { isCalendarExpanded = !isCalendarExpanded },
                weekDays = weekDays,
                monthDays = monthDays,
                currentMonth = currentMonth,
                selectedDate = selectedDate,
                scheduleDatesInWeek = scheduleDatesInWeek,
                scheduleDatesInMonth = scheduleDatesInMonth,
                onPrevWeek = { weekOffset-- },
                onNextWeek = { weekOffset++ },
                onPrevMonth = { monthOffset-- },
                onNextMonth = { monthOffset++ },
                onDateSelect = { selectedDate = it },
            )

            Spacer(Modifier.height(16.dp))
            GradientDivider(
                gradientColors = listOf(Color.Transparent, colors.primary, Color.Transparent),
                thickness = 2.dp,
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 140.dp),
            ) {
                item {
                    SelectedDateHeader(
                        selectedDate = selectedDate,
                        scheduleCount = schedulesOnSelectedDate.size,
                    )
                }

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

                if (upcoming.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = colors.surfaceB)
                        Spacer(Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = colors.secondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "다가오는 일정",
                                fontSize = 13.sp,
                                color = colors.onSurfaceA,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    items(upcoming, key = { "up_${it.id}" }) { schedule ->
                        UpcomingItem(schedule = schedule)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleHeader(onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(end = 8.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = colors.primary,
                modifier = Modifier.size(28.dp),
            )
        }

        GhanaText(
            text = "Weekly Schedule",
            fontSize = 32.sp,
            color = colors.primary,
        )
    }
}

@Composable
private fun CalendarArea(
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    weekDays: List<LocalDate>,
    monthDays: List<LocalDate>,
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    scheduleDatesInWeek: Set<LocalDate>,
    scheduleDatesInMonth: Set<LocalDate>,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(isExpanded) {
                var dragAccumulator = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onDragEnd = {
                        if (dragAccumulator > 50) {
                            if (!isExpanded) onToggleExpanded()
                        } else if (dragAccumulator < -50) {
                            if (isExpanded) onToggleExpanded()
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccumulator += dragAmount
                    },
                )
            }
            .pointerInput(isExpanded) {
                var dragAccumulator = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onDragEnd = {
                        if (dragAccumulator > 50) {
                            if (isExpanded) onPrevMonth() else onPrevWeek()
                        } else if (dragAccumulator < -50) {
                            if (isExpanded) onNextMonth() else onNextWeek()
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulator += dragAmount
                    },
                )
            },
    ) {
        AnimatedContent(
            targetState = isExpanded,
            transitionSpec = {
                if (targetState) {
                    slideInVertically { height -> -height } + fadeIn() togetherWith
                        slideOutVertically { height -> height } + fadeOut()
                } else {
                    slideInVertically { height -> height } + fadeIn() togetherWith
                        slideOutVertically { height -> -height } + fadeOut()
                }
            },
            label = "CalendarAnimation",
        ) { expanded ->
            if (expanded) {
                MonthCalendar(
                    monthDays = monthDays,
                    currentMonth = currentMonth,
                    selectedDate = selectedDate,
                    scheduleDates = scheduleDatesInMonth,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth,
                    onDateSelect = onDateSelect,
                )
            } else {
                WeekStrip(
                    weekDays = weekDays,
                    selectedDate = selectedDate,
                    scheduleDates = scheduleDatesInWeek,
                    onPrevWeek = onPrevWeek,
                    onNextWeek = onNextWeek,
                    onDateSelect = onDateSelect,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleExpanded,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = "달력 확장/축소",
                tint = colors.neutral,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun WeekStrip(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    scheduleDates: Set<LocalDate>,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevWeek, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.ChevronLeft,
                contentDescription = "이전 주",
                tint = colors.neutral,
                modifier = Modifier.size(20.dp),
            )
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            weekDays.forEachIndexed { index, date ->
                val isSelected = date == selectedDate
                val isToday = date == LocalDate.now()
                val hasSchedule = date in scheduleDates
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) colors.primary else Color.Transparent,
                    animationSpec = tween(200),
                    label = "weekDayBg",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onDateSelect(date) },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = WeekDayLabels[index],
                        fontSize = 10.sp,
                        color = if (isSelected) colors.background else colors.neutral,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = date.dayOfMonth.toString(),
                        fontSize = 15.sp,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            isSelected -> colors.background
                            isToday -> colors.primary
                            else -> colors.onSurfaceA
                        },
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasSchedule) {
                                    if (isSelected) colors.background else colors.secondary
                                } else {
                                    Color.Transparent
                                },
                            ),
                    )
                }
            }
        }
        IconButton(onClick = onNextWeek, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "다음 주",
                tint = colors.neutral,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun MonthCalendar(
    monthDays: List<LocalDate>,
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    scheduleDates: Set<LocalDate>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "이전 달",
                    tint = colors.neutral,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = "${currentMonth.year}년 ${currentMonth.monthValue}월",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceA,
            )
            IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "다음 달",
                    tint = colors.neutral,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WeekDayLabels.forEach { label ->
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = colors.neutral,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        monthDays.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                week.forEach { date ->
                    val isSelected = date == selectedDate
                    val isToday = date == LocalDate.now()
                    val hasSchedule = date in scheduleDates
                    val isCurrentMonth = date.monthValue == currentMonth.monthValue
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) colors.primary else Color.Transparent,
                        animationSpec = tween(200),
                        label = "monthDayBg",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onDateSelect(date) },
                            )
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            fontSize = 15.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                isSelected -> colors.background
                                isToday -> colors.primary
                                isCurrentMonth -> colors.onSurfaceA
                                else -> colors.neutral.copy(alpha = 0.5f)
                            },
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasSchedule) {
                                        if (isSelected) colors.background else colors.secondary
                                    } else {
                                        Color.Transparent
                                    },
                                ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SelectedDateHeader(selectedDate: LocalDate, scheduleCount: Int) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = selectedDate.format(SelectedDateFormatter),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurfaceA,
        )
        if (scheduleCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "${scheduleCount}개",
                    fontSize = 12.sp,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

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

@Composable
private fun ScheduleItem(
    schedule: StreamSchedule,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceA),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(colors.primary.copy(alpha = 0.3f), Color.Transparent),
            ),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val startTime = schedule.startTime
                    if (startTime != null) {
                        Text(
                            text = startTime.format(TimeFormatter),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        schedule.category?.let {
                            Spacer(modifier = Modifier.width(10.dp))
                            CategoryTag(it)
                        }
                    } else {
                        schedule.category?.let { CategoryTag(it) }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                GhanaText(
                    text = schedule.title,
                    fontSize = 20.sp,
                    color = colors.onSurfaceA,
                )

                schedule.description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceA,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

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

@Composable
private fun UpcomingItem(schedule: StreamSchedule) {
    val colors = MiyaTheme.colors
    val dateText = schedule.date.format(SelectedDateFormatter)
    val timeText = schedule.startTime?.format(TimeFormatter) ?: "시간 미정"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceA)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = schedule.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceA,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$dateText · $timeText",
                fontSize = 11.sp,
                color = colors.neutral,
            )
        }
    }
}

@Composable
private fun CategoryTag(category: String) {
    val colors = MiyaTheme.colors
    Surface(
        shape = CircleShape,
        color = colors.primary.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.2f)),
    ) {
        Text(
            text = category,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = colors.primary,
            fontWeight = FontWeight.Bold,
            style = PretendardTypography.labelMedium,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ScheduleContentPreview() {
    val mockSchedules = listOf(
        StreamSchedule(
            id = "1",
            date = LocalDate.now(),
            startTime = LocalTime.of(19, 0),
            category = "게임",
            title = "미야의 종합 게임 방송",
            description = "오늘은 공포 게임을 해볼 거에요!",
            isAlarmEnabled = true,
        ),
        StreamSchedule(
            id = "2",
            date = LocalDate.now(),
            startTime = LocalTime.of(22, 0),
            category = "잡담",
            title = "편안한 라디오 시간",
            description = "자기 전에 같이 수다 떨어요",
            isAlarmEnabled = false,
        ),
        StreamSchedule(
            id = "3",
            date = LocalDate.now(),
            startTime = null,
            category = "휴방",
            title = "오늘은 개인 일정 날이에요",
            description = "다음 방송에서 만나요!",
        ),
    )

    MiyaTheme {
        ScheduleContent(
            schedules = mockSchedules,
            onBack = {},
        )
    }
}
```

- [ ] **Step 2: 전체 프로젝트 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt
git commit -m "feat: ScheduleScreen을 onlyou 스타일 주간/월간 캘린더 인터랙션으로 재구성"
```

- [ ] **Step 4: 에뮬레이터 수동 검증**

앱을 에뮬레이터에 설치 후 스케쥴 탭으로 이동해서 확인:
- 주간 스트립이 기본으로 보이고, 오늘 날짜가 강조돼 있다.
- 아래 화살표 아이콘 탭(또는 캘린더 영역을 아래로 스와이프)하면 월간 캘린더로 확장된다. 위 화살표 탭(또는 위로 스와이프)하면 다시 주간 스트립으로 축소된다.
- 주간/월간 모드 각각에서 좌우 스와이프 시 이전/다음 주(월)로 이동한다.
- 일정이 있는 날짜엔 점 표시가 보인다.
- 날짜를 탭하면 그 날짜의 일정이 아래 타임라인에 반영된다.
- `sample_5`(오늘+1일, 시간 미정 "휴방")가 있는 날짜를 선택하면 "시간 미정" 라벨 아래 카드가 뜨고, 시간 텍스트 없이 카테고리 뱃지만 보인다.
- 일정이 없는 날짜를 선택하면 "이 날은 예정된 소식이 없어요" 빈 상태 문구가 보인다.
- 선택 날짜 기준 8일 이내에 다른 일정이 있으면 "다가오는 일정" 섹션에 최대 3개까지 보인다.
