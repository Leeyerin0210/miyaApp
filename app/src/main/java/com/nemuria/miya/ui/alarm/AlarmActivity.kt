package com.nemuria.miya.ui.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.R
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.nemuria.miya.domain.model.DEFAULT_PLAYBACK
import com.nemuria.miya.domain.model.SnoozePolicy
import com.nemuria.miya.domain.repository.AppSettingsRepository
import com.nemuria.miya.domain.repository.VideoRepository
import com.nemuria.miya.service.AlarmService
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.util.RootCheckUtil
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    @Inject lateinit var videoRepository: VideoRepository
    @Inject lateinit var rootCheckUtil: RootCheckUtil
    @Inject lateinit var appSettingsRepository: AppSettingsRepository
    @Inject lateinit var themeManager: com.nemuria.miya.ui.theme.ThemeManager
    @Inject lateinit var alarmSession: com.nemuria.miya.service.AlarmSession
    @Inject lateinit var lockedVoiceGuard: com.nemuria.miya.util.LockedVoiceGuard

    /**
     * 지금 화면이 다루는 알람.
     *
     * 이 액티비티는 `singleInstance`라 다음 알람이 새 인스턴스로 뜨지 않고
     * [onNewIntent]로 들어온다. 인텐트를 필드에 옮겨 두고 화면이 그것을 보게 해야
     * 두 번째 알람이 앞 알람의 제목·영상으로 뜨지 않는다.
     */
    private var args by mutableStateOf(AlarmArgs())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // 뒤로가기로는 알람을 끄지 못하게 막음
                }
            },
        )

        // 잠금화면 위에 표시 + 화면 켜기
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        // 화면 켜진 상태 유지
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // 키가드(잠금화면) 해제 요청. minSdk가 26이라 버전 분기가 필요 없다.
        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        keyguardManager.requestDismissKeyguard(this, null)

        args = AlarmArgs.from(intent)

        // 알람이 멈추면 화면도 닫는다.
        //
        // 끄는 길은 이 화면의 버튼만이 아니다 — 알림의 "알람 끄기", 설정한 자동
        // 종료 시간, 미루기가 모두 서비스만 멈춘다. 영상 알람은 소리까지 이 화면이
        // 내므로, 남아 있으면 끈 줄 알았던 알람이 계속 울린다.
        lifecycleScope.launch {
            alarmSession.ringing.collect { ringing -> if (!ringing) finish() }
        }

        setContent {
            // 파라미터 없이 부르면 기본 금색이 나온다. 알람 화면만 적용 테마와
            // 다른 색으로 뜨던 이유다.
            val primaryLightHex by themeManager.currentPrimaryLightHex.collectAsState()
            val primaryDarkHex by themeManager.currentPrimaryDarkHex.collectAsState()
            val fontFamily by themeManager.currentFontFamily.collectAsState()

            MiyaTheme(
                primaryLightHex = primaryLightHex,
                primaryDarkHex = primaryDarkHex,
                fontFamily = fontFamily,
            ) {
                // 알람이 바뀌면 안에 든 상태(복호화한 영상·남은 스누즈)를 통째로
                // 새로 시작한다. 남겨 두면 새 알람 위로 앞 알람의 영상이 계속 돈다.
                key(args) { RingingScreen(args) }
            }
        }
    }

    /**
     * 다음 알람이 이 화면으로 들어온다.
     *
     * `singleInstance`라 새 인스턴스가 만들어지지 않는다. 인텐트를 받아 두지 않으면
     * [getIntent]는 첫 알람의 것을 계속 돌려주고, 화면도 끄기·미루기도 모두 앞
     * 알람을 가리킨다 — 새로 울린 알람은 끌 수 없고 엉뚱한 알람이 미뤄진다.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        args = AlarmArgs.from(intent)
    }

    @Composable
    private fun RingingScreen(args: AlarmArgs) {
        // 설정을 읽기 전에는 버튼을 그리지 않는다. 미룰 수 없는데 버튼이
        // 잠깐 보였다 사라지는 편보다 낫다.
        var snoozeRemaining by remember { mutableStateOf(0) }
        // 영상 알람은 소리도 이 화면이 낸다. 설정한 알람 볼륨을 따라야 한다.
        var volume by remember { mutableFloatStateOf(1f) }
        LaunchedEffect(Unit) {
            val settings = appSettingsRepository.getSettingsOnce()
            snoozeRemaining = SnoozePolicy.remaining(settings, args.snoozeUsed)
            volume = settings.volumeScale
        }
        // null이 아니면 영상 재생 준비 완료, 아니면 기존 알람 화면.
        var videoBytes by remember { mutableStateOf<ByteArray?>(null) }
        var videoPlayback by remember { mutableStateOf(DEFAULT_PLAYBACK) }
        var videoRejected by remember { mutableStateOf(false) }

        LaunchedEffect(args.videoId) {
            val videoId = args.videoId
            if (videoId.isNullOrBlank()) return@LaunchedEffect
            // 루팅 기기에서는 목소리와 마찬가지로 보호 콘텐츠를 재생하지 않는다.
            // 구독이 끝나 잠긴 영상도 틀지 않는다. 실패로 알리면 서비스가 소리로 울린다.
            val bytes = if (rootCheckUtil.isDeviceRooted() || !lockedVoiceGuard.isVideoPlayable(videoId)) {
                null
            } else {
                videoRepository.getVideoBytes(videoId)
            }
            if (bytes == null) {
                videoRejected = true
                notifyService(AlarmService.ACTION_VIDEO_FAILED)
            } else {
                // 문서가 아니라 기기에서 읽는다. 여기는 네트워크가 없다고 봐야 한다.
                videoPlayback = videoRepository.getVideoPlayback(videoId)
                videoBytes = bytes
            }
        }

        AlarmRingingContent(
            alarmTitle = args.title,
            snoozeRemaining = snoozeRemaining,
            onSnooze = { snoozeAlarmAndFinish() },
            onStop = { stopAlarmAndFinish() },
            background = {
                val bytes = videoBytes
                if (bytes != null && !videoRejected) {
                    AlarmVideoPlayer(
                        videoBytes = bytes,
                        playback = videoPlayback,
                        onStarted = { notifyService(AlarmService.ACTION_VIDEO_STARTED) },
                        onFailed = {
                            videoRejected = true
                            notifyService(AlarmService.ACTION_VIDEO_FAILED)
                        },
                        volume = volume,
                    )
                }
            },
            hasBackground = videoBytes != null && !videoRejected,
        )
    }

    /** 영상 재생 상태를 서비스에 알려 워치독을 제어한다. */
    private fun notifyService(action: String) {
        startService(Intent(this, AlarmService::class.java).apply { this.action = action })
    }

    private fun stopAlarmAndFinish() {
        val stopIntent = Intent(this, AlarmService::class.java).apply {
            action = AlarmService.ACTION_STOP_ALARM
        }
        startService(stopIntent)
        finish()
    }

    /**
     * 다시 예약하는 일은 서비스가 한다. 화면은 신호만 보낸다.
     *
     * 다만 서비스가 자동 종료된 뒤라면 새 인스턴스에는 알람 정보가 없다. 화면이
     * 들고 있는 값을 같이 보내 그 경우에도 예약이 되게 한다.
     */
    private fun snoozeAlarmAndFinish() {
        val snoozeIntent = Intent(this, AlarmService::class.java).apply {
            action = AlarmService.ACTION_SNOOZE_ALARM
            putExtra(AlarmService.EXTRA_ALARM_ID, args.alarmId)
            putExtra(AlarmService.EXTRA_ALARM_TITLE, args.title)
            putExtra(AlarmService.EXTRA_ALARM_VOICE, args.voiceId)
            putExtra(AlarmService.EXTRA_SNOOZE_COUNT, args.snoozeUsed)
        }
        startService(snoozeIntent)
        finish()
    }
}

/**
 * 알람 화면이 인텐트에서 읽는 값.
 *
 * 화면이 인텐트를 직접 보지 않고 이 값을 보게 하는 이유는 [AlarmActivity.onNewIntent]
 * 때문이다. 다음 알람은 새 인스턴스가 아니라 새 인텐트로 들어오므로, 화면이 무엇을
 * 그리고 어떤 알람을 끄는지가 한 곳에서 갈아 끼워져야 한다.
 */
data class AlarmArgs(
    val alarmId: Int = -1,
    val title: String = "알람",
    val voiceId: String = "",
    val videoId: String? = null,
    val snoozeUsed: Int = 0,
) {
    companion object {
        fun from(intent: Intent): AlarmArgs = AlarmArgs(
            alarmId = intent.getIntExtra(AlarmService.EXTRA_ALARM_ID, -1),
            title = intent.getStringExtra(AlarmService.EXTRA_ALARM_TITLE) ?: "알람",
            voiceId = intent.getStringExtra(AlarmService.EXTRA_ALARM_VOICE) ?: "",
            videoId = intent.getStringExtra(AlarmService.EXTRA_ALARM_VIDEO),
            snoozeUsed = intent.getIntExtra(AlarmService.EXTRA_SNOOZE_COUNT, 0),
        )
    }
}

/**
 * 알람이 울리는 동안 보이는 화면.
 *
 * 액티비티에서 떼어 둔 이유는 프리뷰 때문이다. 실제로는 인텐트에서 읽은 값과
 * 복호화한 영상이 들어오지만, 인자로 받게 해 두면 프리뷰에서 아무 배경이나
 * 끼워 넣고 볼 수 있다.
 *
 * [background]는 영상이 준비됐을 때 뒤에 깔리는 것이다. [hasBackground]가
 * 참이면 버튼을 아래로 몰고, 거짓이면 배경 대신 시계 아이콘과 문구를 가운데에
 * 놓는다 — 배경 위에서는 가운데에 두면 그림을 가리기 때문이다.
 */
@Composable
fun AlarmRingingContent(
    alarmTitle: String,
    snoozeRemaining: Int,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    hasBackground: Boolean,
    modifier: Modifier = Modifier,
    background: @Composable () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (hasBackground) {
            background()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hasBackground) Modifier else Modifier.background(MiyaTheme.colors.background),
                )
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (hasBackground) Arrangement.Bottom else Arrangement.Center,
        ) {
            if (!hasBackground) {
                Text(text = "⏰", fontSize = 80.sp)

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = alarmTitle.ifEmpty { "알람" },
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiyaTheme.colors.primary,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "알람이 울리고 있습니다",
                    fontSize = 16.sp,
                    color = MiyaTheme.colors.ink.copy(alpha = 0.6f),
                )

                Spacer(modifier = Modifier.height(64.dp))
            }

            if (snoozeRemaining > 0) {
                SnoozeButton(remaining = snoozeRemaining, onClick = onSnooze)
                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MiyaTheme.colors.primary,
                    contentColor = MiyaTheme.colors.onPrimary,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Text("알람 끄기", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 다시 울림 버튼.
 *
 * 배경을 불투명하게 채운다. 예전에는 [OutlinedButton]이라 배경이 비어 있었는데,
 * 이 버튼은 영상 알람에서 **영상 위에 그대로 얹힌다.** 밝거나 금색 계열 프레임이
 * 지나가면 금색 글자가 배경에 묻혀 읽히지 않았다.
 *
 * 같은 버튼을 영상 없는 알람 화면도 쓰므로 두 배경에서 모두 읽혀야 한다.
 * surface 색으로 채우면 영상 위에서는 대비가 보장되고, 단색 배경 위에서는
 * 살짝 떠 보이는 정도라 [Button]으로 채운 "알람 끄기"보다 여전히 뒤에 선다.
 */
@Composable
private fun SnoozeButton(remaining: Int, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MiyaTheme.colors.surface,
            contentColor = MiyaTheme.colors.primary,
        ),
        border = BorderStroke(1.dp, MiyaTheme.colors.primary.copy(alpha = 0.35f)),
        shape = MaterialTheme.shapes.large,
    ) {
        Text("다시 울림 (${remaining}번 남음)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

// =================================================================
// 프리뷰
//
// 이 버튼은 영상 위에도 얹히므로, 어두운 배경에서도 읽히는지 함께 본다.
// 알람 화면 전체는 Activity가 인텐트를 읽어 조립하므로 프리뷰가 어렵다.
// =================================================================

@Preview(showBackground = true, name = "알람 화면 — 영상 없음", widthDp = 360, heightDp = 720)
@Composable
private fun AlarmRingingContentPreview() {
    MiyaTheme {
        AlarmRingingContent(
            alarmTitle = "출근",
            snoozeRemaining = 3,
            onSnooze = {},
            onStop = {},
            hasBackground = false,
        )
    }
}

@Preview(showBackground = true, name = "알람 화면 — 스누즈 소진", widthDp = 360, heightDp = 720)
@Composable
private fun AlarmRingingContentNoSnoozePreview() {
    MiyaTheme {
        AlarmRingingContent(
            alarmTitle = "",
            snoozeRemaining = 0,
            onSnooze = {},
            onStop = {},
            hasBackground = false,
        )
    }
}

@Preview(showBackground = true, name = "알람 화면 — 영상 위", widthDp = 360, heightDp = 720)
@Composable
private fun AlarmRingingContentOnVideoPreview() {
    MiyaTheme {
        AlarmRingingContent(
            alarmTitle = "출근",
            snoozeRemaining = 2,
            onSnooze = {},
            onStop = {},
            hasBackground = true,
            // 영상은 프리뷰에서 재생되지 않으니 같은 자리에 그림을 깐다.
            // 버튼이 밝은 그림 위에서도 읽히는지가 여기서 보인다.
            background = {
                Image(
                    painter = painterResource(id = R.drawable.miya_login_default),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }
}

@Preview(showBackground = true, name = "다시 울림 — 밝은 배경")
@Composable
private fun SnoozeButtonPreview() {
    MiyaTheme {
        Box(modifier = Modifier.background(MiyaTheme.colors.background).padding(20.dp)) {
            SnoozeButton(remaining = 3, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "다시 울림 — 영상 위 가정")
@Composable
private fun SnoozeButtonOnVideoPreview() {
    MiyaTheme {
        // 영상 프레임 대신 밝은 금색 면을 깔아 최악의 대비를 흉내 낸다.
        Box(modifier = Modifier.background(Color(0xFFE8C88A)).padding(20.dp)) {
            SnoozeButton(remaining = 1, onClick = {})
        }
    }
}
