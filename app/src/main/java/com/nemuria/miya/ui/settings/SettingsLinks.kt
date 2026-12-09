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
 * **개인정보처리방침 웹 주소가 없는 것은 빠뜨린 것이 아니다.** 방침은 앱 안
 * 설정 > 정보 > 개인정보 처리 안내(`PrivacyInfoScreen`)에 짧게 두었다. 방송 알림을
 * 켠 기기의 푸시 토큰이 Google로 가므로 처리 항목·위탁·국외 이전·보호책임자를 거기
 * 밝힌다. 지금 우리 서버에는 토큰도 식별정보도 저장하지 않는다. 치지직 로그인처럼
 * 그것을 저장하는 기능을 더하면 이 짧은 안내를 제대로 된 처리방침으로 키우고 웹
 * 주소로도 내야 한다(docs/RELEASE-CHECKLIST.md §3 "식별정보를 저장하게 되면").
 * 스토어에 올릴 때도 같은 내용을 웹 URL로 옮기면 된다.
 */
object SettingsLinks {
    /** TODO: 자주 묻는 질문 URL. */
    const val FAQ = ""

    /** TODO: 1:1 문의 폼 URL. */
    const val INQUIRY = ""

    /** 문의용 메일 주소. 개인정보 보호책임자 연락처도 이 주소다(`PrivacyInfoScreen`). */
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
