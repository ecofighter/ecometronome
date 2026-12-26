package net.ecofighter.ecometronome.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import net.ecofighter.ecometronome.App
import net.ecofighter.ecometronome.MainActivity
import net.ecofighter.ecometronome.R
import net.ecofighter.ecometronome.audio.Metronome
import net.ecofighter.ecometronome.model.Performance
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 再生中だけ存在するフォアグラウンドサービス。画面を閉じても音を鳴らし続けるために使う。 */
class PlaybackService : Service() {
    private val scope = MainScope()
    private var playback: Job? = null

    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var audioManager: AudioManager

    private val becomingNoisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = Metronome.stop()
    }

    // 音楽に合わせて練習できるよう、オーディオフォーカスは取らず他アプリの音と混ぜる。
    // その代わり、着信と通話は自前で検知して止める。
    private val modeChanged = AudioManager.OnModeChangedListener { mode ->
        if (mode != AudioManager.MODE_NORMAL) Metronome.stop()
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ecometronome:playback")
            .apply { setReferenceCounted(false) }

        session = MediaSession(this, "ecometronome").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPause() = Metronome.stop()
                override fun onStop() = Metronome.stop()
            })
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                    .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                    .build(),
            )
            isActive = true
        }

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW),
        )
        registerReceiver(
            becomingNoisy,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            RECEIVER_NOT_EXPORTED,
        )
        audioManager.addOnModeChangedListener(mainExecutor, modeChanged)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        wakeLock.acquire()
        // 画面が設定を読み込んでから開始するので、ここでnullになることはない。
        Metronome.start(checkNotNull((application as App).settings.settings.value).performance)

        playback?.cancel()
        playback = scope.launch {
            launch {
                Metronome.state.map { it.program.performance }.distinctUntilChanged().collectLatest {
                    delay(METADATA_DEBOUNCE_MILLIS)
                    showPerformance(it)
                }
            }
            Metronome.state.first { !it.isPlaying }
            wakeLock.release()
            stopForeground(STOP_FOREGROUND_REMOVE)
            // 停止直後に再び開始された場合は、startIdが古いのでサービスは残る。
            stopSelf(startId)
            coroutineContext[Job]?.cancel()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        Metronome.stop()
        audioManager.removeOnModeChangedListener(modeChanged)
        unregisterReceiver(becomingNoisy)
        wakeLock.release()
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showPerformance(performance: Performance) {
        val parts = performance.parts.slice(performance.partIndices)
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, parts.joinToString(" → ") { "${it.bpm}" } + " BPM")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, parts.joinToString(" → ") { "${it.numerator}/${it.denominator}" })
                .build(),
        )
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_metronome)
            .setContentTitle(getString(R.string.playing))
            .setContentIntent(openApp)
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken))
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "playback"
        private const val NOTIFICATION_ID = 1
        private const val METADATA_DEBOUNCE_MILLIS = 300L

        /** いまの設定で、選択中のパートから再生する。再生中なら始め直す。 */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, PlaybackService::class.java))
        }
    }
}
