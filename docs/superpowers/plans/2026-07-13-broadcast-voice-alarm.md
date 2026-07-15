# 방송 음성 알람 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 미야의 방송 편성표를 기반으로 방송 시작 정각에 미야 음성 알람(풀스크린)이 자동으로 울리게 하되, 유저가 요일별로 지정한 방해금지 시간에는 울리지 않도록 한다. 동시에 기존 반복요일 알람이 발동 후 재예약되지 않는 버그를 고친다.

**Architecture:** Kotlin + Jetpack Compose(MVVM) + Hilt DI + Room + Firebase. 기존 `AlarmReceiver`/`AlarmService`(발동·재생 경로)를 재사용하고, `AlarmScheduler`의 예약 로직에서 공용 함수를 추출해 신규 `BroadcastAlarmScheduler`와 공유한다. 설정(전역 토글/목소리/방해금지)은 Room에 저장하고 Profile 화면에서 편집한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room(SQLite), AlarmManager(`setAlarmClock`), Firebase Firestore(기존 `schedules`/`voices`)

## Global Constraints

- 이 저장소엔 실질 유닛 테스트가 없다. 각 태스크 종료 시 `./gradlew :app:compileDebugKotlin` 컴파일 성공으로 검증을 대체한다. 순수 로직(`DndChecker`)은 손으로 시나리오를 검증한다(태스크 5에 시나리오 표 포함).
- 기존 파일별 코드 스타일(4-space indent, trailing comma 혼재)을 각 파일 기존 스타일대로 유지한다.
- Room DB는 이미 `fallbackToDestructiveMigration()`이 설정되어 있다(`DatabaseModule.kt`) — 버전만 올리면 마이그레이션 코드 불필요.
- 방송 알람 Intent action은 `"com.nemuria.miya.BROADCAST_ALARM"`, 유저 알람은 기존대로 action 없음 — PendingIntent 네임스페이스 충돌 방지.
- 각 태스크 경계에서 프로젝트가 컴파일되어야 한다(빌드가 깨진 채 커밋 금지).

---

### Task 1: 설정 데이터 모델 (Room)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Entities.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Database.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `BroadcastSettingsEntity`, `DndWindowEntity`, `SettingsDao` (`getSettings(): Flow<BroadcastSettingsEntity?>`, `upsertSettings(...)`, `getDndWindows(): Flow<List<DndWindowEntity>>`, `upsertDndWindow(...)`), DB version 9.

- [ ] **Step 1: `Entities.kt`에 두 엔티티 추가**

파일 끝(`MiyaTypeConverters` 다음)에 추가:

```kotlin
@Entity(tableName = "broadcast_settings")
data class BroadcastSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val enabled: Boolean,
    val voiceId: String,
)

@Entity(tableName = "dnd_windows")
data class DndWindowEntity(
    @PrimaryKey val dayOfWeek: Int, // 1=월 .. 7=일 (java.time.DayOfWeek.value)
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
)
```

- [ ] **Step 2: `Database.kt`에 DAO 추가 + 버전 bump**

`VoiceAssetDao`/`ArtistDao`는 이미 이전 작업에서 제거되어 있다(현재 DAO는 `AlarmDao`, `StreamScheduleDao`뿐). 파일에 아래 DAO를 추가:

```kotlin
@Dao
interface SettingsDao {
    @Query("SELECT * FROM broadcast_settings WHERE id = 0")
    fun getSettings(): Flow<BroadcastSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: BroadcastSettingsEntity)

    @Query("SELECT * FROM dnd_windows ORDER BY dayOfWeek")
    fun getDndWindows(): Flow<List<DndWindowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDndWindow(window: DndWindowEntity)
}
```

`@Database` 블록을 아래로 교체:
```kotlin
@Database(
    entities = [
        AlarmEntity::class,
        DDayEntity::class,
        StreamScheduleEntity::class,
        BroadcastSettingsEntity::class,
        DndWindowEntity::class,
    ],
    version = 9,
    exportSchema = false,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
    abstract fun settingsDao(): SettingsDao
}
```

- [ ] **Step 3: `DatabaseModule.kt`에 provider 추가**

```kotlin
    @Provides
    fun provideSettingsDao(database: MiyaDatabase): SettingsDao = database.settingsDao()
```
필요한 import(`com.nemuria.miya.data.local.SettingsDao`) 추가.

- [ ] **Step 4: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/data/local app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt
git commit -m "feat: 방송 알림 설정/방해금지 Room 저장소 추가 (DB v9)"
```

---

### Task 2: BroadcastSettingsRepository + DndChecker

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/domain/model/BroadcastAlarmModels.kt`
- Create: `app/src/main/java/com/nemuria/miya/util/DndChecker.kt`
- Modify: `app/src/main/java/com/nemuria/miya/domain/repository/Repositories.kt`
- Create: `app/src/main/java/com/nemuria/miya/data/repository/BroadcastSettingsRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/AppModule.kt`

**Interfaces:**
- Consumes: `SettingsDao` (Task 1)
- Produces: `domain.model.DndWindow(dayOfWeek: Int, enabled: Boolean, startMinute: Int, endMinute: Int)`, `domain.model.BroadcastAlarmSettings(enabled: Boolean, voiceId: String)`, `util.DndChecker.isBlocked(t: LocalDateTime, windows: List<DndWindow>): Boolean`, `domain.repository.BroadcastSettingsRepository` (`getSettings(): Flow<BroadcastAlarmSettings>`, `getDndWindows(): Flow<List<DndWindow>>`, `suspend setEnabled(Boolean)`, `suspend setVoiceId(String)`, `suspend setDndWindow(DndWindow)`)

- [ ] **Step 1: 도메인 모델 생성**

`app/src/main/java/com/nemuria/miya/domain/model/BroadcastAlarmModels.kt`:
```kotlin
package com.nemuria.miya.domain.model

data class BroadcastAlarmSettings(
    val enabled: Boolean = false,
    val voiceId: String = "",
)

data class DndWindow(
    val dayOfWeek: Int, // 1=월 .. 7=일
    val enabled: Boolean = false,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
)
```

- [ ] **Step 2: `DndChecker` 순수 함수 생성**

`app/src/main/java/com/nemuria/miya/util/DndChecker.kt`:
```kotlin
package com.nemuria.miya.util

import com.nemuria.miya.domain.model.DndWindow
import java.time.LocalDateTime

/**
 * 요일별 방해금지 창(자정 넘김 지원) 판정.
 */
object DndChecker {

    /** [t] 시각이 [windows] 중 하나에라도 걸리면 true. */
    fun isBlocked(t: LocalDateTime, windows: List<DndWindow>): Boolean {
        val byDay = windows.filter { it.enabled }.associateBy { it.dayOfWeek }

        val todayWindow = byDay[t.dayOfWeek.value]
        if (todayWindow != null && isWithin(t, t.toLocalDate(), todayWindow)) return true

        val yesterday = t.minusDays(1)
        val yesterdayWindow = byDay[yesterday.dayOfWeek.value]
        if (yesterdayWindow != null && isCrossMidnight(yesterdayWindow) &&
            isWithin(t, yesterday.toLocalDate(), yesterdayWindow)
        ) {
            return true
        }

        return false
    }

    private fun isCrossMidnight(w: DndWindow) = w.endMinute <= w.startMinute

    private fun isWithin(t: LocalDateTime, windowDate: java.time.LocalDate, w: DndWindow): Boolean {
        val start = windowDate.atStartOfDay().plusMinutes(w.startMinute.toLong())
        val end = if (isCrossMidnight(w)) {
            windowDate.plusDays(1).atStartOfDay().plusMinutes(w.endMinute.toLong())
        } else {
            windowDate.atStartOfDay().plusMinutes(w.endMinute.toLong())
        }
        return !t.isBefore(start) && t.isBefore(end)
    }
}
```

- [ ] **Step 3: `Repositories.kt`에 인터페이스 추가**

파일 끝에 추가(필요 import: `com.nemuria.miya.domain.model.BroadcastAlarmSettings`, `com.nemuria.miya.domain.model.DndWindow`):
```kotlin
interface BroadcastSettingsRepository {
    fun getSettings(): Flow<BroadcastAlarmSettings>
    fun getDndWindows(): Flow<List<DndWindow>>
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setVoiceId(voiceId: String)
    suspend fun setDndWindow(window: DndWindow)
}
```

- [ ] **Step 4: 구현체 생성**

`app/src/main/java/com/nemuria/miya/data/repository/BroadcastSettingsRepositoryImpl.kt`:
```kotlin
package com.nemuria.miya.data.repository

import com.nemuria.miya.data.local.BroadcastSettingsEntity
import com.nemuria.miya.data.local.DndWindowEntity
import com.nemuria.miya.data.local.SettingsDao
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class BroadcastSettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao,
) : BroadcastSettingsRepository {

    override fun getSettings(): Flow<BroadcastAlarmSettings> =
        settingsDao.getSettings().map { entity ->
            entity?.let { BroadcastAlarmSettings(it.enabled, it.voiceId) } ?: BroadcastAlarmSettings()
        }

    override fun getDndWindows(): Flow<List<DndWindow>> =
        settingsDao.getDndWindows().map { entities ->
            val byDay = entities.associateBy { it.dayOfWeek }
            (1..7).map { day ->
                byDay[day]?.let { DndWindow(day, it.enabled, it.startMinute, it.endMinute) }
                    ?: DndWindow(dayOfWeek = day)
            }
        }

    override suspend fun setEnabled(enabled: Boolean) {
        val current = settingsDao.getSettings().firstOrNull()
        settingsDao.upsertSettings(BroadcastSettingsEntity(id = 0, enabled = enabled, voiceId = current?.voiceId ?: ""))
    }

    override suspend fun setVoiceId(voiceId: String) {
        val current = settingsDao.getSettings().firstOrNull()
        settingsDao.upsertSettings(BroadcastSettingsEntity(id = 0, enabled = current?.enabled ?: false, voiceId = voiceId))
    }

    override suspend fun setDndWindow(window: DndWindow) {
        settingsDao.upsertDndWindow(
            DndWindowEntity(window.dayOfWeek, window.enabled, window.startMinute, window.endMinute),
        )
    }
}
```

- [ ] **Step 5: `AppModule.kt`에 바인딩 추가**

`RepositoryModule`에 추가:
```kotlin
    @Binds
    @Singleton
    abstract fun bindBroadcastSettingsRepository(
        impl: com.nemuria.miya.data.repository.BroadcastSettingsRepositoryImpl,
    ): com.nemuria.miya.domain.repository.BroadcastSettingsRepository
```

- [ ] **Step 6: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: DndChecker 손 검증 (테스트 하네스 없음 — 시나리오로 확인)**

아래 표를 코드와 대조해 논리를 확인한다(자동 실행 아님, 리뷰용 근거로 report에 기록):

| 창 | 대상 시각 | 기대 |
|---|---|---|
| 화요일 23:00~07:00(자정넘김) | 화요일 23:30 | blocked (당일 창) |
| 화요일 23:00~07:00(자정넘김) | 수요일 06:30 | blocked (전날 창의 넘긴 부분) |
| 화요일 23:00~07:00(자정넘김) | 수요일 07:30 | not blocked |
| 화요일 23:00~07:00(자정넘김) | 화요일 22:59 | not blocked |
| 월요일 09:00~18:00(안넘김) | 월요일 09:00 정각 | blocked (시작 포함) |
| 월요일 09:00~18:00(안넘김) | 월요일 18:00 정각 | not blocked (끝 미포함) |
| enabled=false 창 | 그 요일 아무 시각 | not blocked |

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/domain app/src/main/java/com/nemuria/miya/data/repository/BroadcastSettingsRepositoryImpl.kt app/src/main/java/com/nemuria/miya/util/DndChecker.kt app/src/main/java/com/nemuria/miya/di/AppModule.kt
git commit -m "feat: 방송 알림 설정 리포지토리 및 방해금지 판정 로직"
```

---

### Task 3: 공용 예약 함수 추출 (AlarmScheduler 리팩터)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/util/AlarmScheduler.kt`

**Interfaces:**
- Consumes: 없음 (기존 `AlarmScheduler` 내부 리팩터)
- Produces: `AlarmScheduler.scheduleExact(requestCode: Int, triggerAtMillis: Long, voiceId: String, title: String, isBroadcast: Boolean)`, `AlarmScheduler.cancelExact(requestCode: Int, isBroadcast: Boolean)`. 기존 `schedule(MiyaAlarm)`/`cancel(MiyaAlarm)`의 동작(시그니처·외부 호출부)은 변경하지 않는다 — `AlarmViewModel`/`BootReceiver`가 그대로 쓴다.

- [ ] **Step 1: `AlarmScheduler.kt`에 공용 함수 추가, 기존 메서드가 그걸 쓰도록 리팩터**

파일 상단 `companion object` 없음 — 아래처럼 클래스 내부에 상수와 공용 함수를 추가하고, 기존 `schedule`/`cancel`의 PendingIntent 생성 부분을 새 함수 호출로 교체한다:

```kotlin
@Singleton
class AlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        companion object {
            const val ACTION_BROADCAST_ALARM = "com.nemuria.miya.BROADCAST_ALARM"
        }

        /**
         * 특정 시각에 AlarmReceiver를 향한 정확 알람을 예약한다.
         * 유저 알람과 방송 알람은 Intent action으로 네임스페이스가 분리된다.
         */
        fun scheduleExact(
            requestCode: Int,
            triggerAtMillis: Long,
            voiceId: String,
            title: String,
            isBroadcast: Boolean,
        ) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                if (isBroadcast) action = ACTION_BROADCAST_ALARM
                putExtra("ALARM_ID", requestCode)
                putExtra("ALARM_VOICE", voiceId)
                putExtra("ALARM_TITLE", title)
                putExtra("IS_BROADCAST", isBroadcast)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val showIntent = Intent(context, com.nemuria.miya.MainActivity::class.java)
            val showPendingIntent = PendingIntent.getActivity(
                context,
                0,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent)
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
        }

        fun cancelExact(requestCode: Int, isBroadcast: Boolean) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                if (isBroadcast) action = ACTION_BROADCAST_ALARM
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.cancel(pendingIntent)
        }

        fun schedule(alarm: MiyaAlarm) {
            if (!alarm.isEnabled) {
                cancel(alarm)
                return
            }

            val now = LocalDateTime.now()
            var scheduledTime = LocalDateTime.of(now.toLocalDate(), alarm.time)

            if (alarm.date != null) {
                scheduledTime = LocalDateTime.of(alarm.date, alarm.time)
                if (scheduledTime.isBefore(now)) {
                    return
                }
            } else if (alarm.repeatDays.isNotEmpty()) {
                var nextTime = scheduledTime
                while (nextTime.isBefore(now) || !alarm.repeatDays.contains(nextTime.dayOfWeek)) {
                    nextTime = nextTime.plusDays(1)
                }
                scheduledTime = nextTime
            } else {
                if (scheduledTime.isBefore(now)) {
                    scheduledTime = scheduledTime.plusDays(1)
                }
            }

            val timeInMillis = scheduledTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            scheduleExact(
                requestCode = alarm.id,
                triggerAtMillis = timeInMillis,
                voiceId = alarm.voiceId,
                title = alarm.title ?: "",
                isBroadcast = false,
            )
        }

        fun cancel(alarm: MiyaAlarm) {
            cancelExact(requestCode = alarm.id, isBroadcast = false)
        }
    }
```

주의: `ALARM_ID`를 `requestCode`로 재사용하는 것은 기존 동작과 동일(유저 알람은 `alarm.id`를 requestCode이자 ALARM_ID로 씀). `AlarmReceiver`가 이 extras를 읽는 코드는 Task 4에서 함께 수정한다 — 이 태스크 종료 시점엔 `AlarmReceiver`가 아직 `"ALARM_ID"`/`"ALARM_VOICE"`/`"ALARM_TITLE"`만 읽으므로 컴파일은 되지만 `IS_BROADCAST` extra는 아직 안 읽힌다(다음 태스크에서 사용).

- [ ] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/util/AlarmScheduler.kt
git commit -m "refactor: AlarmScheduler에서 공용 예약 함수 추출 (scheduleExact/cancelExact)"
```

---

### Task 4: AlarmReceiver — 방해금지 재확인 + 반복알람 재예약 (버그 수정)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/receiver/AlarmReceiver.kt`

**Interfaces:**
- Consumes: `AlarmScheduler.scheduleExact/cancelExact`(Task 3), `BroadcastSettingsRepository.getDndWindows()`(Task 2), `AlarmRepository.getAlarmById(id)`(기존)
- Produces: 방송 알람 발동 시 방해금지 재확인 후 스킵/재생; 유저 반복 알람 발동 시 다음 회차 자동 재예약.

- [ ] **Step 1: `AlarmReceiver`를 Hilt 주입형으로 전환하고 로직 추가**

전체 파일을 아래로 교체:

```kotlin
package com.nemuria.miya.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.service.AlarmService
import com.nemuria.miya.util.AlarmScheduler
import com.nemuria.miya.util.DndChecker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var broadcastSettingsRepository: BroadcastSettingsRepository
    @Inject lateinit var alarmScheduler: AlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        val voiceId = intent.getStringExtra(AlarmService.EXTRA_ALARM_VOICE) ?: "default"
        val alarmTitle = intent.getStringExtra(AlarmService.EXTRA_ALARM_TITLE) ?: ""
        val isBroadcast = intent.getBooleanExtra("IS_BROADCAST", false)

        Log.d("MiyaAlarm", "Alarm Received: ID=$alarmId, Voice=$voiceId, isBroadcast=$isBroadcast")

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                if (isBroadcast) {
                    val windows = broadcastSettingsRepository.getDndWindows().first()
                    if (DndChecker.isBlocked(LocalDateTime.now(), windows)) {
                        Log.d("MiyaAlarm", "방송 알람 스킵 (방해금지 시간): ID=$alarmId")
                        return@launch
                    }
                    startAlarmService(context, alarmId, alarmTitle, voiceId)
                } else {
                    startAlarmService(context, alarmId, alarmTitle, voiceId)
                    rescheduleIfRepeating(alarmId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun startAlarmService(context: Context, alarmId: Int, title: String, voiceId: String) {
        // 안드로이드 10 이상부터 화면이 꺼진 Background 상황에서 Receiver가
        // startActivity를 강제 호출하면 보안제약에 걸려 무시되거나 에러(BAL 제약)가 납니다.
        // 대신 AlarmService를 Foreground로 시작하고, 그 안에서 FullScreenIntent를 갖는
        // Notification을 시스템에 띄우도록(AlarmService 내부 구현) 이관합니다!
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra(AlarmService.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmService.EXTRA_ALARM_TITLE, title)
            putExtra(AlarmService.EXTRA_ALARM_VOICE, voiceId)
        }
        context.startForegroundService(serviceIntent)
    }

    /** 반복요일 유저 알람이 발동한 뒤, 다음 해당 요일로 재예약한다(버그 수정: 기존엔 1회만 울리고 끝났음). */
    private suspend fun rescheduleIfRepeating(alarmId: Int) {
        val alarm = alarmRepository.getAlarmById(alarmId) ?: return
        if (!alarm.isEnabled || alarm.repeatDays.isEmpty()) return

        var nextTime = LocalDateTime.of(LocalDateTime.now().toLocalDate(), alarm.time).plusDays(1)
        while (!alarm.repeatDays.contains(nextTime.dayOfWeek)) {
            nextTime = nextTime.plusDays(1)
        }
        val triggerAtMillis = nextTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarmScheduler.scheduleExact(
            requestCode = alarm.id,
            triggerAtMillis = triggerAtMillis,
            voiceId = alarm.voiceId,
            title = alarm.title ?: "",
            isBroadcast = false,
        )
        Log.d("MiyaAlarm", "반복 알람 재예약: ID=$alarmId, 다음=$nextTime")
    }
}
```

Note: `plusDays(1)`로 시작해 오늘 요일이 다시 걸리지 않게 한다(발동 당일 재예약 방지, 최소 다음날부터 탐색).

- [ ] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/receiver/AlarmReceiver.kt
git commit -m "fix: 반복요일 알람 재예약 버그 수정 + 방송 알람 방해금지 재확인"
```

---

### Task 5: BroadcastAlarmScheduler + 재동기화 트리거

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt`
- Modify: `app/src/main/java/com/nemuria/miya/receiver/BootReceiver.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt`

**Interfaces:**
- Consumes: `ScheduleRepository.getAllSchedules()`(기존), `BroadcastSettingsRepository`(Task 2), `AlarmScheduler.scheduleExact/cancelExact`(Task 3), `DndChecker.isBlocked`(Task 2)
- Produces: `BroadcastAlarmScheduler.sync(): suspend () -> Unit`

- [ ] **Step 1: `BroadcastAlarmScheduler` 생성**

```kotlin
package com.nemuria.miya.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 미야 방송 편성표를 기반으로 정각 음성 알람을 동기화한다.
 * 전역 설정이 꺼져 있으면 전체 취소, 켜져 있으면 향후 14일 이내 방송(방해금지 제외)을 예약한다.
 */
@Singleton
class BroadcastAlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val scheduleRepository: ScheduleRepository,
        private val settingsRepository: BroadcastSettingsRepository,
        private val alarmScheduler: AlarmScheduler,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences("miya_broadcast_alarms", Context.MODE_PRIVATE)

        suspend fun sync() {
            val settings = settingsRepository.getSettings().first()
            val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()) ?: emptySet()

            if (!settings.enabled) {
                previousIds.forEach { id -> alarmScheduler.cancelExact(requestCode(id), isBroadcast = true) }
                prefs.edit { putStringSet(KEY_SCHEDULED_IDS, emptySet()) }
                return
            }

            val windows = settingsRepository.getDndWindows().first()
            val now = LocalDateTime.now()
            val horizon = now.plusDays(14)

            val schedules = scheduleRepository.getAllSchedules().first()
            val upcoming = schedules.filter { schedule ->
                val dt = LocalDateTime.of(schedule.date, schedule.startTime)
                dt.isAfter(now) && dt.isBefore(horizon)
            }

            val nextIds = mutableSetOf<String>()
            upcoming.forEach { schedule ->
                val dt = LocalDateTime.of(schedule.date, schedule.startTime)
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

            (previousIds - nextIds).forEach { id -> alarmScheduler.cancelExact(requestCode(id), isBroadcast = true) }
            prefs.edit { putStringSet(KEY_SCHEDULED_IDS, nextIds) }
        }

        private fun requestCode(scheduleId: String): Int = scheduleId.hashCode()

        companion object {
            private const val KEY_SCHEDULED_IDS = "scheduled_broadcast_ids"
        }
    }
```

- [ ] **Step 2: `BootReceiver.kt`에 방송 알람 재동기화 추가**

`@Inject lateinit var alarmScheduler: AlarmScheduler` 아래에 추가:
```kotlin
    @Inject lateinit var broadcastAlarmScheduler: com.nemuria.miya.util.BroadcastAlarmScheduler
```

`scope.launch { ... }` 블록의 `try` 안, 기존 `enabledAlarms.forEach { ... }` 다음 줄에 추가:
```kotlin
                broadcastAlarmScheduler.sync()
                Log.d("MiyaAlarm", "방송 알람 재동기화 완료")
```

- [ ] **Step 3: `ScheduleViewModel.kt`에서 방송 알람 재동기화 트리거 + 방송별 토글 제거**

`toggleAlarm` 메서드와 그 사용처(방송별 🔔)는 Task 6에서 UI와 함께 정리한다. 이 스텝에서는 편성표 새로고침 후 재동기화만 연결한다.

`ScheduleViewModel`의 생성자에 `BroadcastAlarmScheduler` 주입 추가:
```kotlin
@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val repository: ScheduleRepository,
    private val broadcastAlarmScheduler: com.nemuria.miya.util.BroadcastAlarmScheduler,
) : ViewModel() {
```

`init` 블록의 `repository.refreshSchedules()` 다음 줄에 추가:
```kotlin
                broadcastAlarmScheduler.sync()
```
(같은 `viewModelScope.launch` 코루틴 안, `try` 블록 내부 — `generateSampleSchedules()` 호출보다 먼저 와도 되고 나중이어도 무방하지만, `refreshSchedules()` 직후에 두어 최신 데이터로 동기화되게 한다.)

`toggleAlarm` 함수는 이번 태스크에서 그대로 둔다(Task 6에서 제거).

- [ ] **Step 4: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt app/src/main/java/com/nemuria/miya/receiver/BootReceiver.kt app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt
git commit -m "feat: 방송 알람 자동 동기화 (편성표 갱신/부팅 시)"
```

---

### Task 6: Profile 설정 화면 (전역 토글/목소리/방해금지)

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/profile/ProfileScreen.kt`
- Create: `app/src/main/java/com/nemuria/miya/ui/profile/ProfileViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleViewModel.kt`

**Interfaces:**
- Consumes: `BroadcastSettingsRepository`(Task 2), `VoiceRepository.getAllVoices()`(기존, 개방된 목소리), `BroadcastAlarmScheduler.sync()`(Task 5)
- Produces: `ProfileScreen` composable. `MainActivity`의 `"profile"` 분기가 이 화면을 띄운다.

- [ ] **Step 1: `ProfileViewModel` 생성**

```kotlin
package com.nemuria.miya.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.util.BroadcastAlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val settings: BroadcastAlarmSettings = BroadcastAlarmSettings(),
    val dndWindows: List<DndWindow> = emptyList(),
    val availableVoices: List<VoiceAsset> = emptyList(),
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val settingsRepository: BroadcastSettingsRepository,
    private val voiceRepository: VoiceRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        settingsRepository.getSettings(),
        settingsRepository.getDndWindows(),
        voiceRepository.getAllVoices(),
    ) { settings, windows, voices ->
        ProfileUiState(settings = settings, dndWindows = windows, availableVoices = voices)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUiState())

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEnabled(enabled)
            broadcastAlarmScheduler.sync()
        }
    }

    fun setVoiceId(voiceId: String) {
        viewModelScope.launch {
            settingsRepository.setVoiceId(voiceId)
            kotlin.runCatching {
                uiState.value.availableVoices.find { it.id == voiceId }?.let {
                    voiceRepository.downloadAndStoreVoice(it)
                }
            }
            broadcastAlarmScheduler.sync()
        }
    }

    fun setDndWindow(window: DndWindow) {
        viewModelScope.launch {
            settingsRepository.setDndWindow(window)
            broadcastAlarmScheduler.sync()
        }
    }
}
```

- [ ] **Step 2: `ProfileScreen` 생성**

```kotlin
package com.nemuria.miya.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.theme.MiyaTheme

private val DayLabels = listOf("월", "화", "수", "목", "금", "토", "일")

@Composable
fun ProfileScreen(viewModel: ProfileViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = MiyaTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background).padding(16.dp),
    ) {
        item {
            Text("설정", style = MaterialTheme.typography.headlineSmall, color = colors.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("방송 알림 받기", color = colors.onSurfaceA, fontWeight = FontWeight.Bold)
                        Text("미야가 올린 방송을 시작 시각에 음성 알람으로 알려드려요.", color = colors.onSurfaceA.copy(alpha = 0.6f))
                    }
                    Switch(
                        checked = uiState.settings.enabled,
                        onCheckedChange = { viewModel.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        item {
            VoiceSelector(
                voices = uiState.availableVoices,
                selectedVoiceId = uiState.settings.voiceId,
                onSelect = { viewModel.setVoiceId(it) },
            )
            Spacer(Modifier.height(24.dp))
        }

        item {
            Text("방해금지 시간", color = colors.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }

        items(uiState.dndWindows) { window ->
            DndWindowRow(window = window, onChange = { viewModel.setDndWindow(it) })
            Spacer(Modifier.height(8.dp))
        }

        item { Spacer(Modifier.height(120.dp)) }
    }
}

@Composable
private fun VoiceSelector(
    voices: List<VoiceAsset>,
    selectedVoiceId: String,
    onSelect: (String) -> Unit,
) {
    val colors = MiyaTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val selectedName = voices.find { it.id == selectedVoiceId }?.name ?: "선택 안 함"

    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("알림 목소리", color = colors.onSurfaceA, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { expanded = true }) {
                Text(selectedName, color = colors.primary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                voices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice.name) },
                        onClick = {
                            onSelect(voice.id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DndWindowRow(window: DndWindow, onChange: (DndWindow) -> Unit) {
    val colors = MiyaTheme.colors
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DayLabels[window.dayOfWeek - 1],
                color = colors.onSurfaceA,
                modifier = Modifier.padding(end = 12.dp),
            )
            TextButton(onClick = { editingStart = true }, enabled = window.enabled) {
                Text("%02d:%02d".format(window.startMinute / 60, window.startMinute % 60), color = colors.primary)
            }
            Text("~", color = colors.onSurfaceA.copy(alpha = 0.5f))
            TextButton(onClick = { editingEnd = true }, enabled = window.enabled) {
                Text("%02d:%02d".format(window.endMinute / 60, window.endMinute % 60), color = colors.primary)
            }
            Spacer(Modifier.weight(1f))
            Switch(
                checked = window.enabled,
                onCheckedChange = { onChange(window.copy(enabled = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = colors.primary),
            )
        }
    }

    if (editingStart) {
        val state = rememberTimePickerState(
            initialHour = window.startMinute / 60,
            initialMinute = window.startMinute % 60,
        )
        AlertDialog(
            onDismissRequest = { editingStart = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(window.copy(startMinute = state.hour * 60 + state.minute))
                    editingStart = false
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { editingStart = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }

    if (editingEnd) {
        val state = rememberTimePickerState(
            initialHour = window.endMinute / 60,
            initialMinute = window.endMinute % 60,
        )
        AlertDialog(
            onDismissRequest = { editingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(window.copy(endMinute = state.hour * 60 + state.minute))
                    editingEnd = false
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { editingEnd = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }
}
```

- [ ] **Step 3: `MainActivity.kt`의 `"profile"` 분기 교체**

```kotlin
                                "profile" -> {
                                    com.nemuria.miya.ui.profile.ProfileScreen()
                                }
```
기존 `Box(...) { Text("Profile Screen (Coming Soon)", ...) }` 블록을 위로 교체.

- [ ] **Step 4: `ScheduleScreen.kt`에서 방송별 🔔 토글 제거**

`ScheduleItem`의 `IconButton(onClick = onAlarmToggle) { Icon(Icons.Default.Notifications, ...) }` 블록을 삭제하고, `ScheduleItem`의 `onAlarmToggle: () -> Unit` 파라미터도 제거한다. `DayScheduleRow`에서 `ScheduleItem(schedule = schedule, onAlarmToggle = { onAlarmToggle(schedule) })` 호출을 `ScheduleItem(schedule = schedule)`로 단순화하고, `DayScheduleRow`의 `onAlarmToggle: (StreamSchedule) -> Unit` 파라미터도 제거한다. `ScheduleContent`에서 `onAlarmToggle = onAlarmToggle`을 전달하던 부분과 `onAlarmToggle: (StreamSchedule) -> Unit` 파라미터를 제거한다. `ScheduleScreen`의 `ScheduleContent(... onAlarmToggle = viewModel::toggleAlarm ...)` 호출에서 그 인자를 제거한다. `@Preview`의 `ScheduleContentPreview`에서 `onAlarmToggle = {}` 인자를 제거하고, mock 데이터의 `isAlarmEnabled = true/false`는 필드가 남아있으므로 그대로 둬도 되고 지워도 무방 — 남겨둔다(컴파일 영향 없음).

- [ ] **Step 5: `ScheduleViewModel.kt`에서 `toggleAlarm` 제거**

`toggleAlarm(schedule: StreamSchedule)` 함수 전체를 삭제한다(더 이상 UI에서 호출되지 않음).

- [ ] **Step 6: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL. `Icons.Default.Notifications`/`StreamSchedule` import가 `ScheduleScreen.kt`에서 더 이상 안 쓰이면 제거(컴파일 경고만 발생하고 에러는 아니지만, 정리 차원에서 미사용 import는 제거).

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/profile app/src/main/java/com/nemuria/miya/MainActivity.kt app/src/main/java/com/nemuria/miya/ui/schedule
git commit -m "feat: 방송 알림 설정 화면 (전역 토글/목소리/방해금지) 및 방송별 토글 제거"
```

---

### Task 7: 전체 빌드 및 수동 시나리오 검증

**Files:** 없음 (검증 전용)

- [ ] **Step 1: 전체 디버그 빌드**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: 수동 시나리오 (기기/에뮬레이터, `google-services.json` 필요)**

1. Profile → "방송 알림 받기" ON, 목소리 지정.
2. Firestore `schedules`에 몇 분 뒤 시작하는 테스트 방송 추가(또는 편성표 화면에서 관찰) → 시작 정각에 풀스크린 음성 알람 발동 확인.
3. 그 방송 시각이 걸리는 요일 방해금지 창을 Profile에서 설정 → 같은 방송을 다시 예약해도 울리지 않는지 확인(또는 다음 테스트 방송으로 확인).
4. "방송 알림 받기" OFF → 예약된 방송 알람이 취소되는지 확인.
5. 반복요일 유저 알람 생성 → 발동 후 다음 해당 요일에 다시 울리는지 확인(재부팅 없이 재예약되는지가 핵심 — 기존 버그 수정 확인).
6. 기기 재부팅 → 방송 알람이 재동기화되는지 확인(로그 `방송 알람 재동기화 완료`).

- [ ] **Step 3: 커밋 없음 (검증 전용 태스크)**

문제가 발견되면 원인 태스크로 돌아가 수정 후 재검증한다.
