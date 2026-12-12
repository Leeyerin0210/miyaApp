package com.nemuria.miya.ui.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import com.nemuria.miya.ui.components.rememberIsTwoPaneWindow
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.components.SoftBadge
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.SoftPillButton
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.permission.hasAllAlarmPermissions
import com.nemuria.miya.ui.theme.MiyaTheme
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun AlarmScreen(
    viewModel: AlarmViewModel = hiltViewModel(),
    onEditingStateChange: (Boolean) -> Unit = {},
    onNavigate: (String) -> Unit = {},
    backTrigger: Int = 0,
    startEditingTrigger: Int = 0,
    /** [startEditingTrigger]로 편집을 시작할 때 미리 선택해 둘 목소리. */
    startEditingVoiceId: String? = null,
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val alarms by viewModel.alarms.collectAsState()
    val editingAlarm by viewModel.editingAlarm.collectAsState()
    val packVoicesMap by viewModel.packVoicesMap.collectAsState()
    val playingVoiceId by viewModel.currentlyPlayingId.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val broadcastAlarmEnabled by viewModel.broadcastAlarmEnabled.collectAsState()
    val nextBroadcast by viewModel.nextBroadcast.collectAsState()
    val dndSummaryText by viewModel.dndSummaryText.collectAsState()
    val packVideosMap by viewModel.packVideosMap.collectAsState()
    val preparingVideoId by viewModel.preparingVideoId.collectAsState()
    val videoError by viewModel.videoError.collectAsState()
    val lockedPacks by viewModel.lockedPacks.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 권한 확인은 AlarmPermissionGate가 앱 진입 시점에 일괄 처리한다.
    // 예전에는 여기서 설명 없이 시스템 설정으로 튕겨냈다.

    // 하단 탭은 한 칸에서 편집할 때만 숨긴다. 두 칸이면 편집기가 옆 칸에 열려
    // 탭이 가릴 것이 없다. 편 채 편집하다 접으면 다시 숨긴다.
    val twoPane = rememberIsTwoPaneWindow()
    LaunchedEffect(editingAlarm, twoPane) {
        onEditingStateChange(editingAlarm != null && !twoPane)
    }

    LaunchedEffect(backTrigger) {
        if (backTrigger > 0) {
            viewModel.stopEditing()
        }
    }

    LaunchedEffect(startEditingTrigger) {
        if (startEditingTrigger > 0) {
            viewModel.startEditing(null, startEditingVoiceId)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.message.collect { text ->
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    AlarmContent(
        alarms = alarms,
        editingAlarm = editingAlarm,
        packVoicesMap = packVoicesMap,
        playingVoiceId = playingVoiceId,
        isBuffering = isBuffering,
        isPlaying = isPlaying,
        broadcastAlarmEnabled = broadcastAlarmEnabled,
        nextBroadcast = nextBroadcast,
        dndSummaryText = dndSummaryText,
        packVideosMap = packVideosMap,
        preparingVideoId = preparingVideoId,
        videoError = videoError,
        lockedPacks = lockedPacks,
        onVideoSelected = { video -> scope.launch { viewModel.prepareVideo(video) } },
        onToggleAlarm = { viewModel.toggleAlarm(it) },
        onDeleteAlarm = { viewModel.deleteAlarm(it) },
        onStartEditing = { viewModel.startEditing(it) },
        onSaveAlarm = { ti, v, t, rd, d, vid -> viewModel.saveAlarm(ti, v, t, rd, d, vid) },
        onPlayToggle = { id, url -> viewModel.playVoice(id, url) },
        onToggleBroadcastAlarm = { viewModel.toggleBroadcastAlarm() },
        onNavigate = onNavigate,
        onCancelEditing = { viewModel.stopEditing() },
        onboardingStep = onboardingStep,
        onOnboardingTargetPositioned = onOnboardingTargetPositioned,
    )
}

@Composable
fun AlarmContent(
    alarms: List<MiyaAlarm>,
    editingAlarm: MiyaAlarm?,
    packVoicesMap: Map<VoicePack, List<VoiceAsset>>,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    broadcastAlarmEnabled: Boolean = false,
    nextBroadcast: NextBroadcastAlarmUi? = null,
    dndSummaryText: String = "설정 안 함",
    packVideosMap: Map<VoicePack, List<VideoAsset>> = emptyMap(),
    preparingVideoId: String? = null,
    videoError: String? = null,
    lockedPacks: Map<String, Int>? = emptyMap(),
    onVideoSelected: (VideoAsset) -> Unit = {},
    onToggleAlarm: (MiyaAlarm) -> Unit,
    onDeleteAlarm: (MiyaAlarm) -> Unit,
    onStartEditing: (MiyaAlarm?) -> Unit,
    onSaveAlarm: (LocalTime, String, String?, Set<DayOfWeek>, LocalDate?, String?) -> Unit,
    onPlayToggle: (String, String) -> Unit,
    onToggleBroadcastAlarm: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onCancelEditing: () -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }

    val twoPane = rememberIsTwoPaneWindow()

    // 알람 목록. 한 칸이면 화면 전체, 두 칸이면 왼쪽 칸이다.
    val listPane: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = 64.dp),
        ) {
            val onAddAlarmClick = {
                if (hasAllAlarmPermissions(context)) {
                    onStartEditing(null)
                } else {
                    Toast
                        .makeText(
                            context,
                            "알람 권한이 필요합니다.\n설정 > 앱 > Miya에서 권한을 허용해 주세요.",
                            Toast.LENGTH_LONG,
                        ).show()
                }
            }

            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                MiyaTopBar(title = "알람") {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "설정",
                        tint = MiyaTheme.colors.primary,
                        modifier = Modifier
                            .size(26.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onNavigate("profile") },
                            ),
                    )
                }
                Spacer(modifier = Modifier.height(TopBarGap))
                BroadcastAlarmCard(
                    broadcast = nextBroadcast,
                    enabled = broadcastAlarmEnabled,
                    onToggle = onToggleBroadcastAlarm,
                )
                Spacer(modifier = Modifier.height(20.dp))
                AlarmListHeader(
                    count = alarms.size,
                    isSearching = isSearching,
                    onSearchClick = { isSearching = !isSearching },
                    onAddClick = onAddAlarmClick,
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        if (onboardingStep == OnboardingStep.AlarmVoice) {
                            onOnboardingTargetPositioned(coordinates.boundsInRoot())
                        }
                    },
                )
                if (isSearching) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("알람 이름으로 검색") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            val filteredAlarms = remember(alarms, searchQuery) {
                if (searchQuery.isBlank()) {
                    alarms
                } else {
                    alarms.filter { it.title?.contains(searchQuery, ignoreCase = true) == true }
                }
            }

            if (filteredAlarms.isEmpty()) {
                AlarmEmptyState(
                    isSearchResult = searchQuery.isNotBlank(),
                    onAddClick = onAddAlarmClick,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    items(filteredAlarms) { alarm ->
                        AlarmItem(
                            alarm = alarm,
                            packVoicesMap = packVoicesMap,
                            onToggle = { onToggleAlarm(alarm) },
                            onDelete = { onDeleteAlarm(alarm) },
                            onClick = { onStartEditing(alarm) },
                            selected = twoPane && alarm.id == editingAlarm?.id,
                        )
                    }
                }
            }

            DndRow(
                summaryText = dndSummaryText,
                onClick = { onNavigate("profile") },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }

    val editPane: @Composable (MiyaAlarm) -> Unit = { alarm ->
        AlarmEditPage(
        alarm = alarm,
        packVoicesMap = packVoicesMap,
        playingVoiceId = playingVoiceId,
        isBuffering = isBuffering,
        isPlaying = isPlaying,
        packVideosMap = packVideosMap,
        preparingVideoId = preparingVideoId,
        videoError = videoError,
        lockedPacks = lockedPacks,
        onVideoSelected = onVideoSelected,
        onSave = onSaveAlarm,
        onDelete = { onDeleteAlarm(alarm) },
        onPlayToggle = onPlayToggle,
        onBack = onCancelEditing,
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        when {
            // 펼친 폴더블: 왼쪽 목록, 오른쪽 편집. 편집 중에도 목록과 하단 탭이 남아
            // 다른 알람으로 바로 옮겨 갈 수 있다.
            twoPane -> Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.width(AlarmListPaneWidth).fillMaxHeight()) {
                    listPane()
                }
                VerticalDivider(color = colors.surfaceMuted)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // 하단 탭이 떠 있으니 저장 버튼을 그 위로 올린다. 여기서
                        // 내비게이션 바 여백을 먹어 두면 편집 화면 안쪽의
                        // navigationBarsPadding은 0이 되어 두 번 비지 않는다.
                        .navigationBarsPadding()
                        .padding(bottom = 64.dp),
                ) {
                    if (editingAlarm != null) {
                        // 알람마다 편집 화면을 새로 만든다. 그러지 않으면 펼친 화면에서
                        // 다른 알람을 골라도 시간 휠과 스크롤이 앞 알람 것으로 남아,
                        // 보이는 시간과 저장될 시간이 어긋났다.
                        key(editingAlarm.id) { editPane(editingAlarm) }
                    } else {
                        AlarmPanePlaceholder()
                    }
                }
            }

            editingAlarm == null -> listPane()

            else -> key(editingAlarm.id) { editPane(editingAlarm) }
        }
    }
}

/** 두 칸 배치의 왼쪽 알람 목록 폭. 방송 알림 카드와 알람 카드가 폰에서와 같은 모양으로 들어간다. */
private val AlarmListPaneWidth = 380.dp

/** 두 칸 배치에서 아무 알람도 열지 않았을 때 오른쪽 칸. */
@Composable
private fun AlarmPanePlaceholder() {
    val colors = MiyaTheme.colors
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = "알람을 고르거나 새로 추가하면 여기서 바로 고칠 수 있어요",
            fontSize = 14.sp,
            color = colors.inkMuted,
        )
    }
}

@Composable
private fun BroadcastAlarmCard(
    broadcast: NextBroadcastAlarmUi?,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MiyaTheme.colors
    SoftCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SoftBadge(text = "ON AIR", icon = Icons.Outlined.Notifications)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "방송 알림",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "방송이 켜지면 알려 드려요",
                    fontSize = 12.sp,
                    color = colors.inkMuted,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onToggle() },
                colors = MiyaTheme.switchColors,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (broadcast != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceMuted, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(text = "다음 방송까지", fontSize = 11.sp, color = colors.inkMuted)
                    Text(
                        text = broadcast.countdownText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${broadcast.dayText} ${broadcast.timeText}",
                        fontSize = 13.sp,
                        color = colors.ink,
                    )
                    if (broadcast.category != null) {
                        SoftBadge(text = broadcast.category.uppercase())
                    }
                }
            }
        } else {
            Text(text = "예정된 방송이 없어요", fontSize = 13.sp, color = colors.inkMuted)
        }
    }
}

@Composable
private fun AlarmListHeader(
    count: Int,
    isSearching: Boolean,
    onSearchClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "내 알람",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
            )
            SoftBadge(text = "${count}개")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "검색",
                tint = if (isSearching) colors.primary else colors.ink,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSearchClick,
                    ),
            )
            SoftPillButton(text = "알람 추가", onClick = onAddClick, icon = Icons.Default.Add)
        }
    }
}

@Composable
private fun DndRow(
    summaryText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceMuted,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = colors.ink,
                    modifier = Modifier.size(18.dp),
                )
                Text(text = "방해 금지 시간 설정", fontSize = 13.sp, color = colors.ink)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = summaryText, fontSize = 13.sp, color = colors.inkMuted)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AlarmEmptyState(
    isSearchResult: Boolean,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = null,
            tint = colors.inkMuted.copy(alpha = 0.5f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isSearchResult) "일치하는 알람이 없어요" else "아직 등록된 알람이 없어요",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink,
        )
        if (!isSearchResult) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "첫 알람을 만들어 미야와 하루를 시작해보세요",
                fontSize = 13.sp,
                color = colors.inkMuted,
            )
            Spacer(modifier = Modifier.height(20.dp))
            SoftPillButton(text = "알람 추가하기", onClick = onAddClick, icon = Icons.Default.Add)
        }
    }
}

@Preview(showBackground = true, name = "Alarm List - Dark Mode")
@Composable
fun AlarmListPreview() {
    val mockAlarms = listOf(
        MiyaAlarm(id = 1, "test", LocalTime.of(8, 30), isEnabled = true, voiceId = "default_voice"),
        MiyaAlarm(id = 2, time = LocalTime.of(12, 0), isEnabled = false, voiceId = "default_voice", repeatDays = setOf(DayOfWeek.MONDAY)),
    )

    MiyaTheme {
        AlarmContent(
            alarms = mockAlarms,
            editingAlarm = null,
            packVoicesMap = emptyMap(),
            playingVoiceId = null,
            isBuffering = false,
            isPlaying = false,
            onToggleAlarm = {},
            onDeleteAlarm = {},
            onStartEditing = {},
            onSaveAlarm = { _, _, _, _, _, _ -> },
            onPlayToggle = { _, _ -> },
        )
    }
}

// =================================================================
// 조각 프리뷰
//
// AlarmScreen 자체는 hiltViewModel을 받아 프리뷰할 수 없다. 화면 전체는
// 위의 AlarmContent로 보고, 아래는 손볼 때 쓰는 조각들이다.
// =================================================================

@Preview(showBackground = true, name = "방송 알림 — 예정 있음")
@Composable
private fun BroadcastAlarmCardPreview() {
    MiyaTheme {
        BroadcastAlarmCard(
            broadcast = NextBroadcastAlarmUi(
                dayText = "오늘",
                timeText = "오후 8:00",
                countdownText = "2시간 34분 후",
                category = "팰월드",
            ),
            enabled = true,
            onToggle = {},
        )
    }
}

@Preview(showBackground = true, name = "방송 알림 — 꺼짐")
@Composable
private fun BroadcastAlarmCardOffPreview() {
    MiyaTheme {
        BroadcastAlarmCard(broadcast = null, enabled = false, onToggle = {})
    }
}

@Preview(showBackground = true, name = "목록 머리글")
@Composable
private fun AlarmListHeaderPreview() {
    MiyaTheme {
        Column {
            AlarmListHeader(count = 6, isSearching = false, onSearchClick = {}, onAddClick = {})
            AlarmListHeader(count = 0, isSearching = true, onSearchClick = {}, onAddClick = {})
        }
    }
}

@Preview(showBackground = true, name = "방해 금지 줄")
@Composable
private fun DndRowPreview() {
    MiyaTheme {
        Column {
            DndRow(summaryText = "설정 안 함", onClick = {})
            DndRow(summaryText = "23:00 ~ 07:00", onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "빈 상태 — 알람 없음")
@Composable
private fun AlarmEmptyStatePreview() {
    MiyaTheme { AlarmEmptyState(isSearchResult = false, onAddClick = {}) }
}

@Preview(showBackground = true, name = "빈 상태 — 검색 결과 없음")
@Composable
private fun AlarmEmptySearchPreview() {
    MiyaTheme { AlarmEmptyState(isSearchResult = true, onAddClick = {}) }
}
