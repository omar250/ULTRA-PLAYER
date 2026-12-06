package com.ultraplayer

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private var audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioSessionIdChanged(
                    eventTime: AnalyticsListener.EventTime,
                    audioSessionId: Int
                ) {
                    this@PlaybackService.audioSessionId = audioSessionId
                    recreateEffects()
                }
            })
        }
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private fun recreateEffects() {
        releaseEffects()
        if (audioSessionId <= 0) return
        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        applyCurrentEffects()
    }

    private fun applyCurrentEffects() {
        equalizer?.let { effect ->
            runCatching {
                val count = effect.numberOfPresets.toInt()
                if (count > 0) {
                    effect.usePreset(selectedPreset.coerceIn(0, count - 1).toShort())
                    effect.enabled = true
                }
            }
        }
        bassBoost?.let { effect ->
            runCatching {
                effect.setStrength((selectedBass.coerceIn(0, 100) * 10).toShort())
                effect.enabled = selectedBass > 0
            }
        }
        virtualizer?.let { effect ->
            runCatching {
                effect.setStrength(500)
                effect.enabled = selectedVirtualizer
            }
        }
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        releaseEffects()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: PlaybackService? = null
        @Volatile private var selectedPreset: Int = 0
        @Volatile private var selectedBass: Int = 0
        @Volatile private var selectedVirtualizer: Boolean = false

        fun setAudioEffects(preset: Int, bass: Int, surround: Boolean): Boolean {
            selectedPreset = preset.coerceAtLeast(0)
            selectedBass = bass.coerceIn(0, 100)
            selectedVirtualizer = surround
            val service = instance ?: return false
            service.applyCurrentEffects()
            return service.audioSessionId > 0
        }
    }
}
