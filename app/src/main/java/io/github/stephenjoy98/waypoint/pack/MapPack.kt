package io.github.stephenjoy98.waypoint.pack

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/**
 * One game: its maps, how game coordinates sit on them, and the things to find. Packs are bundled in
 * assets/packs/<id>/pack.json, written by tools/build_packs.py from GTAVIMap (with permission) and gtadb.org.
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

    fun item(key: String): Item? = byKey[key]
    fun collection(id: String): Collection? = collectionById[id]
    fun pictureUrl(item: Item): String? = item.picture?.let { p -> pictureBase?.let { it + p } }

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
                            items = c.getJSONArray("items").arrays().map { a ->
                                Item(
                                    key = a.getString(0),
                                    collectionId = cid,
                                    x = a.getDouble(1),
                                    y = a.getDouble(2),
                                    title = a.getString(3),
                                    description = a.optStringOrNull(4),
                                    picture = a.optStringOrNull(5),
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
)

/** Collections' marker pictures, read from the app's assets once. */
object Blips {
    private val cache = HashMap<String, android.graphics.Bitmap?>()

    fun get(context: android.content.Context, collection: Collection): android.graphics.Bitmap? {
        val path = collection.blip ?: return null
        return synchronized(cache) {
            cache.getOrPut(path) { runCatching { context.assets.open(path).use(android.graphics.BitmapFactory::decodeStream) }.getOrNull() }
        }
    }
}

/** One thing to find, at game coordinates [x], [y]. [key] is unique in its pack and is what progress remembers. */
class Item(
    val key: String,
    val collectionId: String,
    val x: Double,
    val y: Double,
    val title: String,
    val description: String?,
    val picture: String?,
)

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

/** The bundled packs, read once. */
object Packs {
    /** In the order the game picker lists them: newest game first. */
    val IDS = listOf("gta6", "gta5", "gta4")
    private val loaded = mutableMapOf<String, MapPack>()

    @Synchronized
    fun get(context: Context, id: String): MapPack = loaded.getOrPut(id) {
        val text = context.assets.open("packs/$id/pack.json").bufferedReader().use { it.readText() }
        MapPack.parse(JSONObject(text))
    }

    fun all(context: Context): List<MapPack> = IDS.map { get(context, it) }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
internal fun JSONArray.arrays(): List<JSONArray> = (0 until length()).map { getJSONArray(it) }
internal fun JSONArray.optStringOrNull(i: Int): String? = if (isNull(i) || i >= length()) null else optString(i).ifEmpty { null }
internal fun JSONObject.optStringOrNull(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }
