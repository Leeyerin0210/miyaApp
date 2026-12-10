package com.nemuria.miya.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 홈 날짜 카운터의 기기 로컬 설정. 백업에서 뺀다(backup_rules.xml) —
 * 새 기기에서는 그 기기를 처음 켠 날이 기준이어야 한다.
 */
@Singleton
class DateAnchorStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val dateTimeProvider: DateTimeProvider,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences("miya_date_anchor", Context.MODE_PRIVATE)

        /** 없으면 오늘로 기록한다. 이 기능이 들어간 버전을 처음 켠 날이 된다. */
        var firstRunDate: LocalDate
            get() = readDate(KEY_FIRST_RUN) ?: dateTimeProvider.nowLocalDate().also { firstRunDate = it }
            private set(value) = prefs.edit { putString(KEY_FIRST_RUN, value.toString()) }

        var customDate: LocalDate?
            get() = readDate(KEY_CUSTOM)
            set(value) = prefs.edit {
                if (value == null) remove(KEY_CUSTOM) else putString(KEY_CUSTOM, value.toString())
            }

        var useFollow: Boolean
            get() = prefs.getBoolean(KEY_USE_FOLLOW, false)
            set(value) = prefs.edit { putBoolean(KEY_USE_FOLLOW, value) }

        var followOfferAsked: Boolean
            get() = prefs.getBoolean(KEY_OFFER_ASKED, false)
            set(value) = prefs.edit { putBoolean(KEY_OFFER_ASKED, value) }

        private fun readDate(key: String): LocalDate? =
            prefs.getString(key, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        private companion object {
            const val KEY_FIRST_RUN = "first_run"
            const val KEY_CUSTOM = "custom"
            const val KEY_USE_FOLLOW = "use_follow"
            const val KEY_OFFER_ASKED = "follow_offer_asked"
        }
    }
