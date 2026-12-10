package com.nemuria.miya.domain.model

/** 치지직 로그인 상태와 구독 개월수. 익명 세션은 [signedIn]이 false다. */
data class Entitlement(
    val signedIn: Boolean,
    /** 구독 개월수. 익명이면 null, 로그인했지만 구독하지 않았으면 0. */
    val subMonth: Int?,
    val channelId: String?,
    /**
     * 구독 개월수를 아직 알 수 없으면 false(치지직 유저인데 캐시도 없는 첫 순간).
     * 이때는 구독자를 잘못 잠그지 않도록 열어 둔다 — [SubscriberLock.isUnlocked] 참고.
     */
    val resolved: Boolean = true,
)

/** 구독 개월수 잠금 판정. */
object SubscriberLock {
    /** [minSubMonth]가 0 이하면 공개라서 익명도 열린다. 잠긴 것은 [subMonth]가 모자라면 닫힌다. */
    fun isUnlocked(minSubMonth: Int, subMonth: Int?): Boolean = when {
        minSubMonth <= 0 -> true
        subMonth == null -> false
        else -> subMonth >= minSubMonth
    }

    /** 상태를 모르면([Entitlement.resolved]가 false) 연다. 실제 파일은 서버 Storage 규칙이 지킨다. */
    fun isUnlocked(minSubMonth: Int, entitlement: Entitlement): Boolean =
        !entitlement.resolved || isUnlocked(minSubMonth, entitlement.subMonth)

    /** 잠긴 이유. 잠긴 테마를 눌렀을 때 무엇을 안내할지 정한다. 열림 판정은 [isUnlocked]와 같다. */
    fun lockState(minSubMonth: Int, entitlement: Entitlement): LockState = when {
        isUnlocked(minSubMonth, entitlement) -> LockState.Open
        !entitlement.signedIn -> LockState.NeedLogin
        (entitlement.subMonth ?: 0) == 0 -> LockState.NeedSubscription
        else -> LockState.NeedMonths(required = minSubMonth, current = entitlement.subMonth ?: 0)
    }
}

/** [SubscriberLock.lockState]의 결과. */
sealed interface LockState {
    data object Open : LockState
    data object NeedLogin : LockState
    data object NeedSubscription : LockState
    data class NeedMonths(val required: Int, val current: Int) : LockState
}

/** 갤러리에 보여줄 이미지. 공개 표지가 있으면 그것을, 없으면 메인 이미지를 쓴다. */
fun Theme.galleryImageUrl(): String? = coverUrl ?: imageUrl
