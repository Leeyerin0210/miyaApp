package com.nemuria.miya.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.nemuria.miya.data.repository.CUSTOM_FONT_KEY
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.data.repository.FirebaseSession
import com.nemuria.miya.data.repository.RemoteFontStore
import com.nemuria.miya.data.repository.defaultThemeIdFrom
import com.nemuria.miya.data.repository.isLegacyVoicePack
import com.nemuria.miya.data.repository.minSubMonthOf
import com.nemuria.miya.data.repository.themeFontOf
import com.nemuria.miya.data.repository.toTheme
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Entitlement
import com.nemuria.miya.domain.model.StreamerTheme
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.ThemeFont
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 적용 중인 테마(구독 [appliedMin]개월부터)를 기본 테마로 되돌려야 하는지.
 * 구독 상태를 아직 모르면([Entitlement.resolved]가 false) 구독자를 잘못 내쫓지 않도록 그대로 둔다.
 */
internal fun shouldRevertTheme(appliedMin: Int, e: Entitlement): Boolean =
    !SubscriberLock.isUnlocked(appliedMin, e)

/**
 * 앱 전체 테마(색상 + 폰트)를 관리하는 싱글톤 매니저.
 *
 * 구독자 테마를 쓰다가 구독이 끝나거나 로그아웃해 그 테마가 잠기면 기본 테마로 되돌린다.
 */
@Singleton
class ThemeManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val firestore: FirebaseFirestore,
        private val session: FirebaseSession,
        private val fontStore: RemoteFontStore,
        private val entitlementRepository: EntitlementRepository,
        @ApplicationScope private val appScope: CoroutineScope,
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

        /** 지금 적용하려는 글꼴. 서버 글꼴을 받는 사이 테마가 바뀌면 늦게 끝난 쪽을 버리는 데 쓴다. */
        @Volatile
        private var requestedFont: ThemeFont = readCachedFont()

        /**
         * 화면에 쓸 글꼴. 앱을 켜자마자 지난번 글꼴로 그리도록 캐시에서 시작한다.
         * 서버 글꼴도 기기에 받아 둔 파일이 있으면 네트워크 없이 바로 쓴다.
         */
        private val _currentFontFamily = MutableStateFlow(localFamilyOf(requestedFont) ?: defaultFontFamily())
        val currentFontFamily: StateFlow<FontFamily> = _currentFontFamily.asStateFlow()

        /** [_currentFontFamily]가 [requestedFont]를 실제로 그리고 있는지. 받는 중이면 false다. */
        @Volatile
        private var fontReady: Boolean = localFamilyOf(requestedFont) != null

        private val _currentMainImageUrl = MutableStateFlow(prefs.getString(KEY_MAIN_IMAGE, null))
        val currentMainImageUrl: StateFlow<String?> = _currentMainImageUrl.asStateFlow()

        private var listenerRegistration: ListenerRegistration? = null

        /**
         * 적용 중인 테마가 몇 개월 구독부터인지. 테마 문서가 오면 채운다. 앱을 켜자마자
         * (문서가 오기 전에) 잠긴 테마를 되돌릴 수 있도록 기기에 저장해 둔다.
         */
        private val appliedMinSubMonth = MutableStateFlow(prefs.getInt(KEY_APPLIED_MIN_SUB_MONTH, 0))

        init {
            // 테마 상태는 스냅샷 리스너와 같은 메인 스레드에서만 바꾼다.
            appScope.launch(Dispatchers.Main.immediate) {
                combine(appliedMinSubMonth, entitlementRepository.entitlement, ::shouldRevertTheme)
                    .distinctUntilChanged()
                    .collect { revert -> if (revert) revertLockedTheme() }
            }
        }

        fun observeAppliedTheme() {
            // 세션이 없으면 규칙이 막고, 막힌 리스너는 다시 열리지 않는다. 첫 실행의
            // onStart가 여기에 해당한다 — 세션이 생기면 [syncAppliedTheme]이 다시 연다.
            if (!session.isActive) return
            listenerRegistration?.remove()
            listenerRegistration = firestore
                .collection("themes")
                .document(_appliedThemeId.value)
                .addSnapshotListener { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    // 테마와 보이스팩을 나누기 전의 보이스팩 문서는 외형이 없다. 그런 문서가
                    // 적용돼 있으면 홈이 빈 채로 남으므로 기본 테마로 되돌린다.
                    if (doc.isLegacyVoicePack()) {
                        fallbackToDefaultTheme()
                        return@addSnapshotListener
                    }
                    rememberAppliedMinSubMonth(doc.minSubMonthOf())
                    // 잠긴 테마의 이미지는 보여주지 않는다. 되돌리는 것은 위 값을 받은 init의 수집기가 한다.
                    if (shouldRevertTheme(appliedMinSubMonth.value, entitlementRepository.entitlement.value)) {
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
                            font = themeFontOf(
                                font = doc.getString("font"),
                                fontUrl = doc.getString("fontUrl"),
                                fontBoldUrl = doc.getString("fontBoldUrl"),
                            ),
                            mainImageUrl = doc.getString("mainImage"),
                        ),
                    )
                }
        }

        /** 갤러리에서 테마 "적용" 시 호출. 로컬 prefs에 저장 후 재관찰. */
        suspend fun setAppliedTheme(themeId: String) {
            applyThemeIdLocally(themeId)
            observeAppliedTheme()
        }

        /**
         * 적용 테마를 정하고 관찰을 시작한다.
         *
         * 한때는 `users/{uid}.appliedThemeId`에 사본을 두고 여기서 읽었다. 기기를
         * 옮겨도 선택이 따라오게 하려는 의도였지만 그렇게 동작한 적이 없다 —
         * 세션이 익명이라 재설치·기기 변경이면 uid가 새로 생기고, 같은 설치본이면
         * prefs에 이미 값이 있다. 읽히는 경우가 없는 쓰기였으므로 걷어냈다.
         */
        suspend fun syncAppliedTheme() {
            session.await()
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
         * order 순으로 정렬해 넘긴다. isDefault 표시가 아무 테마에도 없으면
         * [defaultThemeIdFrom]이 첫 테마를 쓰는데, 정렬하지 않으면 그 "첫 테마"가
         * Firestore가 돌려준 임의 순서에 따라 바뀐다 — 홈 화면이 실행마다 다른
         * 테마로 열릴 수 있다는 뜻이다. 작업 중(draft) 테마도 걸러낸다.
         */
        private suspend fun resolveDefaultThemeId() {
            val themes = runCatching {
                firestore.collection("themes")
                    .get().await()
                    .documents
                    .filterNot { it.getBoolean("draft") == true }
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE }
                    .map { it.toTheme() }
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

        /**
         * 잠긴 테마를 기본 테마로 되돌린다. 기본 테마 문서가 오기 전까지 잠긴 테마의 이미지가
         * 남지 않게 먼저 지운다(받아 둔 캐시는 남지만 표시하지 않는다).
         */
        private fun revertLockedTheme() {
            if (_appliedThemeId.value == resolvedDefaultThemeId) return
            _currentMainImageUrl.value = null
            prefs.edit().remove(KEY_MAIN_IMAGE).apply()
            fallbackToDefaultTheme()
        }

        private fun applyThemeIdLocally(themeId: String) {
            _appliedThemeId.value = themeId
            prefs.edit().putString(KEY_APPLIED_THEME, themeId).apply()
            // 새 테마의 개월수는 그 문서가 오면 채운다.
            rememberAppliedMinSubMonth(0)
        }

        private fun rememberAppliedMinSubMonth(min: Int) {
            appliedMinSubMonth.value = min
            prefs.edit().putInt(KEY_APPLIED_MIN_SUB_MONTH, min).apply()
        }

        fun stopObserveTheme() {
            listenerRegistration?.remove()
        }

        fun updateTheme(theme: StreamerTheme) {
            _currentPrimaryLightHex.value = theme.primaryLightHex
            _currentPrimaryDarkHex.value = theme.primaryDarkHex
            applyFont(theme.font)
            _currentMainImageUrl.value = theme.mainImageUrl
            saveThemeToCache(theme)
        }

        private fun saveThemeToCache(theme: StreamerTheme) {
            prefs.edit().apply {
                putString(KEY_PRIMARY_LIGHT, theme.primaryLightHex)
                putString(KEY_PRIMARY_DARK, theme.primaryDarkHex)
                when (val font = theme.font) {
                    is ThemeFont.Bundled -> {
                        putString(KEY_FONT, font.font.key)
                        remove(KEY_FONT_URL)
                        remove(KEY_FONT_BOLD_URL)
                    }
                    is ThemeFont.Remote -> {
                        putString(KEY_FONT, CUSTOM_FONT_KEY)
                        putString(KEY_FONT_URL, font.regularUrl)
                        putString(KEY_FONT_BOLD_URL, font.boldUrl)
                    }
                }
                putString(KEY_MAIN_IMAGE, theme.mainImageUrl)
                apply()
            }
        }

        /**
         * 글꼴을 바꾼다.
         *
         * 앱에 든 글꼴과 받아 둔 서버 글꼴은 바로 바뀐다. 아직 안 받은 서버 글꼴은
         * 받는 동안 기본 글꼴로 그리고, 다 받으면 바꾼다. 받지 못하면 기본 글꼴로 남고
         * 다음에 테마 문서가 다시 올 때(앱을 다시 열 때) 또 받으러 간다.
         */
        private fun applyFont(font: ThemeFont) {
            // 같은 테마 문서가 다시 와도(다른 필드가 바뀌었거나 리스너가 다시 붙었거나)
            // 글꼴을 새로 만들지 않는다. 만들 때마다 앱 전체가 다시 그려진다.
            if (font == requestedFont && fontReady) return
            requestedFont = font

            val local = localFamilyOf(font)
            if (local != null) {
                _currentFontFamily.value = local
                fontReady = true
                fontStore.keepOnly(urlsOf(font))
                return
            }

            fontReady = false
            _currentFontFamily.value = defaultFontFamily()
            if (font !is ThemeFont.Remote) return
            appScope.launch {
                val regular = fontStore.fetch(font.regularUrl) ?: return@launch
                // 굵은 글꼴을 못 받으면 보통 글꼴을 두껍게 그린다. 글꼴 전체를 포기할 일은 아니다.
                val bold = font.boldUrl?.let { fontStore.fetch(it) }
                if (requestedFont != font) return@launch
                _currentFontFamily.value = familyOf(regular, bold)
                fontReady = true
                fontStore.keepOnly(urlsOf(font))
            }
        }

        /** 네트워크 없이 만들 수 있는 글꼴. 서버 글꼴인데 기기에 파일이 없으면 null. */
        private fun localFamilyOf(font: ThemeFont): FontFamily? = when (font) {
            is ThemeFont.Bundled -> font.font.family()
            is ThemeFont.Remote -> {
                val regular = fontStore.cachedFile(font.regularUrl)
                val bold = font.boldUrl?.let { fontStore.cachedFile(it) }
                // 굵은 글꼴이 있어야 하는데 아직 없으면, 받으러 가도록 null로 둔다.
                if (regular == null || (font.boldUrl != null && bold == null)) null else familyOf(regular, bold)
            }
        }

        private fun familyOf(regular: File, bold: File?): FontFamily = FontFamily(
            listOfNotNull(
                Font(regular, FontWeight.Normal),
                bold?.let { Font(it, FontWeight.Bold) },
            ),
        )

        private fun urlsOf(font: ThemeFont): List<String> = when (font) {
            is ThemeFont.Bundled -> emptyList()
            is ThemeFont.Remote -> listOfNotNull(font.regularUrl, font.boldUrl)
        }

        private fun defaultFontFamily(): FontFamily = (ThemeFont.Default as ThemeFont.Bundled).font.family()

        private fun readCachedFont(): ThemeFont = themeFontOf(
            font = prefs.getString(KEY_FONT, null),
            fontUrl = prefs.getString(KEY_FONT_URL, null),
            fontBoldUrl = prefs.getString(KEY_FONT_BOLD_URL, null),
        )

        companion object {
            /**
             * 서버에서 기본 테마를 찾기 전까지 쓰는 임시 ID.
             *
             * 이 문서가 실제로 있으리라 기대하면 안 된다 — 관리자 웹으로 만든
             * 테마는 자동 생성된 ID를 갖는다. 실제 기본값은 isDefault 표시로 찾는다.
             */
            const val SEED_THEME_ID = "nemuria_miya"

            private const val KEY_DEFAULT_THEME = "resolvedDefaultThemeId"
            private const val PREFS_NAME = "miya_theme_cache"
            private const val KEY_PRIMARY_LIGHT = "primaryLight"
            private const val KEY_PRIMARY_DARK = "primaryDark"
            private const val KEY_FONT = "font"
            private const val KEY_FONT_URL = "fontUrl"
            private const val KEY_FONT_BOLD_URL = "fontBoldUrl"
            private const val KEY_MAIN_IMAGE = "mainImage"
            private const val KEY_APPLIED_THEME = "appliedThemeId"
            private const val KEY_APPLIED_MIN_SUB_MONTH = "appliedMinSubMonth"
        }
    }
