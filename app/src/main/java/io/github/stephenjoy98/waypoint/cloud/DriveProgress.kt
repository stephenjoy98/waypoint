package io.github.stephenjoy98.waypoint.cloud

import io.github.stephenjoy98.common.drive.DriveBackup
import io.github.stephenjoy98.common.drive.DriveFile
import io.github.stephenjoy98.common.drive.DriveFolder
import io.github.stephenjoy98.waypoint.progress.Progress
import org.json.JSONObject
import java.io.IOException

/** What [DriveProgress] needs of the app's folder in Google Drive: [DriveFolder] on a phone, an in-memory one in the tests. */
interface DriveFiles {
    suspend fun files(): List<DriveFile>
    suspend fun read(file: DriveFile): ByteArray
    suspend fun write(name: String, bytes: ByteArray, replaces: DriveFile?): DriveFile
    suspend fun delete(file: DriveFile)
}

/** The real folder. */
class FolderFiles(private val folder: DriveFolder) : DriveFiles {
    override suspend fun files() = folder.files()
    override suspend fun read(file: DriveFile) = folder.read(file)
    override suspend fun write(name: String, bytes: ByteArray, replaces: DriveFile?) = folder.write(name, bytes, replaces)
    override suspend fun delete(file: DriveFile) = folder.delete(file)
}

/**
 * Progress in the person's own Google Drive: a file per game, "<packId>.json", holding the game's marks as JSON (item key → time
 * ticked off, negative once un-ticked), the same as a Firestore document's `j`. A backup merges both ways, item by item, as with
 * Firestore. Drive may hold two files with one name (two phones writing at once): all of them are merged, one is written, the rest
 * deleted. [DriveBackup.MOVED] and names of games this app doesn't know are left alone. [knows] says which games it knows.
 */
class DriveProgress(private val drive: DriveFiles, private val knows: (String) -> Boolean) {
    /** What's in Drive: each game's marks, merged over its files, and the files themselves. */
    class Held(val marks: Map<String, Map<String, Long>>, val files: Map<String, List<DriveFile>>)

    suspend fun read(): Held {
        val files = drive.files()
            .filter { it.name != DriveBackup.MOVED && it.name.endsWith(SUFFIX) && knows(it.name.removeSuffix(SUFFIX)) }
            .groupBy { it.name.removeSuffix(SUFFIX) }
        var marks = emptyMap<String, Map<String, Long>>()
        for ((pack, list) in files) for (f in list) marks = Progress.mergeMaps(marks, mapOf(pack to parse(pack, drive.read(f))))
        return Held(marks, files)
    }

    /**
     * Writes [marks] for every game that has any, over the file that's there, deleting any second file of the same name. With [all]
     * false a game whose only file already holds the same marks is skipped. Returns the games written.
     */
    suspend fun write(marks: Map<String, Map<String, Long>>, held: Held, all: Boolean = false, progress: (Float) -> Unit = {}): Set<String> {
        val games = marks.filterValues { it.isNotEmpty() }
        val written = mutableSetOf<String>()
        games.entries.forEachIndexed { i, (pack, m) ->
            val there = held.files[pack].orEmpty()
            if (all || there.size != 1 || held.marks[pack] != m) {
                drive.write(pack + SUFFIX, bytes(m), there.firstOrNull())
                written += pack
            }
            there.drop(1).forEach { drive.delete(it) }
            progress((i + 1f) / games.size)
        }
        return written
    }

    /** Reads every game back and throws if one isn't exactly what was [written]. */
    suspend fun check(written: Map<String, Map<String, Long>>) {
        val back = read()
        for ((pack, m) in written.filterValues { it.isNotEmpty() }) {
            if (back.files[pack]?.size != 1) throw IOException("${pack + SUFFIX} is missing in Google Drive")
            if (back.marks[pack] != m) throw IOException("${pack + SUFFIX} in Google Drive isn't what was written")
        }
    }

    companion object {
        const val SUFFIX = ".json"

        fun bytes(marks: Map<String, Long>): ByteArray = JSONObject().apply { marks.forEach { (k, v) -> put(k, v) } }.toString().toByteArray()

        /** A file that can't be read counts as empty, as a Firestore document's does. */
        fun parse(pack: String, bytes: ByteArray): Map<String, Long> =
            runCatching { Progress.fromJson(JSONObject().put(pack, JSONObject(bytes.decodeToString())))[pack] }.getOrNull().orEmpty()
    }
}
