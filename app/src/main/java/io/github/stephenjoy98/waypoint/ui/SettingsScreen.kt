package io.github.stephenjoy98.waypoint.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.BuildConfig
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.cloud.Account
import io.github.stephenjoy98.waypoint.cloud.FirebaseGate
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.data.ThemeMode
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.common.theme.dynamicColorSupported
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** The Settings tab: Gmail-style tiles from app-common, grouped Look / Map / Your progress / App. */
@Composable
fun SettingsScreen(open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    val showCollected by Prefs.showCollected.collectAsStateWithLifecycle()
    val haptics by Prefs.haptics.collectAsStateWithLifecycle()
    val hapticsTried by Prefs.hapticsTried.collectAsStateWithLifecycle()
    val haptic = rememberHaptic()
    val packId by Prefs.pack.collectAsStateWithLifecycle()
    val user by Account.user.collectAsStateWithLifecycle()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf<Progress.Imported?>(null) }
    val pack = remember(packId) { Packs.get(context, packId) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(Progress.exportJson().toByteArray()) }
                }
            }.onSuccess { snackbar.showSnackbar("Progress saved to a file") }
                .onFailure { snackbar.showSnackbar("Couldn't save the file: ${it.message}") }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    val gta6 = Packs.get(context, "gta6")
                    Progress.parseImport(text, { key -> gta6.item(key)?.key ?: gta6.items.firstOrNull { it.key.endsWith(":$key") }?.key })
                }
            }.onSuccess { importing = it }
                .onFailure { snackbar.showSnackbar("Couldn't read that file: ${it.message}") }
        }
    }

    PageScaffold("Settings", onBack = {}, snackbar = snackbar, navIcon = {}) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SettingsGroup("Look") {
                tile {
                    Column {
                        SettingRow(R.drawable.ic_dark_mode, "Theme")
                        ThemeChoice(theme) { haptic(Haptic.SELECT); Prefs.setTheme(it) }
                    }
                }
                tile {
                    SettingRow(
                        R.drawable.ic_palette, "Colours from wallpaper",
                        if (dynamicColorSupported) "Match your phone's colours" else "Needs Android 12 or later",
                        checked = dynamic && dynamicColorSupported,
                        enabled = dynamicColorSupported,
                        onChecked = haptic.switch(Prefs::setDynamicColor),
                    )
                }
                tile {
                    SettingRow(
                        R.drawable.ic_auto_awesome, "Material expressive", "Rounder shapes, bolder type and springier motion",
                        checked = expressive, onChecked = haptic.switch(Prefs::setExpressive),
                    )
                }
            }
            SettingsGroup("Feel") {
                tile(highlight = !hapticsTried) {
                    SettingRow(
                        R.drawable.ic_touch_app, "Vibration", "A little buzz when you tick things off, tap a pin or switch a setting",
                        checked = haptics, new = !hapticsTried,
                        // Buzz after switching on, so the buzz itself shows it works; nothing after switching off.
                        onChecked = { Prefs.setHaptics(it); if (it) haptic(Haptic.ON) },
                    )
                }
            }
            SettingsGroup("Map") {
                tile {
                    SettingRow(
                        R.drawable.ic_visibility, "Show found items", "Greyed out with a tick, instead of hidden",
                        checked = showCollected, onChecked = haptic.switch(Prefs::setShowCollected),
                    )
                }
            }
            SettingsGroup("Your progress") {
                val backupText = when {
                    !FirebaseGate.isConfigured(context) -> "Not set up in this build"
                    user == null -> "Sign in with Google to back up"
                    last == 0L -> "Signed in · not backed up yet"
                    else -> "Backing up to ${user?.email ?: "your Google account"}"
                }
                tile { SettingRow(R.drawable.ic_backup, "Backup", backupText, onClick = tapped { open(Page.Backup) }) }
                tile {
                    SettingRow(
                        R.drawable.ic_file_upload, "Save progress to a file", "Every game, as a file you can keep or move",
                        onClick = tapped { export.launch("waypoint-progress-${LocalDate.now()}.json") },
                    )
                }
                tile {
                    SettingRow(
                        R.drawable.ic_file_download, "Import progress",
                        "From a Waypoint file, or GTAVIMap's \"Export storage\" file",
                        onClick = tapped { import.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    )
                }
                tile {
                    SettingRow(
                        R.drawable.ic_restore, "Start ${pack.short} again", "Un-tick everything in ${pack.name}",
                        onClick = tapped { confirmReset = true },
                    )
                }
            }
            SettingsGroup("App") {
                tile { SettingRow(R.drawable.ic_system_update, "Updates", updateStatus(), dot = updateWaiting(), onClick = tapped { open(Page.Updates) }) }
                tile {
                    SettingRow(
                        R.drawable.ic_info, "About Waypoint", "Version ${BuildConfig.VERSION_NAME}",
                        onClick = tapped { open(Page.About) },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmReset) {
        WideAlertDialog(
            onDismiss = { confirmReset = false },
            title = "Start ${pack.short} again?",
            text = { Text("Everything you've ticked off in ${pack.name} is un-ticked, on this phone and, at the next backup, in your backup.") },
            confirm = {
                TextButton(onClick = { haptic(Haptic.REJECT); Progress.reset(pack.id); confirmReset = false; SyncWorker.runNow(context, changed = true) }) {
                    Text("Start again")
                }
            },
            dismiss = { TextButton(onClick = tapped { confirmReset = false }) { Text("Cancel") } },
        )
    }
    importing?.let { imp ->
        WideAlertDialog(
            onDismiss = { importing = null },
            title = "Import progress?",
            text = {
                Text(
                    if (imp.count == 0) "There's nothing ticked off in that file that Waypoint knows."
                    else (if (imp.fromGtaviMap) "GTAVIMap's file has ${imp.count} GTA VI items ticked off. "
                    else "The file has ${imp.count} items ticked off. ") +
                        "They're added to what you have; nothing is un-ticked.",
                )
            },
            confirm = {
                TextButton(enabled = imp.count > 0, onClick = {
                    importing = null
                    val ticked = imp.marks.mapValues { (_, m) -> m.filterValues { it > 0 } }
                    var n = 0
                    for ((p, m) in ticked) {
                        val before = Progress.collected(Progress.marks.value, p).size
                        Progress.setAll(p, m.keys, true)
                        n += Progress.collected(Progress.marks.value, p).size - before
                    }
                    haptic(Haptic.CONFIRM)
                    scope.launch { snackbar.showSnackbar(if (n == 1) "Ticked off 1 item" else "Ticked off $n items") }
                }) { Text("Import") }
            },
            dismiss = { TextButton(onClick = tapped { importing = null }) { Text("Cancel") } },
        )
    }
}

/**
 * Light · Dark · System segmented buttons, in the same order in every app (Gmail's and Android's order), indented
 * under the Theme row's title inside its tile.
 */
@Composable
fun ThemeChoice(theme: ThemeMode, onPick: (ThemeMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 16.dp)) {
        val modes = listOf(ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark", ThemeMode.SYSTEM to "System")
        modes.forEachIndexed { i, (mode, label) ->
            SegmentedButton(
                selected = theme == mode,
                onClick = { onPick(mode) },
                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
            ) { Text(label) }
        }
    }
}
