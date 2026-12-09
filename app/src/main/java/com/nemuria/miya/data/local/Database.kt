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
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 15,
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
         * 버전 12는 첫 출시 기준선이라 앞이 없다.
         *
         * 스키마를 바꿀 때:
         * 1. [Database] 어노테이션의 version을 하나 올린다.
         * 2. 빌드하면 app/schemas에 새 json이 생긴다. 앞 버전 json과 비교한다.
         * 3. 그 차이를 메우는 Migration을 여기에 더한다.
         * 4. MigrationTestHelper로 실제 이관을 확인한다(androidTest, 기기 필요).
         */
        /**
         * 12 → 13: 영상 보관 한도를 설정에 더한다.
         *
         * 열 하나를 붙일 뿐이라 기존 행은 기본값(300MB)을 받는다. 유저의 알람은
         * 이 이관과 무관하게 그대로 남는다 — app_settings 한 테이블만 건드린다.
         *
         * [MIGRATIONS]보다 먼저 선언한다. 초기화는 적힌 순서대로 돌아서, 뒤에 두면
         * 배열에 null이 담긴 채로 앱이 켜진다.
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN videoLimitMb INTEGER NOT NULL DEFAULT 300",
                )
            }
        }

        /**
         * 13 → 14: 수집 동의 값(`analyticsEnabled`)을 설정에서 뺀다.
         *
         * Analytics 자체를 의존성에서 걷어냈으므로 저장할 값이 없어졌다
         * (app/build.gradle.kts 주석 참고). 열을 남겨 두면 "끌 수 있는 수집이
         * 있다"는 오해가 스키마에 남는다.
         *
         * `DROP COLUMN`을 쓰지 않는다. SQLite 3.35+에서만 되는데 minSdk 26
         * 기기에는 없다. Room이 권하는 대로 새 테이블을 만들어 옮겨 담는다.
         * `DEFAULT`를 붙이지 않는 것도 의도다 — Room이 내보낸 생성문에 없어서,
         * 넣으면 스키마 대조에서 갈라질 수 있다.
         */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_settings_new` (" +
                        "`id` INTEGER NOT NULL, `snoozeMinutes` INTEGER NOT NULL, " +
                        "`snoozeCount` INTEGER NOT NULL, `alarmVolume` INTEGER NOT NULL, " +
                        "`vibrate` INTEGER NOT NULL, `autoStopMinutes` INTEGER NOT NULL, " +
                        "`defaultVoiceId` TEXT NOT NULL, `darkMode` INTEGER, " +
                        "`videoLimitMb` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `app_settings_new` (" +
                        "`id`, `snoozeMinutes`, `snoozeCount`, `alarmVolume`, `vibrate`, " +
                        "`autoStopMinutes`, `defaultVoiceId`, `darkMode`, `videoLimitMb`) " +
                        "SELECT `id`, `snoozeMinutes`, `snoozeCount`, `alarmVolume`, " +
                        "`vibrate`, `autoStopMinutes`, `defaultVoiceId`, `darkMode`, " +
                        "`videoLimitMb` FROM `app_settings`",
                )
                db.execSQL("DROP TABLE `app_settings`")
                db.execSQL("ALTER TABLE `app_settings_new` RENAME TO `app_settings`")
            }
        }

        /**
         * 14 → 15: 편성표에 없는 방송을 어떻게 울릴지(`guerrillaMode`)를 방송 설정에 더한다.
         *
         * 열 하나를 붙일 뿐이라 기존 행은 기본값(알림만)을 받는다.
         *
         * [MIGRATIONS]보다 먼저 선언한다.
         */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE broadcast_settings ADD COLUMN guerrillaMode TEXT NOT NULL DEFAULT 'NOTIFICATION'",
                )
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
    }
}
