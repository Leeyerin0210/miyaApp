package com.nemuria.miya.service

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

    companion object {
        const val CHANNEL_ID = "alarm_channel"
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
        
        val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            createAttributionContext("MiyaAlarm")
        } else {
            this
        }
        audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> {
                stopAlarm()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_ALARM -> {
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

        startForeground(NOTIFICATION_ID, buildNotification(alarmTitle, alarmId, videoId, snoozeUsed, canSnooze = false))

        // 설정은 DB에 있어 그 자리에서 읽을 수 없다. 포그라운드 승격만 먼저 끝내고
        // 소리·진동은 값을 읽은 뒤에 시작한다. 승격이 늦으면 시스템이 서비스를 죽인다.
        serviceScope.launch {
            val settings = appSettingsRepository.getSettingsOnce()
            playbackVolume = settings.alarmVolume.coerceIn(0, 100) / 100f
            if (settings.vibrate) startVibration()
            scheduleAutoStop(settings.autoStopMinutes)

            // 미룰 수 있는지는 설정을 읽어야 안다. 알 수 있게 된 뒤에 알림을 갈아 끼워
            // 잠금화면에서도 앱을 열지 않고 미룰 수 있게 한다.
            if (SnoozePolicy.canSnooze(settings, snoozeUsed)) {
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(
                    NOTIFICATION_ID,
                    buildNotification(alarmTitle, alarmId, videoId, snoozeUsed, canSnooze = true),
                )
            }

            if (!videoId.isNullOrBlank()) {
                // 소리는 AlarmActivity가 영상과 함께 낸다. 여기서는 화면이 뜨는지만 감시한다.
                requestAudioFocus()
                videoWatchdog = VideoPlaybackWatchdog(serviceScope, VIDEO_WATCHDOG_MS) {
                    serviceScope.launch(Dispatchers.IO) { playSystemAlarmSound() }
                }.also { it.start() }
            } else {
                requestAudioFocusAndPlay(voiceId)
            }
        }

        return START_NOT_STICKY
    }

    /**
     * 오디오 포커스를 요청한 후 보이스를 재생합니다.
     * 루팅된 기기면 시스템 기본 알람음으로 폴백합니다.
     */
    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .build()
            audioFocusRequest = focusRequest
            audioManager?.requestAudioFocus(focusRequest)
        }
    }

    private fun requestAudioFocusAndPlay(voiceId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .build()
            audioFocusRequest = focusRequest
            audioManager?.requestAudioFocus(focusRequest)
        }

        serviceScope.launch(Dispatchers.IO) {
            if (rootCheckUtil.isDeviceRooted()) {
                playSystemAlarmSound()
            } else {
                val voiceBytes = voiceRepository.getVoiceBytes(voiceId)
                if (voiceBytes != null) {
                    playVoiceBytes(voiceBytes)
                } else {
                    playSystemAlarmSound()
                }
            }
        }
    }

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
        releaseMediaPlayer()
        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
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
                isLooping = true
                // IO 스레드에서 호출 중이므로 blocking prepare() 사용 가능
                prepare()
                setVolume(playbackVolume, playbackVolume)
                start()
            }
        }.onFailure { e ->
            android.util.Log.e("MiyaAlarm", "playVoiceBytes failed: ${e.message}, fallback to system sound")
            playSystemAlarmSound()
        }
    }

    /** 시스템 기본 알람음을 재생합니다 (루팅 감지 또는 보이스 없을 때 폴백). */
    private fun playSystemAlarmSound() {
        val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            createAttributionContext("MiyaAlarm")
        } else {
            this
        }

        releaseMediaPlayer()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            setDataSource(ctx, alarmUri)
            isLooping = true
            prepare()
            setVolume(playbackVolume, playbackVolume)
            start()
        }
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
        val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            createAttributionContext("MiyaAlarm")
        } else {
            this
        }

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
        autoStopJob?.cancel()
        autoStopJob = null
        videoWatchdog?.cancel()
        videoWatchdog = null
        releaseMediaPlayer()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        }
        vibrator?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseMediaPlayer() {
        mediaPlayer?.apply {
            if (isPlaying) stop()
            release()
        }
        mediaPlayer = null
    }

    private fun buildNotification(
        title: String,
        alarmId: Int,
        videoId: String?,
        snoozeUsed: Int,
        canSnooze: Boolean,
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

        val alarmActivityIntent = Intent(this, AlarmActivity::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_TITLE, title)
            putExtra(EXTRA_ALARM_VIDEO, videoId)
            putExtra(EXTRA_SNOOZE_COUNT, snoozeUsed)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            alarmId + 1000,
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozePendingIntent = PendingIntent.getService(
            this,
            alarmId + 2000,
            Intent(this, AlarmService::class.java).apply { action = ACTION_SNOOZE_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(title.ifEmpty { "알람" })
            .setContentText("알람이 울리고 있습니다")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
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
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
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
