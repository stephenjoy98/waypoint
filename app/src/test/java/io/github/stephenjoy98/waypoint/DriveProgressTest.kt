package io.github.stephenjoy98.waypoint

import io.github.stephenjoy98.common.drive.DriveBackup
import io.github.stephenjoy98.common.drive.DriveFile
import io.github.stephenjoy98.common.drive.DriveFiles
import io.github.stephenjoy98.waypoint.cloud.DriveProgress
import io.github.stephenjoy98.waypoint.progress.Progress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** The backup in Google Drive, with a folder held in memory: nothing here reaches Drive or Firestore. */
class DriveProgressTest {
    /** The app's folder in Drive as [DriveProgress] sees it. Two files may have one name, as in Drive. */
    private class Folder : DriveFiles {
        val held = linkedMapOf<String, Pair<String, ByteArray>>()
        var next = 1
        /** Writes that still work before one fails, as when the connection drops in the middle of a move. */
        var writesLeft = Int.MAX_VALUE
        /** What a file reads back as, when Drive kept something else. */
        var spoil: ((String) -> ByteArray?)? = null
        val deleted = mutableListOf<String>()
        var writes = 0

        fun put(name: String, text: String) { held["f${next++}"] = name to text.toByteArray() }
        fun names() = held.values.map { it.first }.sorted()
        fun text(name: String) = held.values.single { it.first == name }.second.decodeToString()

        override suspend fun files() = held.map { (id, f) -> DriveFile(id, f.first, f.second.size.toLong(), null, "", emptyMap()) }
        override suspend fun read(file: DriveFile) = spoil?.invoke(file.name) ?: held.getValue(file.id).second
        override suspend fun write(name: String, bytes: ByteArray, replaces: DriveFile?, properties: Map<String, String>): DriveFile {
            if (writesLeft-- <= 0) throw IOException("No answer from Google Drive")
            writes++
            val id = replaces?.id ?: "f${next++}"
            held[id] = name to bytes
            return DriveFile(id, name, bytes.size.toLong(), null, "", emptyMap())
        }
        override suspend fun delete(file: DriveFile) { held.remove(file.id); deleted += file.id }
    }

    private val folder = Folder()
    private val drive = DriveProgress(folder) { it in setOf("gta6", "gta5", "gta4") }

    /** What Backup.move does, without Firestore's and the phone's files: merge the three, write every game, read it back. */
    private fun move(firestore: Map<String, Map<String, Long>>, phone: Map<String, Map<String, Long>>): Map<String, Map<String, Long>> = runBlocking {
        val held = drive.read()
        val written = Progress.mergeMaps(phone, Progress.mergeMaps(firestore, held.marks)).filterValues { it.isNotEmpty() }
        drive.write(written, held, all = true)
        drive.check(written)
        written
    }

    @Test fun aMoveWritesWhatFirestoreDriveAndThePhoneHold() {
        folder.put("gta6.json", """{"a":5,"b":-9}""")
        val written = move(
            firestore = mapOf("gta6" to mapOf("b" to 3L, "c" to 4L), "gta5" to mapOf("x" to 1L)),
            phone = mapOf("gta6" to mapOf("a" to 2L, "d" to 8L), "gta4" to emptyMap()),
        )
        // The newer change wins for every item: a's tick (5) over the phone's (2), b's un-tick (-9) over Firestore's tick (3).
        assertEquals(mapOf("a" to 5L, "b" to -9L, "c" to 4L, "d" to 8L), written["gta6"])
        assertEquals(mapOf("x" to 1L), written["gta5"])
        // A game with no marks gets no file; the one that was there is written over, not added to.
        assertEquals(listOf("gta5.json", "gta6.json"), folder.names())
    }

    @Test fun twoFilesWithOneNameAreMergedIntoOne() = runBlocking {
        folder.put("gta6.json", """{"a":5}""")
        folder.put("gta6.json", """{"a":-7,"b":2}""")
        val held = drive.read()
        assertEquals(mapOf("a" to -7L, "b" to 2L), held.marks["gta6"])
        drive.write(held.marks, held)
        assertEquals(listOf("gta6.json"), folder.names())
        assertEquals(mapOf("a" to -7L, "b" to 2L), DriveProgress.parse("gta6", folder.text("gta6.json").toByteArray()))
        assertEquals(1, folder.deleted.size)
    }

    @Test fun movedAndUnknownNamesAreLeftAlone() = runBlocking {
        folder.put(DriveBackup.MOVED, "1")
        folder.put("gta9.json", """{"z":1}""")
        folder.put("notes.txt", "hello")
        folder.put("gta5.json", """{"x":1}""")
        val held = drive.read()
        assertEquals(setOf("gta5"), held.marks.keys)
        drive.write(mapOf("gta5" to mapOf("x" to 1L, "y" to 2L)), held)
        assertEquals(listOf("gta5.json", "gta9.json", DriveBackup.MOVED, "notes.txt").sorted(), folder.names())
        assertTrue(folder.deleted.isEmpty())
    }

    @Test fun aBackupSkipsGamesThatHaveNotChanged() = runBlocking {
        folder.put("gta6.json", """{"a":5}""")
        val held = drive.read()
        val written = drive.write(mapOf("gta6" to mapOf("a" to 5L), "gta5" to mapOf("x" to 1L)), held)
        assertEquals(setOf("gta5"), written)
        assertEquals(1, folder.writes)
    }

    @Test fun aMoveCutOffHalfWayCanBeStartedAgain() {
        val firestore = mapOf("gta6" to mapOf("a" to 1L), "gta5" to mapOf("x" to 1L), "gta4" to mapOf("n" to 1L))
        folder.writesLeft = 1
        assertThrows(IOException::class.java) { move(firestore, emptyMap()) }
        // One game got there; Firestore is untouched, so starting again brings the rest, with nothing twice.
        assertEquals(1, folder.names().size)
        folder.writesLeft = Int.MAX_VALUE
        val written = move(firestore, emptyMap())
        assertEquals(firestore, written)
        assertEquals(listOf("gta4.json", "gta5.json", "gta6.json"), folder.names())
    }

    @Test fun aCheckFailsWhenDriveKeptSomethingElse() {
        folder.spoil = { name -> if (name == "gta5.json") """{"x":2}""".toByteArray() else null }
        val e = assertThrows(IOException::class.java) { move(mapOf("gta5" to mapOf("x" to 1L)), emptyMap()) }
        assertTrue(e.message!!.contains("gta5.json"))
    }

    @Test fun aCheckFailsWhenAFileIsMissing() = runBlocking {
        val written = mapOf("gta6" to mapOf("a" to 1L))
        val e = try { drive.check(written); null } catch (e: IOException) { e }
        assertTrue(e?.message.orEmpty().contains("missing"))
        assertFalse(folder.names().contains("gta6.json"))
    }

    @Test fun aFileThatCanNotBeReadCountsAsEmpty() {
        assertEquals(emptyMap<String, Long>(), DriveProgress.parse("gta6", "<html>Sign in to the Wi-Fi</html>".toByteArray()))
    }
}
