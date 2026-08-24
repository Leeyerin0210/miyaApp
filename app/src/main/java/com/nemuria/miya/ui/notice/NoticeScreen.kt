package com.nemuria.miya.ui.notice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.domain.model.Notice
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NoticeDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREAN)

/** 공지의 작성 시각을 기기 시간대의 날짜 문자열로. */
fun formatNoticeDate(createdAt: Instant): String =
    NoticeDateFormatter.format(createdAt.atZone(ZoneId.systemDefault()))

@Composable
fun NoticeScreen(
    viewModel: NoticeViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val notices by viewModel.notices.collectAsState()

    BackHandler(onBack = onBack)

    NoticeContent(notices = notices, onBack = onBack)
}

@Composable
fun NoticeContent(
    notices: List<Notice>,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors

    // 어느 공지를 펼쳤는지는 이 화면이 들고 있다. 어디에도 저장하지 않는다 —
    // 화면을 나갔다 오면 다시 접혀 있는 편이 목록으로서 자연스럽다.
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        MiyaTopBar(title = "공지", onBack = onBack)
        Spacer(modifier = Modifier.height(TopBarGap))

        if (notices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "아직 공지가 없어요",
                    fontSize = 15.sp,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(bottom = 80.dp),
                )
            }
            return@Column
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(notices, key = { it.id }) { notice ->
                NoticeRow(
                    notice = notice,
                    expanded = expanded[notice.id] == true,
                    onToggle = { expanded[notice.id] = expanded[notice.id] != true },
                )
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

/**
 * 공지 한 줄.
 *
 * 접혀 있으면 제목과 날짜만, 펼치면 그 아래 이미지와 본문이 나온다. 여러 개를
 * 동시에 펼칠 수 있다 — 하나만 열리게 막을 이유가 없다.
 */
@Composable
private fun NoticeRow(
    notice: Notice,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MiyaTheme.colors

    SoftCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 물결 효과를 끄는 이유는 카드 자체가 눌린 느낌을 주기 때문이다.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                )
                // 펼침이 툭 튀지 않게 높이를 잇는다.
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (notice.pinned) {
                Text(text = "📌", fontSize = 13.sp)
                Spacer(modifier = Modifier.size(6.dp))
            }
            Text(
                text = notice.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = formatNoticeDate(notice.createdAt),
                fontSize = 12.sp,
                color = colors.inkMuted,
            )
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "접기" else "펼치기",
                tint = colors.inkMuted,
                modifier = Modifier.size(20.dp),
            )
        }

        if (!expanded) return@SoftCard

        if (notice.imageUrl != null) {
            Spacer(modifier = Modifier.height(12.dp))
            AsyncImage(
                model = notice.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = notice.body,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = colors.ink,
        )
    }
}

// =================================================================
// 프리뷰
// =================================================================

private val previewNotices = listOf(
    Notice(
        id = "n1",
        title = "업데이트 안내",
        body = "이번 업데이트에서는 영상 알람이 추가됐어요.\n" +
            "알람 편집에서 영상 탭을 눌러 보세요.",
        createdAt = Instant.parse("2026-08-13T02:00:00Z"),
        pinned = true,
    ),
    Notice(
        id = "n2",
        title = "서버 점검 안내",
        body = "8월 20일 새벽 2시부터 4시까지 점검이 있어요.",
        createdAt = Instant.parse("2026-08-10T02:00:00Z"),
    ),
    Notice(
        id = "n3",
        title = "제목이 아주 길면 접힌 상태에서는 한 줄로 줄어들고 펼치면 다 보입니다",
        body = "본문입니다.",
        createdAt = Instant.parse("2026-08-01T02:00:00Z"),
    ),
)

@Preview(showBackground = true, name = "공지 목록", heightDp = 560)
@Composable
private fun NoticeContentPreview() {
    MiyaTheme { NoticeContent(notices = previewNotices, onBack = {}) }
}

@Preview(showBackground = true, name = "공지 목록 — 비어 있음", heightDp = 400)
@Composable
private fun NoticeContentEmptyPreview() {
    MiyaTheme { NoticeContent(notices = emptyList(), onBack = {}) }
}

@Preview(showBackground = true, name = "공지 한 줄 — 접힘")
@Composable
private fun NoticeRowCollapsedPreview() {
    MiyaTheme {
        Column {
            NoticeRow(notice = previewNotices[0], expanded = false, onToggle = {})
            NoticeRow(notice = previewNotices[2], expanded = false, onToggle = {})
        }
    }
}

@Preview(showBackground = true, name = "공지 한 줄 — 펼침")
@Composable
private fun NoticeRowExpandedPreview() {
    MiyaTheme {
        NoticeRow(notice = previewNotices[0], expanded = true, onToggle = {})
    }
}
