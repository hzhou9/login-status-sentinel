package com.insuranceai.loginsentinel.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AlertManager(private val context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var alertActive: Boolean = false

    fun startAlert(explicitSound: Uri?) {
        if (alertActive) return
        alertActive = true
        startSound(explicitSound)
        startVibration()
    }

    fun stopAlert() {
        alertActive = false
        stopSound()
        stopVibration()
    }

    private fun startSound(explicitSound: Uri?) {
        val alarmUri = explicitSound ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { /* no-op: we ignore focus changes */ }
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(false)
            .build()

        val result = audioManager?.requestAudioFocus(focusRequest)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_FAILED) {
            // Best effort: continue without exclusive focus
        }
        audioFocusRequest = focusRequest

        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(attributes)
            setDataSource(context, alarmUri)
            isLooping = true
            prepare()
            start()
        }
    }

    private fun stopSound() {
        mediaPlayer?.run {
            stop()
            reset()
            release()
        }
        mediaPlayer = null

        audioFocusRequest?.let {
            audioManager?.abandonAudioFocusRequest(it)
        }
        audioFocusRequest = null
    }

    private fun startVibration() {
        vibrator ?: return
        val pattern = longArrayOf(0L, 800L, 400L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, 0)
        }
    }

    private fun stopVibration() {
        vibrator?.cancel()
    }
}
