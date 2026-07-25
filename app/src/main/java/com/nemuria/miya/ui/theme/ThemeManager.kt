package com.nemuria.miya.ui.theme

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.nemuria.miya.data.repository.defaultThemeIdFrom
import com.nemuria.miya.data.repository.themeKindOf
import com.nemuria.miya.data.repository.toTheme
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
            prefs.getString(KEY_APPLIED_THEME, SEED_THEME_ID) ?: SEED_THEME_ID,
        )
        val appliedThemeId: StateFlow<String> = _appliedThemeId.asStateFlow()

        /**
         * 되돌아갈 기본 테마의 실제 문서 ID.
         *
         * 예전에는 [SEED_THEME_ID]를 그대로 썼는데, 관리자 웹으로 만든 테마는 자동
         * 생성된 ID를 가져서 그 문서가 존재하지 않았다. 그래서 테마를 한 번도 적용한
         * 적 없는 유저는 홈 화면에 이미지도 색도 뜨지 않았다. 이제 서버에서 실제
         * 기본 테마를 찾아 여기에 담고 캐시한다.
         */
        private var resolvedDefaultThemeId: String =
            prefs.getString(KEY_DEFAULT_THEME, SEED_THEME_ID) ?: SEED_THEME_ID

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
            resolveDefaultThemeId()
            // 적용된 테마 문서가 없으면(첫 실행이거나 테마가 지워졌으면) 관찰해봐야
            // 아무것도 안 온다. 그전에 실제 기본 테마로 바꿔 둔다.
            if (!appliedThemeExists()) {
                applyThemeIdLocally(resolvedDefaultThemeId)
            }
            observeAppliedTheme()
        }

        /**
         * 서버에서 isDefault로 표시된 테마를 찾아 기억한다.
         *
         * 목록 쿼리는 보안 규칙상 무료 테마로 좁혀야 통과한다. 기본 테마는 언제나
         * 무료이므로 이 조건으로 충분하다.
         */
        private suspend fun resolveDefaultThemeId() {
            val themes = runCatching {
                firestore.collection("themes")
                    .whereEqualTo("unlockMethod", FREE_UNLOCK_METHOD)
                    .get().await()
                    .documents.map { it.toTheme() }
            }.getOrNull() ?: return
            val resolved = defaultThemeIdFrom(themes) ?: return
            if (resolved == resolvedDefaultThemeId) return
            resolvedDefaultThemeId = resolved
            prefs.edit().putString(KEY_DEFAULT_THEME, resolved).apply()
        }

        /** 규칙에 막히거나 문서가 없으면 둘 다 false로 본다 — 어느 쪽이든 되돌려야 한다. */
        private suspend fun appliedThemeExists(): Boolean = runCatching {
            firestore.collection("themes").document(_appliedThemeId.value).get().await().exists()
        }.getOrDefault(false)

        /**
         * 적용할 수 없는 테마가 적용돼 있을 때 기본 테마로 되돌린다.
         *
         * 기본 테마 자체가 문제일 때 무한히 되돌리지 않도록 한 번만 시도한다.
         */
        private fun fallbackToDefaultTheme() {
            if (_appliedThemeId.value == resolvedDefaultThemeId) return
            applyThemeIdLocally(resolvedDefaultThemeId)
            observeAppliedTheme()
        }

        private fun applyThemeIdLocally(themeId: String) {
            _appliedThemeId.value = themeId
            prefs.edit().putString(KEY_APPLIED_THEME, themeId).apply()
            firebaseAuth.currentUser?.uid?.let { uid ->
                // 원격 값도 맞춰 둔다. 실패해도 로컬은 이미 정상이라 그냥 둔다.
                firestore.collection("users").document(uid).set(
                    hashMapOf("appliedThemeId" to themeId),
                    com.google.firebase.firestore.SetOptions.merge(),
                )
            }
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
            /**
             * 서버에서 기본 테마를 찾기 전까지 쓰는 임시 ID.
             *
             * 이 문서가 실제로 있으리라 기대하면 안 된다 — 관리자 웹으로 만든
             * 테마는 자동 생성된 ID를 갖는다. 실제 기본값은 isDefault 표시로 찾는다.
             */
            const val SEED_THEME_ID = "nemuria_miya"

            private const val FREE_UNLOCK_METHOD = "free"
            private const val KEY_DEFAULT_THEME = "resolvedDefaultThemeId"
            private const val PREFS_NAME = "miya_theme_cache"
            private const val KEY_PRIMARY_LIGHT = "primaryLight"
            private const val KEY_PRIMARY_DARK = "primaryDark"
            private const val KEY_FONT_TYPE = "fontType"
            private const val KEY_MAIN_IMAGE = "mainImage"
            private const val KEY_APPLIED_THEME = "appliedThemeId"
        }
    }
