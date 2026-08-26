package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.AppSettings
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VideoPlayback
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

    /** 기기에 저장된 암호화 목소리 파일이 차지하는 바이트 수. 설정의 저장 공간 화면이 쓴다. */
    suspend fun getStoredBytes(): Long

    /** 저장된 목소리 파일을 모두 지운다. 서버에는 남아 있어 다시 받을 수 있다. */
    suspend fun clearStoredVoices()
}

/**
 * 앱 전역 설정. 화면이 값 하나만 바꿔도 나머지는 그대로 두도록,
 * 갱신은 현재 값을 받아 새 값을 돌려주는 형태로 받는다.
 */
interface AppSettingsRepository {
    fun getSettings(): Flow<AppSettings>

    /** 알람이 울리는 순간처럼 Flow를 구독할 수 없는 곳에서 한 번만 읽는다. */
    suspend fun getSettingsOnce(): AppSettings

    suspend fun update(transform: (AppSettings) -> AppSettings)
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

    /**
     * 이미 받아 둔 영상의 초점을 서버 값에 맞춘다.
     *
     * 목록을 읽는 화면(알람 편집의 영상 탭)을 지나지 않아도 초점이 따라오게 하려고
     * 앱을 열 때 부른다. 받아 둔 영상이 없으면 아무것도 묻지 않는다.
     */
    suspend fun syncDownloadedFocus()

    /** 영상을 받아 암호화 저장. 알람 저장 시점에 호출한다. */
    suspend fun downloadAndStoreVideo(video: VideoAsset): Result<Unit>

    /** 기기에 받아 둔 암호화 영상이 차지하는 바이트 수. 설정의 저장 공간 화면이 쓴다. */
    suspend fun getStoredBytes(): Long

    /**
     * 한도를 넘긴 만큼, 오래 안 쓴 영상부터 지운다.
     *
     * 알람이 쓰는 영상은 건드리지 않는다 — 지우면 그 알람이 기본 알람음으로
     * 울린다. 판정 규칙은 [com.nemuria.miya.domain.model.VideoStorageBudget]에 있다.
     *
     * @return 실제로 지운 개수.
     */
    suspend fun pruneToLimit(inUseIds: Set<String>, limitMb: Int): Int

    /** 알람이 쓰지 않는 영상을 모두 지운다. 저장 공간 화면의 "영상 삭제"가 쓴다. */
    suspend fun deleteUnusedVideos(inUseIds: Set<String>): Int

    /** 재생용 복호화 바이트. 없거나 상한 초과면 null. */
    suspend fun getVideoBytes(videoId: String): ByteArray?

    /**
     * 재생에 필요한 값을 기기에서 읽는다.
     *
     * 알람 시점에는 네트워크가 없다고 봐야 하므로 Firestore를 보지 않는다.
     * 적어 둔 것이 없으면 가운데로 떨어진다.
     */
    suspend fun getVideoPlayback(videoId: String): VideoPlayback
}
