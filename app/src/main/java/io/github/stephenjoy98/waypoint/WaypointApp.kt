package io.github.stephenjoy98.waypoint

import io.github.stephenjoy98.common.localization.Localization
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.stephenjoy98.waypoint.cloud.Account
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.DataWorker
import io.github.stephenjoy98.waypoint.pack.PackData
import io.github.stephenjoy98.waypoint.progress.Progress
import io.github.stephenjoy98.waypoint.update.UpdateWorker
import io.github.stephenjoy98.waypoint.update.Updater

class WaypointApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        // Settings › Localization (app-common): the date format, shared with my other apps if they say so.
        Localization.init(getSharedPreferences("waypoint", MODE_PRIVATE))
        Progress.init(this)
        PackData.init(this)
        // A damaged download was dropped: look for the collectibles again as the app opens, not half a day later.
        if (PackData.droppedIncomplete) Prefs.dataCheckedAt = 0L
        Account.init(this)
        // Something ticked off is backed up soon after (when signed in and automatic backup is on).
        Progress.onChanged = { SyncWorker.runNow(this, changed = true) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Updater.CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A new version of Waypoint is available or ready to install"
            },
        )
        UpdateWorker.schedule(this)
        SyncWorker.schedule(this)
        DataWorker.schedule(this)
    }
}
