package com.example.sikrepmus.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.sikrepmus.MainActivity

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val dspProcessor = DspAudioProcessor()
    private val spectrumProcessor = AudioSpectrumProcessor()
    private var audioManager: AudioManager? = null
    private var pausedByHeadsetDisconnect = false
    private var wasPlayingBeforePause = false
    private var lastPausedAtMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun isExternalHeadsetDevice(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        return when (info.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
            else -> {
                val usbHeadset = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    info.type == AudioDeviceInfo.TYPE_USB_HEADSET
                val bleHeadset = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    info.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                usbHeadset || bleHeadset
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { isExternalHeadsetDevice(it) }) {
                if (::player.isInitialized &&
                    (player.isPlaying || (wasPlayingBeforePause && System.currentTimeMillis() - lastPausedAtMs < 30_000L))
                ) {
                    pausedByHeadsetDisconnect = true
                }
            }
            AudioEffectsHolder.refreshActiveDevice(applicationContext)
        }

        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            AudioEffectsHolder.refreshActiveDevice(applicationContext)
            if (addedDevices.any { isExternalHeadsetDevice(it) }) {
                val autoResume = getSharedPreferences("sikrepmus_settings", Context.MODE_PRIVATE)
                    .getBoolean("auto_resume_headset", true)
                val isIdleAudio = (audioManager?.mode ?: AudioManager.MODE_NORMAL) == AudioManager.MODE_NORMAL &&
                    audioManager?.isMusicActive != true
                if (autoResume && isIdleAudio && pausedByHeadsetDisconnect && ::player.isInitialized && player.mediaItemCount > 0 && !player.isPlaying) {
                    pausedByHeadsetDisconnect = false
                    player.play()
                }
            }
        }
    }

    private fun persistPlaybackState(sync: Boolean = false) {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val songId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val count = minOf(player.mediaItemCount, 500)
        val queueIds = ArrayList<Long>(count)
        for (i in 0 until count) {
            player.getMediaItemAt(i).mediaId.toLongOrNull()?.let { queueIds.add(it) }
        }
        val editor = getSharedPreferences("sikrepmus_settings", Context.MODE_PRIVATE).edit()
            .putLong("last_song_id", songId)
            .putLong("last_position_ms", pos)
            .putString("last_queue_ids", queueIds.joinToString(","))
        if (sync) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    override fun onCreate() {
        super.onCreate()
        AudioEffectsHolder.init(applicationContext)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(dspProcessor, spectrumProcessor))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffectsHolder.attachToSession(applicationContext, audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    wasPlayingBeforePause = true
                    pausedByHeadsetDisconnect = false
                } else {
                    lastPausedAtMs = System.currentTimeMillis()
                    AudioVisualizerBus.reset()
                    persistPlaybackState(sync = false)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                persistPlaybackState(sync = false)
            }
        })

        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            AudioEffectsHolder.attachToSession(applicationContext, player.audioSessionId)
        }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        persistPlaybackState(sync = true)
        audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        AudioEffectsHolder.release()
        AudioVisualizerBus.reset()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistPlaybackState(sync = true)
        val player = mediaSession?.player
        if (player != null) {
            if (!player.playWhenReady || player.mediaItemCount == 0) {
                stopSelf()
            }
        }
    }
}
