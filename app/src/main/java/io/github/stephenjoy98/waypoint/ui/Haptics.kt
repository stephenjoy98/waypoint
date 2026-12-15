package io.github.stephenjoy98.waypoint.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

/** The kinds of buzz the app gives, each mapped to the closest Android haptic the phone has. */
enum class Haptic {
    /** Ticked something off, or switched a setting on. */
    ON,
    /** Un-ticked something, or switched a setting off. */
    OFF,
    /** The last one of a collection is found. */
    DONE,
    /** Something big went through: tick all, a backup, a restore, a new game. */
    CONFIRM,
    /** Something big was undone or failed: un-tick all, start again, a failed backup. */
    REJECT,
    /** A light tap: a pin opened on the map. */
    TAP,
    /** A choice among several: a chip, a map layer. */
    SELECT,
}

/**
 * Plays [h] on this view, unless Settings → Vibration is off. Android also skips it when the phone's own touch
 * feedback is off, so nobody is buzzed against their wishes. Newer haptics (Android 11's confirm and reject,
 * Android 14's toggles) fall back to older ones on older phones.
 */
fun View.haptic(h: Haptic) {
    if (!Prefs.haptics.value) return
    val sdk = Build.VERSION.SDK_INT
    val constant = when (h) {
        Haptic.ON -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CONTEXT_CLICK
        Haptic.OFF -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
        Haptic.DONE, Haptic.CONFIRM -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        Haptic.REJECT -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        Haptic.TAP -> HapticFeedbackConstants.CONTEXT_CLICK
        Haptic.SELECT -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
    }
    performHapticFeedback(constant)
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
 * Ticks [keys] of [pack] on or off and buzzes: [Haptic.ON] or [Haptic.OFF], or [Haptic.DONE] when this finds the
 * last one of the collection [collectionId] (the item's).
 */
fun mark(pack: MapPack, keys: Collection<String>, on: Boolean, collectionId: String?, haptic: (Haptic) -> Unit) {
    val col = collectionId?.let(pack::collection)
    val wasDone = col != null && col.found(Progress.collected(Progress.marks.value, pack.id)) == col.total
    Progress.setAll(pack.id, keys, on)
    val nowDone = col != null && col.found(Progress.collected(Progress.marks.value, pack.id)) == col.total
    haptic(
        when {
            !on -> Haptic.OFF
            nowDone && !wasDone -> Haptic.DONE
            else -> Haptic.ON
        },
    )
}
