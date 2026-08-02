package com.nemuria.miya.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nemuria.miya.domain.model.PendingSnooze
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 미뤄둔 알람을 재부팅 너머로 남긴다.
 *
 * Room을 쓰지 않는다. 스누즈는 알람과 달리 몇 분 살다 사라지는 값이고, 이걸
 * 담으려고 DB 스키마를 올리면 유저마다 이관을 지고 가야 한다. 알람 하나에
 * 미뤄둔 것도 하나뿐이라 id를 키로 쓰면 충분하다.
 */
@Singleton
class SnoozeStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences("miya_pending_snoozes", Context.MODE_PRIVATE)

        fun put(snooze: PendingSnooze) {
            val json = JSONObject().apply {
                put(KEY_TRIGGER_AT, snooze.triggerAtMillis)
                put(KEY_VOICE, snooze.voiceId)
                put(KEY_TITLE, snooze.title)
                put(KEY_USED_COUNT, snooze.usedCount)
            }
            prefs.edit { putString(keyOf(snooze.alarmId), json.toString()) }
        }

        fun remove(alarmId: Int) {
            prefs.edit { remove(keyOf(alarmId)) }
        }

        /** 남아 있는 것 전부. 읽을 수 없는 값은 조용히 버린다. */
        fun all(): List<PendingSnooze> = prefs.all.mapNotNull { (key, value) ->
            val alarmId = key.removePrefix(PREFIX).toIntOrNull() ?: return@mapNotNull null
            val raw = value as? String ?: return@mapNotNull null
            runCatching {
                val json = JSONObject(raw)
                PendingSnooze(
                    alarmId = alarmId,
                    triggerAtMillis = json.getLong(KEY_TRIGGER_AT),
                    voiceId = json.optString(KEY_VOICE),
                    title = json.optString(KEY_TITLE),
                    usedCount = json.optInt(KEY_USED_COUNT),
                )
            }.getOrNull()
        }

        private fun keyOf(alarmId: Int) = "$PREFIX$alarmId"

        private companion object {
            const val PREFIX = "snooze_"
            const val KEY_TRIGGER_AT = "triggerAt"
            const val KEY_VOICE = "voice"
            const val KEY_TITLE = "title"
            const val KEY_USED_COUNT = "usedCount"
        }
    }
