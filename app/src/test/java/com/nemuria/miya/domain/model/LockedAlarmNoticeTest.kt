package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LockedAlarmNoticeTest {

    private val voicePacks = mapOf("v-open" to "open", "v-locked" to "sub")
    private val videoPacks = mapOf("m-open" to "open", "m-locked" to "sub")
    private val locked = mapOf("sub" to 3)
    private val broadcastOff = BroadcastAlarmSettings(enabled = false)

    private fun affected(
        alarms: List<MiyaAlarm>,
        broadcast: BroadcastAlarmSettings = broadcastOff,
        lockedPacks: Map<String, Int> = locked,
    ) = LockedAlarmNotice.affectedIds(alarms, broadcast, voicePacks, videoPacks, lockedPacks)

    @Test fun `켜진 알람이 잠긴 목소리를 쓰면 대상이다`() = assertEquals(
        setOf("voice:v-locked"),
        affected(listOf(MiyaAlarm(id = 1, voiceId = "v-locked"), MiyaAlarm(id = 2, voiceId = "v-open"))),
    )

    @Test fun `꺼진 알람은 대상이 아니다`() = assertEquals(
        emptySet<String>(),
        affected(listOf(MiyaAlarm(id = 1, voiceId = "v-locked", isEnabled = false))),
    )

    @Test fun `영상 알람은 목소리가 아니라 영상으로 본다`() {
        assertEquals(
            setOf("video:m-locked"),
            affected(listOf(MiyaAlarm(id = 1, voiceId = "v-open", videoId = "m-locked"))),
        )
        assertEquals(
            emptySet<String>(),
            affected(listOf(MiyaAlarm(id = 1, voiceId = "v-locked", videoId = "m-open"))),
        )
    }

    @Test fun `켜진 방송 알람의 잠긴 목소리도 대상이다`() {
        assertEquals(
            setOf("voice:v-locked"),
            affected(emptyList(), BroadcastAlarmSettings(enabled = true, voiceId = "v-locked")),
        )
        assertEquals(
            emptySet<String>(),
            affected(emptyList(), BroadcastAlarmSettings(enabled = false, voiceId = "v-locked")),
        )
    }

    @Test fun `팩을 모르는 목소리는 대상이 아니다`() = assertEquals(
        emptySet<String>(),
        affected(listOf(MiyaAlarm(id = 1, voiceId = "default_voice"))),
    )

    @Test fun `잠긴 팩이 없으면 대상이 없다`() = assertEquals(
        emptySet<String>(),
        affected(listOf(MiyaAlarm(id = 1, voiceId = "v-locked")), lockedPacks = emptyMap()),
    )

    @Test fun `처음 잠긴 것이 생기면 안내한다`() = assertEquals(
        LockedAlarmNotice.Decision.Show(setOf("voice:a")),
        LockedAlarmNotice.decide(affected = setOf("voice:a"), shown = emptySet()),
    )

    @Test fun `이미 안내한 것뿐이면 다시 안내하지 않는다`() {
        assertEquals(
            LockedAlarmNotice.Decision.Keep,
            LockedAlarmNotice.decide(affected = setOf("voice:a"), shown = setOf("voice:a", "video:b")),
        )
    }

    @Test fun `새로 잠긴 것이 생기면 다시 안내한다`() = assertEquals(
        LockedAlarmNotice.Decision.Show(setOf("voice:a", "video:b")),
        LockedAlarmNotice.decide(affected = setOf("voice:a", "video:b"), shown = setOf("voice:a")),
    )

    @Test fun `다시 안내할 때 이미 안내한 것도 계속 기억한다`() {
        val decision = LockedAlarmNotice.decide(affected = setOf("video:b"), shown = setOf("voice:a"))
        assertEquals(LockedAlarmNotice.Decision.Show(setOf("voice:a", "video:b")), decision)
        // 안내했던 voice:a가 다시 잠겨도 또 알리지 않는다.
        val record = (decision as LockedAlarmNotice.Decision.Show).record
        assertEquals(
            LockedAlarmNotice.Decision.Keep,
            LockedAlarmNotice.decide(affected = setOf("voice:a", "video:b"), shown = record),
        )
    }

    @Test fun `잠긴 것이 없어지면 기록을 지운다`() {
        assertEquals(
            LockedAlarmNotice.Decision.Clear,
            LockedAlarmNotice.decide(affected = emptySet(), shown = setOf("voice:a")),
        )
        assertEquals(
            LockedAlarmNotice.Decision.Keep,
            LockedAlarmNotice.decide(affected = emptySet(), shown = emptySet()),
        )
    }
}
