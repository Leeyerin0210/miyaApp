package com.nemuria.miya.service

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.nemuria.miya.MainActivity
import com.nemuria.miya.R
import com.nemuria.miya.domain.model.SnoozePolicy
import com.nemuria.miya.domain.repository.AppSettingsRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.alarm.AlarmActivity
import com.nemuria.miya.util.AlarmScheduler
import com.nemuria.miya.util.LockedVoiceGuard
import com.nemuria.miya.util.RootCheckUtil
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import javax.inject.Inject

@AndroidEntryPoint
class AlarmService : Service() {

    @Inject lateinit var voiceRepository: VoiceRepository
    @Inject lateinit var rootCheckUtil: RootCheckUtil
    @Inject lateinit var appSettingsRepository: AppSettingsRepository
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var alarmSession: AlarmSession
    @Inject lateinit var lockedVoiceGuard: LockedVoiceGuard

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var videoWatchdog: VideoPlaybackWatchdog? = null

    /** 설정 화면의 알람 볼륨(0~100)을 MediaPlayer 배율로 바꾼 값. */
    private var playbackVolume: Float = 1f
    private var autoStopJob: Job? = null

    // 미룰 때 같은 알람으로 다시 예약해야 해서, 지금 울리는 알람의 정보를 들고 있는다.
    private var currentAlarmId: Int = -1
    private var currentTitle: String = ""
    private var currentVoiceId: String = ""
    private var currentSnoozeUsed: Int = 0

    /**
     * 알람을 이미 껐는지.
     *
     * 목소리는 복호화를 거쳐야 해서 준비가 즉시 끝나지 않는다. 그사이 유저가 알람을
     * 끄면 준비가 끝난 뒤에 재생이 시작돼, 서비스는 이미 죽었는데 소리만 남는다.
     * 끌 방법이 없는 소리다. 재생을 시작하기 직전에 이 값을 본다.
     */
    @Volatile
    private var stopped = false

    /**
     * 몇 번째로 시작한 알람인지. 서비스 인스턴스는 재사용되는데, 팩 확인과 복호화는
     * 1초 가까이 걸릴 수 있다. 그사이 다음 알람이 시작되면 [stopped]가 다시 false가 되어
     * 앞 알람의 코루틴이 옛 목소리를 틀 수 있다. 기다림이 끝날 때마다 이 값이 그대로인지 본다.
     */
    @Volatile
    private var generation = 0

    companion object {
        const val CHANNEL_ID = "alarm_channel"

        /**
         * 서비스가 알람 화면을 직접 띄울 때 쓰는 알림 채널.
         *
         * 그 경우 알림이 팝업으로 화면을 가릴 이유가 없다. 채널 설정은 만든 뒤에
         * 코드로 바꿀 수 없어, 조용한 채널을 따로 둔다.
         */
        const val VIDEO_CHANNEL_ID = "alarm_channel_quiet"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP_ALARM = "com.nemuria.miya.STOP_ALARM"
        const val EXTRA_ALARM_ID = "ALARM_ID"
        const val EXTRA_ALARM_TITLE = "ALARM_TITLE"
        const val EXTRA_ALARM_VOICE = "ALARM_VOICE"
        const val EXTRA_ALARM_VIDEO = "ALARM_VIDEO"

        /** 지금까지 미룬 횟수. 알람 화면이 남은 횟수를 보여줄 때 쓴다. */
        const val EXTRA_SNOOZE_COUNT = "SNOOZE_COUNT"

        /** 알람 화면의 "다시 울림" 버튼과 알림의 같은 동작이 함께 보낸다. */
        const val ACTION_SNOOZE_ALARM = "com.nemuria.miya.SNOOZE_ALARM"

        /** AlarmActivity가 영상 재생을 시작했음을 알린다 → 워치독 해제 */
        const val ACTION_VIDEO_STARTED = "com.nemuria.miya.VIDEO_STARTED"

        /** 영상을 재생할 수 없음을 알린다 → 즉시 알람음 폴백 */
        const val ACTION_VIDEO_FAILED = "com.nemuria.miya.VIDEO_FAILED"

        /** 이 시간 안에 재생 보고가 없으면 알람음으로 폴백한다. */
        private const val VIDEO_WATCHDOG_MS = 5_000L
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        audioManager = attributionContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    /** AppOps(진동·미디어) 로그 스팸을 줄이려고 태그를 단 컨텍스트. */
    private fun attributionContext(): Context =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) createAttributionContext("MiyaAlarm") else this

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> {
                stopAlarm()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_ALARM -> {
                // 서비스가 자동 종료된 뒤 알림·알람 화면에서 들어올 수 있다. 그때는
                // 필드가 비어 있으므로 인텐트에 실려 온 값으로 채운다.
                restoreAlarmContext(intent)
                snoozeAlarm()
                return START_NOT_STICKY
            }
            // 영상이 실제로 나오기 시작했다. 폴백을 취소한다.
            ACTION_VIDEO_STARTED -> {
                videoWatchdog?.onVideoStarted()
                return START_NOT_STICKY
            }
            // 영상을 재생할 수 없다. 기다리지 않고 알람음으로 넘어간다.
            ACTION_VIDEO_FAILED -> {
                videoWatchdog?.onVideoFailed()
                return START_NOT_STICKY
            }
        }

        val alarmId = intent?.getIntExtra(EXTRA_ALARM_ID, -1) ?: -1
        val alarmTitle = intent?.getStringExtra(EXTRA_ALARM_TITLE) ?: ""
        val voiceId = intent?.getStringExtra(EXTRA_ALARM_VOICE) ?: ""
        val videoId = intent?.getStringExtra(EXTRA_ALARM_VIDEO)
        val snoozeUsed = intent?.getIntExtra(EXTRA_SNOOZE_COUNT, 0) ?: 0

        currentAlarmId = alarmId
        currentTitle = alarmTitle
        currentVoiceId = voiceId
        currentSnoozeUsed = snoozeUsed
        // 서비스 인스턴스는 재사용된다. 앞선 알람을 끄고 남은 값을 물려받지 않게 한다.
        stopped = false
        val startGeneration = ++generation
        // 앞 알람의 영상 감시자가 남아 있으면 이 알람 위에 옛 대체음을 틀 수 있다. 새 알람이 자기 것을 켠다.
        videoWatchdog?.cancel()
        videoWatchdog = null
        // 알람 화면이 이 신호를 보고 떠 있을지 닫을지 정한다. 화면을 띄우기 전에 켠다.
        alarmSession.start()

        // 영상은 알람 화면의 Surface에서만 재생된다. 그런데 그 화면을 띄우는 길이
        // 상황에 따라 갈린다.
        //
        //   앱이 보이는 중 → 직접 startActivity가 허용된다(BAL_ALLOW_VISIBLE_WINDOW).
        //                    이때 fullScreenIntent까지 달면 시스템이 영상 위에
        //                    팝업(헤드업)을 겹쳐 띄운다. 그래서 빼고 직접 띄운다.
        //   그 밖      → 직접 실행은 막힌다(BAL_BLOCK). 정확 알람의 임시 허용은
        //                    포그라운드 서비스 시작만 열어 주고 액티비티 실행은
        //                    열어 주지 않는다. fullScreenIntent가 유일한 길이다.
        val launchDirectly = !videoId.isNullOrBlank() && hasVisibleActivity()

        startForeground(
            NOTIFICATION_ID,
            buildNotification(alarmTitle, alarmId, videoId, snoozeUsed, canSnooze = false, quiet = launchDirectly),
        )

        if (launchDirectly) {
            launchAlarmScreen(alarmId, alarmTitle, videoId!!, snoozeUsed)
        }

        // 설정은 DB에 있어 그 자리에서 읽을 수 없다. 포그라운드 승격만 먼저 끝내고
        // 소리·진동은 값을 읽은 뒤에 시작한다. 승격이 늦으면 시스템이 서비스를 죽인다.
        serviceScope.launch {
            val settings = appSettingsRepository.getSettingsOnce()
            playbackVolume = settings.volumeScale
            if (settings.vibrate) startVibration()
            scheduleAutoStop(settings.autoStopMinutes)

            // 미룰 수 있는지는 설정을 읽어야 안다. 알 수 있게 된 뒤에 알림을 갈아 끼워
            // 잠금화면에서도 앱을 열지 않고 미룰 수 있게 한다.
            if (SnoozePolicy.canSnooze(settings, snoozeUsed)) {
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(
                    NOTIFICATION_ID,
                    // 갈아 끼울 때 채널이 바뀌면 팝업이 뒤늦게 뜬다. 처음 판단을 따른다.
                    buildNotification(alarmTitle, alarmId, videoId, snoozeUsed, canSnooze = true, quiet = launchDirectly),
                )
            }

            if (!videoId.isNullOrBlank()) {
                // 소리는 AlarmActivity가 영상과 함께 낸다. 여기서는 화면이 뜨는지만 감시한다.
                requestAudioFocus()
                val watchdog = VideoPlaybackWatchdog(serviceScope, VIDEO_WATCHDOG_MS) {
                    serviceScope.launch(Dispatchers.IO) { playFallbackSound() }
                }.also { it.start() }
                videoWatchdog = watchdog
                // 구독이 끝나 잠긴 영상이면 영상 없이 목소리(그것도 잠겼으면 대체 알람음)로
                // 울린다. 알람 화면도 같은 판정으로 영상을 건너뛴다(AlarmActivity).
                // 판정은 기기 캐시만 보고 오래 기다리지 않는다. 그사이 화면의 신호를
                // 놓치지 않게 감시자를 먼저 켜 둔다.
                val videoPlayable = lockedVoiceGuard.isVideoPlayable(videoId)
                if (startGeneration != generation) return@launch // 그사이 다음 알람이 시작됐다
                if (!videoPlayable) {
                    watchdog.cancel()
                    playVoice(voiceId, startGeneration) // 포커스는 위에서 이미 받았다
                }
            } else {
                requestAudioFocusAndPlay(voiceId, startGeneration)
            }
        }

        return START_NOT_STICKY
    }

    /** 알람 화면을 여는 인텐트. 알림의 fullScreenIntent와 직접 실행이 함께 쓴다. */
    private fun alarmScreenIntent(
        alarmId: Int,
        title: String,
        videoId: String?,
        snoozeUsed: Int,
    ): Intent = Intent(this, AlarmActivity::class.java).apply {
        putExtra(EXTRA_ALARM_ID, alarmId)
        putExtra(EXTRA_ALARM_TITLE, title)
        putExtra(EXTRA_ALARM_VOICE, currentVoiceId)
        putExtra(EXTRA_ALARM_VIDEO, videoId)
        putExtra(EXTRA_SNOOZE_COUNT, snoozeUsed)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    /**
     * 우리 앱의 화면이 지금 보이고 있는지.
     *
     * 보이는 동안에만 백그라운드 액티비티 실행 제한이 풀린다. 포그라운드 서비스로
     * 승격한 것만으로는 부족하다 — 그때 importance는 FOREGROUND_SERVICE(125)라
     * 이 검사를 통과하지 못하고, 실제로 화면이 꺼진 상태에서는 startActivity가
     * BAL_BLOCK으로 조용히 막힌다(예외가 나지 않아 호출만으로는 알 수 없다).
     */
    private fun hasVisibleActivity(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    /**
     * 알람 화면을 직접 띄운다. 앱이 보이는 중에만 부를 것 — [hasVisibleActivity].
     *
     * 막히더라도 예외는 나지 않는다. 화면이 뜨지 않으면 워치독이 알람음으로
     * 폴백해 알람이 조용히 지나가는 것만은 막는다.
     */
    private fun launchAlarmScreen(alarmId: Int, title: String, videoId: String, snoozeUsed: Int) {
        runCatching { startActivity(alarmScreenIntent(alarmId, title, videoId, snoozeUsed)) }
            .onFailure { e ->
                android.util.Log.w("MiyaAlarm", "알람 화면을 직접 띄우지 못했다: ${e.message}")
            }
    }

    /** 알람 소리는 무음 모드와 볼륨 슬라이더를 알람 채널로 따라간다. */
    private fun alarmAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(alarmAudioAttributes())
                .build()
            audioFocusRequest = focusRequest
            audioManager?.requestAudioFocus(focusRequest)
        }
    }

    /** 오디오 포커스를 요청한 후 보이스를 재생합니다. */
    private fun requestAudioFocusAndPlay(voiceId: String, startGeneration: Int) {
        requestAudioFocus()
        playVoice(voiceId, startGeneration)
    }

    /**
     * 보이스를 재생합니다. 포커스는 부르는 쪽이 이미 받아 두었어야 합니다.
     * 루팅된 기기, 구독이 끝나 잠긴 목소리, 받아 둔 목소리가 없을 때는 대체 알람음으로 울립니다.
     *
     * 잠긴 목소리는 복호화도 하지 않는다. 파일은 지우지 않으므로 다시 구독하면 원래 목소리로 돌아온다.
     *
     * @param startGeneration 이 소리를 낼 알람의 [generation]. 기다리는 사이 다음 알람이
     *   시작됐으면 아무것도 틀지 않는다.
     */
    private fun playVoice(voiceId: String, startGeneration: Int) {
        serviceScope.launch(Dispatchers.IO) {
            if (rootCheckUtil.isDeviceRooted()) {
                playFallbackSound()
                return@launch
            }
            val playable = lockedVoiceGuard.isPlayable(voiceId)
            if (startGeneration != generation) return@launch
            if (!playable) {
                android.util.Log.i("MiyaAlarm", "구독이 끝난 목소리 — 대체 알람음으로 울린다")
                playFallbackSound()
            } else {
                val voiceBytes = voiceRepository.getVoiceBytes(voiceId)
                if (startGeneration != generation) return@launch
                if (voiceBytes != null) {
                    playVoiceBytes(voiceBytes)
                } else {
                    playFallbackSound()
                }
            }
        }
    }

    /**
     * 목소리·영상을 낼 수 없을 때 대신 울리는 소리. 대체 소리를 고르는 곳은 여기 한 곳이다.
     *
     * 지금은 기기의 시스템 알람음이다. 나중에 앱에 넣어 둘 미야 기본 목소리로 바꿀 예정이다
     * (구독이 끝난 알람이 "기본 목소리로" 울리게 — 스펙 5.3).
     */
    private fun playFallbackSound() = playSystemAlarmSound()

    /**
     * 복호화된 ByteArray를 MediaPlayer로 메모리에서 재생합니다.
     *
     * Android에서 MediaPlayer는 FileDescriptor를 요구합니다.
     * ByteArrayInputStream에는 FileDescriptor가 없으므로,
     * [ParcelFileDescriptor.createPipe]로 양방향 파이프를 만들어
     * 쓰기 측에서 bytes를 보내고, 읽기 측 FD를 MediaPlayer에 전달합니다.
     * 디스크에 평문 파일을 절대 생성하지 않습니다.
     */
    private fun playVoiceBytes(bytes: ByteArray) {
        if (stopped) return
        val player = preparePlayer {
            // ParcelFileDescriptor 파이프는 lseek 불가 → MediaPlayer가 항상 실패함.
            // MediaDataSource는 ByteArray를 직접 메모리에서 제공 → 파이프/FD 불필요.
            setDataSource(object : android.media.MediaDataSource() {
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position >= bytes.size) return -1
                    val len = minOf(size, (bytes.size - position).toInt())
                    System.arraycopy(bytes, position.toInt(), buffer, offset, len)
                    return len
                }
                override fun getSize(): Long = bytes.size.toLong()
                override fun close() {}
            })
        }
        if (player == null) {
            android.util.Log.e("MiyaAlarm", "목소리 재생 실패 — 대체 알람음으로 넘어간다")
            playFallbackSound()
            return
        }
        startPrepared(player)
    }

    /**
     * 시스템 기본 알람음을 재생한다 (루팅 감지·보이스 없음·재생 실패 폴백).
     *
     * 이 경로는 마지막 보루라 무엇도 밖으로 던지지 않는다. 여기서 예외가 나면
     * 알람이 안 울리는 데서 그치지 않고 IO 코루틴을 타고 나가 앱을 죽인다.
     */
    private fun playSystemAlarmSound() {
        if (stopped) return
        val ctx = attributionContext()

        // 알람음을 "없음"으로 둔 기기에서는 TYPE_ALARM이 null이다. 벨소리까지 훑는다.
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        if (alarmUri == null) {
            android.util.Log.e("MiyaAlarm", "기기에 쓸 수 있는 알람음이 없다")
            vibrateAsLastResort()
            return
        }

        val player = preparePlayer { setDataSource(ctx, alarmUri) }
        if (player == null) {
            vibrateAsLastResort()
            return
        }
        startPrepared(player)
    }

    /**
     * 재생 직전까지 준비된 MediaPlayer. 준비에 실패하면 자원을 반납하고 null.
     *
     * IO 스레드에서 호출 중이므로 blocking prepare()를 쓴다.
     */
    private fun preparePlayer(setSource: MediaPlayer.() -> Unit): MediaPlayer? {
        val player = MediaPlayer()
        return runCatching {
            player.setAudioAttributes(alarmAudioAttributes())
            player.setSource()
            player.isLooping = true
            player.prepare()
            player.setVolume(playbackVolume, playbackVolume)
            player
        }.onFailure { e ->
            android.util.Log.e("MiyaAlarm", "알람음 준비 실패: ${e.message}")
            runCatching { player.release() }
        }.getOrNull()
    }

    /**
     * 준비된 소리를 실제로 튼다.
     *
     * 준비하는 사이 알람이 꺼졌으면 소리 없이 반납한다. [stopAlarm]의 정리와
     * 같은 잠금을 써서, 검사와 재생 사이에 알람이 꺼지는 틈을 없앤다.
     */
    @Synchronized
    private fun startPrepared(player: MediaPlayer) {
        if (stopped) {
            runCatching { player.release() }
            return
        }
        releaseMediaPlayer()
        mediaPlayer = player
        runCatching { player.start() }
    }

    /** 소리를 전혀 낼 수 없을 때. 조용히 지나가는 것보다 진동이라도 낫다. */
    private fun vibrateAsLastResort() {
        if (stopped || vibrator != null) return
        runCatching { startVibration() }
    }

    /**
     * 설정한 시간이 지나면 스스로 멈춘다. 0이면 끌 때까지 계속 울린다.
     *
     * 알람을 못 끄는 상황(집에 없는데 울림)에서 배터리와 이웃을 지키는 장치다.
     */
    private fun scheduleAutoStop(minutes: Int) {
        autoStopJob?.cancel()
        if (minutes <= 0) return
        autoStopJob = serviceScope.launch {
            delay(minutes * 60_000L)
            stopAlarm()
            stopSelf()
        }
    }

    private fun startVibration() {
        val ctx = attributionContext()

        vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val vibratorManager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 800, 400, 800, 400)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val attributes = android.os.VibrationAttributes.Builder()
                .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attributes)
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val attributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attributes)
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    /**
     * 알람 정보를 인텐트에서 되살린다.
     *
     * 자동 종료 시간이 지나 서비스가 스스로 멈춘 뒤에도 알림과 알람 화면은 남아
     * 있다. 거기서 "다시 울림"을 누르면 새 인스턴스가 뜨는데, 필드가 비어 있어
     * 아무 예약도 못 하고 조용히 끝나 버렸다.
     */
    private fun restoreAlarmContext(intent: Intent) {
        if (currentAlarmId >= 0) return
        currentAlarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1)
        currentTitle = intent.getStringExtra(EXTRA_ALARM_TITLE) ?: ""
        currentVoiceId = intent.getStringExtra(EXTRA_ALARM_VOICE) ?: ""
        currentSnoozeUsed = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
    }

    /**
     * 알람을 끄고 설정한 시간 뒤에 같은 알람을 다시 예약한다.
     *
     * 미룰 수 없는 상태(스누즈 끔, 횟수 소진)에서 들어오면 그냥 끈다. 버튼을 그리지
     * 않지만, 알림 동작이 남아 있거나 설정이 그사이 바뀌었을 수 있다.
     */
    private fun snoozeAlarm() {
        serviceScope.launch {
            val settings = appSettingsRepository.getSettingsOnce()
            val plan = SnoozePolicy.plan(settings, currentSnoozeUsed, System.currentTimeMillis())
            if (plan != null && currentAlarmId >= 0) {
                alarmScheduler.scheduleSnooze(
                    alarmId = currentAlarmId,
                    triggerAtMillis = plan.triggerAtMillis,
                    voiceId = currentVoiceId,
                    title = currentTitle,
                    snoozeUsedCount = plan.nextUsedCount,
                )
                android.util.Log.d(
                    "MiyaAlarm",
                    "스누즈: ID=$currentAlarmId, ${settings.snoozeMinutes}분 뒤, ${plan.nextUsedCount}/${settings.snoozeCount}",
                )
            }
            stopAlarm()
        }
    }

    private fun stopAlarm() {
        // 소리를 준비하던 코루틴이 뒤늦게 재생을 시작하지 못하게 먼저 막는다.
        stopped = true
        // 알람 화면도 함께 닫힌다. 영상 알람은 소리까지 화면이 내므로, 이 신호가
        // 없으면 자동 종료·알림의 끄기로 서비스만 멈추고 영상은 계속 울린다.
        alarmSession.stop()
        autoStopJob?.cancel()
        autoStopJob = null
        videoWatchdog?.cancel()
        videoWatchdog = null
        releaseMediaPlayer()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        }
        vibrator?.cancel()
        vibrator = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * 재생을 멈추고 자원을 반납한다.
     *
     * 오류 상태의 MediaPlayer는 [MediaPlayer.isPlaying]과 [MediaPlayer.stop]에서
     * IllegalStateException을 던진다. 알람을 끄는 길목이라 여기서 예외가 나면
     * 나머지 정리가 통째로 건너뛰어진다.
     */
    @Synchronized
    private fun releaseMediaPlayer() {
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }

    /**
     * @param quiet 알람 화면을 서비스가 직접 띄우는 경우. 팝업으로 화면을 가리지
     *   않도록 조용한 채널에 얹고 fullScreenIntent를 뺀다. 그 밖의 경우에는
     *   fullScreenIntent가 화면을 띄우는 유일한 수단이라 반드시 남겨야 한다.
     */
    private fun buildNotification(
        title: String,
        alarmId: Int,
        videoId: String?,
        snoozeUsed: Int,
        canSnooze: Boolean,
        quiet: Boolean,
    ): Notification {
        val stopIntent = Intent(this, AlarmService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            alarmId,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            alarmId + 1000,
            alarmScreenIntent(alarmId, title, videoId, snoozeUsed),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // 서비스가 이미 멈춘 뒤에 눌릴 수 있다. 다시 예약하는 데 필요한 값을 실어 둔다.
        val snoozePendingIntent = PendingIntent.getService(
            this,
            alarmId + 2000,
            Intent(this, AlarmService::class.java).apply {
                action = ACTION_SNOOZE_ALARM
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_ALARM_TITLE, title)
                putExtra(EXTRA_ALARM_VOICE, currentVoiceId)
                putExtra(EXTRA_SNOOZE_COUNT, snoozeUsed)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // 포그라운드 서비스라 알림 자체는 없앨 수 없다. 조용한 채널에 얹어
        // 알림 목록에만 남긴다.
        return NotificationCompat.Builder(this, if (quiet) VIDEO_CHANNEL_ID else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(title.ifEmpty { "알람" })
            .setContentText("알람이 울리고 있습니다")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPendingIntent)
            .apply { if (!quiet) setFullScreenIntent(fullScreenPendingIntent, true) }
            .addAction(0, "알람 끄기", stopPendingIntent)
            .apply { if (canSnooze) addAction(0, "다시 울림", snoozePendingIntent) }
            .setAutoCancel(false)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "알람",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "알람 알림 채널"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            enableVibration(false) // 진동은 서비스에서 직접 처리
        }

        // 알람 화면을 직접 띄울 때용. 화면을 가리지 않게 팝업도 소리도 내지 않는다.
        //   IMPORTANCE_HIGH  → 팝업이 뜬다
        //   IMPORTANCE_LOW   → 팝업은 없지만 포그라운드 서비스 알림 표시가
        //                      10초까지 늦춰질 수 있다
        // 그 사이의 DEFAULT를 쓰고, 알림음만 따로 끈다.
        val quietChannel = NotificationChannel(
            VIDEO_CHANNEL_ID,
            "영상 알람",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "영상 알람이 울리는 동안 표시되는 알림"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null) // 알람 소리는 영상에서 난다
            enableVibration(false)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(quietChannel)
    }

    override fun onDestroy() {
        stopped = true
        // 시스템이 서비스를 거둬 간 경우에도 알람 화면이 남지 않게 한다.
        alarmSession.stop()
        videoWatchdog?.cancel()
        videoWatchdog = null
        releaseMediaPlayer()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        }
        vibrator?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
