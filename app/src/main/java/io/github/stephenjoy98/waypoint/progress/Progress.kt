package io.github.stephenjoy98.waypoint.progress

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What you've found, per pack: item key → the time it was ticked off (positive) or un-ticked (negative). Un-ticks are
 * kept too, so merging two copies (the phone and the backup) keeps whichever change is newer for every item.
 * Saved as filesDir/progress.json with atomic writes.
 */
object Progress {
    private lateinit var file: File
    private val _marks = MutableStateFlow<Map<String, Map<String, Long>>>(emptyMap())
    /** packId → itemKey → signed time (see [Progress]). */
    val marks: StateFlow<Map<String, Map<String, Long>>> = _marks
    /** Bumped on every local change, so the backup knows when there's something new. */
    private val _changedAt = MutableStateFlow(0L)
    val changedAt: StateFlow<Long> = _changedAt
    /** Called after every change made on the phone (the backup schedules itself from it). */
    var onChanged: (() -> Unit)? = null

    fun init(context: Context) {
        file = File(context.filesDir, "progress.json")
        if (file.exists()) runCatching {
            val json = JSONObject(file.readText())
            _marks.value = fromJson(json.getJSONObject("packs"))
            _changedAt.value = json.optLong("changedAt", 0L)
        }
    }

    /** The keys of the items ticked off in [packId]. */
    fun collected(marks: Map<String, Map<String, Long>>, packId: String): Set<String> =
        marks[packId].orEmpty().filterValues { it > 0 }.keys

    fun isCollected(packId: String, key: String): Boolean = (_marks.value[packId]?.get(key) ?: 0L) > 0

    fun set(packId: String, key: String, collected: Boolean, now: Long = System.currentTimeMillis()) =
        setAll(packId, listOf(key), collected, now)

    @Synchronized
    fun setAll(packId: String, keys: Collection<String>, collected: Boolean, now: Long = System.currentTimeMillis()) {
        if (keys.isEmpty()) return
        val pack = _marks.value[packId].orEmpty().toMutableMap()
        var changed = false
        for (k in keys) {
            if (((pack[k] ?: 0L) > 0) != collected) {
                pack[k] = if (collected) now else -now
                changed = true
            }
        }
        if (!changed) return
        _marks.value = _marks.value + (packId to pack)
        _changedAt.value = now
        save()
        onChanged?.invoke()
    }

    /** Clears a whole pack (the un-ticks are kept for the backup). */
    fun reset(packId: String) {
        setAll(packId, _marks.value[packId].orEmpty().filterValues { it > 0 }.keys, false)
    }

    /**
     * Merges [other] (from the backup or a file) into the phone's progress, item by item, keeping the newer change.
     * Returns how many items changed on the phone.
     */
    @Synchronized
    fun merge(other: Map<String, Map<String, Long>>): Int {
        val merged = mergeMaps(_marks.value, other)
        val changes = merged.entries.sumOf { (pack, m) -> m.count { (k, v) -> _marks.value[pack]?.get(k) != v } }
        if (changes == 0) return 0
        _marks.value = merged
        save()
        return changes
    }

    private fun save() {
        val json = JSONObject().put("version", 1).put("changedAt", _changedAt.value).put("packs", toJson(_marks.value))
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** The whole progress as Waypoint's export file. */
    fun exportJson(): String = JSONObject()
        .put("app", "waypoint")
        .put("version", 1)
        .put("exportedAt", System.currentTimeMillis())
        .put("packs", toJson(_marks.value))
        .toString(2)

    /** What an imported file holds. */
    class Imported(val marks: Map<String, Map<String, Long>>, val fromGtaviMap: Boolean) {
        val count get() = marks.values.sumOf { m -> m.count { it.value > 0 } }
    }

    /**
     * Reads Waypoint's own export, or GTAVIMap's "Export storage" file ({version, exportedAt, storage: {collected:
     * [marker keys]}}), whose keys are the GTA VI pack's item keys. [knownGta6Keys] maps GTAVIMap keys to the pack's.
     */
    fun parseImport(text: String, knownGta6Keys: (String) -> String?, now: Long = System.currentTimeMillis()): Imported {
        val json = JSONObject(text)
        if (json.has("packs")) return Imported(fromJson(json.getJSONObject("packs")), false)
        val storage = json.optJSONObject("storage") ?: error("This isn't a Waypoint or GTAVIMap export")
        val raw = storage.opt("collected")
        val list = when (raw) {
            is JSONArray -> raw
            is String -> runCatching { JSONArray(raw) }.getOrNull()
            else -> null
        } ?: JSONArray()
        val keys = (0 until list.length()).mapNotNull { list.optString(it).ifEmpty { null } }.mapNotNull(knownGta6Keys)
        return Imported(mapOf("gta6" to keys.associateWith { now }), true)
    }

    internal fun mergeMaps(a: Map<String, Map<String, Long>>, b: Map<String, Map<String, Long>>): Map<String, Map<String, Long>> =
        (a.keys + b.keys).associateWith { pack ->
            val x = a[pack].orEmpty()
            val y = b[pack].orEmpty()
            (x.keys + y.keys).associateWith { k ->
                val p = x[k]
                val q = y[k]
                when {
                    p == null -> q!!
                    q == null -> p
                    kotlin.math.abs(q) > kotlin.math.abs(p) -> q
                    else -> p
                }
            }
        }

    fun toJson(m: Map<String, Map<String, Long>>): JSONObject = JSONObject().apply {
        m.forEach { (pack, items) -> put(pack, JSONObject().apply { items.forEach { (k, v) -> put(k, v) } }) }
    }

    fun fromJson(json: JSONObject): Map<String, Map<String, Long>> =
        json.keys().asSequence().associateWith { pack ->
            val o = json.getJSONObject(pack)
            o.keys().asSequence().associateWith { o.getLong(it) }
        }
}
