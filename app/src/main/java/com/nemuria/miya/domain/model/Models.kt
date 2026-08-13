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
    /** null이 아니면 영상 알람. 목소리와 배타적이다. */
    val videoId: String? = null,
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

/**
 * 테마가 정하는 것은 강조색뿐이다. 바탕·글자색은 앱 고정 상수이고
 * 나머지 슬롯은 강조색에서 파생된다 — ui/theme/MiyaColors.kt 참고.
 */
data class StreamerTheme(
    val primaryLightHex: String,
    val primaryDarkHex: String,
    val fontType: MiyaFontType = MiyaFontType.DEFAULT,
    val mainImageUrl: String? = null,
)

// =================================================================
// 테마 & 보이스 도메인 모델
// =================================================================

enum class ThemeUnlockMethod {
    FREE, // 갤러리에서 무료 "받기"
    CODE, // 코드 입력으로만 개방 (미개방 시 서버가 문서째 가린다)
}

/**
 * 테마의 종류.
 *
 * 테마는 원래 두 역할을 겸했다 — 앱 외형을 바꾸는 스킨이자, 목소리를 묶는 단위.
 * [VOICE_PACK]은 후자만 필요한 경우다. 이벤트 대사 묶음처럼 비주얼을 준비할
 * 이유가 없을 때 쓰며, 개방만 되고 앱 외형에는 적용할 수 없다.
 */
enum class ThemeKind {
    SKIN,
    VOICE_PACK,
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
    val kind: ThemeKind = ThemeKind.SKIN,
) {
    /** 보이스팩은 앱 외형을 바꾸지 않으므로 "적용"이 없다. */
    val isApplicable: Boolean get() = kind == ThemeKind.SKIN
}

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

/** 알람이 울릴 때 전체화면으로 재생되는 영상. 목소리와 같은 방식으로 암호화 보관된다. */
data class VideoAsset(
    val id: String,
    val themeId: String,
    val name: String,
    val videoUrl: String,
    val durationSec: Int,
    /** 화면에 채울 때 가운데에 둘 지점. 영상 크기 기준 0~1 비율. */
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val isDownloaded: Boolean = false,
)

data class DDay(
    val id: String = "",
    val emoji: String,
    val title: String,
    val date: java.time.LocalDate,
    val repeatsYearly: Boolean,
    /** 회차를 세는 기준 연도. 없으면 제목의 {n} 토큰이 채워지지 않는다. */
    val baseYear: Int? = null,
    val imageUrl: String? = null,
    val order: Int = 0,
)
