package io.github.stephenjoy98.waypoint.ui

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

/**
 * The app's vibrations, each with a pattern of its own so it can be told apart without looking:
 * - [ON] one crisp click; [OFF] one soft, low tick;
 * - [DONE] a rising buzz and three quick clicks ("ta-da-da-da");
 * - [CONFIRM] two clicks, the second stronger; [REJECT] two long, heavy thuds;
 * - [TAP] a light tick; [SELECT] a faint tick.
 */
enum class Haptic {
    /** Ticked something off, or switched a setting on. */
    ON,
    /** Un-ticked something, or switched a setting off. */
    OFF,
    /** A category is complete: a whole collection, a type or a kind. */
    DONE,
    /** Something big went through: tick all, a backup, a restore, a new game. */
    CONFIRM,
    /** Something big was undone or failed: un-tick all, start again, a failed backup. */
    REJECT,
    /** A light tap: a pin opened on the map. */
    TAP,
    /** A choice among several: a chip, a map layer, the theme. */
    SELECT,
}

/** Builds and plays the patterns: rich primitives where the phone has them, simpler effects or timings otherwise. */
private object Patterns {
    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(VibratorManager::class.java))?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    fun play(context: Context, h: Haptic) {
        val v = vibrator(context)?.takeIf { it.hasVibrator() } ?: return
        val effect = composed(v, h) ?: predefined(h) ?: waveform(v, h)
        if (Build.VERSION.SDK_INT >= 33) {
            // Touch usage: follows the phone's touch vibration strength, and is off when touch feedback is off.
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
    }

    /** Android 11+: the vibrator's own primitives (click, tick, thud, rise), when it has them all. */
    private fun composed(v: Vibrator, h: Haptic): VibrationEffect? {
        if (Build.VERSION.SDK_INT < 30) return null
        val C = VibrationEffect.Composition.PRIMITIVE_CLICK
        val T = VibrationEffect.Composition.PRIMITIVE_TICK
        val RISE = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        val LOW = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else T
        val THUD = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else C
        // (primitive, strength 0–1, pause before it in ms)
        val steps: List<Triple<Int, Float, Int>> = when (h) {
            Haptic.ON -> listOf(Triple(C, 0.9f, 0))
            Haptic.OFF -> listOf(Triple(LOW, 0.6f, 0))
            Haptic.TAP -> listOf(Triple(T, 0.7f, 0))
            Haptic.SELECT -> listOf(Triple(T, 0.35f, 0))
            Haptic.CONFIRM -> listOf(Triple(C, 0.6f, 0), Triple(C, 1f, 90))
            Haptic.REJECT -> listOf(Triple(THUD, 1f, 0), Triple(THUD, 1f, 140))
            Haptic.DONE -> listOf(Triple(RISE, 0.7f, 0), Triple(C, 1f, 40), Triple(C, 0.8f, 90), Triple(C, 1f, 90))
        }
        if (!v.areAllPrimitivesSupported(*steps.map { it.first }.distinct().toIntArray())) return null
        return VibrationEffect.startComposition().apply { steps.forEach { (p, s, d) -> addPrimitive(p, s, d) } }.compose()
    }

    /** Android 10: the phone's tuned effects, for the single-pulse kinds. */
    private fun predefined(h: Haptic): VibrationEffect? {
        if (Build.VERSION.SDK_INT < 29) return null
        return when (h) {
            Haptic.ON -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            Haptic.OFF, Haptic.TAP, Haptic.SELECT -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            Haptic.CONFIRM -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
            else -> null // DONE and REJECT keep their own rhythm below
        }
    }

    /** Timings in ms (off, on, off, on…) and strengths; strengths only where the motor can vary them. */
    private fun waveform(v: Vibrator, h: Haptic): VibrationEffect {
        val (timings, amps) = when (h) {
            Haptic.ON -> longArrayOf(0, 20) to intArrayOf(0, 200)
            Haptic.OFF -> longArrayOf(0, 12) to intArrayOf(0, 70)
            Haptic.TAP -> longArrayOf(0, 10) to intArrayOf(0, 120)
            Haptic.SELECT -> longArrayOf(0, 8) to intArrayOf(0, 60)
            Haptic.CONFIRM -> longArrayOf(0, 20, 90, 30) to intArrayOf(0, 150, 0, 255)
            Haptic.REJECT -> longArrayOf(0, 70, 130, 70) to intArrayOf(0, 255, 0, 255)
            Haptic.DONE -> longArrayOf(0, 50, 50, 20, 70, 20, 70, 40) to intArrayOf(0, 120, 0, 255, 0, 200, 0, 255)
        }
        return if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amps, -1)
        else VibrationEffect.createWaveform(timings, -1)
    }
}

/**
 * Plays [h], unless Settings → Vibration is off or the phone's touch feedback is off (Android 13 and later check
 * that themselves, through the touch usage).
 */
fun View.haptic(h: Haptic) {
    if (!Prefs.haptics.value) return
    if (Build.VERSION.SDK_INT < 33 &&
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0
    ) return
    runCatching { Patterns.play(context, h) }
}

/** [View.haptic] on the current view, for Compose click handlers. */
@Composable
fun rememberHaptic(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) { { h: Haptic -> view.haptic(h) } }
}

/** A switch's change handler that buzzes on or off first. */
fun ((Haptic) -> Unit).switch(onChange: (Boolean) -> Unit): (Boolean) -> Unit = { on ->
    this(if (on) Haptic.ON else Haptic.OFF)
    onChange(on)
}

/**
 * Ticks [keys] of [pack] on or off and buzzes [Haptic.ON] or [Haptic.OFF]. When this finishes a category of the
 * collection [collectionId] (the whole collection, a type or a kind) it buzzes [Haptic.DONE] instead and shows
 * confetti with a toast (see [Celebrations]).
 */
fun mark(pack: MapPack, keys: Collection<String>, on: Boolean, collectionId: String?, haptic: (Haptic) -> Unit) {
    val before = Progress.collected(Progress.marks.value, pack.id)
    Progress.setAll(pack.id, keys, on)
    if (!on) return haptic(Haptic.OFF)
    if (celebrate(pack, collectionId, before)) haptic(Haptic.DONE) else haptic(Haptic.ON)
}

/**
 * Ticks or un-ticks a whole list: [Haptic.CONFIRM] or [Haptic.REJECT], or [Haptic.DONE] with confetti when that
 * finishes a category of [collectionId].
 */
fun tickAll(pack: MapPack, keys: Collection<String>, on: Boolean, collectionId: String?, haptic: (Haptic) -> Unit) {
    val before = Progress.collected(Progress.marks.value, pack.id)
    Progress.setAll(pack.id, keys, on)
    haptic(if (!on) Haptic.REJECT else if (celebrate(pack, collectionId, before)) Haptic.DONE else Haptic.CONFIRM)
}

/** Shows a celebration if ticking since [before] finished a category of [collectionId]; true when it did. */
fun celebrate(pack: MapPack, collectionId: String?, before: Set<String>): Boolean {
    val col = collectionId?.let(pack::collection) ?: return false
    val c = Celebrations.finished(pack, col, before, Progress.collected(Progress.marks.value, pack.id)) ?: return false
    Celebrations.show(c)
    return true
}
