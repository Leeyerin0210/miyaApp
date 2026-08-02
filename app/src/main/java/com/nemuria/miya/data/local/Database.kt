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
import androidx.room.migration.Migration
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
    // 스키마를 app/schemas에 남긴다. 버전을 올릴 때 이 파일과 대조해 마이그레이션을
    // 쓰고, 기기 테스트로 실제 이관을 확인한다.
    exportSchema = true,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        /**
         * 버전 사이를 잇는 이관들.
         *
         * 버전 12는 첫 출시 기준선이라 앞이 없다. 여기가 비어 있는 것은 아직
         * 올린 적이 없다는 뜻이지, 이관이 필요 없다는 뜻이 아니다.
         *
         * 스키마를 바꿀 때:
         * 1. [Database] 어노테이션의 version을 하나 올린다.
         * 2. 빌드하면 app/schemas에 새 json이 생긴다. 앞 버전 json과 비교한다.
         * 3. 그 차이를 메우는 Migration을 여기에 더한다.
         * 4. MigrationTestHelper로 실제 이관을 확인한다(androidTest, 기기 필요).
         */
        val MIGRATIONS: Array<Migration> = emptyArray()
    }
}
