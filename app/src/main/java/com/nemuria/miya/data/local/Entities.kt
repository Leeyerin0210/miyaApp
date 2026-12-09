package com.nemuria.miya.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String?,
    val time: LocalTime,
    val isEnabled: Boolean,
    val repeatDays: Set<DayOfWeek>,
    val date: LocalDate?,
    val voiceId: String,
    val label: String?,
    val isOneTime: Boolean,
    /** null이 아니면 영상 알람 */
    val videoId: String? = null,
)

@Entity(tableName = "ddays")
data class DDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val startDate: LocalDate,
    val type: String,
)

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

class MiyaTypeConverters {
    @TypeConverter
    fun fromDayOfWeekSet(days: Set<DayOfWeek>): String = days.joinToString(",") { it.name }

    @TypeConverter
    fun toDayOfWeekSet(data: String): Set<DayOfWeek> =
        if (data.isEmpty()) emptySet() else data.split(",").map { DayOfWeek.valueOf(it) }.toSet()

    @TypeConverter
    fun fromDayOfWeek(day: DayOfWeek): String = day.name

    @TypeConverter
    fun toDayOfWeek(data: String): DayOfWeek = DayOfWeek.valueOf(data)

    @TypeConverter
    fun fromLocalDate(date: LocalDate): String = date.toString()

    @TypeConverter
    fun toLocalDate(data: String): LocalDate = LocalDate.parse(data)

    @TypeConverter
    fun fromLocalTime(time: LocalTime): String = time.toString()

    @TypeConverter
    fun toLocalTime(data: String): LocalTime = LocalTime.parse(data)
}

@Entity(tableName = "broadcast_settings")
data class BroadcastSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val enabled: Boolean,
    val voiceId: String,
    /** [com.nemuria.miya.domain.model.GuerrillaMode]의 이름. */
    val guerrillaMode: String = "NOTIFICATION",
)

/**
 * 앱 전역 설정. 한 행만 존재한다([id] = 0).
 *
 * 방송 알림만 다루는 [BroadcastSettingsEntity]와 따로 둔다. 저 테이블은 방송 도메인의
 * 것이고, 이쪽은 알람 동작·화면·저장처럼 성격이 다른 값들이 모인다.
 */
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 0,
    /** 스누즈 간격(분). 0이면 스누즈를 쓰지 않는다. */
    val snoozeMinutes: Int = 5,
    /** 스누즈 최대 반복 횟수. */
    val snoozeCount: Int = 3,
    /** 알람 소리 크기 0~100. */
    val alarmVolume: Int = 80,
    val vibrate: Boolean = true,
    /** 끄지 않았을 때 알람이 스스로 멈추는 시간(분). */
    val autoStopMinutes: Int = 10,
    /** 새 알람을 만들 때 미리 선택될 목소리. 비어 있으면 지정 안 함. */
    val defaultVoiceId: String = "",
    /** null이면 시스템 설정을 따른다. 유저가 스위치를 건드리면 그때부터 명시값이 된다. */
    val darkMode: Boolean? = null,
    /** 받아 둔 영상 보관 한도(MB). 0이면 제한 없음. */
    val videoLimitMb: Int = 300,
)

@Entity(tableName = "dnd_windows")
data class DndWindowEntity(
    @PrimaryKey val dayOfWeek: Int, // 1=월 .. 7=일 (java.time.DayOfWeek.value)
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
)

