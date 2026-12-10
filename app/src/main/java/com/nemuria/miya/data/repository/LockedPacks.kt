package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.repository.VoicePackRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * 지금 잠긴 보이스팩(팩 id → 열리는 구독 개월수). 알람 편집과 설정의 목소리 선택이
 * 같은 판정을 쓰도록 한 곳에 둔다. 판정 자체는 [SubscriberLock.lockedPacks].
 */
class LockedPacks @Inject constructor(
    voicePackRepository: VoicePackRepository,
    entitlementRepository: EntitlementRepository,
) {
    val lockedPacks: Flow<Map<String, Int>> = combine(
        voicePackRepository.getVisiblePacks(),
        entitlementRepository.entitlement,
        SubscriberLock::lockedPacks,
    )
}
