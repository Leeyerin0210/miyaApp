package com.nemuria.miya.domain.model

import java.time.Instant

/**
 * 미야가 유저에게 알리는 글.
 *
 * 읽음 상태를 다루지 않는다. 유저별로 무엇을 읽었는지 남기지 않으므로
 * 이 모델에도, 저장소에도 그 자리가 없다.
 */
data class Notice(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Instant,
    val pinned: Boolean = false,
    /** 없으면 null. 본문만 보인다. */
    val imageUrl: String? = null,
)

/**
 * 고정한 것을 먼저, 그 안에서 최신순.
 *
 * Firestore에 맡기면 pinned와 createdAt을 함께 거는 복합 색인이 필요하다.
 * 공지는 수백 개가 될 물건이 아니라 받아서 정렬하는 편이 싸다.
 *
 * 새 목록을 돌려준다. 스냅샷에서 받은 목록을 그대로 넘기는 자리라, 제자리에서
 * 뒤집으면 호출자가 들고 있던 목록까지 바뀐다.
 */
fun sortNotices(notices: List<Notice>): List<Notice> =
    notices.sortedWith(
        compareByDescending<Notice> { it.pinned }.thenByDescending { it.createdAt },
    )
