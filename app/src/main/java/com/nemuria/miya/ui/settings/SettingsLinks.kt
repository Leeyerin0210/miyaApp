package com.nemuria.miya.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 설정 화면이 바깥으로 내보내는 주소들.
 *
 * 아직 창구가 준비되지 않아 값이 비어 있다. 비어 있으면 화면이 링크를 열지 않고
 * "준비 중"이라고 알린다 — 눌렀는데 404가 뜨는 것보다 낫다. 문서가 올라가면
 * 여기 상수만 채우면 된다.
 *
 * **개인정보처리방침·이용약관·Analytics 안내 주소가 없는 것은 빠뜨린 것이 아니다.**
 * 이 앱은 개인정보를 수집하지 않으므로(익명 세션만 쓰고 Analytics를 걷어냈다)
 * 처리방침을 수립·공개할 의무가 없고, 개인 배포라 스토어가 요구하지도 않는다.
 * 대신 설정 > 정보 > 개인정보가 "수집하지 않는다"는 사실을 앱 안에서 밝힌다.
 * 식별정보를 받는 기능을 더하거나 스토어에 올리게 되면 그때 다시 필요해진다.
 */
object SettingsLinks {
    /** TODO: 자주 묻는 질문 URL. */
    const val FAQ = ""

    /** TODO: 1:1 문의 폼 URL. */
    const val INQUIRY = ""

    /** TODO: 문의용 메일 주소. */
    const val SUPPORT_EMAIL = ""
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
