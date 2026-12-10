package com.nemuria.miya.ui.alarm

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.domain.model.LockedAlarmNotice
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.VideoRepository
import com.nemuria.miya.domain.repository.VoicePackRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.theme.MiyaTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 구독이 끝나 잠긴 목소리·영상을 쓰는 켜진 알람이 있으면 한 번 알린다. 판정은 [LockedAlarmNotice].
 *
 * 구독 상태를 아직 모르거나 목록을 아직 못 읽었으면 아무것도 하지 않는다 — 빈 목록을
 * "잠긴 것 없음"으로 읽으면 안내 기록이 지워져 같은 안내가 또 뜬다.
 */
@HiltViewModel
class LockedAlarmNoticeViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val voiceRepository: VoiceRepository,
    private val videoRepository: VideoRepository,
    private val voicePackRepository: VoicePackRepository,
    private val entitlementRepository: EntitlementRepository,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("miya_locked_notice", Context.MODE_PRIVATE)

    /** null이 아니면 안내창을 띄운다. 닫으면 이 집합을 안내한 것으로 기억한다. */
    private val _pending = MutableStateFlow<Set<String>?>(null)
    val pending: StateFlow<Set<String>?> = _pending.asStateFlow()
    private var watchJob: Job? = null

    /** 잠긴 대상. 판정할 수 없으면 null. */
    private val affected = combine(
        voiceRepository.getAllVoices(),
        videoRepository.getAllVideos(),
        voicePackRepository.getVisiblePacks(),
        entitlementRepository.entitlement,
    ) { voices, videos, packs, entitlement ->
        if (!entitlement.resolved || voices.isEmpty() || packs.isEmpty()) {
            null
        } else {
            Lookup(
                voicePacks = voices.associate { it.id to it.packId },
                videoPacks = videos.associate { it.id to it.packId },
                lockedPacks = SubscriberLock.lockedPacks(packs, entitlement),
            )
        }
    }.let { lookups ->
        combine(
            alarmRepository.getAllAlarms(),
            broadcastSettingsRepository.getSettings(),
            lookups,
        ) { alarms, broadcast, lookup ->
            lookup?.let {
                LockedAlarmNotice.affectedIds(alarms, broadcast, it.voicePacks, it.videoPacks, it.lockedPacks)
            }
        }
    }

    /** 세션이 생긴 뒤에 부른다. 세션 전에는 규칙이 목록을 막는다. */
    fun startWatching() {
        if (watchJob != null) return
        watchJob = viewModelScope.launch {
            affected.collect { ids ->
                if (ids == null) return@collect
                when (val decision = LockedAlarmNotice.decide(ids, shown())) {
                    is LockedAlarmNotice.Decision.Show -> _pending.value = decision.record
                    LockedAlarmNotice.Decision.Clear -> {
                        prefs.edit().remove(KEY_SHOWN).apply()
                        _pending.value = null
                    }
                    LockedAlarmNotice.Decision.Keep -> Unit
                }
            }
        }
    }

    fun dismiss() {
        val record = _pending.value ?: return
        prefs.edit().putStringSet(KEY_SHOWN, record).apply()
        _pending.value = null
    }

    private fun shown(): Set<String> = prefs.getStringSet(KEY_SHOWN, null)?.toSet().orEmpty()

    private class Lookup(
        val voicePacks: Map<String, String>,
        val videoPacks: Map<String, String>,
        val lockedPacks: Map<String, Int>,
    )

    private companion object {
        const val KEY_SHOWN = "shownIds"
    }
}

/** 구독 종료 안내. [enabled]는 세션이 생겼는지다. */
@Composable
fun LockedAlarmNoticePrompt(enabled: Boolean, viewModel: LockedAlarmNoticeViewModel = hiltViewModel()) {
    val pending by viewModel.pending.collectAsState()
    LaunchedEffect(enabled) { if (enabled) viewModel.startWatching() }
    if (pending == null) return
    LockedAlarmNoticeDialog(onDismiss = viewModel::dismiss)
}

@Composable
fun LockedAlarmNoticeDialog(onDismiss: () -> Unit) {
    val colors = MiyaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        text = { Text(text = LockedAlarmNotice.MESSAGE, color = colors.ink, fontSize = 15.sp) },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) { Text("확인") }
        },
    )
}

@Preview(name = "구독 종료 안내")
@Composable
private fun LockedAlarmNoticeDialogPreview() {
    MiyaTheme { LockedAlarmNoticeDialog(onDismiss = {}) }
}
