package io.github.stephenjoy98.waypoint.pack

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The collectibles data, kept up to date without updating the app. The packs bundled in the APK
 * (assets/packs, with their manifest.json) are the starting point; the "Collectible updates" workflow publishes newer
 * ones on the repository's `data` branch with a manifest of its own: a data version, the pack format (schema) and a
 * SHA-256 for every file. [refresh] downloads only the files whose checksum differs from what the app has, checks
 * each against its checksum and every pack by reading it, and only then switches to the new set (a folder under
 * filesDir, named by its version). Files that match the bundled ones aren't downloaded; they're read from the APK.
 *
 * A downloaded set is used only while it's newer than the bundled one, so an app update with newer packs wins, and
 * only if its schema is one this version reads ([SCHEMA]) and none of its files are missing ([complete]).
 */
object PackData {
    /** The pack format this version of the app reads (tools/data_manifest.py SCHEMA). */
    const val SCHEMA = 1
    private const val TAG = "PackData"
    const val MANIFEST_URL = "https://raw.githubusercontent.com/stephenjoy98/waypoint/data/packs/manifest.json"
    private const val BASE_URL = "https://raw.githubusercontent.com/stephenjoy98/waypoint/data/"

    class Manifest(val schema: Int, val version: Long, val files: Map<String, String>, val sizes: Map<String, Long> = emptyMap()) {
        companion object {
            fun parse(text: String): Manifest {
                val json = JSONObject(text)
                val files = json.getJSONObject("files")
                return Manifest(
                    json.getInt("schema"), json.getLong("version"),
                    files.keys().asSequence().associateWith { files.getJSONObject(it).getString("sha256") },
                    files.keys().asSequence().associateWith { files.getJSONObject(it).optLong("size") },
                )
            }
        }
    }

    private var bundled: Manifest? = null
    // The downloaded set in use: its folder and manifest, or null to read everything from the APK.
    private var active: Pair<File, Manifest>? = null
    // One refresh at a time: the daily check and the one on opening can start together, and the first to finish
    // tidies away every other folder, the other's half-made set included.
    private val refreshing = Mutex()
    private val _version = MutableStateFlow(0L)
    private val _progress = MutableStateFlow<Float?>(null)

    /** How far a download of newer collectibles has got (0..1), or null when none is under way. */
    val progress: StateFlow<Float?> = _progress

    /** The data version in use; it changes when newer collectibles have been downloaded (pages reload their pack). */
    val version: StateFlow<Long> = _version

    private fun root(context: Context) = File(context.filesDir, "packdata")

    /** True when [init] found a downloaded set with files missing and dropped it: worth downloading again soon. */
    var droppedIncomplete = false
        private set

    /** Reads the bundled manifest and picks up a downloaded set that's newer. Called once, as the app starts. */
    @Synchronized
    fun init(context: Context) {
        if (bundled != null) return
        val b = context.assets.open("packs/manifest.json").bufferedReader().use { Manifest.parse(it.readText()) }
        bundled = b
        val newest = root(context).listFiles()?.filter { it.isDirectory && it.name.toLongOrNull() != null }
            ?.maxByOrNull { it.name.toLong() }
        val m = newest?.let { dir -> runCatching { Manifest.parse(File(dir, "manifest.json").readText()) }.getOrNull()?.let { dir to it } }
        val wanted = m != null && m.second.schema == SCHEMA && m.second.version > b.version
        if (m != null && wanted && complete(m.first, m.second, b)) {
            active = m
        } else {
            // Older than what the app brought (it was updated since), a format it doesn't read, or files missing
            // (before 1.22.1 two downloads at once could leave that): not needed, or downloaded again.
            droppedIncomplete = wanted
            root(context).deleteRecursively()
        }
        _version.value = (active?.second ?: b).version
    }

    /** Opens a pack file ("packs/gta6/pack.json", "packs/gta6/blips/x.png"): the downloaded copy if there is one. */
    fun open(context: Context, path: String): InputStream {
        init(context)
        val file = active?.first?.let { File(it, path) }
        return if (file != null && file.isFile) file.inputStream() else context.assets.open(path)
    }

    /**
     * Looks for newer collectibles and downloads them. True when a new set is now in use. Network and checksum
     * failures leave things as they were (and throw, so the worker can try again later). A second call waits for the
     * first, then finds nothing newer.
     */
    suspend fun refresh(context: Context): Boolean = refreshing.withLock { refreshNow(context) }

    private suspend fun refreshNow(context: Context): Boolean = withContext(Dispatchers.IO) {
        init(context)
        val remote = Manifest.parse(String(download(MANIFEST_URL)))
        val current = active?.second ?: bundled!!
        if (remote.schema != SCHEMA || remote.version <= current.version) {
            android.util.Log.i(TAG, "Collectibles up to date: ${current.version} (data branch ${remote.version}, schema ${remote.schema})")
            return@withContext false
        }
        val (dir, downloaded) = try {
            install(
                remote, bundled!!, active, root(context),
                fetch = { path, onBytes -> download(BASE_URL + path, onBytes) },
                readBundled = { path -> context.assets.open(path).bufferedReader().use { it.readText() } },
                manifestBytes = { download(MANIFEST_URL) },
                onProgress = { _progress.value = it },
            )
        } finally {
            _progress.value = null
        }
        synchronized(this@PackData) {
            active = dir to remote
            Packs.clear()
            Blips.clear()
        }
        root(context).listFiles()?.filter { it != dir }?.forEach { it.deleteRecursively() }
        _version.value = remote.version
        android.util.Log.i(TAG, "Collectibles updated to ${remote.version}: $downloaded files downloaded")
        true
    }

    /**
     * Puts together the set described by [remote] in a folder of [root] named by its version, and returns it with
     * how many files were downloaded. Files the APK has ([bundled]) are left out; files the set in use ([active])
     * has are copied; the rest are fetched and checked against their checksum. Every pack must then read. Nothing
     * changes in [root] but a "<version>.part" folder until it's all done; any failure throws.
     */
    internal fun install(
        remote: Manifest, bundled: Manifest, active: Pair<File, Manifest>?, root: File,
        fetch: (String, (Long) -> Unit) -> ByteArray,
        readBundled: (String) -> String,
        manifestBytes: () -> ByteArray,
        onProgress: (Float) -> Unit = {},
    ): Pair<File, Int> {
        val dir = File(root, remote.version.toString())
        val tmp = File(root, "${remote.version}.part")
        tmp.deleteRecursively()
        fun have(path: String, sha: String) =
            active?.let { (d, m) -> File(d, path).takeIf { m.files[path] == sha && it.isFile } }
        // What has to come over the network, for the progress.
        val needed = remote.files.filter { (path, sha) -> bundled.files[path] != sha && have(path, sha) == null }
        val total = needed.keys.sumOf { remote.sizes[it] ?: 0L }.coerceAtLeast(1L)
        var done = 0L
        if (needed.isNotEmpty()) onProgress(0f)
        for ((path, sha) in remote.files) {
            if (bundled.files[path] == sha) continue // the APK has it
            val out = File(tmp, path).apply { parentFile?.mkdirs() }
            val copy = have(path, sha)
            if (copy != null) {
                copy.copyTo(out, overwrite = true)
                continue
            }
            val bytes = fetch(path) { n -> onProgress(((done + n).toFloat() / total).coerceAtMost(1f)) }
            check(sha256(bytes) == sha) { "$path doesn't match its checksum" }
            done += bytes.size
            out.writeBytes(bytes)
        }
        // Every pack must read, from the new files or the APK's.
        for (path in remote.files.keys.filter { it.endsWith("/pack.json") }) {
            val f = File(tmp, path)
            MapPack.parse(JSONObject(if (f.isFile) f.readText() else readBundled(path)))
        }
        val m = manifestBytes()
        check(Manifest.parse(String(m)).version == remote.version) { "The manifest changed while downloading" }
        File(tmp.apply { mkdirs() }, "manifest.json").writeBytes(m)
        check(complete(tmp, remote, bundled)) { "Some of the new collectibles went missing" }
        dir.deleteRecursively()
        check(tmp.renameTo(dir)) { "Couldn't keep the new collectibles" }
        return dir to needed.size
    }

    /**
     * Whether the set [m] in [dir] has every file the APK ([bundled]) doesn't have in the same version. [open] falls
     * back to the APK for a file that isn't there, so a set with one missing would quietly show old collectibles.
     * Looks only at names and sizes: it runs as the app starts, and the checksums were checked on download.
     */
    internal fun complete(dir: File, m: Manifest, bundled: Manifest): Boolean = m.files.all { (path, sha) ->
        bundled.files[path] == sha || File(dir, path).let { f ->
            f.isFile && (m.sizes[path] ?: 0L).let { it == 0L || it == f.length() }
        }
    }

    private fun download(url: String, onBytes: (Long) -> Unit = {}): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.setRequestProperty("Cache-Control", "no-cache")
        try {
            check(c.responseCode == 200) { "$url: HTTP ${c.responseCode}" }
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(1 shl 16)
                var n = 0L
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    out.write(buf, 0, r)
                    n += r
                    onBytes(n)
                }
            }
            return out.toByteArray()
        } finally {
            c.disconnect()
        }
    }

    internal fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
