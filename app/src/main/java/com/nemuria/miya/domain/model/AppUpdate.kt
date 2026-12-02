package com.nemuria.miya.domain.model

/**
 * 서버에 올라온 최신 앱 버전. Firestore `appConfig/latestRelease` 문서 하나다.
 *
 * 미야는 스토어 없이 APK로 직접 배포한다. 어드민의 "앱 업데이트" 화면이 APK를
 * Storage(`releases/{versionCode}/miya.apk`)에 올리고 이 문서를 쓴다.
 */
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    /** APK 파일의 SHA-256(소문자 16진수). 받은 파일이 올린 파일과 같은지 확인한다. */
    val sha256: String,
    val notes: String = "",
    /** 켜져 있으면 "나중에"가 없다. 서버 데이터 구조가 바뀌어 옛 앱이 동작하지 않을 때 쓴다. */
    val required: Boolean = false,
)

/**
 * 업데이트 안내를 띄울지.
 *
 * 설치된 것보다 새 버전이어야 하고, 유저가 "나중에"로 넘긴 바로 그 버전이면 다시
 * 묻지 않는다. 더 새 버전이 올라오거나 필수 업데이트면 다시 묻는다.
 */
fun shouldOfferUpdate(info: AppUpdateInfo?, installedVersionCode: Int, dismissedVersionCode: Int?): Boolean {
    if (info == null || info.versionCode <= installedVersionCode) return false
    if (info.apkUrl.isBlank() || info.sha256.isBlank()) return false
    return info.required || info.versionCode != dismissedVersionCode
}
