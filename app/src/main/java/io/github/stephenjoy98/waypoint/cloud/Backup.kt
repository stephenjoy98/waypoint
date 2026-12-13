package io.github.stephenjoy98.waypoint.cloud

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.progress.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Backs progress up to Firestore under users/{uid}/progress/{packId} (only the owner can read or write it, see
 * firestore.rules): j = the game's marks as JSON (item key → time ticked off, negative once un-ticked), u = when it
 * was written. A backup merges both ways, item by item, keeping the newer change, so phones signed in to the same
 * account end up with the same progress. A few thousand items take a few tens of KB.
 */
object Backup {
    private val mutex = Mutex()

    private fun user() = FirebaseAuth.getInstance().currentUser ?: error("Not signed in")
    private fun progressRef(): CollectionReference =
        FirebaseFirestore.getInstance().collection("users").document(user().uid).collection("progress")

    /** What a backup did: items brought from the backup to the phone, and games written to the backup. */
    data class Summary(val toPhone: Int, val toBackup: Int) {
        val nothing get() = toPhone == 0 && toBackup == 0
    }

    private suspend fun remote(): Map<String, Map<String, Long>> =
        progressRef().get().await().documents.associate { d ->
            val marks = d.getString("j")?.let { j ->
                runCatching { Progress.fromJson(JSONObject().put(d.id, JSONObject(j)))[d.id] }.getOrNull()
            }
            d.id to marks.orEmpty()
        }

    suspend fun backUp(): Summary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cloud = remote()
            val toPhone = Progress.merge(cloud)
            var toBackup = 0
            val now = System.currentTimeMillis()
            for ((pack, marks) in Progress.marks.value) {
                if (marks.isEmpty() || cloud[pack] == marks) continue
                val json = JSONObject().apply { marks.forEach { (k, v) -> put(k, v) } }.toString()
                progressRef().document(pack).set(mapOf("j" to json, "u" to now)).await()
                toBackup++
            }
            val all = Progress.marks.value
            Prefs.setBackupDone(now, all.values.sumOf { m -> m.count { it.value > 0 } }, all.values.sumOf { m -> m.size * 40L })
            Summary(toPhone, toBackup)
        }
    }

    /** What a restore would bring back: items ticked off in the backup but not on the phone, per game. */
    class Preview(val inBackup: Int, val newOnPhone: Map<String, Int>, val marks: Map<String, Map<String, Long>>) {
        val isEmpty get() = inBackup == 0
        val total get() = newOnPhone.values.sum()
    }

    suspend fun preview(): Preview = withContext(Dispatchers.IO) {
        val cloud = remote()
        val local = Progress.marks.value
        val merged = Progress.mergeMaps(local, cloud)
        val newOnPhone = merged.mapValues { (pack, m) ->
            m.count { (k, v) -> v > 0 && (local[pack]?.get(k) ?: 0L) <= 0 }
        }.filterValues { it > 0 }
        Preview(cloud.values.sumOf { m -> m.count { it.value > 0 } }, newOnPhone, cloud)
    }

    /** Brings the backup's newer changes to the phone; returns how many items were ticked off by it. */
    suspend fun restore(preview: Preview): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            Progress.merge(preview.marks)
            preview.total
        }
    }
}
