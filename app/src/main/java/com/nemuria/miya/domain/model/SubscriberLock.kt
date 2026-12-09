package com.nemuria.miya.domain.model

/** 치지직 로그인 상태와 구독 개월수. 익명 세션은 [signedIn]이 false다. */
data class Entitlement(
    val signedIn: Boolean,
    /** 구독 개월수. 익명이면 null, 로그인했지만 구독하지 않았으면 0. */
    val subMonth: Int?,
    val channelId: String?,
)

/** 구독 개월수 잠금 판정. */
object SubscriberLock {
    /** [minSubMonth]가 0 이하면 공개라서 익명도 열린다. 잠긴 것은 [subMonth]가 모자라면 닫힌다. */
    fun isUnlocked(minSubMonth: Int, subMonth: Int?): Boolean = when {
        minSubMonth <= 0 -> true
        subMonth == null -> false
        else -> subMonth >= minSubMonth
    }
}

/** 갤러리에 보여줄 이미지. 공개 표지가 있으면 그것을, 없으면 메인 이미지를 쓴다. */
fun Theme.galleryImageUrl(): String? = coverUrl ?: imageUrl
