package com.mechboard.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.mechboard.R
import com.mechboard.pack.PackParser
import com.mechboard.settings.KeyboardSettings
import java.io.File
import kotlin.random.Random

/**
 * Sound and haptic feedback for key presses.
 *
 * SoundPool plays short WAV samples with low latency and a small random pitch jitter.
 * A short VibrationEffect one-shot gives the haptic tick. No typed text is processed.
 */
class FeedbackEngine(context: Context) {
    private val appContext = context.applicationContext

    // Defaults follow the design guide (sound.json).
    var globalVolume: Float = 0.85f
    var basePitch: Float = 1.0f
    var pitchJitter: Float = 0.04f
    var hapticMs: Long = 9L
    var soundEnabled: Boolean = true
    var hapticsEnabled: Boolean = true

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val rawAlphaId: Int = soundPool.load(appContext, R.raw.thock_mid, 1)
    private val rawModifierId: Int = soundPool.load(appContext, R.raw.thock_deep, 1)
    private val rawAccentId: Int = soundPool.load(appContext, R.raw.enter_clack, 1)
    private val rawSpaceId: Int = soundPool.load(appContext, R.raw.space_hollow, 1)
    private var alphaId: Int = rawAlphaId
    private var modifierId: Int = rawModifierId
    private var accentId: Int = rawAccentId
    private var spaceId: Int = rawSpaceId

    private val audioManager: AudioManager? = appContext.getSystemService(AudioManager::class.java)

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    /** Plays the switch sound and haptic tick for a key press of [category]. */
    fun triggerPress(category: String) {
        if (soundEnabled) playSound(category)
        if (hapticsEnabled && hapticMs > 0L) {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (!systemHapticsEnabled()) return
            try {
                val amplitude = if (v.hasAmplitudeControl()) amplitudeFor(category) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(hapticMs, amplitude))
            } catch (_: Exception) {
                // Some devices reject vibration in special modes; ignore.
            }
        }
    }

    /** Plays only the key switch sound, for external keyboard key presses. */
    fun triggerHardwarePress(category: String) {
        playSound(category)
    }

    private fun playSound(category: String) {
        val id: Int
        val profileVolume: Float
        when (category) {
            "modifier" -> {
                id = modifierId
                profileVolume = 0.9f
            }
            "accent" -> {
                id = accentId
                profileVolume = 1.0f
            }
            "space" -> {
                id = spaceId
                profileVolume = 1.0f
            }
            else -> {
                id = alphaId
                profileVolume = 1.0f
            }
        }
        if (globalVolume > 0f && !isSilentOrVibrate()) {
            // Each built-in key type has its own recorded sample, so play it at natural pitch.
            val jitter = Random.nextFloat() * 2f * pitchJitter - pitchJitter
            val rate = (basePitch + jitter).coerceIn(0.5f, 2.0f)
            val vol = (globalVolume * profileVolume).coerceIn(0f, 1f)
            if (vol > 0f) soundPool.play(id, vol, vol, 1, 0, rate)
        }
    }

    /** A short, light tick when the accent popup opens or its selection moves. */
    fun triggerPopupTick() {
        if (!hapticsEnabled || hapticMs <= 0L) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (!systemHapticsEnabled()) return
        try {
            val ms = minOf(hapticMs, POPUP_TICK_MS)
            val amplitude = if (v.hasAmplitudeControl()) POPUP_TICK_AMPLITUDE else VibrationEffect.DEFAULT_AMPLITUDE
            v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
        } catch (_: Exception) {
            // Ignore devices that reject vibration in special modes.
        }
    }

    /** Modifier keys feel deeper than letters on devices with amplitude control. */
    private fun amplitudeFor(category: String): Int = when (category) {
        "modifier" -> 255
        "accent" -> 230
        "space" -> 170
        else -> 200
    }

    /**
     * Uses the active pack's sound files for categories it provides. Missing or bad
     * files keep the built-in sample.
     */
    fun setPackSounds(soundDir: File?, sounds: Map<String, String>) {
        alphaId = rawAlphaId
        modifierId = rawModifierId
        accentId = rawAccentId
        spaceId = rawSpaceId
        if (soundDir == null) return
        for ((category, relativePath) in sounds) {
            if (!PackParser.isSafeSoundPath(relativePath)) continue
            val file = File(soundDir, relativePath)
            if (!file.isFile) continue
            val loaded = try {
                soundPool.load(file.absolutePath, 1)
            } catch (_: Exception) {
                0
            }
            if (loaded == 0) continue
            when (category) {
                "alpha" -> alphaId = loaded
                "modifier" -> modifierId = loaded
                "accent" -> accentId = loaded
                "space" -> spaceId = loaded
            }
        }
    }

    /** Applies volume and haptic settings saved on the setup screen. */
    fun applySettings(settings: KeyboardSettings) {
        globalVolume = settings.soundVolume.coerceIn(0f, 1f)
        hapticMs = settings.hapticMs.coerceIn(0L, 20L)
        soundEnabled = settings.soundEnabled
        hapticsEnabled = settings.hapticsEnabled
    }

    /** Ringer mode is readable without a permission. Sound is off in silent and vibrate mode. */
    private fun isSilentOrVibrate(): Boolean {
        val mode = audioManager?.ringerMode ?: return false
        return mode == AudioManager.RINGER_MODE_SILENT || mode == AudioManager.RINGER_MODE_VIBRATE
    }

    private fun systemHapticsEnabled(): Boolean = try {
        Settings.System.getInt(appContext.contentResolver, HAPTIC_FEEDBACK_SETTING, 1) != 0
    } catch (_: Exception) {
        true
    }

    fun release() {
        soundPool.release()
    }

    private companion object {
        const val HAPTIC_FEEDBACK_SETTING = "haptic_feedback_enabled"
        const val POPUP_TICK_MS = 5L
        const val POPUP_TICK_AMPLITUDE = 120
    }
}
