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
)

@Entity(tableName = "dnd_windows")
data class DndWindowEntity(
    @PrimaryKey val dayOfWeek: Int, // 1=월 .. 7=일 (java.time.DayOfWeek.value)
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
)

