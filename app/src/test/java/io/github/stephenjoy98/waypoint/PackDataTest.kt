package io.github.stephenjoy98.waypoint

import io.github.stephenjoy98.waypoint.pack.PackData
import io.github.stephenjoy98.waypoint.pack.PackData.Manifest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Newer collectibles from the data branch: only what changed is downloaded, and nothing bad is ever kept. */
class PackDataTest {
    private val assets = File("src/main/assets")
    private val bundled = Manifest.parse(File(assets, "packs/manifest.json").readText())
    private fun readBundled(path: String) = File(assets, path).readText()

    private fun manifestJson(m: Manifest) = JSONObject().put("schema", m.schema).put("version", m.version).put(
        "files", JSONObject().apply { m.files.forEach { (p, sha) -> put(p, JSONObject().put("sha256", sha).put("size", m.sizes[p] ?: 0)) } },
    ).toString()

    /** The bundled set with GTA V's pack replaced by [bytes], at [version]. */
    private fun changed(bytes: ByteArray, version: Long) = Manifest(
        PackData.SCHEMA, version, bundled.files + ("packs/gta5/pack.json" to PackData.sha256(bytes)),
        mapOf("packs/gta5/pack.json" to bytes.size.toLong()),
    )

    private val newGta5 = readBundled("packs/gta5/pack.json").replaceFirst("\"name\":\"", "\"name\":\"Updated ").toByteArray()

    @Test
    fun downloadsOnlyWhatChanged() {
        val root = Files.createTempDirectory("packdata").toFile()
        val remote = changed(newGta5, bundled.version + 1)
        val fetched = mutableListOf<String>()
        val progress = mutableListOf<Float>()
        val (dir, n) = PackData.install(
            remote, bundled, null, root,
            fetch = { path, onBytes -> fetched += path; onBytes(newGta5.size.toLong()); newGta5 },
            readBundled = ::readBundled, manifestBytes = { manifestJson(remote).toByteArray() }, onProgress = { progress += it },
        )
        assertEquals(listOf("packs/gta5/pack.json"), fetched)
        assertEquals(1, n)
        assertEquals(File(root, remote.version.toString()), dir)
        assertTrue(File(dir, "packs/gta5/pack.json").readBytes().contentEquals(newGta5))
        // What matches the APK isn't kept twice.
        assertFalse(File(dir, "packs/gta6/pack.json").exists())
        assertEquals(remote.version, Manifest.parse(File(dir, "manifest.json").readText()).version)
        assertEquals(listOf(0f, 1f), progress)

        // The next set copies what it already has instead of downloading it again.
        val next = Manifest(remote.schema, remote.version + 1, remote.files, remote.sizes)
        val (dir2, n2) = PackData.install(
            next, bundled, dir to remote, root,
            fetch = { path, _ -> fail("downloaded $path again"); ByteArray(0) },
            readBundled = ::readBundled, manifestBytes = { manifestJson(next).toByteArray() },
        )
        assertEquals(0, n2)
        assertTrue(File(dir2, "packs/gta5/pack.json").readBytes().contentEquals(newGta5))
    }

    @Test
    fun keepsNothingThatDoesNotCheckOut() {
        val root = Files.createTempDirectory("packdata").toFile()
        // A file that doesn't match its checksum (cut short, or changed on the way).
        val remote = changed(newGta5, bundled.version + 1)
        runCatching {
            PackData.install(remote, bundled, null, root, fetch = { _, _ -> newGta5.copyOf(100) }, readBundled = ::readBundled,
                manifestBytes = { manifestJson(remote).toByteArray() })
        }.onSuccess { fail("kept a file with the wrong checksum") }
        assertFalse(File(root, remote.version.toString()).exists())
        // A pack that doesn't read, however well it matches its checksum.
        val broken = "{\"id\":\"gta5\"}".toByteArray()
        val bad = changed(broken, bundled.version + 2)
        runCatching {
            PackData.install(bad, bundled, null, root, fetch = { _, _ -> broken }, readBundled = ::readBundled,
                manifestBytes = { manifestJson(bad).toByteArray() })
        }.onSuccess { fail("kept a pack that doesn't read") }
        assertFalse(File(root, bad.version.toString()).exists())
    }

    /** Two checks at once (the daily one and the one on opening): the first to finish tidied away the other's files. */
    @Test
    fun keepsNoSetWithFilesMissing() {
        val root = Files.createTempDirectory("packdata").toFile()
        val remote = changed(newGta5, bundled.version + 1)
        runCatching {
            PackData.install(remote, bundled, null, root, fetch = { _, _ -> newGta5 }, readBundled = ::readBundled,
                manifestBytes = {
                    File(root, "${remote.version}.part").deleteRecursively()
                    manifestJson(remote).toByteArray()
                })
        }.onSuccess { fail("kept a set without its files") }
        assertFalse(File(root, remote.version.toString()).exists())
    }

    /** A set left without its files by an older version isn't used, nor one whose file was cut short. */
    @Test
    fun knowsWhenFilesAreMissing() {
        val dir = Files.createTempDirectory("packdata").toFile()
        val remote = changed(newGta5, bundled.version + 1)
        assertFalse(PackData.complete(dir, remote, bundled))
        val file = File(dir, "packs/gta5/pack.json").apply { parentFile!!.mkdirs() }
        file.writeBytes(newGta5.copyOf(100))
        assertFalse(PackData.complete(dir, remote, bundled))
        file.writeBytes(newGta5)
        assertTrue(PackData.complete(dir, remote, bundled))
    }
}
