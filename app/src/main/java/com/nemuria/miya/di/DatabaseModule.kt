package com.nemuria.miya.di

import android.content.Context
import androidx.room.Room
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.nemuria.miya.data.local.AlarmDao
import com.nemuria.miya.data.local.MiyaDatabase
import com.nemuria.miya.data.local.SettingsDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 받기 실패 뒤 다시 시도하는 최대 시간. 오프라인이면 이만큼 기다린 뒤 실패를 알린다. */
private const val STORAGE_RETRY_MILLIS = 15_000L

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideFirestore(): FirebaseFirestore {
        return FirebaseFirestore.getInstance()
    }

    /**
     * 목소리·영상 파일을 받아 오는 통로.
     *
     * 생 HTTP로 URL을 여는 대신 이 SDK를 거치는 이유는 인증이다. SDK는 요청에
     * 로그인 토큰을 붙여 주고, 그래야 storage.rules가 개방 여부를 보고 판정할 수
     * 있다. URL을 직접 열면 규칙이 적용되지 않는다.
     */
    @Provides
    @Singleton
    fun provideFirebaseStorage(): FirebaseStorage {
        // SDK 기본값은 받기 실패 후 다시 시도하는 시간이 10분이다. 오프라인에서 영상을
        // 고르면 10분 동안 "준비 중"만 돌고, 테마 글꼴·목소리 받기도 그만큼 매달린다.
        // 연결이 없으면 금방 실패하고 이유를 알려 주는 편이 낫다.
        return FirebaseStorage.getInstance().apply {
            maxDownloadRetryTimeMillis = STORAGE_RETRY_MILLIS
            maxOperationRetryTimeMillis = STORAGE_RETRY_MILLIS
        }
    }

    /**
     * 알람 DB.
     *
     * 유저의 알람은 서버에 사본이 없다. 기기에서 지워지면 그걸로 끝이고, 알람이
     * 사라졌다는 사실은 울리지 않은 다음 날 아침에야 알게 된다. 그래서 스키마를
     * 바꿀 때는 반드시 [MIGRATIONS]에 이관을 적는다. 빠뜨리면 앱이 켜질 때
     * 예외로 알려 준다 — 조용히 지워지는 것보다 낫다.
     *
     * 버전을 되돌린 앱(내부 테스트에서 옛 APK를 까는 경우)만 예외로 둔다. 그때는
     * 이관할 방법이 없어, 지우지 않으면 켤 때마다 죽어 아무것도 못 하게 된다.
     */
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MiyaDatabase {
        return Room.databaseBuilder(
            context,
            MiyaDatabase::class.java,
            "miya_database",
        )
            .addMigrations(*MiyaDatabase.MIGRATIONS)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideAlarmDao(database: MiyaDatabase): AlarmDao = database.alarmDao()

    @Provides
    fun provideStreamScheduleDao(database: MiyaDatabase): com.nemuria.miya.data.local.StreamScheduleDao =
        database.streamScheduleDao()

    @Provides
    fun provideSettingsDao(database: MiyaDatabase): SettingsDao = database.settingsDao()
}
