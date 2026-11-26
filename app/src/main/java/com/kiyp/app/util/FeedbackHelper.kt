package com.kiyp.app.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import java.io.File

object FeedbackHelper {
    private const val TAG = "FeedbackHelper"

    private var soundPool: SoundPool? = null
    private var keypressSoundId: Int = 0
    @Volatile
    private var isSoundPoolInitialized = false

    @Volatile
    private var cachedVibrator: Vibrator? = null
    @Volatile
    private var vibratorChecked = false
    @Volatile
    private var cachedHasVibrator = false
    @Volatile
    private var lastVibrationDurationMs: Long = -1L
    private var lastVibrationEffect: VibrationEffect? = null
    @Volatile
    private var cachedAudioManager: AudioManager? = null

    private fun initSoundPool(context: Context) {
        if (isSoundPoolInitialized) return
        synchronized(this) {
            if (isSoundPoolInitialized) return
            try {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                soundPool = SoundPool.Builder()
                    .setMaxStreams(5)
                    .setAudioAttributes(audioAttributes)
                    .build()

                val soundCandidates = listOf(
                    "/system/media/audio/ui/TW_SIP.ogg",
                    "/system/media/audio/ui/TW_Touch.ogg",
                    "/system/media/audio/ui/SIP_Modifier.ogg",
                    "/system/media/audio/ui/KeypressStandard.ogg"
                )

                for (path in soundCandidates) {
                    val soundFile = File(path)
                    if (soundFile.exists()) {
                        keypressSoundId = soundPool?.load(soundFile.absolutePath, 1) ?: 0
                        if (keypressSoundId != 0) {
                            break
                        }
                    }
                }
                isSoundPoolInitialized = true
            } catch (e: Exception) {
                android.util.Log.e(TAG, "SoundPool init error: ${e.message}")
            }
        }
    }

    private fun getVibrator(context: Context): Vibrator? {
        if (!vibratorChecked) {
            val appCtx = context.applicationContext
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            cachedVibrator = vib
            cachedHasVibrator = vib?.hasVibrator() == true
            vibratorChecked = true
        }
        return if (cachedHasVibrator) cachedVibrator else null
    }

    fun playKeyPressFeedback(
        view: View,
        isHapticEnabled: Boolean,
        hapticDurationMs: Int = 45,
        isSoundEnabled: Boolean,
        soundVolume: Float = 0.5f
    ) {
        if (isHapticEnabled) {
            try {
                val vibrator = getVibrator(view.context)
                if (vibrator != null) {
                    val duration = hapticDurationMs.coerceIn(5, 150).toLong()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        var effect = lastVibrationEffect
                        if (effect == null || lastVibrationDurationMs != duration) {
                            effect = VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                            lastVibrationEffect = effect
                            lastVibrationDurationMs = duration
                        }
                        vibrator.vibrate(effect)
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(duration)
                    }
                } else {
                    view.performHapticFeedback(
                        HapticFeedbackConstants.KEYBOARD_TAP,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                    )
                }
            } catch (_: Exception) {}
        }

        if (isSoundEnabled) {
            try {
                val vol = soundVolume.coerceIn(0.05f, 1.0f)
                initSoundPool(view.context.applicationContext)

                if (keypressSoundId != 0) {
                    soundPool?.play(keypressSoundId, vol, vol, 1, 0, 1.0f)
                } else {
                    val audioManager = cachedAudioManager ?: (view.context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.also {
                        cachedAudioManager = it
                    }
                    audioManager?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, vol)
                }
            } catch (_: Exception) {}
        }
    }
}
