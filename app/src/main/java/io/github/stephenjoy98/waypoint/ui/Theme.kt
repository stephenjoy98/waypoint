package io.github.stephenjoy98.waypoint.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.theme.AppTheme
import io.github.stephenjoy98.common.winter.ProvideSnow
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.data.ThemeMode

// The theme itself (colours, type, shapes, motion) lives in app-common's AppTheme, shared by every app by
// @stephenjoy98; this file only feeds it Waypoint's own settings.

/** Whether Waypoint is dark right now: Settings › Look and feel › Theme, with System following the phone. */
@Composable
fun isDarkTheme(): Boolean {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    return when (theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

/**
 * Waypoint's theme: app-common's [AppTheme] with the "Colours from wallpaper" and "Material expressive" switches, and
 * app-common's winter snow when Settings → Look and feel → Winter is on.
 */
@Composable
fun WaypointTheme(dark: Boolean = isDarkTheme(), content: @Composable () -> Unit) {
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    AppTheme(dark = dark, dynamicColor = dynamic, expressive = expressive) { ProvideSnow(content) }
}
