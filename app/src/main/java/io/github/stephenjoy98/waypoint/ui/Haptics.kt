package io.github.stephenjoy98.waypoint.ui

import android.content.Context
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import top.ltfan.multihaptic.HapticEffect
import top.ltfan.multihaptic.getVibrator
import kotlin.time.Duration.Companion.milliseconds
import top.ltfan.multihaptic.vibrator.Vibrator as MultiVibrator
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

/**
 * The patterns, written with multihaptic's [HapticEffect] DSL and played by its vibrator. It follows the advice of
 * Hapticlabs' comparison of Android's haptics APIs: the phone's own tuned primitives
 * (`VibrationEffect.Composition`, Android 11+) where it has them, else envelopes (Android 16), else waveforms with
 * strength control, else plain on/off buzzes, so every phone gets a version of each pattern.
 */
private object Patterns {
    private var vibrator: MultiVibrator? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun vibrator(context: Context): MultiVibrator =
        vibrator ?: getVibrator(scope, context.applicationContext).also { vibrator = it }

    private val effects: Map<Haptic, HapticEffect> = mapOf(
        Haptic.ON to HapticEffect { click { scale = 0.9f } },
        Haptic.OFF to HapticEffect { lowTick { scale = 0.6f } },
        Haptic.TAP to HapticEffect { tick { scale = 0.7f } },
        Haptic.SELECT to HapticEffect { tick { scale = 0.35f } },
        Haptic.CONFIRM to HapticEffect {
            click { scale = 0.6f }
            click { delay = 90.milliseconds }
        },
        Haptic.REJECT to HapticEffect {
            thud
            thud { delay = 140.milliseconds }
        },
        Haptic.DONE to HapticEffect {
            quickRise { scale = 0.7f }
            click { delay = 40.milliseconds }
            click { scale = 0.8f; delay = 90.milliseconds }
            click { delay = 90.milliseconds }
        },
    )

    fun play(context: Context, h: Haptic) = vibrator(context).vibrate(effects.getValue(h))
}

/** Plays [h], unless Settings → Vibration or the phone's own touch feedback is off. */
fun View.haptic(h: Haptic) {
    if (!Prefs.haptics.value) return
    if (Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
    runCatching { Patterns.play(context, h) }
}

/** [View.haptic] on the current view, for Compose click handlers. */
@Composable
fun rememberHaptic(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) { { h: Haptic -> view.haptic(h) } }
}

/** [onClick] with a light tap first: every button and row that isn't a tick, a switch or a choice. */
@Composable
fun tapped(onClick: () -> Unit): () -> Unit {
    val haptic = rememberHaptic()
    val current = androidx.compose.runtime.rememberUpdatedState(onClick)
    return remember(haptic) { { haptic(Haptic.TAP); current.value() } }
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
