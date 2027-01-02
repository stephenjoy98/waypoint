package io.github.stephenjoy98.waypoint.debug

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import io.github.stephenjoy98.common.drive.DriveBackup
import io.github.stephenjoy98.common.drive.DriveFolder
import io.github.stephenjoy98.common.settings.BackupPage
import io.github.stephenjoy98.common.settings.DrivePart
import io.github.stephenjoy98.common.settings.PhoneStorage
import io.github.stephenjoy98.common.settings.StoragePart
import io.github.stephenjoy98.common.settings.rememberBackupWork
import io.github.stephenjoy98.waypoint.ui.SettingsPage
import io.github.stephenjoy98.waypoint.ui.WaypointTheme

/**
 * Debug builds only: the Backup page as a signed-in person with the backup in [EXTRA_STATE] (OLD, NOWHERE, DRIVE, FULL, NOT_ALLOWED)
 * sees it, with made-up numbers, for the emulator's pictures: it has no Google account. Its Drive is nowhere (nothing is sent), so the
 * Google storage says it can't be asked; the buttons do nothing.
 * `adb shell am start -n io.github.stephenjoy98.waypoint/.debug.DrivePreviewActivity --es state OLD`
 */
class DrivePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val state = intent.getStringExtra(EXTRA_STATE) ?: "OLD"
        val who = "preview-$state"
        val place = when (state) { "FULL", "NOT_ALLOWED" -> "DRIVE"; else -> state }
        getSharedPreferences("app_common_drive", Context.MODE_PRIVATE).edit()
            .putString("place:$who", place).putBoolean("later:$who", false).putLong("old:$who", if (state == "DRIVE") 48_000 else 0)
            .putString("problem:$who", state.takeIf { it == "FULL" || it == "NOT_ALLOWED" })
            .commit()
        val backup = DriveBackup(this, DriveFolder { "none" }.apply { address = "http://127.0.0.1:9" }).apply { account(who) }
        setContent {
            WaypointTheme {
                val snackbar = remember { SnackbarHostState() }
                val work = rememberBackupWork(snackbar)
                SettingsPage("Backup", { finish() }, snackbar) {
                    BackupPage(
                        "Waypoint", work, true, "you@gmail.com", signIn = {},
                        last = System.currentTimeMillis() - 3_600_000, held = "312 items ticked off", onBackUp = {}, onRestore = {},
                        automatic = true, onAutomatic = {}, everyHours = 24, onEveryHours = {},
                        phone = remember { PhoneStorage.measure(this@DrivePreviewActivity, listOf(StoragePart("Your progress", 64_000))) },
                        cloud = listOf(StoragePart("Backup", 48_000)),
                        drive = DrivePart(backup, "Your progress is", onMove = {}, onAllow = {}, onDeleteOld = {}),
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_STATE = "state"
    }
}
