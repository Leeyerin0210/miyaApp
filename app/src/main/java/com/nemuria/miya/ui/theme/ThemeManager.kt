package com.nemuria.miya.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.nemuria.miya.domain.model.MiyaFontType
import com.nemuria.miya.domain.model.StreamerTheme
import com.nemuria.miya.domain.model.ThemeModeColors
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

        // 라이트/다크 모드 각각의 커스텀 색상을 관리
        private val _currentLightColors = MutableStateFlow(MiyaDefaultColors)
        val currentLightColors: StateFlow<MiyaColors> = _currentLightColors.asStateFlow()

        private val _currentDarkColors = MutableStateFlow(MiyaDefaultDarkColors)
        val currentDarkColors: StateFlow<MiyaColors> = _currentDarkColors.asStateFlow()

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
                    if (error != null || doc == null || !doc.exists()) {
                        Log.w(
                            TAG,
                            "themes/${_appliedThemeId.value} 관찰 실패 — " +
                                "error=$error, exists=${doc?.exists()}",
                        )
                        return@addSnapshotListener
                    }
                    val fontTypeStr = doc.getString("fontType")
                    val mainImage = doc.getString("mainImage")
                    val primary = doc.getString("primary") ?: "#C5A059"
                    val secondary = doc.getString("secondary") ?: "#800101"
                    val lightMap = doc.get("lightTheme") as? Map<*, *>
                    val darkMap = doc.get("darkTheme") as? Map<*, *>
                    Log.d(
                        TAG,
                        "themes/${doc.id} 수신 — primary=$primary lightTheme=${lightMap != null} " +
                            "darkTheme=${darkMap != null} 필드=${doc.data?.keys}",
                    )
                    if (lightMap == null || darkMap == null) {
                        Log.w(TAG, "lightTheme/darkTheme 맵이 없어 색상 적용을 건너뜀 — 이전 테마 색 유지됨")
                    }
                    if (lightMap != null && darkMap != null) {
                        updateTheme(
                            StreamerTheme(
                                primaryHex = primary,
                                secondaryHex = secondary,
                                light = lightMap.toThemeModeColors(),
                                dark = darkMap.toThemeModeColors(),
                                fontType = fontTypeStr.toMiyaFontType(),
                                mainImageUrl = mainImage,
                            ),
                        )
                    }
                }
        }

        /** 갤러리에서 테마 "적용" 시 호출. 로컬 prefs + user 문서에 저장 후 재관찰. */
        suspend fun setAppliedTheme(themeId: String) {
            Log.d(TAG, "setAppliedTheme — $themeId (이전=${_appliedThemeId.value})")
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

        fun stopObserveTheme() {
            listenerRegistration?.remove()
        }

        private fun Map<*, *>.toThemeModeColors(): ThemeModeColors {
            val bg = this["background"] as? String ?: "#FFFFFF"
            val surfaceA = this["surfaceA"] as? String ?: bg
            val onSurfaceA = this["onSurfaceA"] as? String ?: "#1A1A1A"

            return ThemeModeColors(
                backgroundHex = bg,
                surfaceHex = surfaceA,
                inkHex = onSurfaceA,
                // 강조 카드가 없으면 일반 카드색(surfaceA)을 따라감
                surfaceMutedHex = this["surfaceB"] as? String ?: surfaceA,
                // 강조 텍스트가 없으면 일반 텍스트색(onSurfaceA)을 따라감
                onSurfaceBHex = this["onSurfaceB"] as? String ?: onSurfaceA,
                inkMutedHex = this["neutral"] as? String ?: "#9A9A9A",
            )
        }

        fun updateTheme(theme: StreamerTheme) {
            val primary = theme.primaryHex.toColor()
            val secondary = theme.secondaryHex.toColor()

            _currentLightColors.value = theme.light.toMiyaColors(primary, secondary)
            _currentDarkColors.value = theme.dark.toMiyaColors(primary, secondary)
            _currentFontType.value = theme.fontType
            _currentMainImageUrl.value = theme.mainImageUrl
            saveThemeToCache(theme)
        }

        private fun saveThemeToCache(theme: StreamerTheme) {
            prefs.edit().apply {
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
            private const val KEY_FONT_TYPE = "fontType"
            private const val KEY_MAIN_IMAGE = "mainImage"
            private const val KEY_APPLIED_THEME = "appliedThemeId"
            private const val TAG = "MiyaThemeDebug"
        }
    }
