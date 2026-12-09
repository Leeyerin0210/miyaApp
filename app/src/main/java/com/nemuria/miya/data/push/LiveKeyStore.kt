package com.nemuria.miya.data.push

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** 마지막으로 처리한 방송의 liveKey. 같은 방송 푸시가 두 번 와도 한 번만 울리기 위해 쓴다. */
@Singleton
class LiveKeyStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun last(): String? = prefs.getString(KEY_LAST, null)

    fun save(key: String) {
        prefs.edit().putString(KEY_LAST, key).apply()
    }

    companion object {
        const val PREFS = "miya_live_push"
        private const val KEY_LAST = "last_live_key"
    }
}
