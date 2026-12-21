package io.github.stephenjoy98.waypoint.pack

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/**
 * One game: its maps, how game coordinates sit on them, and the things to find. Packs are bundled in
 * assets/packs/<id>/pack.json, written by tools/build_packs.py from jeanropke's maps and gtadb.org.
 */
class MapPack(
    val id: String,
    val name: String,
    val short: String,
    val region: String,
    val projection: Projection,
    val layers: List<MapLayer>,
    /** Where the map opens, in game units, and its zoom limits (web-map zoom levels). */
    val centerX: Double,
    val centerY: Double,
    val zoom: Double,
    val minZoom: Double,
    val maxZoom: Double,
    /** Item pictures are [pictureBase] + the item's picture path; null when the pack has none. */
    val pictureBase: String?,
    val sections: List<Section>,
    val credits: List<PackCredit>,
) {
    val collections: List<Collection> get() = sections.flatMap { it.collections }
    val items: List<Item> by lazy { collections.flatMap { it.items } }
    private val byKey: Map<String, Item> by lazy { items.associateBy { it.key } }
    private val collectionById: Map<String, Collection> by lazy { collections.associateBy { it.id } }

    /** Every progress key of the pack, once each (an item with a checklist has several; some are shared). */
    val keys: Set<String> by lazy { items.flatMapTo(LinkedHashSet()) { it.keys } }

    /**
     * The part of the web-map world the game's map takes up, as (left, top, right, bottom) fractions of it: where its
     * things are, with a margin of 15% each side so the coast and sea round them show too. The camera stays over it
     * and zooming out stops when all of it fits.
     */
    val extent: DoubleArray by lazy {
        val us = items.map { projection.toWorld(it.x, it.y).first }
        val vs = items.map { projection.toWorld(it.x, it.y).second }
        if (us.isEmpty()) {
            val (u, v) = projection.toWorld(centerX, centerY)
            return@lazy doubleArrayOf(u - 0.01, v - 0.01, u + 0.01, v + 0.01)
        }
        val mu = (us.max() - us.min()) * 0.15; val mv = (vs.max() - vs.min()) * 0.15
        doubleArrayOf(us.min() - mu, vs.min() - mv, us.max() + mu, vs.max() + mv)
    }

    /**
     * How far out the map zooms on a view [widthDp] by [heightDp]: until the whole [extent] fits, but no further than
     * the pack's own [minZoom] needs, nor past where its pictures stop (a layer's 256 px tiles at zoom n cover map
     * zoom n - 1; half a level of those is still sharp enough).
     */
    fun minZoomFor(widthDp: Float, heightDp: Float): Double {
        val floor = layers.maxOf { it.minZoom } - 0.5
        if (widthDp <= 0f || heightDp <= 0f) return clampZoom(minZoom, floor)
        val (l, t, r, b) = extent.toList()
        val fit = kotlin.math.log2(minOf(widthDp / ((r - l) * 512.0), heightDp / ((b - t) * 512.0)))
        return clampZoom(minOf(minZoom, fit), floor)
    }

    private fun clampZoom(zoom: Double, floor: Double) = zoom.coerceAtLeast(floor).coerceAtMost(maxZoom)

    fun item(key: String): Item? = byKey[key]

    // Items that are one thing at several spots, by their one progress key.
    private val byProgressKey: Map<String, List<Item>> by lazy {
        items.filter { !it.hasChecklist }.groupBy { it.keys.single() }.filterValues { it.size > 1 }
    }

    /**
     * Every spot of the thing [item] is, when it turns up at several (a random event, a side mission, a fish, a
     * standout vehicle: items sharing one progress key), [item] first and then the others nearest first. Empty for
     * an item found at one spot, and for checklists (a contact's missions share keys but aren't one thing).
     */
    fun spotsOf(item: Item): List<Spot> {
        if (item.hasChecklist) return emptyList()
        val same = byProgressKey[item.keys.single()] ?: return emptyList()
        return same.filter { it.key != item.key }
            .map { Spot(it, Math.hypot(it.x - item.x, it.y - item.y), compass(it.x - item.x, it.y - item.y)) }
            .sortedBy { it.distance }
            .let { listOf(Spot(item, 0.0, null)) + it }
    }
    fun collection(id: String): Collection? = collectionById[id]
    /** The item's picture: a full URL as it is (GTABase's), else [pictureBase] + its path. */
    fun pictureUrl(item: Item): String? = item.picture?.let { p -> if (p.startsWith("https://")) p else pictureBase?.let { it + p } }

    companion object {
        fun parse(json: JSONObject): MapPack {
            val sections = json.getJSONArray("sections").objects().map { s ->
                Section(
                    s.getString("id"), s.getString("name"),
                    s.getJSONArray("collections").objects().map { c ->
                        val cid = c.getString("id")
                        Collection(
                            id = cid,
                            name = c.getString("name"),
                            icon = c.getString("icon"),
                            color = parseColor(c.getString("color")),
                            blip = c.optString("blip").takeIf { it.isNotEmpty() }?.let { "packs/${json.getString("id")}/$it" },
                            visibleByDefault = c.optBoolean("visible", true),
                            anchorBottom = c.optString("anchor") == "bottom",
                            description = c.optStringOrNull("desc"),
                            items = c.getJSONArray("items").arrays().map { a ->
                                Item(
                                    key = a.getString(0),
                                    collectionId = cid,
                                    x = a.getDouble(1),
                                    y = a.getDouble(2),
                                    title = a.getString(3),
                                    description = a.optStringOrNull(4),
                                    picture = a.optStringOrNull(5),
                                    checks = a.optJSONArray(6)?.arrays()?.map { g ->
                                        CheckGroup(g.optStringOrNull(0), g.getJSONArray(1).arrays().map { Check(it.getString(0), it.getString(1)) })
                                    }.orEmpty(),
                                    group = a.optJSONArray(7)?.let { g -> (0 until g.length()).map { g.getString(it) } }.orEmpty(),
                                )
                            },
                        )
                    },
                )
            }
            val center = json.getJSONArray("center")
            return MapPack(
                id = json.getString("id"),
                name = json.getString("name"),
                short = json.getString("short"),
                region = json.getString("region"),
                projection = Projection.parse(json.getJSONObject("projection")),
                layers = json.getJSONArray("layers").objects().map {
                    MapLayer(it.getString("id"), it.getString("name"), it.getString("url"), it.getInt("minzoom"),
                        it.getInt("maxzoom"), parseColor(it.getString("background")))
                },
                centerX = center.getDouble(0),
                centerY = center.getDouble(1),
                zoom = json.getDouble("zoom"),
                minZoom = json.getDouble("minZoom"),
                maxZoom = json.getDouble("maxZoom"),
                pictureBase = json.optStringOrNull("pictureBase"),
                sections = sections,
                credits = json.optJSONArray("credits")?.objects()?.map {
                    PackCredit(it.getString("name"), it.getString("text"), it.getString("url"))
                }.orEmpty(),
            )
        }

        private fun parseColor(hex: String): Int = (0xFF000000 or hex.removePrefix("#").toLong(16)).toInt()
    }
}

class MapLayer(val id: String, val name: String, val url: String, val minZoom: Int, val maxZoom: Int, val background: Int)

class Section(val id: String, val name: String, val collections: List<Collection>)

/**
 * A set of things to find, shown with one icon and colour (an icon name from app-common's ic_* drawables), or with
 * [blip]: the asset path of its own marker picture (GTA VI's come from GTAVIMap, closest to the game's), drawn as is.
 */
class Collection(
    val id: String,
    val name: String,
    val icon: String,
    val color: Int,
    val visibleByDefault: Boolean,
    val items: List<Item>,
    val blip: String? = null,
    /** The marker's point is the bottom middle of its picture (a pin), not its centre. */
    val anchorBottom: Boolean = false,
    /** A line or two about what these are, shown under the collection's name; null when the pack has none. */
    val description: String? = null,
) {
    /** The items in alphabetical order ([ItemOrder]), for lists. */
    val sortedItems: List<Item> by lazy { items.alphabetical() }

    /** The progress keys counted for this collection, once each. */
    val keys: Set<String> by lazy { items.flatMapTo(LinkedHashSet()) { it.keys } }

    /** How many of [keys] are in [collected]. */
    fun found(collected: Set<String>): Int = keys.count { it in collected }
    val total: Int get() = keys.size

    /**
     * The items by type, then sub-type ([Item.group]), in the pack's order; empty when the items have no groups.
     * Items without a group of their own go in an "Other" group at the end.
     */
    val groups: List<ItemGroup> by lazy {
        if (items.none { it.group.isNotEmpty() }) return@lazy emptyList()
        items.groupBy { it.group.firstOrNull() ?: "Other" }.map { (type, inType) ->
            val subs = inType.groupBy { it.group.getOrNull(1) }
            ItemGroup(type, inType, if (subs.size > 1 || subs.keys.single() != null) {
                subs.map { (sub, inSub) -> ItemGroup(sub ?: "Other", inSub) }
            } else emptyList())
        }
    }
}

/** A type or sub-type of a collection's items (Cars, then Muscle cars), with its own progress. */
class ItemGroup(val name: String, val items: List<Item>, val subgroups: List<ItemGroup> = emptyList()) {
    /** The items in alphabetical order ([ItemOrder]), for lists. */
    val sortedItems: List<Item> by lazy { items.alphabetical() }
    val keys: Set<String> by lazy { items.flatMapTo(LinkedHashSet()) { it.keys } }
    fun found(collected: Set<String>): Int = keys.count { it in collected }
}

/** Collections' marker pictures, read from the app's assets once. */
object Blips {
    private val cache = HashMap<String, android.graphics.Bitmap?>()

    fun get(context: android.content.Context, collection: Collection): android.graphics.Bitmap? {
        val path = collection.blip ?: return null
        return synchronized(cache) {
            cache.getOrPut(path) { runCatching { PackData.open(context, path).use(android.graphics.BitmapFactory::decodeStream) }.getOrNull() }
        }
    }

    /** Forgets the pictures read, after newer collectibles were downloaded. */
    fun clear() = synchronized(cache) { cache.clear() }
}

/**
 * One thing to find, at game coordinates [x], [y]. [key] is unique in its pack. What progress remembers is [keys]:
 * the item's own key, or the keys of its [checks] when it has a checklist (a contact's missions, a friend's
 * activities). A checklist key can be shared by several items; ticking it ticks it everywhere, as in the game.
 */
class Item(
    val key: String,
    val collectionId: String,
    val x: Double,
    val y: Double,
    val title: String,
    val description: String?,
    val picture: String?,
    val checks: List<CheckGroup> = emptyList(),
    /** Its type and maybe sub-type in its collection, as ["Cars", "Muscle cars"]; empty when not grouped. */
    val group: List<String> = emptyList(),
) {
    val keys: List<String> = if (checks.isEmpty()) listOf(key) else checks.flatMap { g -> g.entries.map { it.key } }.distinct()

    /** Done when every one of its [keys] is collected. */
    fun done(collected: Set<String>): Boolean = keys.all { it in collected }
    fun found(collected: Set<String>): Int = keys.count { it in collected }
    /**
     * Several things to tick, or one with a name of its own. A single check named like the item (a vehicle that
     * turns up at one of several spots, all sharing its key) is just the item: Mark found ticks it.
     */
    val hasChecklist: Boolean
        get() = keys.size > 1 || checks.flatMap { it.entries }.singleOrNull()?.let { it.key != key && it.label != title } == true
}

/**
 * One spot of a thing found at several: the [item] there, its [distance] in game units (about a metre each) from the
 * spot being looked at, and which way it is ("north-east"; null for the spot itself).
 */
class Spot(val item: Item, val distance: Double, val direction: String?) {
    /** "290 m · north-east", "1.4 km · south". */
    val distanceText: String
        get() {
            val d = if (distance < 1000) "${(Math.round(distance / 10) * 10).coerceAtLeast(10)} m" else "%.1f km".format(java.util.Locale.ROOT, distance / 1000)
            return if (direction == null) d else "$d · $direction"
        }

    /** Where it is, in a few words: the first sentence of its description, else its name. */
    val where: String
        get() = item.description?.split(Regex("(?<=[.!?])\\s+"))?.firstOrNull()?.trim()?.trimEnd('.')?.ifEmpty { null } ?: item.title
}

private val COMPASS = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")

/** The compass direction of a step ([dx] east, [dy] north) in game units, in eight parts. */
fun compass(dx: Double, dy: Double): String {
    val deg = (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360
    return COMPASS[((deg + 22.5) / 45).toInt() % 8]
}

/** Part of an item's checklist, with an optional heading. */
class CheckGroup(val label: String?, val entries: List<Check>)

/** One thing to tick in a checklist: its progress key and what it is (a mission's name). */
class Check(val key: String, val label: String)

class PackCredit(val name: String, val text: String, val url: String)

/** Where game coordinates fall on the web-map world square (0..1 across and down), then as longitude/latitude. */
sealed interface Projection {
    /** The point (x, y) in game units as a fraction of the web-map world, (0, 0) top left. */
    fun toWorld(x: Double, y: Double): Pair<Double, Double>

    /** Inverse of [toWorld]. */
    fun fromWorld(u: Double, v: Double): Pair<Double, Double>

    /** Longitude and latitude for MapLibre. */
    fun toLngLat(x: Double, y: Double): Pair<Double, Double> {
        val (u, v) = toWorld(x, y)
        return worldToLngLat(u, v)
    }

    fun fromLngLat(lng: Double, lat: Double): Pair<Double, Double> {
        val u = (lng + 180.0) / 360.0
        val r = Math.toRadians(lat)
        val v = (1.0 - kotlin.math.ln(kotlin.math.tan(r) + 1.0 / kotlin.math.cos(r)) / PI) / 2.0
        return fromWorld(u, v)
    }

    /** gtadb.org's maps: a square of [size] game units with (0, 0) at ([zeroX], [zeroY]) from its top left. */
    data class Square(val zeroX: Double, val zeroY: Double, val size: Double) : Projection {
        override fun toWorld(x: Double, y: Double) = (zeroX + x) / size to (zeroY - y) / size
        override fun fromWorld(u: Double, v: Double) = u * size - zeroX to zeroY - v * size
    }

    /**
     * GTAVIMap's maps: game units in web-map tiles at [zoom]; tile ([originX], [originY]) starts at ([left], [top])
     * and each tile is [size] game units.
     */
    data class Tiles(
        val zoom: Int,
        val originX: Double,
        val originY: Double,
        val left: Double,
        val top: Double,
        val size: Double,
    ) : Projection {
        private val n = (1 shl zoom).toDouble()
        override fun toWorld(x: Double, y: Double) =
            (originX + (x - left) / size) / n to (originY + (top - y) / size) / n

        override fun fromWorld(u: Double, v: Double) =
            left + (u * n - originX) * size to top - (v * n - originY) * size
    }

    companion object {
        fun parse(json: JSONObject): Projection = when (json.getString("type")) {
            "square" -> Square(json.getDouble("zeroX"), json.getDouble("zeroY"), json.getDouble("size"))
            "tiles" -> Tiles(json.getInt("zoom"), json.getDouble("originX"), json.getDouble("originY"),
                json.getDouble("left"), json.getDouble("top"), json.getDouble("size"))
            else -> error("Unknown projection ${json.getString("type")}")
        }

        fun worldToLngLat(u: Double, v: Double): Pair<Double, Double> =
            u * 360.0 - 180.0 to Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * v))))
    }
}

/** The packs: bundled, or newer ones downloaded by [PackData]; each read once (again after a download). */
object Packs {
    /** In the order the game picker lists them: newest game first. */
    val IDS = listOf("gta6", "gta5", "gta4", "gta4-tlad", "gta4-tbogt")
    private val loaded = mutableMapOf<String, MapPack>()

    @Synchronized
    fun get(context: Context, id: String): MapPack = loaded.getOrPut(id) {
        val text = PackData.open(context, "packs/$id/pack.json").bufferedReader().use { it.readText() }
        MapPack.parse(JSONObject(text))
    }

    /** Forgets the packs read, after newer collectibles were downloaded. */
    @Synchronized
    fun clear() = loaded.clear()

    fun all(context: Context): List<MapPack> = IDS.map { get(context, it) }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
internal fun JSONArray.arrays(): List<JSONArray> = (0 until length()).map { getJSONArray(it) }
internal fun JSONArray.optStringOrNull(i: Int): String? = if (isNull(i) || i >= length()) null else optString(i).ifEmpty { null }
internal fun JSONObject.optStringOrNull(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

/**
 * Items in alphabetical order for lists, ignoring case and a leading "The", with numbers in number order ("Card 2"
 * before "Card 10"). The pack's own order stays for types and kinds; only lists of items are sorted.
 */
val ItemOrder: Comparator<Item> = Comparator { a, b -> naturalCompare(sortName(a.title), sortName(b.title)).takeIf { it != 0 } ?: a.key.compareTo(b.key) }

/** [items] in [ItemOrder]. */
fun List<Item>.alphabetical(): List<Item> = sortedWith(ItemOrder)

private fun sortName(title: String): String = title.trim().removePrefix("The ").removePrefix("the ").trimStart('\'', '"', '‘', '“', '#')

/** Compares two strings ignoring case, with runs of digits compared as numbers. */
internal fun naturalCompare(a: String, b: String): Int {
    var i = 0; var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]; val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            var ei = i; while (ei < a.length && a[ei].isDigit()) ei++
            var ej = j; while (ej < b.length && b[ej].isDigit()) ej++
            val na = a.substring(i, ei).trimStart('0'); val nb = b.substring(j, ej).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val c = na.compareTo(nb); if (c != 0) return c
            i = ei; j = ej
        } else {
            val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (c != 0) return c
            i++; j++
        }
    }
    return (a.length - i) - (b.length - j)
}
