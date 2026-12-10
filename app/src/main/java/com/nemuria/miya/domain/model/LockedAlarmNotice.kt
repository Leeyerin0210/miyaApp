package com.nemuria.miya.domain.model

/**
 * 구독이 끝나 잠긴 목소리·영상을 쓰는 알람이 있다고 한 번 알리는 판정.
 *
 * 이전 구독 개월수와 비교하지 않고, **지금 잠긴 대상(목소리·영상 id)의 집합**으로 정한다.
 * 안내한 것을 쌓아 기억해 두고 새로 잠긴 것이 생길 때만 다시 알린다. 잠긴 것이
 * 하나도 없어지면(다시 구독했거나 알람을 바꿨으면) 기억을 지워 다음에 또 알린다.
 */
object LockedAlarmNotice {
    const val MESSAGE = "구독이 끝나 일부 알람이 기본 알람음으로 울려요"

    /**
     * 켜진 알람과 켜진 방송 알람이 쓰는 것 가운데 잠긴 팩에 속한 것. `voice:{id}`·`video:{id}` 꼴이다.
     *
     * 영상 알람은 목소리와 배타적이라 영상만 본다. 팩을 모르는 목소리·영상은 대상이 아니다.
     *
     * @param voicePacks 목소리 id → 팩 id
     * @param videoPacks 영상 id → 팩 id
     * @param lockedPacks 지금 잠긴 팩 — [SubscriberLock.lockedPacks]
     */
    fun affectedIds(
        alarms: List<MiyaAlarm>,
        broadcast: BroadcastAlarmSettings,
        voicePacks: Map<String, String>,
        videoPacks: Map<String, String>,
        lockedPacks: Map<String, Int>,
    ): Set<String> {
        fun voiceLocked(id: String) = voicePacks[id]?.let { it in lockedPacks } == true
        fun videoLocked(id: String) = videoPacks[id]?.let { it in lockedPacks } == true

        val ids = mutableSetOf<String>()
        alarms.filter { it.isEnabled }.forEach { alarm ->
            val videoId = alarm.videoId
            if (!videoId.isNullOrBlank()) {
                if (videoLocked(videoId)) ids += "video:$videoId"
            } else if (voiceLocked(alarm.voiceId)) {
                ids += "voice:${alarm.voiceId}"
            }
        }
        if (broadcast.enabled && voiceLocked(broadcast.voiceId)) ids += "voice:${broadcast.voiceId}"
        return ids
    }

    /** [affected]는 지금 잠긴 대상, [shown]은 마지막으로 안내했을 때의 대상. */
    fun decide(affected: Set<String>, shown: Set<String>): Decision = when {
        affected.isEmpty() -> if (shown.isEmpty()) Decision.Keep else Decision.Clear
        shown.containsAll(affected) -> Decision.Keep
        else -> Decision.Show(shown + affected)
    }

    sealed interface Decision {
        /** 안내한다. 안내한 뒤 [record](이미 안내한 것 + 지금 잠긴 것)를 기억해 둔다. */
        data class Show(val record: Set<String>) : Decision

        /** 잠긴 것이 없어졌다. 기억을 지운다. */
        data object Clear : Decision

        /** 할 일이 없다. */
        data object Keep : Decision
    }
}
