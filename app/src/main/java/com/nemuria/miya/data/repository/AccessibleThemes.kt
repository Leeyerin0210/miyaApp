package com.nemuria.miya.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeFont
import com.nemuria.miya.ui.theme.DefaultPrimaryLightHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 갤러리에 보여줄 테마를 한 곳에서 읽는다.
 *
 * 예전에는 읽기가 두 갈래였다 — 무료 테마는 목록 쿼리로, 코드로 개방한 숨김
 * 테마는 문서 단위로. 서버가 유저마다 다른 테마를 내보냈기 때문이다. 지금은
 * 올라온 테마가 모두에게 열려 있어서 목록 쿼리 하나로 끝난다.
 *
 * 리스너가 한 벌만 뜨도록 싱글톤으로 두고 [shareIn]으로 공유한다.
 */
@Singleton
class AccessibleThemes @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val session: FirebaseSession,
    @ApplicationScope private val appScope: CoroutineScope,
) {

    /**
     * 갤러리에 보여줄 테마 전체.
     *
     * `draft`가 켜진 테마는 걸러낸다. 표지와 목소리를 올리는 중인 테마를 유저가
     * 반쯤 만들어진 상태로 보지 않게 하는 장치다. **서버가 가리는 것이 아니다** —
     * 보안 규칙은 로그인한 요청에 테마를 전부 내보내므로 Firestore를 직접 짚어
     * 보는 사람에게는 보인다. 가려야 할 비밀이 아니라 보여 줄 때가 아직 아닌
     * 것이라서 이 수준으로 둔다.
     */
    val visibleThemes: Flow<List<Theme>> =
        session.after { firestore.collection("themes").snapshots() }
            .map { snapshot ->
                snapshot.documents
                    .filterNot { it.getBoolean("draft") == true }
                    // 테마와 보이스팩을 나누기 전 보이스팩 문서다. 이관 전까지 남아 있어도
                    // 테마 목록에 섞이지 않게 뺀다.
                    .filterNot { it.isLegacyVoicePack() }
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE } // 갤러리 노출 순서
                    .map { it.toTheme() }
            }
            .catch { emit(emptyList()) }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
}

/** 구 스키마(primary 단일 필드) 문서도 그대로 읽힌다. */
internal fun DocumentSnapshot.toTheme(): Theme {
    val light = getString("primaryLight") ?: getString("primary") ?: DefaultPrimaryLightHex
    return toTheme(light, getString("primaryDark") ?: light)
}

private fun DocumentSnapshot.toTheme(light: String, dark: String): Theme = Theme(
    id = id,
    name = getString("name") ?: "미야",
    imageUrl = getString("mainImage"),
    primaryHex = light,
    primaryDarkHex = dark,
    isDefault = getBoolean("isDefault") ?: false,
    minSubMonth = minSubMonthOf(),
    coverUrl = getString("coverImage"),
    fontUrls = when (val font = themeFontOf(getString("font"), getString("fontUrl"), getString("fontBoldUrl"))) {
        is ThemeFont.Remote -> listOfNotNull(font.regularUrl, font.boldUrl)
        else -> emptyList()
    },
)

/** `minSubMonth` 필드. 없거나 음수면 0(공개). Long·Double 어느 쪽으로 저장돼도 읽는다. */
internal fun DocumentSnapshot.minSubMonthOf(): Int = minSubMonthOf(get("minSubMonth"))

internal fun minSubMonthOf(value: Any?): Int = ((value as? Number)?.toInt() ?: 0).coerceAtLeast(0)

/** 테마와 보이스팩을 나누기 전, themes 컬렉션에 들어 있던 보이스팩 문서. */
internal fun DocumentSnapshot.isLegacyVoicePack(): Boolean = getString("kind") == "voicePack"
