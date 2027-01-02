package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.localization.LocalizationTiles
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.common.settings.AccountPage
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.waypoint.BuildConfig
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.cloud.Account
import io.github.stephenjoy98.waypoint.cloud.Backup
import io.github.stephenjoy98.waypoint.cloud.FirebaseGate
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.data.ThemeMode
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings: a short list of sections, each with a page of its own. app-common's [SettingsTree] decides their order. */
@Composable
fun SettingsScreen(open: (Page) -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val user by Account.user.collectAsStateWithLifecycle()
    val possible = remember { FirebaseGate.isConfigured(context) }
    val showCollected by Prefs.showCollected.collectAsStateWithLifecycle()
    PageScaffold("Settings", onBack = {}, snackbar = snackbar, navIcon = {}) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SettingsTree(
                "Waypoint", BuildConfig.VERSION_NAME, updateStatus(), updateWaiting(),
                onLook = { open(Page.Look) }, onUpdates = { open(Page.Updates) }, onAbout = { open(Page.About) },
                onLocalization = { open(Page.Localization) },
                account = {
                    val u = user
                    if (u != null) SignedInRow(u.displayName, u.email, u.photoUrl?.toString(), "Backup") { open(Page.Account) }
                    else SignInRow(possible, "To back up, and have your progress on every phone", snackbar, { Account.signIn(it) }) {
                        Backup.signedIn()
                        SyncWorker.runNow(context, changed = true)
                        open(Page.Account)
                    }
                },
            ) {
                group {
                    section(R.drawable.ic_map, "Map", if (showCollected) "Found items shown" else "Found items hidden") { open(Page.MapSettings) }
                    section(R.drawable.ic_check_circle, "Your progress", "Save to a file, import, start again") { open(Page.Progress) }
                }
            }
            Spacer(Modifier.height(24.dp + LocalDockInset.current))
        }
    }
}

/** A page inside Settings: a title, a back arrow and tiles that scroll. */
@Composable
fun SettingsPage(title: String, onBack: () -> Unit, snackbar: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit) =
    PageScaffold(title, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), content = content)
    }

/** Localization: app-common's page, the same in every app (the date format, and sharing it with my other apps). */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) {
    LocalizationTiles("Waypoint")
}

/** Look and feel: app-common's tiles, the same in every app. */
@Composable
fun LookScreen(onBack: () -> Unit) = SettingsPage("Look and feel", onBack) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val wallpaper by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        lookTiles(
            ThemeOption.valueOf(theme.name), { Prefs.setTheme(ThemeMode.valueOf(it.name)) },
            wallpaper, Prefs::setDynamicColor, expressive, Prefs::setExpressive,
        )
    }
}

/** The account: who's signed in, and all that comes with it. app-common's page, the same in every app. */
@Composable
fun AccountScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = Account.user.collectAsStateWithLifecycle().value
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    // Signed out, here or elsewhere.
    LaunchedEffect(user == null) { if (user == null) onBack() }
    SettingsPage("", onBack) {
        if (user != null) AccountPage(
            true, user.displayName, user.email, user.photoUrl?.toString(), last, onBackup = { open(Page.Backup) },
            stays = "Your progress stays on this phone", onSignOut = { scope.launch { Account.signOut(context) } },
            drive = if (FirebaseGate.isConfigured(context)) Backup.drive else null,
        )
    }
}

/** Settings › Map. */
@Composable
fun MapSettingsScreen(onBack: () -> Unit) = SettingsPage("Map", onBack) {
    val showCollected by Prefs.showCollected.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        tile {
            SettingRow(
                R.drawable.ic_visibility, "Show found items", "Greyed out with a tick, instead of hidden",
                checked = showCollected, onChecked = Prefs::setShowCollected,
            )
        }
    }
}

/** Settings › Your progress: to a file and back, and starting the current game again. */
@Composable
fun ProgressScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val packId by Prefs.pack.collectAsStateWithLifecycle()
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
            }.onSuccess { Haptics.play(Haptic.CONFIRM); snackbar.showSnackbar("Progress saved to a file") }
                .onFailure { Haptics.play(Haptic.REJECT); snackbar.showSnackbar("Couldn't save the file: ${it.message}") }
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
                .onFailure { Haptics.play(Haptic.REJECT); snackbar.showSnackbar("Couldn't read that file: ${it.message}") }
        }
    }

    SettingsPage("Your progress", onBack, snackbar) {
        SettingsGroup(null) {
            tile {
                SettingRow(
                    R.drawable.ic_file_upload, "Save progress to a file", "Every game, as a file you can keep or move",
                    onClick = { export.launch("waypoint-progress-${LocalDate.now()}.json") },
                )
            }
            tile {
                SettingRow(
                    R.drawable.ic_file_download, "Import progress",
                    "From a Waypoint file, or GTAVIMap's \"Export storage\" file",
                    onClick = { import.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
            }
            tile {
                SettingRow(
                    R.drawable.ic_restore, "Start ${pack.short} again", "Un-tick everything in ${pack.name}",
                    feel = Haptic.WARNING,
                    onClick = { confirmReset = true },
                )
            }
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
