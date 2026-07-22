package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VoiceAsset
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun getAllAlarms(): Flow<List<MiyaAlarm>>
    suspend fun getEnabledAlarms(): List<MiyaAlarm>
    suspend fun getAlarmById(id: Int): MiyaAlarm?
    suspend fun insertAlarm(alarm: MiyaAlarm): Int
    suspend fun updateAlarm(alarm: MiyaAlarm)
    suspend fun deleteAlarm(alarm: MiyaAlarm)
}

interface ScheduleRepository {
    fun getAllSchedules(): Flow<List<StreamSchedule>>
    suspend fun refreshSchedules()
    suspend fun insertSchedule(schedule: StreamSchedule)
    suspend fun updateSchedule(schedule: StreamSchedule)
    suspend fun deleteSchedule(schedule: StreamSchedule)
}

// =================================================================
// 테마 & 보이스 Repository 인터페이스
// =================================================================

/**
 * 테마 개방 상태 관리 (Firebase Auth + Firestore).
 */
interface ThemeRepository {
    /** 갤러리 노출용: free이거나 이미 개방된 테마만. code 미개방 테마는 제외(숨김). */
    fun getVisibleThemesWithState(): Flow<List<Theme>>

    /** 기본 테마 포함, 현재 유저가 개방한 모든 테마. */
    fun getUnlockedThemes(): Flow<List<Theme>>

    /** 특정 테마의 목소리 목록. */
    fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>>

    /** 무료 "받기": unlockedThemeIds에 추가. 실패는 호출자가 사용자에게 알린다. */
    suspend fun unlockTheme(themeId: String): Result<Unit>

    /** 코드 개방: codes/{code}가 active면 해당 테마 개방하고 Theme 반환. */
    suspend fun redeemCode(code: String): Result<Theme>
}

/**
 * 보이스 에셋 조회 및 암호화 파일 관리.
 */
interface VoiceRepository {
    fun getAllVoices(): Flow<List<VoiceAsset>>

    /** 서버에서 다운로드하여 AES-256/GCM 암호화 저장. 이미 있으면 스킵. */
    suspend fun downloadAndStoreVoice(voice: VoiceAsset)

    /** 암호화 파일을 메모리에서 복호화. 실패 시 null. */
    suspend fun getVoiceBytes(voiceId: String): ByteArray?
}

interface BroadcastSettingsRepository {
    fun getSettings(): Flow<BroadcastAlarmSettings>
    fun getDndWindows(): Flow<List<DndWindow>>
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setVoiceId(voiceId: String)
    suspend fun setDndWindow(window: DndWindow)
}

/**
 * 알람 영상 관리. 목소리와 같은 암호화 파이프라인을 쓴다.
 */
interface VideoRepository {
    /** 전체 영상 목록. */
    fun getAllVideos(): Flow<List<VideoAsset>>

    /** 특정 테마의 영상 목록. */
    fun getThemeVideos(themeId: String): Flow<List<VideoAsset>>

    /** 암호화 파일이 기기에 있는지. */
    fun isDownloaded(videoId: String): Boolean

    /** 영상을 받아 암호화 저장. 알람 저장 시점에 호출한다. */
    suspend fun downloadAndStoreVideo(video: VideoAsset): Result<Unit>

    /** 재생용 복호화 바이트. 없거나 상한 초과면 null. */
    suspend fun getVideoBytes(videoId: String): ByteArray?
}
