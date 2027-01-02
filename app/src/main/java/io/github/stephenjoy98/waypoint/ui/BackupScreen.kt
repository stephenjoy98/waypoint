package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.BackupPage
import io.github.stephenjoy98.common.settings.DrivePart
import io.github.stephenjoy98.waypoint.cloud.DriveAccess
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import io.github.stephenjoy98.common.settings.PhoneStorage
import io.github.stephenjoy98.common.settings.SignInRow
import io.github.stephenjoy98.common.settings.StoragePart
import io.github.stephenjoy98.common.settings.rememberBackupWork
import io.github.stephenjoy98.waypoint.cloud.Account
import io.github.stephenjoy98.waypoint.cloud.Backup
import io.github.stephenjoy98.waypoint.cloud.FirebaseGate
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backing progress up and restoring: app-common's page, the same in every app. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val work = rememberBackupWork(snackbar)
    val possible = remember { FirebaseGate.isConfigured(context) }
    val user by Account.user.collectAsStateWithLifecycle()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val count by Prefs.backupCount.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val every by Prefs.backupEveryHours.collectAsStateWithLifecycle()
    val cloud by Prefs.cloudBytes.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Backup.Preview?>(null) }
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val phone by produceState<PhoneStorage?>(null, marks) {
        value = withContext(Dispatchers.IO) {
            val files = context.filesDir
            PhoneStorage.measure(
                context, listOf(StoragePart("Your progress", File(files, "progress.json").length())), cache = "Map and picture cache",
                // MapLibre keeps the map tiles you've looked at here.
                cached = listOf("mbgl-offline.db", "mbgl-offline.db-wal", "mbgl-offline.db-shm", "mbgl-offline.db-journal").map { File(files, it) },
            )
        }
    }

    val scope = rememberCoroutineScope()
    val backUpNow: () -> Unit = {
        work.start("Backing up…", "Backup failed") {
            val did = Backup.backUp()
            when {
                did.needsDrive -> "Allow Google Drive first"
                did.nothing -> "Already up to date"
                did.toPhone > 0 -> "Backed up, and brought ${did.toPhone} newer changes from your backup"
                else -> if (did.toBackup == 1) "Backed up 1 game" else "Backed up ${did.toBackup} games"
            }
        }
    }
    val tell: (String) -> Unit = { message -> scope.launch { snackbar.showSnackbar(message) } }
    // Google's own question for the app's folder in their Drive; then the move, or the first backup.
    val askToMove = DriveAccess.rememberAsk(onAllowed = { Backup.move() }, onError = tell)
    val askToAllow = DriveAccess.rememberAsk(onAllowed = { Backup.drive.allowed(); backUpNow() }, onError = tell)
    val drive = remember(possible) {
        if (!possible) null else DrivePart(
            Backup.drive, "Your progress is",
            onMove = askToMove, onAllow = askToAllow,
            onDeleteOld = { Backup.deleteOld() },
        )
    }

    SettingsPage("Backup", onBack, snackbar) {
        BackupPage(
            "Waypoint", work, user != null, user?.email,
            signIn = { SignInRow(possible, "To back up, and have your progress on every phone", snackbar, { Account.signIn(it) }) { Backup.signedIn(); SyncWorker.runNow(context, changed = true) } },
            last = last, held = if (count == 1) "1 item ticked off" else "$count items ticked off",
            onBackUp = backUpNow,
            onRestore = {
                work.start("Checking your backup…", "Couldn't read your backup") {
                    val held = Backup.preview()
                    if (held.isEmpty) "There's nothing in your backup yet" else { haptic(Haptic.WARNING); preview = held; null }
                }
            },
            automatic = auto, onAutomatic = Prefs::setAutoBackup,
            everyHours = every, onEveryHours = { Prefs.setBackupEveryHours(it); SyncWorker.schedule(context) },
            phone = phone, cloud = listOf(StoragePart("Backup", cloud)),
            drive = drive,
        )
    }

    preview?.let { p ->
        WideAlertDialog(
            onDismiss = { preview = null },
            title = "Restore from backup?",
            text = {
                val names = p.newOnPhone.entries.joinToString(", ") { (pack, n) ->
                    "$n in ${runCatching { Packs.get(context, pack).short }.getOrDefault(pack)}"
                }
                Text(
                    if (p.total == 0) "Your backup has ${p.inBackup} items ticked off, and this phone already has all of them."
                    else "Your backup has ${p.inBackup} items ticked off. ${p.total} of them aren't ticked off on this phone " +
                        "($names) and will be. Anything newer on this phone stays as it is.",
                )
            },
            confirm = {
                TextButton(enabled = p.total > 0, onClick = tapped {
                    preview = null
                    work.start("Restoring…", "Restore failed") {
                        val n = Backup.restore(p)
                        if (n == 1) "Restored 1 item" else "Restored $n items"
                    }
                }) { Text("Restore") }
            },
            dismiss = { TextButton(onClick = tapped { preview = null }) { Text("Cancel") } },
        )
    }
}

/**
 * Google's question for Drive, right after somebody signs in (owner, 2027-01-02: "make this switch automatic"), wherever they signed
 * in: it lives at the activity's root, as the Settings page is left as soon as sign-in ends. If Google already allows it, nothing is
 * asked. "No" leaves it to the Backup page's card.
 */
@Composable
fun DriveAskAfterSignIn() {
    val context = LocalContext.current
    if (!remember { FirebaseGate.isConfigured(context) }) return
    val scope = rememberCoroutineScope()
    val ask by Backup.askDrive.collectAsStateWithLifecycle()
    val askNow = DriveAccess.rememberAsk(
        onAllowed = { scope.launch { Backup.afterAllowed(); SyncWorker.runNow(context, changed = true) } },
        onError = {},
    )
    androidx.compose.runtime.LaunchedEffect(ask) {
        if (ask) { Backup.askedDrive(); askNow() }
    }
}
