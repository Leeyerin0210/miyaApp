# 방송 음성 알람 (Broadcast Voice Alarm) Design Spec

> 작성일: 2026-07-13

## 1. 목표

미야가 올린 방송 편성표를 기반으로, **방송 시작 정각에 미야 음성 알람(풀스크린)**이 자동으로 울리게 한다. 단 유저가 지정한 **방해금지 시간**에는 울리지 않는다.

유저 요구 3줄:
1. 미야가 스케줄을 올린다. (이미 존재: Firestore `schedules` → `ScheduleRepository`)
2. 자동으로 그 시간대에 알림이 울린다.
3. 유저가 지정한 방해금지 시간에는 울리지 않는다.

## 2. 확정된 결정

- **켜는 방식**: 전역 ON/OFF 스위치 "방송 알림 받기". ON이면 미야의 모든 미래 방송이 자동 예약.
- **형태**: 기존과 동일한 **풀스크린 미야 음성 알람**(깨우는 알람). 일반 배너 알림 아님.
- **시점**: 방송 `startTime` **정각**.
- **목소리**: 유저가 **설정에서 지정**(개방된 목소리 중 1개).
- **방해금지**: **요일별**로 각각 창(시작~종료, 자정 넘김 지원)을 설정. 걸리는 방송은 스킵.
- **발동 경로**: 기존 `AlarmReceiver`/`AlarmService` **재사용**(울리는 부분), 예약은 얇은 공용 함수로 분리.
- **설정 위치**: 현재 "Coming Soon"인 **Profile 화면**에 구현.
- **덤**: 기존 알람의 **반복요일 재예약 버그**를 함께 수정.

## 3. 범위

### In scope
- 전역 "방송 알림 받기" 토글, 알림 목소리 선택, 요일별 방해금지 설정 (Profile 화면).
- 미래 방송(향후 14일)을 정각 음성 알람으로 예약하는 `BroadcastAlarmScheduler`.
- 편성표 변경/설정 변경/부팅 시 재동기화.
- `AlarmReceiver`를 Hilt 주입형으로 전환: 방송 알람이면 발동 시점 방해금지 재확인; 반복 유저 알람이면 다음 회차 재예약.
- 기존 `AlarmScheduler`에서 공용 예약 함수 추출.

### Out of scope (나중에)
- 리드타임(N분 전) — 정각 고정.
- 방송별 개별 선택 — 전역 모델.
- 방해금지 다중 구간/복잡 규칙 — 요일당 1개 창.
- 방송 알람 "하루 최대 N회" 제한, 무음 알림 폴백 등 완화책.
- 방송 알람 목소리의 자동 다운로드 보장은 기존 메커니즘에 의존(§8 참고).

## 4. 데이터 모델 (Room, DB version 8 → 9)

`fallbackToDestructiveMigration()`가 이미 설정되어 있어 스키마 변경은 자동 처리된다.

```
// 단일 행 (id 고정 0)
@Entity broadcast_settings
  id: Int = 0 (PK)
  enabled: Boolean          // "방송 알림 받기"
  voiceId: String           // 알림 목소리 (개방된 목소리 id, 미설정 시 "")

// 요일당 1행 (총 7행, dayOfWeek = java.time.DayOfWeek.value 1..7)
@Entity dnd_windows
  dayOfWeek: Int (PK)       // 1=월 ... 7=일
  enabled: Boolean          // 이 요일 방해금지 사용 여부
  startMinute: Int          // 0..1439 (하루 중 분)
  endMinute: Int            // 0..1439; endMinute <= startMinute 이면 자정 넘김
```

- `SettingsDao`: 두 테이블을 Flow로 노출 + upsert. 최초 접근 시 7개 요일 행이 없으면 기본값(enabled=false, 0,0)으로 시드.
- `BroadcastSettingsRepository` (domain interface + impl): 설정/방해금지 조회·수정을 캡슐화.

## 5. 방해금지 판정 규칙

방송 시작 datetime `T`가 방해금지에 걸리는지:

- 후보 요일 2개를 검사한다: `T.dayOfWeek`(당일 창)와 `T.minusDays(1).dayOfWeek`(전날 창이 자정을 넘겨 T까지 이어질 수 있음).
- 각 요일 창 `W`(enabled인 경우만)에 대해, 그 요일 날짜 `D`를 기준으로 절대 구간을 만든다:
  - 자정 안 넘김(`endMinute > startMinute`): `[D+start, D+end)`
  - 자정 넘김(`endMinute <= startMinute`): `[D+start, (D+1)+end)`
- `T`가 어느 한 구간에라도 포함되면 **방해금지** → 알람 스킵.
- 공용 함수: `DndChecker.isBlocked(t: LocalDateTime, windows: List<DndWindow>): Boolean` — 순수 함수(테스트 용이).

## 6. 스케줄링

### 6.1 공용 예약 함수 (기존 AlarmScheduler에서 추출)
```
// 특정 시각에 AlarmReceiver로 향하는 정확 알람 예약
fun scheduleExact(
    requestCode: Int,
    triggerAtMillis: Long,
    voiceId: String,
    title: String,
    isBroadcast: Boolean,
)
fun cancelExact(requestCode: Int, isBroadcast: Boolean)
```
- `setAlarmClock` 사용(도즈 회피). Intent에 `ALARM_ID`/`ALARM_VOICE`/`ALARM_TITLE`/`IS_BROADCAST` 담음.
- **유저 알람 vs 방송 알람 PendingIntent 충돌 방지**: 방송 알람은 Intent action `com.nemuria.miya.BROADCAST_ALARM`, 유저 알람은 action 없음(기존). requestCode도 분리 네임스페이스 사용.
- `AlarmScheduler.schedule(MiyaAlarm)`은 내부적으로 이 공용 함수를 호출하도록 리팩터(동작 동일).

### 6.2 BroadcastAlarmScheduler
```
suspend fun sync()   // 현재 편성표 + 설정을 읽어 방송 알람 전체 재동기화
```
- `enabled == false`면 이전에 예약한 방송 알람을 모두 취소하고 종료.
- `enabled == true`면:
  1. `ScheduleRepository`에서 방송 목록을 읽어 **지금 이후 ~ 향후 14일 이내** 것만 추림.
  2. 각 방송의 시작 datetime이 방해금지에 걸리면 제외.
  3. 남은 방송을 `scheduleExact(requestCode = broadcastRequestCode(schedule.id), ... , voiceId = settings.voiceId, title = "미야 방송: ${schedule.title}", isBroadcast = true)`로 예약.
  4. 직전에 예약했던 방송 알람 id 집합(SharedPreferences에 보관)과 비교해 **이번에 빠진 것들 취소**, 새 집합 저장.
- `broadcastRequestCode(id: String): Int` = 안정 해시(예: `id.hashCode()`), 유저 알람 int id 영역과 분리되도록 action 네임스페이스로 구분(6.1).

### 6.3 재동기화 트리거
- **편성표 변경**: 편성표를 관찰하는 지점(앱 시작/스케줄 화면 진입 등)에서 `sync()` 호출.
- **설정 변경**: 토글/목소리/방해금지 변경 시 `sync()` 호출.
- **부팅**: `BootReceiver`가 기존 유저 알람 재등록에 더해 `BroadcastAlarmScheduler.sync()`도 호출.

## 7. 발동 (AlarmReceiver 재사용 + Hilt화)

- `AlarmReceiver`를 `@AndroidEntryPoint`로 전환하고 `AlarmScheduler`, `AlarmRepository`, `BroadcastSettingsRepository`를 주입. `goAsync()` + 코루틴으로 DB 접근.
- `onReceive`:
  - `IS_BROADCAST == true`(방송 알람):
    - 발동 시점의 방해금지를 **재확인**(예약 후 방해금지가 바뀐 경우 대비). 걸리면 아무것도 안 함(스킵).
    - 통과하면 `AlarmService` 시작(`voiceId`, `title` 전달) — 기존과 동일.
  - `IS_BROADCAST != true`(유저 알람):
    - 기존대로 `AlarmService` 시작.
    - **반복요일 재예약(버그 수정)**: 해당 알람을 id로 조회해 `repeatDays`가 비어있지 않으면, 다음 해당 요일 발동 시각을 계산해 다시 예약한다.
- `AlarmService`는 변경 없음(이미 `voiceId`/`title` 파라미터화). 목소리 파일(.enc)이 없으면 기존처럼 시스템 알람음 폴백.

## 8. UI — Profile 화면 구현

Bottom-nav "Profile" 탭이 현재 "Coming Soon" 텍스트다. 이를 설정 화면으로 구현한다.

- **방송 알림 받기**: `Switch` (전역 enabled).
- **알림 목소리**: 현재 선택된 목소리 이름 표시 → 탭하면 개방된 목소리 목록에서 선택(기존 알람 편집의 `VoiceSelection` UI/데이터 소스 재사용: 개방 테마의 목소리들). 선택 시 미리듣기 가능하면 좋음(있으면 재사용, 없으면 생략).
- **방해금지 시간**: 월~일 7개 행. 각 행에 on/off 스위치 + 시작/종료 `TimePicker`(off면 시간 비활성).
- 저장은 즉시 반영(변경 → repository → `sync()` 트리거).
- **기존 ScheduleScreen 정리**: 방송별 🔔 토글(`isAlarmEnabled`)은 전역 모델로 대체되므로 UI에서 제거한다. `StreamSchedule.isAlarmEnabled` 필드/DB 컬럼은 남겨도 무방하나 UI·토글 로직(`ScheduleViewModel.toggleAlarm`)은 제거한다.

## 9. 주의/전제

- **목소리 파일 가용성**: `AlarmService`는 로컬 암호화 파일(.enc)을 재생하고 없으면 시스템 알람음으로 폴백한다. 방송 알림 목소리가 항상 재생되려면 그 목소리가 다운로드되어 있어야 한다. 개방 목소리는 알람 화면 진입 시 자동 다운로드되는 기존 메커니즘이 있으나, 방송 목소리 선택 시점에도 다운로드를 트리거하는 것이 바람직(설정에서 목소리 선택 시 `downloadAndStoreVoice` 호출). 폴백이 있으므로 필수는 아니나 권장.
- **정확 알람 권한**: `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM`은 이미 매니페스트에 있음. `setAlarmClock`은 도즈 예외.
- **공격성**: 방송이 잦으면 매번 풀스크린 음성 알람이라 강할 수 있음(방해금지가 완충). 완화책은 out of scope.

## 10. 검증

- **컴파일 게이트**: 각 태스크 종료 시 `./gradlew :app:compileDebugKotlin`; 최종 `./gradlew :app:assembleDebug`.
- **순수 로직 확인**: `DndChecker.isBlocked` — 자정 넘김/전날 창/경계값을 손으로 검증(테스트 하네스 없으므로 시나리오 표로 확인).
- **수동 시나리오**:
  1. Profile에서 "방송 알림 받기" ON + 목소리 지정.
  2. 곧 시작할 테스트 방송을 편성표에 넣고 → 정각에 음성 알람 발동.
  3. 그 방송 시각을 덮는 요일 방해금지 창 설정 → 알람이 울리지 않음.
  4. 토글 OFF → 예약 취소(알람 안 울림).
  5. 반복요일 유저 알람 발동 후 다음 회차가 재예약되는지(로그/재발동) 확인.
  6. 재부팅 후 방송 알람이 재동기화되는지 확인.
