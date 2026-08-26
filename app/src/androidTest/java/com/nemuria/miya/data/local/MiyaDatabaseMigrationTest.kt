package com.nemuria.miya.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 스키마를 올릴 때 유저의 알람이 살아남는지 본다.
 *
 * 알람은 서버에 사본이 없다. 기기에서 지워지면 그걸로 끝이고, 사라졌다는 사실은
 * 울리지 않은 다음 날 아침에야 알게 된다. 그래서 이관은 "예외가 안 났다"가 아니라
 * **행이 그대로 있다**로 확인한다.
 *
 * 기기(또는 에뮬레이터)가 있어야 돈다:
 * `./gradlew :app:connectedDebugAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class MiyaDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MiyaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate12To13_유저의_알람과_설정이_그대로_남는다() {
        val dbName = "migration-test"

        helper.createDatabase(dbName, 12).use { db ->
            db.execSQL(
                """
                INSERT INTO alarms
                    (id, title, time, isEnabled, repeatDays, date, voiceId, label, isOneTime, videoId)
                VALUES (7, '출근', '07:30', 1, '1,2,3,4,5', NULL, 'voice-1', NULL, 0, 'video-1')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO app_settings
                    (id, snoozeMinutes, snoozeCount, alarmVolume, vibrate, autoStopMinutes,
                     defaultVoiceId, darkMode, analyticsEnabled)
                VALUES (0, 10, 5, 40, 1, 30, 'voice-1', 1, 1)
                """.trimIndent(),
            )
        }

        val db = helper.runMigrationsAndValidate(dbName, 13, true, *MiyaDatabase.MIGRATIONS)

        db.query("SELECT id, title, videoId, isEnabled FROM alarms").use { c ->
            assertTrue("이관 뒤 알람이 사라졌다", c.moveToFirst())
            assertEquals(7, c.getInt(0))
            assertEquals("출근", c.getString(1))
            assertEquals("video-1", c.getString(2))
            assertEquals(1, c.getInt(3))
        }

        db.query("SELECT snoozeMinutes, alarmVolume, videoLimitMb FROM app_settings WHERE id = 0").use { c ->
            assertTrue("이관 뒤 설정이 사라졌다", c.moveToFirst())
            // 이미 정해 둔 값은 건드리지 않는다.
            assertEquals(10, c.getInt(0))
            assertEquals(40, c.getInt(1))
            // 새 열은 기본값을 받는다.
            assertEquals(300, c.getInt(2))
        }
    }
}
