package io.github.stephenjoy98.waypoint.cloud

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import io.github.stephenjoy98.common.drive.DriveBackup
import io.github.stephenjoy98.common.drive.DriveBackup.Place
import io.github.stephenjoy98.common.drive.DriveFolder
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Backs progress up, merging both ways item by item and keeping the newer change, so phones signed in to the same account end up with
 * the same progress. Where it goes is app-common's [DriveBackup]'s to say:
 * - [Place.DRIVE]: the person's own Google Drive, a file per game ([DriveProgress]);
 * - [Place.OLD]: Firestore, users/{uid}/progress/{packId} (only the owner can read or write it, see firestore.rules): j = the game's
 *   marks as JSON (item key → time ticked off, negative once un-ticked), u = when it was written. It stays there, untouched, after a
 *   move, until the person deletes it;
 * - [Place.NOWHERE]: nothing yet, as somebody new hasn't allowed Drive.
 * A few thousand items take a few tens of KB.
 */
object Backup {
    private val mutex = Mutex()
    private lateinit var app: Context

    /** Where the backup is, and the move. One for the app; [Account] tells it who's signed in. */
    lateinit var drive: DriveBackup
        private set

    fun init(context: Context) {
        if (::drive.isInitialized) return
        app = context.applicationContext
        // What the old place holds is asked of Firestore itself (see firestoreBytes).
        drive = DriveBackup(app, DriveFolder { refused -> DriveAccess.token(app, refused) }) { firestoreBytes() }
    }

    private fun user() = FirebaseAuth.getInstance().currentUser ?: error("Not signed in")
    private fun progressRef(): CollectionReference =
        FirebaseFirestore.getInstance().collection("users").document(user().uid).collection("progress")

    private fun driveProgress(folder: DriveFolder) = DriveProgress(folder) { id -> id in Packs.IDS }

    /**
     * What a backup did: items brought from the backup to the phone, and games written to the backup. [needsDrive]: nothing was backed
     * up because Google Drive has to be allowed first.
     */
    data class Summary(val toPhone: Int, val toBackup: Int, val needsDrive: Boolean = false) {
        val nothing get() = toPhone == 0 && toBackup == 0
    }

    /**
     * Firestore's backup, from the server itself: offline it throws instead of answering from its cache, where an old backup could
     * look empty.
     */
    private suspend fun firestore(): Map<String, Map<String, Long>> =
        progressRef().get(Source.SERVER).await().documents.associate { d ->
            d.id to DriveProgress.parse(d.id, d.getString("j").orEmpty().toByteArray())
        }

    /** About how many bytes the old backup takes in Firestore, 0 if it holds nothing. Throws when Firestore can't be reached. */
    private suspend fun firestoreBytes(): Long =
        progressRef().get(Source.SERVER).await().documents.sumOf { d -> (d.getString("j")?.length ?: 0) + d.id.length + 40L }

    /** Where the backup is now; [Place.UNKNOWN] if somebody else signed in meanwhile. */
    private suspend fun place(): Place = drive.find()

    suspend fun backUp(): Summary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val summary = when (place()) {
                Place.OLD -> {
                    val cloud = firestore()
                    val toPhone = Progress.merge(cloud)
                    var toBackup = 0
                    for ((pack, marks) in Progress.marks.value) {
                        if (marks.isEmpty() || cloud[pack] == marks) continue
                        val json = JSONObject().apply { marks.forEach { (k, v) -> put(k, v) } }.toString()
                        progressRef().document(pack).set(mapOf("j" to json, "u" to now)).await()
                        toBackup++
                    }
                    // Google already lets Waypoint into its Drive folder (a yes on another phone, or a move that was cut off): move
                    // without asking. It waits for this backup's lock, so it starts once this backup is done.
                    if (mayMoveQuietly()) move()
                    Summary(toPhone, toBackup)
                }
                Place.DRIVE -> drive.use(writing = true) { folder ->
                    val files = driveProgress(folder)
                    val held = files.read()
                    val toPhone = Progress.merge(held.marks)
                    Summary(toPhone, files.write(Progress.marks.value, held).size)
                }
                // Somebody new who hasn't allowed Drive yet: nothing to do until they do, and nothing wrong.
                Place.NOWHERE -> return@withContext Summary(0, 0, needsDrive = true)
                // Somebody else signed in meanwhile.
                Place.UNKNOWN -> return@withContext Summary(0, 0)
            }
            val all = Progress.marks.value
            Prefs.setBackupDone(now, all.values.sumOf { m -> m.count { it.value > 0 } }, all.values.sumOf { m -> m.size * 40L })
            summary
        }
    }

    /** What a restore would bring back: items ticked off in the backup but not on the phone, per game. */
    class Preview(val inBackup: Int, val newOnPhone: Map<String, Int>, val marks: Map<String, Map<String, Long>>) {
        val isEmpty get() = inBackup == 0
        val total get() = newOnPhone.values.sum()
    }

    suspend fun preview(): Preview = withContext(Dispatchers.IO) {
        val cloud = when (place()) {
            Place.OLD -> firestore()
            Place.DRIVE -> drive.use { driveProgress(it).read().marks }
            Place.NOWHERE, Place.UNKNOWN -> emptyMap()
        }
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

    /**
     * Moves the backup to Drive, once the person has allowed it: Firestore, Drive and the phone merged, every game written, then every
     * file read back and compared. Firestore isn't touched. [DriveBackup.move] holds the backup's lock all through, so no backup runs
     * in the middle of it (copy and check mustn't take it themselves: it isn't re-entrant).
     */
    fun move() {
        var written: Map<String, Map<String, Long>> = emptyMap()
        drive.move(
            lock = mutex,
            copy = { progress ->
                withContext(Dispatchers.IO) {
                    val cloud = firestore()
                    drive.use(writing = true) { folder ->
                        val files = driveProgress(folder)
                        val held = files.read()
                        Progress.merge(Progress.mergeMaps(cloud, held.marks))
                        written = Progress.marks.value.filterValues { it.isNotEmpty() }
                        files.write(written, held, all = true, progress = progress)
                    }
                }
            },
            check = { withContext(Dispatchers.IO) { drive.use { driveProgress(it).check(written) } } },
        )
    }

    /** True if Google gives a Drive token without asking, and no move is going on or has just failed (that one waits for a tap). */
    private suspend fun mayMoveQuietly(): Boolean {
        val s = drive.state.value
        if (s.moving != null || s.failed != null) return false
        return try {
            DriveAccess.token(app, null)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private val _askDrive = MutableStateFlow(false)

    /** True just after somebody signed in: Google's question for Drive comes next, without waiting for the Backup page. */
    val askDrive: StateFlow<Boolean> = _askDrive

    fun signedIn() { _askDrive.value = true }
    fun askedDrive() { _askDrive.value = false }

    /**
     * Google Drive was just allowed: the backup moves there if it's still in Firestore, or goes there from now on if there's none yet.
     * Left as it is if Firestore can't be reached: the Backup page's card is still there.
     */
    suspend fun afterAllowed() {
        val place = try { drive.find() } catch (e: CancellationException) { throw e } catch (e: Exception) { return }
        when (place) {
            Place.OLD -> move()
            Place.NOWHERE -> drive.allowed()
            Place.DRIVE, Place.UNKNOWN -> {}
        }
    }

    /** Deletes the old backup in Firestore, users/{uid}/progress only, once it's been moved. */
    suspend fun deleteOld() = withContext(Dispatchers.IO) {
        progressRef().get(Source.SERVER).await().documents.forEach { it.reference.delete().await() }
    }
}
