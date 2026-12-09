package com.nemuria.miya.domain.model

import com.nemuria.miya.util.DndChecker
import java.time.LocalDateTime

/** 서버가 보낸 방송 시작 FCM 데이터 메시지. */
data class LiveStartMessage(
    val liveKey: String,
    val scheduled: Boolean,
    val title: String,
    val openedAtMillis: Long,
) {
    companion object {
        /** type이 live_start가 아니거나 필수 필드가 없거나 openedAt이 숫자가 아니면 null. */
        fun parse(data: Map<String, String>): LiveStartMessage? {
            if (data["type"] != "live_start") return null
            val liveKey = data["liveKey"]?.takeIf { it.isNotEmpty() } ?: return null
            val title = data["title"] ?: return null
            val openedAt = data["openedAt"]?.toLongOrNull() ?: return null
            return LiveStartMessage(liveKey, data["scheduled"] == "true", title, openedAt)
        }
    }
}

enum class LiveAlarmAction { FULLSCREEN, NOTIFICATION, IGNORE }

object LiveAlarmDecider {
    const val FRESHNESS_MILLIS = 10 * 60_000L

    /** 신선도 → 중복 → 알림 켜짐 → 방해금지 → 편성표/게릴라 설정 순으로 판정한다. */
    fun decide(
        msg: LiveStartMessage,
        lastHandledKey: String?,
        settings: BroadcastAlarmSettings,
        windows: List<DndWindow>,
        now: LocalDateTime,
        nowMillis: Long,
    ): LiveAlarmAction {
        if (nowMillis - msg.openedAtMillis > FRESHNESS_MILLIS) return LiveAlarmAction.IGNORE
        if (lastHandledKey == msg.liveKey) return LiveAlarmAction.IGNORE
        if (!settings.enabled) return LiveAlarmAction.IGNORE
        if (DndChecker.isBlocked(now, windows)) return LiveAlarmAction.IGNORE
        if (msg.scheduled) return LiveAlarmAction.FULLSCREEN
        return when (settings.guerrillaMode) {
            GuerrillaMode.FULLSCREEN -> LiveAlarmAction.FULLSCREEN
            GuerrillaMode.NOTIFICATION -> LiveAlarmAction.NOTIFICATION
            GuerrillaMode.OFF -> LiveAlarmAction.IGNORE
        }
    }
}
