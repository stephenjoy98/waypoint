package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

// The haptics engine itself (kinds, patterns, rememberHaptic, tapped, the Vibration setting) is app-common's
// haptics package; these tick progress with the right one.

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
