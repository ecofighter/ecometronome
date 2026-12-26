package dev.ecometronome.playback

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
import dev.ecometronome.MainActivity
import dev.ecometronome.R
import dev.ecometronome.audio.Metronome
import dev.ecometronome.model.Score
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
        Metronome.start()

        playback?.cancel()
        playback = scope.launch {
            launch {
                Metronome.state.map { it.score }.distinctUntilChanged().collectLatest {
                    delay(METADATA_DEBOUNCE_MILLIS)
                    showScore(it)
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

    private fun showScore(score: Score) {
        val part = score.parts.first()
        val bar = part.bars.first()
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "${part.tempo.bpm} BPM")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "${bar.numerator}/${bar.denominator}")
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

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PlaybackService::class.java))
        }
    }
}
