package com.nemuria.miya.domain.model

import java.time.DayOfWeek
import java.time.LocalTime

data class MiyaAlarm(
    val id: Int = 0,
    val title: String? = null,
    val time: LocalTime = LocalTime.now().plusMinutes(1).withSecond(0).withNano(0),
    val isEnabled: Boolean = true,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val date: java.time.LocalDate? = null,
    val voiceId: String = "default_voice",
    val label: String? = null,
    val isOneTime: Boolean = false,
)

data class DDayInfo(
    val id: Int = 0,
    val title: String,
    val startDate: java.time.LocalDate,
    val type: DDayType,
)

data class StreamSchedule(
    val id: String = "",
    val date: java.time.LocalDate,
    val startTime: java.time.LocalTime?,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val isAlarmEnabled: Boolean = false,
)

enum class DDayType {
    MEETING_DAY,
    BIRTHDAY,
    DEBUT_ANNIVERSARY,
    CUSTOM,
}

enum class MiyaFontType {
    GOTHIC,
    DEFAULT,
}

data class ThemeModeColors(
    val backgroundHex: String,
    val surfaceAHex: String,
    val onSurfaceAHex: String,
    val surfaceBHex: String,
    val onSurfaceBHex: String,
    val neutralHex: String = "#9A9A9A",
)

data class StreamerTheme(
    val primaryHex: String,
    val secondaryHex: String,
    val light: ThemeModeColors,
    val dark: ThemeModeColors,
    val fontType: MiyaFontType = MiyaFontType.GOTHIC,
    val mainImageUrl: String? = null,
)

// =================================================================
// 테마 & 보이스 도메인 모델
// =================================================================

enum class ThemeUnlockMethod {
    FREE, // 갤러리에서 무료 "받기"
    CODE, // 코드 입력으로만 개방 (미개방 시 목록에서 숨김)
}

/**
 * 미야의 비주얼 테마.
 * [isUnlocked] 는 현재 유저의 개방 여부(기본 테마는 항상 true).
 */
data class Theme(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val primaryHex: String = "#C5A059",
    val isDefault: Boolean = false,
    val unlockMethod: ThemeUnlockMethod = ThemeUnlockMethod.FREE,
    val isUnlocked: Boolean = false,
)

/**
 * 테마에 소속된 목소리. 소속 테마가 개방되면 알람에 사용 가능.
 * [isDownloaded] 는 기기 내부에 암호화 파일이 있는지 여부.
 */
data class VoiceAsset(
    val id: String,
    val themeId: String,
    val name: String,
    val audioUrl: String,
    val isDownloaded: Boolean = false,
)

data class DDay(
    val id: String = "",
    val emoji: String,
    val title: String,
    val date: java.time.LocalDate,
    val repeatsYearly: Boolean,
    val imageUrl: String? = null,
    val order: Int = 0,
)
