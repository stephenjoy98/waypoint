package io.github.stephenjoy98.waypoint.pack

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Item pictures from the web (GTAVIMap's, used with permission): downloaded once into the app's cache folder so they
 * open without a connection afterwards, then decoded at the size asked for and kept in memory for a while.
 */
object Pictures {
    private const val MAX_DISK_BYTES = 300L * 1024 * 1024
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun dir(context: Context) = File(context.cacheDir, "pictures").apply { mkdirs() }

    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    /** The picture at [url], about [targetPx] wide; null if it can't be fetched. Call off the main thread. */
    fun load(context: Context, url: String, targetPx: Int): Bitmap? {
        val key = "$url@$targetPx"
        memory.get(key)?.let { return it }
        val file = File(dir(context), name(url))
        if (!file.exists() && !download(url, file)) return null
        file.setLastModified(System.currentTimeMillis())
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: run { file.delete(); return null }
        memory.put(key, bitmap)
        trim(context)
        return bitmap
    }

    private fun download(url: String, file: File): Boolean = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "Waypoint (Android)")
        try {
            if (conn.responseCode != 200) return false
            val tmp = File(file.parentFile, file.name + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file)
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    /** Keeps the folder under [MAX_DISK_BYTES], dropping the pictures not looked at for longest. */
    private fun trim(context: Context) {
        val files = dir(context).listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_DISK_BYTES) break
            total -= f.length()
            f.delete()
        }
    }

    fun diskBytes(context: Context): Long = dir(context).listFiles()?.sumOf { it.length() } ?: 0L
}
