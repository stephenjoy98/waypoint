package io.github.stephenjoy98.waypoint.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.ProgressHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.waypoint.pack.PackData
import io.github.stephenjoy98.waypoint.update.Updater

/**
 * Haptics for what downloads while the app is open with no bar of its own on screen (owner, 2026-12-18): READY when
 * an update has downloaded and its prompt appears (unless an update bar is on screen: it plays its own), and ticks that grow firmer as newer collectibles download
 * (app-common's ProgressHaptics), then REFRESHED when they're loaded into the app. The update's own bars tick where
 * they show (UpdatesScreen). Nothing plays while the app is in the background: the flows are only collected while
 * it's on screen.
 */
@Composable
fun BackgroundHaptics() {
    val haptic = rememberHaptic()
    val update by Updater.state.collectAsStateWithLifecycle()
    val ready = update is Updater.State.Ready
    val wasReady = remember { booleanArrayOf(ready) }
    LaunchedEffect(ready) {
        // The Updates page and the update sheet play it themselves (DownloadHaptics) when they're on screen.
        if (ready && !wasReady[0] && UpdateBars.shown == 0) haptic(Haptic.READY)
        wasReady[0] = ready
    }

    val data by PackData.progress.collectAsStateWithLifecycle()
    ProgressHaptics(data)
    val version by PackData.version.collectAsStateWithLifecycle()
    val seen = remember { longArrayOf(version) }
    LaunchedEffect(version) {
        if (version > seen[0]) haptic(Haptic.REFRESHED)
        seen[0] = version
    }
}
