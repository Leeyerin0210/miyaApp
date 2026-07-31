package com.nemuria.miya.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms")
    fun getAllAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE isEnabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getAlarmById(id: Int): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Delete
    suspend fun deleteAlarm(alarm: AlarmEntity)
}

@Dao
interface StreamScheduleDao {
    @Query("SELECT * FROM stream_schedules")
    fun getAllSchedules(): Flow<List<StreamScheduleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: StreamScheduleEntity)

    @Update
    suspend fun updateSchedule(schedule: StreamScheduleEntity)

    @Delete
    suspend fun deleteSchedule(schedule: StreamScheduleEntity)
}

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

    @Query("SELECT * FROM app_settings WHERE id = 0")
    fun getAppSettings(): Flow<AppSettingsEntity?>

    /** 부분 수정을 위해 현재 값을 한 번 읽어야 할 때 쓴다. */
    @Query("SELECT * FROM app_settings WHERE id = 0")
    suspend fun getAppSettingsOnce(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppSettings(settings: AppSettingsEntity)
}

@Database(
    entities = [
        AlarmEntity::class,
        DDayEntity::class,
        StreamScheduleEntity::class,
        BroadcastSettingsEntity::class,
        DndWindowEntity::class,
        AppSettingsEntity::class,
    ],
    version = 12,
    exportSchema = false,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
    abstract fun settingsDao(): SettingsDao
}
