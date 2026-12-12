package com.nemuria.miya.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 설정 화면이 바깥으로 내보내는 주소들.
 *
 * 비어 있는 값은 창구가 아직 준비되지 않은 것이다. 비어 있으면 화면이 링크를 열지
 * 않고 "준비 중"이라고 알린다 — 눌렀는데 404가 뜨는 것보다 낫다. 문서가 올라가면
 * 여기 상수만 채우면 된다.
 *
 * 개인정보 처리방침과 이용약관은 앱 안 설정 > 정보에서 연다. 원본은 `docs/legal`이고
 * 빌드할 때 앱에 들어간다(ui/legal/LegalDocument.kt). 웹 주소는 아직 없다.
 */
object SettingsLinks {
    /** TODO: 자주 묻는 질문 URL. */
    const val FAQ = ""

    /** TODO: 1:1 문의 폼 URL. */
    const val INQUIRY = ""

    /** 문의용 메일 주소. 개인정보 보호책임자 연락처도 이 주소다(docs/legal/privacy_policy.md 13절). */
    const val SUPPORT_EMAIL = "nemuriamiya@gmail.com"
}

/** 주소가 비어 있으면 false를 돌려준다. 화면은 그걸 보고 안내를 띄운다. */
fun Context.openLink(url: String): Boolean {
    if (url.isBlank()) return false
    return runCatching {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}

fun Context.openMail(address: String, subject: String): Boolean {
    if (address.isBlank()) return false
    return runCatching {
        startActivity(
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address"))
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}
