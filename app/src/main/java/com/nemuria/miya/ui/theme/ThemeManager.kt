package com.nemuria.miya.ui.theme

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.nemuria.miya.data.repository.themeKindOf
import com.nemuria.miya.domain.model.MiyaFontType
import com.nemuria.miya.domain.model.StreamerTheme
import com.nemuria.miya.domain.model.ThemeKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 앱 전체 테마(색상 + 폰트)를 관리하는 싱글톤 매니저.
 */
@Singleton
class ThemeManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val firestore: FirebaseFirestore,
        private val firebaseAuth: FirebaseAuth,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private val _appliedThemeId = MutableStateFlow(
            prefs.getString(KEY_APPLIED_THEME, DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID,
        )
        val appliedThemeId: StateFlow<String> = _appliedThemeId.asStateFlow()

        // 테마가 정하는 것은 강조색 두 개(라이트/다크)뿐이다.
        // 나머지 색은 MiyaTheme이 buildMiyaColors로 조립한다.
        private val _currentPrimaryLightHex = MutableStateFlow(
            prefs.getString(KEY_PRIMARY_LIGHT, DefaultPrimaryLightHex) ?: DefaultPrimaryLightHex,
        )
        val currentPrimaryLightHex: StateFlow<String> = _currentPrimaryLightHex.asStateFlow()

        private val _currentPrimaryDarkHex = MutableStateFlow(
            prefs.getString(KEY_PRIMARY_DARK, DefaultPrimaryDarkHex) ?: DefaultPrimaryDarkHex,
        )
        val currentPrimaryDarkHex: StateFlow<String> = _currentPrimaryDarkHex.asStateFlow()

        private val _currentFontType = MutableStateFlow(MiyaFontType.DEFAULT)
        val currentFontType: StateFlow<MiyaFontType> = _currentFontType.asStateFlow()

        private val _currentMainImageUrl = MutableStateFlow(prefs.getString(KEY_MAIN_IMAGE, null))
        val currentMainImageUrl: StateFlow<String?> = _currentMainImageUrl.asStateFlow()

        private var listenerRegistration: ListenerRegistration? = null

        fun observeAppliedTheme() {
            listenerRegistration?.remove()
            listenerRegistration = firestore
                .collection("themes")
                .document(_appliedThemeId.value)
                .addSnapshotListener { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    // 보이스팩은 외형이 없다. 관리자가 스킨 테마를 보이스팩으로 바꾸거나
                    // 데이터가 어긋나면 홈이 빈 채로 남으므로 기본 테마로 되돌린다.
                    if (themeKindOf(doc.getString("kind")) == ThemeKind.VOICE_PACK) {
                        fallbackToDefaultTheme()
                        return@addSnapshotListener
                    }
                    // 구 스키마(primary 단일 필드) 문서도 그대로 읽힌다.
                    val light = doc.getString("primaryLight")
                        ?: doc.getString("primary")
                        ?: DefaultPrimaryLightHex
                    val dark = doc.getString("primaryDark") ?: light
                    updateTheme(
                        StreamerTheme(
                            primaryLightHex = light,
                            primaryDarkHex = dark,
                            fontType = doc.getString("fontType").toMiyaFontType(),
                            mainImageUrl = doc.getString("mainImage"),
                        ),
                    )
                }
        }

        /** 갤러리에서 테마 "적용" 시 호출. 로컬 prefs + user 문서에 저장 후 재관찰. */
        suspend fun setAppliedTheme(themeId: String) {
            _appliedThemeId.value = themeId
            prefs.edit().putString(KEY_APPLIED_THEME, themeId).apply()
            observeAppliedTheme()
            val uid = firebaseAuth.currentUser?.uid ?: return
            runCatching {
                firestore.collection("users").document(uid).set(
                    hashMapOf("appliedThemeId" to themeId),
                    com.google.firebase.firestore.SetOptions.merge(),
                ).await()
            }
        }

        /**
         * 원격(users/{uid}.appliedThemeId)에 저장된 적용 테마를 1회 읽어 반영한 뒤 관찰을 시작한다.
         * 교차기기/재설치 시 로컬 prefs가 비어도 서버에 저장된 선택을 복원한다.
         */
        suspend fun syncAppliedThemeFromRemote() {
            val uid = firebaseAuth.currentUser?.uid
            if (uid != null) {
                runCatching {
                    val doc = firestore.collection("users").document(uid).get().await()
                    val remote = doc.getString("appliedThemeId")
                    if (!remote.isNullOrBlank() && remote != _appliedThemeId.value) {
                        _appliedThemeId.value = remote
                        prefs.edit().putString(KEY_APPLIED_THEME, remote).apply()
                    }
                }
            }
            observeAppliedTheme()
        }

        /**
         * 적용할 수 없는 테마가 적용돼 있을 때 기본 테마로 되돌린다.
         *
         * 기본 테마 자체가 문제일 때 무한히 되돌리지 않도록 한 번만 시도한다.
         */
        private fun fallbackToDefaultTheme() {
            if (_appliedThemeId.value == DEFAULT_THEME_ID) return
            _appliedThemeId.value = DEFAULT_THEME_ID
            prefs.edit().putString(KEY_APPLIED_THEME, DEFAULT_THEME_ID).apply()
            firebaseAuth.currentUser?.uid?.let { uid ->
                // 원격 값도 지워 둔다. 실패해도 로컬은 이미 정상이라 그냥 둔다.
                firestore.collection("users").document(uid).set(
                    hashMapOf("appliedThemeId" to DEFAULT_THEME_ID),
                    com.google.firebase.firestore.SetOptions.merge(),
                )
            }
            observeAppliedTheme()
        }

        fun stopObserveTheme() {
            listenerRegistration?.remove()
        }

        fun updateTheme(theme: StreamerTheme) {
            _currentPrimaryLightHex.value = theme.primaryLightHex
            _currentPrimaryDarkHex.value = theme.primaryDarkHex
            _currentFontType.value = theme.fontType
            _currentMainImageUrl.value = theme.mainImageUrl
            saveThemeToCache(theme)
        }

        private fun saveThemeToCache(theme: StreamerTheme) {
            prefs.edit().apply {
                putString(KEY_PRIMARY_LIGHT, theme.primaryLightHex)
                putString(KEY_PRIMARY_DARK, theme.primaryDarkHex)
                putString(KEY_FONT_TYPE, theme.fontType.name)
                putString(KEY_MAIN_IMAGE, theme.mainImageUrl)
                apply()
            }
        }

        private fun String?.toMiyaFontType(): MiyaFontType =
            try {
                MiyaFontType.valueOf(this?.uppercase() ?: "DEFAULT")
            } catch (e: Exception) {
                MiyaFontType.DEFAULT
            }

        companion object {
            const val DEFAULT_THEME_ID = "nemuria_miya"
            private const val PREFS_NAME = "miya_theme_cache"
            private const val KEY_PRIMARY_LIGHT = "primaryLight"
            private const val KEY_PRIMARY_DARK = "primaryDark"
            private const val KEY_FONT_TYPE = "fontType"
            private const val KEY_MAIN_IMAGE = "mainImage"
            private const val KEY_APPLIED_THEME = "appliedThemeId"
        }
    }
