package com.nemuria.miya.di

import com.nemuria.miya.data.repository.AlarmRepositoryImpl
import com.nemuria.miya.data.repository.DDayRepositoryImpl
import com.nemuria.miya.data.repository.LiveStatusRepositoryImpl
import com.nemuria.miya.data.repository.NoticeRepositoryImpl
import com.nemuria.miya.data.repository.ScheduleRepositoryImpl
import com.nemuria.miya.data.repository.ThemeRepositoryImpl
import com.nemuria.miya.data.repository.VoicePackRepositoryImpl
import com.nemuria.miya.data.repository.VideoRepositoryImpl
import com.nemuria.miya.data.repository.VoiceRepositoryImpl
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.DDayRepository
import com.nemuria.miya.domain.repository.LiveStatusRepository
import com.nemuria.miya.domain.repository.NoticeRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.domain.repository.VoicePackRepository
import com.nemuria.miya.domain.repository.VideoRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.util.DateTimeProvider
import com.nemuria.miya.util.DefaultDateTimeProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** 앱 생명주기와 동일한 CoroutineScope — Repository SharedFlow 호스팅용 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAlarmRepository(
        alarmRepositoryImpl: AlarmRepositoryImpl,
    ): AlarmRepository

    @Binds
    @Singleton
    abstract fun bindScheduleRepository(
        scheduleRepositoryImpl: ScheduleRepositoryImpl,
    ): ScheduleRepository

    @Binds
    @Singleton
    abstract fun bindThemeRepository(
        themeRepositoryImpl: ThemeRepositoryImpl,
    ): ThemeRepository

    @Binds
    @Singleton
    abstract fun bindVoicePackRepository(
        voicePackRepositoryImpl: VoicePackRepositoryImpl,
    ): VoicePackRepository

    @Binds
    @Singleton
    abstract fun bindDDayRepository(
        ddayRepositoryImpl: DDayRepositoryImpl,
    ): DDayRepository

    @Binds
    @Singleton
    abstract fun bindLiveStatusRepository(
        liveStatusRepositoryImpl: LiveStatusRepositoryImpl,
    ): LiveStatusRepository

    @Binds
    @Singleton
    abstract fun bindNoticeRepository(
        noticeRepositoryImpl: NoticeRepositoryImpl,
    ): NoticeRepository

    @Binds
    @Singleton
    abstract fun bindVoiceRepository(
        voiceRepositoryImpl: VoiceRepositoryImpl,
    ): VoiceRepository

    @Binds
    @Singleton
    abstract fun bindVideoRepository(
        videoRepositoryImpl: VideoRepositoryImpl,
    ): VideoRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        authRepositoryImpl: com.nemuria.miya.data.repository.AuthRepositoryImpl,
    ): com.nemuria.miya.domain.repository.AuthRepository

    @Binds
    @Singleton
    abstract fun bindBroadcastSettingsRepository(
        impl: com.nemuria.miya.data.repository.BroadcastSettingsRepositoryImpl,
    ): com.nemuria.miya.domain.repository.BroadcastSettingsRepository

    @Binds
    @Singleton
    abstract fun bindAppSettingsRepository(
        impl: com.nemuria.miya.data.repository.AppSettingsRepositoryImpl,
    ): com.nemuria.miya.domain.repository.AppSettingsRepository
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDateTimeProvider(): DateTimeProvider = DefaultDateTimeProvider()

    @Provides
    @Singleton
    fun provideFirebaseAuth(): com.google.firebase.auth.FirebaseAuth = com.google.firebase.auth.FirebaseAuth.getInstance()

    /** 치지직 로그인 등 callable 함수. 함수는 서울 리전에 배포돼 있다. */
    @Provides
    @Singleton
    fun provideFirebaseFunctions(): com.google.firebase.functions.FirebaseFunctions =
        com.google.firebase.functions.FirebaseFunctions.getInstance("asia-northeast3")

    /** 앱 전체 생명주기를 따르는 코루틴 스코프 (Repository SharedFlow 전용) */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
