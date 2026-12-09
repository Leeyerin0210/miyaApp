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

    /**
     * 13 → 14는 열을 **지우는** 이관이다. 테이블을 새로 만들어 옮겨 담으므로,
     * 옮기다 빠뜨린 열이 있으면 유저가 정해 둔 설정이 기본값으로 돌아간다.
     * 그래서 값을 전부 확인한다.
     */
    @Test
    fun migrate13To14_수집_동의_열만_사라지고_나머지는_그대로다() {
        val dbName = "migration-test-13-14"

        helper.createDatabase(dbName, 13).use { db ->
            db.execSQL(
                """
                INSERT INTO alarms
                    (id, title, time, isEnabled, repeatDays, date, voiceId, label, isOneTime, videoId)
                VALUES (9, '기상', '06:40', 1, '6,7', NULL, 'voice-2', NULL, 0, 'video-2')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO app_settings
                    (id, snoozeMinutes, snoozeCount, alarmVolume, vibrate, autoStopMinutes,
                     defaultVoiceId, darkMode, analyticsEnabled, videoLimitMb)
                VALUES (0, 15, 10, 35, 0, 5, 'voice-2', 0, 1, 150)
                """.trimIndent(),
            )
        }

        val db = helper.runMigrationsAndValidate(dbName, 14, true, *MiyaDatabase.MIGRATIONS)

        db.query("SELECT id, title, videoId, isEnabled FROM alarms").use { c ->
            assertTrue("이관 뒤 알람이 사라졌다", c.moveToFirst())
            assertEquals(9, c.getInt(0))
            assertEquals("기상", c.getString(1))
            assertEquals("video-2", c.getString(2))
            assertEquals(1, c.getInt(3))
        }

        db.query(
            "SELECT snoozeMinutes, snoozeCount, alarmVolume, vibrate, autoStopMinutes, " +
                "defaultVoiceId, darkMode, videoLimitMb FROM app_settings WHERE id = 0",
        ).use { c ->
            assertTrue("이관 뒤 설정이 사라졌다", c.moveToFirst())
            assertEquals(15, c.getInt(0))
            assertEquals(10, c.getInt(1))
            assertEquals(35, c.getInt(2))
            assertEquals(0, c.getInt(3))
            assertEquals(5, c.getInt(4))
            assertEquals("voice-2", c.getString(5))
            assertEquals(0, c.getInt(6))
            assertEquals(150, c.getInt(7))
        }

        // 열 자체가 없어야 한다. 남아 있으면 Room의 스키마 대조가 통과해도
        // "끌 수 있는 수집이 있다"는 오해가 DB에 남는다.
        db.query("SELECT * FROM app_settings LIMIT 0").use { c ->
            assertEquals(-1, c.getColumnIndex("analyticsEnabled"))
        }
    }

    /**
     * 14 → 15는 방송 설정에 열 하나를 붙인다. 기존 설정은 그대로 남고,
     * 게릴라 방송은 가장 얌전한 "알림만"으로 시작해야 한다.
     */
    @Test
    fun migrate14To15_방송_설정이_남고_게릴라는_알림만() {
        val dbName = "migration-test-14-15"

        helper.createDatabase(dbName, 14).use { db ->
            db.execSQL(
                "INSERT INTO broadcast_settings (id, enabled, voiceId) VALUES (0, 1, 'voice-1')",
            )
        }

        val db = helper.runMigrationsAndValidate(dbName, 15, true, *MiyaDatabase.MIGRATIONS)

        db.query("SELECT enabled, voiceId, guerrillaMode FROM broadcast_settings WHERE id = 0").use { c ->
            assertTrue("이관 뒤 방송 설정이 사라졌다", c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals("voice-1", c.getString(1))
            assertEquals("NOTIFICATION", c.getString(2))
        }
    }
}
