package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * 로그인한 유저가 개방한 테마 id 집합을 흘려보낸다.
 *
 * uid를 한 번 읽고 마는 대신 [uids]를 계속 관찰하는 것이 핵심이다. 저장소는
 * `@Singleton`이라 프로세스 수명 내내 살아 있는데, uid를 생성 시점에 붙잡아 두면
 * 로그아웃·계정 전환 뒤에도 옛 uid의 목록을 계속 읽는다. 그러면 개방 쓰기는 새 uid로
 * 가고 읽기는 옛 uid에서 오므로, 테마를 받아도 잠긴 상태로 남는다.
 *
 * @param uids 현재 로그인 uid. 로그아웃 상태면 null.
 * @param idsForUid 해당 uid의 개방 목록을 관찰하는 flow를 만든다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun unlockedIdsFlow(
    uids: Flow<String?>,
    idsForUid: (String) -> Flow<Set<String>>,
): Flow<Set<String>> =
    uids
        .distinctUntilChanged()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(emptySet()) else idsForUid(uid)
        }

/**
 * 로그인 상태 변화를 uid 스트림으로 바꾼다.
 *
 * 리스너는 등록 즉시 현재 상태로 한 번 호출되므로 최초 값도 흘러나온다.
 */
internal fun FirebaseAuth.uidFlow(): Flow<String?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser?.uid) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}
