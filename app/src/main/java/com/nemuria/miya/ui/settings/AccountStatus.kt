package com.nemuria.miya.ui.settings

import com.nemuria.miya.data.repository.MemberUi
import com.nemuria.miya.domain.model.Entitlement

/**
 * 구독 상태 한 줄. 회원 문서를 먼저 보고, 아직 못 읽었으면 클레임으로 대신한다.
 */
internal fun subscriptionStatusText(member: MemberUi?, entitlement: Entitlement): String {
    val months = if (member != null) {
        member.subMonth.takeIf { member.subscribed } ?: 0
    } else {
        entitlement.subMonth ?: 0
    }
    return if (months > 0) "구독 ${months}개월째" else "구독 중이 아니에요"
}

/** 운영자가 준 권한으로 실제 구독보다 많이 열려 있으면 그 개월수를 알려 준다. */
internal fun grantText(member: MemberUi?, entitlement: Entitlement): String? {
    val effective = entitlement.subMonth ?: return null
    val actual = member?.let { if (it.subscribed) it.subMonth else 0 } ?: return null
    return if (effective > actual) "구독자 테마는 ${effective}개월 기준으로 열려요" else null
}
