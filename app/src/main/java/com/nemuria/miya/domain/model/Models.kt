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

/** 앱에 들어 있는 글꼴. Firestore의 `font` 필드 값이 [key]다. */
enum class BundledFont(val key: String) {
    GHANA("ghana"),
    PRETENDARD("pretendard"),
    HEIR("heir"),
    ;

    companion object {
        fun fromKey(key: String?): BundledFont? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 테마가 쓰는 글꼴.
 *
 * 앱에 든 글꼴은 바로 쓸 수 있고, 서버에 올린 글꼴은 처음 한 번 받아 기기에
 * 저장한 뒤 쓴다. 받는 동안에는 [Default]로 보인다.
 */
sealed interface ThemeFont {
    data class Bundled(val font: BundledFont) : ThemeFont

    /** [boldUrl]이 없으면 굵은 글씨는 [regularUrl]을 두껍게 그려 흉내 낸다. */
    data class Remote(val regularUrl: String, val boldUrl: String? = null) : ThemeFont

    companion object {
        /** `font` 필드가 없는 테마의 글꼴. 테마별 글꼴이 생기기 전 앱 전체가 쓰던 것이다. */
        val Default: ThemeFont = Bundled(BundledFont.GHANA)
    }
}

/**
 * 테마가 정하는 것은 강조색뿐이다. 바탕·글자색은 앱 고정 상수이고
 * 나머지 슬롯은 강조색에서 파생된다 — ui/theme/MiyaColors.kt 참고.
 */
data class StreamerTheme(
    val primaryLightHex: String,
    val primaryDarkHex: String,
    val font: ThemeFont = ThemeFont.Default,
    val mainImageUrl: String? = null,
)

// =================================================================
// 테마 & 보이스 도메인 모델
// =================================================================

/**
 * 미야의 비주얼 테마. 앱 외형(이미지·색·글꼴)만 정하고 목소리·영상은 갖지 않는다.
 * 목소리·영상은 [VoicePack]에 묶인다.
 *
 * 올라온 테마는 모두에게 열려 있으므로 유저별 개방 상태가 없다.
 */
data class Theme(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val primaryHex: String = "#C5A059",
    /** 다크 모드에서 앱이 실제로 쓰는 강조색(`primaryDark`). 없으면 밝은 모드 색과 같다. */
    val primaryDarkHex: String = primaryHex,
    val isDefault: Boolean = false,
    /** 이 개월수 이상 구독해야 쓸 수 있다. 0이면 공개 테마. */
    val minSubMonth: Int = 0,
    /** 잠긴 테마를 갤러리에서 미리 보여줄 공개 표지. 없으면 [imageUrl]을 쓴다. */
    val coverUrl: String? = null,
    /** 서버에서 받아야 하는 글꼴 파일(보통체, 굵은체). 앱에 든 글꼴이면 비어 있다. */
    val fontUrls: List<String> = emptyList(),
) {
    /** 앱이 테마를 입힐 때 고르는 색과 똑같이, 다크 모드면 다크 색을 돌려준다. */
    fun primaryHexFor(isDark: Boolean): String = if (isDark) primaryDarkHex else primaryHex
}

/**
 * 목소리와 알람 영상의 묶음. 앱 외형은 바꾸지 않는다.
 *
 * 예전에는 테마가 이 역할을 겸했다(themes 문서의 kind=voicePack). 지금은
 * `voicePacks` 컬렉션으로 따로 둔다.
 */
data class VoicePack(
    val id: String,
    val name: String,
    /** 이 개월수 이상 구독해야 쓸 수 있다. 0이면 공개. */
    val minSubMonth: Int = 0,
    /** 이 팩이 보일 테마들. 비면 기본 테마에 임시로 보인다. */
    val themeIds: List<String> = emptyList(),
)

/**
 * 보이스팩에 소속된 목소리. 알람 소리로 고를 수 있다.
 * [isDownloaded] 는 기기 내부에 암호화 파일이 있는지 여부.
 */
data class VoiceAsset(
    val id: String,
    val packId: String,
    val name: String,
    val audioUrl: String,
    val isDownloaded: Boolean = false,
)

/** 알람이 울릴 때 전체화면으로 재생되는 영상. 목소리와 같은 방식으로 암호화 보관된다. */
data class VideoAsset(
    val id: String,
    val packId: String,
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
