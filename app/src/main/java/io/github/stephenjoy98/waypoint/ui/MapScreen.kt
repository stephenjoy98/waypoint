@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.dockColor
import io.github.stephenjoy98.common.ui.LocalDockInset
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.winter.LocalSnow
import io.github.stephenjoy98.common.winter.snowCap
import android.view.View
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.Blips
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.pack.Projection
import io.github.stephenjoy98.waypoint.progress.Progress
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** An item to show on the map: the Map tab flies there and opens its sheet. Set from Collections and search. */
/**
 * Fly to an item. [open]: open its sheet when there. [hop]: from one spot of a thing to another, with the sheet up:
 * out a little, across, and back in, keeping the zoom, with the item in the clear part of the map above the sheet.
 */
data class Focus(
    val packId: String, val key: String, val stamp: Long = System.nanoTime(),
    val open: Boolean = true, val hop: Boolean = false,
)

private const val PINS = "pins"
private const val PINS_SOURCE = "pins-source"
private const val PIN_DP = 30
// Marker pictures are drawn a little larger: their outlines and tiles leave less room for the symbol.
private const val BLIP_DP = 34
// How far from a pin a tap still finds it (pins are then ranked by distance, so the nearest wins).
private const val TAP_RADIUS_DP = 20
// Pins closer than this on screen are on the same spot: a tap there offers all of them.
private const val SAME_SPOT_DP = 3
private const val SPOTS = "spots"
private const val SPOTS_SOURCE = "spots-source"
// The ring round a spot of a thing found at several, with room for its number badge.
private const val RING_DP = 52

/** How big pins are drawn at [zoom], as [pinLook] sizes them (without the open pin's 1.6). */
private fun pinScale(zoom: Double, pack: MapPack): Float {
    val a = pack.minZoom; val b = pack.minZoom + 3; val c = pack.maxZoom
    val s = when {
        zoom <= a -> 0.45
        zoom <= b -> 0.45 + (zoom - a) / (b - a) * (0.8 - 0.45)
        zoom <= c -> 0.8 + (zoom - b) / (c - b) * (1.0 - 0.8)
        else -> 1.0
    }
    return s.toFloat()
}

/** Where an item shown from a list or the search goes on screen, from the top: above the sheet that opens. */
private const val ITEM_AT = 0.3

/**
 * The latitude [dp] density-independent pixels south of [lat] at [zoom] (MapLibre's world is 512 dp wide at zoom 0,
 * in Web Mercator): centring the camera there puts [lat] that far above the middle of the screen.
 */
private fun latBelow(lat: Double, dp: Double, zoom: Double): Double {
    val world = 512.0 * Math.pow(2.0, zoom)
    val rad = Math.toRadians(lat)
    val y = (1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2 * world + dp
    val n = Math.PI * (1 - 2 * y / world)
    return Math.toDegrees(Math.atan(Math.sinh(n)))
}

/**
 * Keeps the camera over [pack]'s map (owner, 2026-12-21: it could be dragged off into the empty dark and not found
 * again, and GTA V and IV wouldn't zoom out far enough to see the whole map): its middle stays inside the map's
 * extent, and it zooms out until all of it fits [view]. Returns the zoom-out limit.
 */
private fun limitCamera(m: MapLibreMap, pack: MapPack, view: View): Double {
    val density = view.resources.displayMetrics.density
    val minZoom = pack.minZoomFor(view.width / density, view.height / density)
    m.setMinZoomPreference(minZoom)
    boundCamera(m, pack, view, m.cameraPosition.zoom.coerceAtLeast(minZoom))
    return minZoom
}

/**
 * Where the camera's middle may go at [zoom]: inside [pack]'s extent, less half of what [view] shows each way, so the
 * map's edge stops at the screen's edge instead of sliding off it; once the whole map fits, its middle.
 */
private fun boundCamera(m: MapLibreMap, pack: MapPack, view: View, zoom: Double) {
    val density = view.resources.displayMetrics.density
    val world = 512.0 * Math.pow(2.0, zoom)
    val halfU = view.width / density / 2 / world; val halfV = view.height / density / 2 / world
    val (l, t, r, b) = pack.extent.toList()
    val (west, east) = if (r - l > 2 * halfU) (l + halfU) to (r - halfU) else ((l + r) / 2).let { it to it }
    val (north, south) = if (b - t > 2 * halfV) (t + halfV) to (b - halfV) else ((t + b) / 2).let { it to it }
    val (w, n) = Projection.worldToLngLat(west, north)
    val (e, so) = Projection.worldToLngLat(east, south)
    m.setLatLngBoundsForCameraTarget(LatLngBounds.from(n, e + 1e-9, so - 1e-9, w))
}

/** The drawable for an icon name in a pack (app-common's ic_* icons), with a plain pin when it's missing. */
@SuppressLint("DiscouragedApi") // Packs name their icons; the names are app-common's drawables.
fun iconRes(context: Context, name: String): Int =
    context.resources.getIdentifier("ic_$name", "drawable", context.packageName).takeIf { it != 0 } ?: R.drawable.ic_place

/** The map style: every layer of the pack as a raster source (only the chosen one visible) under a background. */
private fun styleJson(pack: MapPack, layerId: String): String {
    val sources = JSONObject()
    val layers = JSONArray()
    val chosen = pack.layers.firstOrNull { it.id == layerId } ?: pack.layers.first()
    layers.put(JSONObject().put("id", "background").put("type", "background")
        .put("paint", JSONObject().put("background-color", "#%06X".format(chosen.background and 0xFFFFFF))))
    for (l in pack.layers) {
        sources.put(l.id, JSONObject().put("type", "raster").put("url", l.url).put("tileSize", 256)
            .put("minzoom", l.minZoom).put("maxzoom", l.maxZoom))
        layers.put(JSONObject().put("id", "raster-${l.id}").put("type", "raster").put("source", l.id)
            .put("layout", JSONObject().put("visibility", if (l.id == chosen.id) "visible" else "none"))
            .put("paint", JSONObject().put("raster-fade-duration", 150)))
    }
    return JSONObject().put("version", 8).put("sources", sources).put("layers", layers).toString()
}

/**
 * A collection's own marker picture as a pin; once ticked off, greyed and faded with a small tick in its corner, so
 * which kind it was still shows. [dim]: greyed and faded without the tick, for the other pins while one is open.
 */
private fun blipPin(context: Context, blip: Bitmap, done: Boolean, dim: Boolean = false): Bitmap {
    val d = context.resources.displayMetrics.density
    // Square icons fill BLIP_DP; a tall pin (GTAIVMap's teardrops) keeps its shape and is a little taller.
    val tall = blip.height > blip.width
    val h = (BLIP_DP * d * (if (tall) 1.25f else 1f)).toInt()
    val w = (h.toFloat() * blip.width / blip.height).toInt()
    val size = w
    val bmp = createBitmap(w, h)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (done || dim) {
        p.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
        p.alpha = if (dim) 120 else 150
    }
    c.drawBitmap(blip, null, android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), p)
    if (done) {
        val r = size * 0.22f
        val cx = size - r
        val cy = size - r
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.color = 0xFF121212.toInt()
        c.drawCircle(cx, cy, r, q)
        q.color = 0xFF81C784.toInt()
        c.drawCircle(cx, cy, r - 1.5f * d, q)
        val tick = ContextCompat.getDrawable(context, R.drawable.ic_check)!!.mutate()
        tick.setTint(0xFF0B2E0F.toInt())
        val i = (r * 0.55f).toInt()
        tick.setBounds((cx - i).toInt(), (cy - i).toInt(), (cx + i).toInt(), (cy + i).toInt())
        tick.draw(c)
    }
    return bmp
}

/**
 * A round pin: the collection's colour (grey once ticked off) with its icon (a tick once ticked off) in white.
 * [dim]: grey with its own icon, faded, for the other pins while one is open.
 */
private fun pinBitmap(context: Context, icon: Int, color: Int, done: Boolean, dim: Boolean = false): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (PIN_DP * d).toInt()
    val bmp = createBitmap(size, size)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val r = size / 2f
    p.color = 0xFF121212.toInt()
    c.drawCircle(r, r, r, p)
    p.color = if (done || dim) 0xFF6B6B6B.toInt() else color
    if (dim) p.alpha = 120
    c.drawCircle(r, r, r - 2.5f * d, p)
    val drawable = ContextCompat.getDrawable(context, if (done) R.drawable.ic_check else icon)!!.mutate()
    drawable.setTint(if (done || dim) 0xFFD0D0D0.toInt() else 0xFFFFFFFF.toInt())
    if (dim) drawable.alpha = 140
    val inset = (size * 0.22f).toInt()
    drawable.setBounds(inset, inset, size - inset, size - inset)
    drawable.draw(c)
    return bmp
}

/**
 * The pins as GeoJSON: visible collections only, ticked-off ones too unless they're hidden. The open item and its
 * other spots ([open]) are always there, even when their collection is hidden or they're found, so the map shows
 * where the sheet's item is.
 */
private fun pins(
    pack: MapPack, collected: Set<String>, visible: (String) -> Boolean, showCollected: Boolean, open: Set<String> = emptySet(),
): FeatureCollection {
    val features = ArrayList<Feature>(pack.items.size)
    for (col in pack.collections) {
        val shown = visible(col.id)
        if (!shown && col.items.none { it.key in open }) continue
        for (item in col.items) {
            if (!shown && item.key !in open) continue
            val done = item.done(collected)
            if (done && !showCollected && item.key !in open) continue
            val (lng, lat) = pack.projection.toLngLat(item.x, item.y)
            val f = Feature.fromGeometry(Point.fromLngLat(lng, lat))
            f.addStringProperty("k", item.key)
            val img = if (done) (if (col.blip != null) "d:${col.id}" else "done") else "c:${col.id}"
            f.addStringProperty("img", img)
            // While another pin is open: greyed (a found pin is grey already).
            f.addStringProperty("g", if (done) img else "g:${col.id}")
            // Ticked-off pins draw under the others.
            f.addNumberProperty("o", if (done) 0 else 1)
            f.addStringProperty("a", if (col.anchorBottom && col.blip != null) "bottom" else "center")
            features += f
        }
    }
    return FeatureCollection.fromFeatures(features)
}

/**
 * The pins' picture, order and size. With [selected] (the item whose sheet is open) that pin is 1.6 times as big and
 * drawn on top, and every other pin shows its grey picture ("g"), so it's clear which one the sheet is about. The
 * same thing's other spots ([spots]) keep their colour and draw above the grey ones.
 */
private fun pinLook(pack: MapPack, selected: String?, spots: List<String> = emptyList()): Array<org.maplibre.android.style.layers.PropertyValue<*>> {
    fun size(base: Double): Expression =
        if (selected == null) Expression.literal(base)
        else Expression.switchCase(Expression.eq(Expression.get("k"), Expression.literal(selected)), Expression.literal(base * 1.6), Expression.literal(base))
    val sizeByZoom = Expression.interpolate(Expression.linear(), Expression.zoom(),
        Expression.stop(pack.minZoom, size(0.45)), Expression.stop(pack.minZoom + 3, size(0.8)), Expression.stop(pack.maxZoom, size(1.0)))
    if (selected == null) return arrayOf(
        PropertyFactory.iconImage(Expression.get("img")),
        PropertyFactory.symbolSortKey(Expression.get("o")),
        PropertyFactory.iconSize(sizeByZoom),
    )
    val isSelected = Expression.eq(Expression.get("k"), Expression.literal(selected))
    val others = spots.filter { it != selected }
    val isSpot = if (others.isEmpty()) Expression.literal(false)
    else Expression.match(Expression.get("k"), Expression.literal(false), *others.map { Expression.stop(it, true) }.toTypedArray())
    return arrayOf(
        PropertyFactory.iconImage(Expression.switchCase(isSelected, Expression.get("img"), isSpot, Expression.get("img"), Expression.get("g"))),
        PropertyFactory.symbolSortKey(Expression.switchCase(isSelected, Expression.literal(3), isSpot, Expression.literal(2), Expression.get("o"))),
        PropertyFactory.iconSize(sizeByZoom),
    )
}

/** Sizes for the rings round a thing's spots, matching [pinLook]'s pins ("big": the open one, 1.6 times). */
private fun ringSize(pack: MapPack): Expression {
    fun size(base: Double): Expression =
        Expression.switchCase(Expression.get("big"), Expression.literal(base * 1.6), Expression.literal(base))
    return Expression.interpolate(Expression.linear(), Expression.zoom(),
        Expression.stop(pack.minZoom, size(0.45)), Expression.stop(pack.minZoom + 3, size(0.8)), Expression.stop(pack.maxZoom, size(1.0)))
}

/**
 * A ring in [color] to go round a pin, with its number [n] in a badge at the top right: one of the spots of a thing
 * found at several. Drawn at [RING_DP] so it sits just outside a [BLIP_DP] pin.
 */
private fun ringBitmap(context: Context, n: Int, color: Int, onColor: Int): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (RING_DP * d).toInt()
    val bmp = createBitmap(size, size)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val mid = size / 2f
    val r = BLIP_DP * 0.66f * d
    p.style = Paint.Style.STROKE
    p.strokeWidth = 3f * d
    p.color = 0xFF121212.toInt()
    c.drawCircle(mid, mid, r + 1.5f * d, p)
    p.strokeWidth = 2.5f * d
    p.color = color
    c.drawCircle(mid, mid, r, p)
    // The badge, where the ring meets its top-right diagonal.
    val br = 9.5f * d
    val bx = (mid + r * 0.7071f).coerceAtMost(size - br - 1f)
    val by = (mid - r * 0.7071f).coerceAtLeast(br + 1f)
    p.style = Paint.Style.FILL
    p.color = 0xFF121212.toInt()
    c.drawCircle(bx, by, br + 1.5f * d, p)
    p.color = color
    c.drawCircle(bx, by, br, p)
    p.color = onColor
    p.textAlign = Paint.Align.CENTER
    p.typeface = android.graphics.Typeface.DEFAULT_BOLD
    val label = n.toString()
    p.textSize = (if (label.length > 2) 8.5f else 11f) * d
    c.drawText(label, bx, by - (p.descent() + p.ascent()) / 2, p)
    return bmp
}

@Composable
fun MapScreen(
    pack: MapPack,
    focus: Focus?,
    onFocusHandled: () -> Unit,
    onPickGame: () -> Unit,
    onFilters: () -> Unit,
    onOpenItem: (Item) -> Unit,
    onToggleItem: (Item) -> Unit,
    /** Several pins drawn on the same spot were tapped: let the user choose one. */
    onOpenStack: (List<Item>) -> Unit = { it.firstOrNull()?.let(onOpenItem) },
    /** The item whose sheet is open: its pin is drawn bigger and on top, the others in grey. */
    selectedKey: String? = null,
    /** Set (a new stamp each time) to fit every spot of [selectedKey]'s thing on screen, all numbered. */
    showAll: Long? = null,
    /** The top of the sheet over the map, in window pixels, or null: spots under it count as off screen. */
    sheetTop: Float? = null,
    /** Of [selectedKey]'s spots, the one the map is showing (its arrows): drawn big, with its number. Null: the open one. */
    shownKey: String? = null,
    /** The map was touched (a pan, a zoom, or a tap on no pin): an open sheet goes small and the map bright. */
    onMapTouch: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val hidden by Prefs.hidden.collectAsStateWithLifecycle()
    val layers by Prefs.layer.collectAsStateWithLifecycle()
    val showCollected by Prefs.showCollected.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val layerId = layers[pack.id] ?: pack.layers.first().id
    // The dock's search says where it looks: the whole map ("Search Leonida").
    SearchScopeEffect(null, emptyList(), hint = "Search ${pack.region}")
    val visible = remember(hidden, pack) {
        { id: String -> Prefs.isVisible(hidden, pack.id, id, pack.collection(id)?.visibleByDefault ?: true) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val packNow by rememberUpdatedState(pack)
    // The zoom the camera's bounds were last worked out for.
    var boundZoom by remember { mutableDoubleStateOf(-1.0) }
    var style by remember { mutableStateOf<Style?>(null) }
    // The game whose camera this map has been given (restored or its default view): only then is the camera saved.
    // A new map reports its blank starting view (0, 0) as come to rest before that, which mustn't be kept.
    val cameraFor = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    // Bumped as the camera moves, so the chips for spots off screen follow it.
    var cameraTick by remember { mutableIntStateOf(0) }
    // The winter theme's snow (drawn over the whole app by MainActivity) fades while the map moves.
    DisposableEffect(Unit) { onDispose { MapMotion.moving = false } }
    // The thing's spots while its sheet is open: the open one first, then the others nearest first.
    val spots = remember(pack, selectedKey) { selectedKey?.let(pack::item)?.let(pack::spotsOf).orEmpty() }
    val spotKeys = remember(spots) { spots.map { it.item.key } }
    // Which spot is shown big: the one the arrows went to, else the open one (0).
    val shown = shownKey?.let { k -> spotKeys.indexOf(k).takeIf { it >= 0 } } ?: 0
    val ringColor = MaterialTheme.colorScheme.primary.toArgb()
    val onRingColor = MaterialTheme.colorScheme.onPrimary.toArgb()
    val openItem by rememberUpdatedState(onOpenItem)
    val toggleItem by rememberUpdatedState(onToggleItem)
    val openStack by rememberUpdatedState(onOpenStack)
    val mapTouched by rememberUpdatedState(onMapTouch)
    // The map's tap listeners are set once, when the map is made: they read the pack through this, so a game
    // picked later is the one they look in (they used to keep the first game and find nothing in the next).
    val currentPack by rememberUpdatedState(pack)

    val mapView = remember {
        MapLibre.getInstance(context)
        // Map tiles you've looked at stay on the phone (up to 512 MB), so they open without a connection.
        OfflineManager.getInstance(context).setMaximumAmbientCacheSize(512L * 1024 * 1024, null)
        MapView(context).apply { onCreate(Bundle()) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            // Where the map was left: the Map tab opens there again.
            if (cameraFor.get() == currentPack.id) {
                map?.cameraPosition?.let { c -> c.target?.let { Prefs.setCamera(currentPack.id, it.latitude, it.longitude, c.zoom) } }
            }
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    /**
     * The pins under a tap, the one nearest the finger first, and how many share its spot. Pins are found within
     * [TAP_RADIUS_DP] of the tap, then ranked by the distance from the tap to the middle of each pin's picture
     * (a pin anchored at its tip has its middle above the point), so of two pins close together the one you
     * aimed at wins rather than whichever is drawn on top.
     */
    fun itemsAt(m: MapLibreMap, latLng: LatLng): List<Item> {
        val density = context.resources.displayMetrics.density
        val pt = m.projection.toScreenLocation(latLng)
        val r = TAP_RADIUS_DP * density
        val hit = m.queryRenderedFeatures(RectF(pt.x - r, pt.y - r, pt.x + r, pt.y + r), PINS)
        if (hit.isEmpty()) return emptyList()
        val p = currentPack
        // A pin anchored at its tip (GTAIVMap's teardrops, BLIP_DP * 1.25 tall) has its middle this far above it.
        val pinHalf = BLIP_DP * 1.25f / 2 * density * pinScale(m.cameraPosition.zoom, p)
        data class Hit(val item: Item, val x: Float, val y: Float, val dist: Float)
        val hits = hit.mapNotNull { f ->
            val item = f.getStringProperty("k")?.let(p::item) ?: return@mapNotNull null
            val point = f.geometry() as? Point ?: return@mapNotNull null
            val s = m.projection.toScreenLocation(LatLng(point.latitude(), point.longitude()))
            val cy = if (f.getStringProperty("a") == "bottom") s.y - pinHalf else s.y
            Hit(item, s.x, s.y, kotlin.math.hypot(s.x - pt.x, cy - pt.y))
        }.distinctBy { it.item.key }.sortedBy { it.dist }
        val first = hits.firstOrNull() ?: return emptyList()
        // Pins on (nearly) the same spot can't be told apart by tapping: they all come back.
        val same = SAME_SPOT_DP * density
        return hits.filter { kotlin.math.hypot(it.x - first.x, it.y - first.y) <= same }.map { it.item }
    }

    fun onTap(m: MapLibreMap, latLng: LatLng, long: Boolean): Boolean {
        val items = itemsAt(m, latLng)
        when {
            items.isEmpty() -> { if (!long) mapTouched(); return false }
            items.size > 1 -> { haptic(Haptic.TAP); openStack(items) }
            long -> toggleItem(items[0]) // buzzes as it ticks
            else -> { haptic(Haptic.TAP); openItem(items[0]) }
        }
        return true
    }

    // A new pack: its style, pins and camera (where the map was last left for this game, else the game's own view).
    LaunchedEffect(map, pack) {
        val m = map ?: return@LaunchedEffect
        style = null
        cameraFor.set(null)
        m.setLatLngBoundsForCameraTarget(null) // the last game's bounds would hold this one's camera
        val minZoom = pack.minZoomFor(mapView.width / mapView.resources.displayMetrics.density,
            mapView.height / mapView.resources.displayMetrics.density)
        m.setMinZoomPreference(minZoom)
        m.setMaxZoomPreference(pack.maxZoom)
        // A saved view is used only when it's over the game's map (where its things are, give or take).
        val last = Prefs.camera(pack.id)?.takeIf { (lat, lng, _) ->
            val (x, y) = pack.projection.fromLngLat(lng, lat)
            val xs = pack.items.map { it.x }; val ys = pack.items.map { it.y }
            val mx = (xs.max() - xs.min()) * 0.25; val my = (ys.max() - ys.min()) * 0.25
            x in (xs.min() - mx)..(xs.max() + mx) && y in (ys.min() - my)..(ys.max() + my)
        }
        m.cameraPosition = if (last != null) {
            CameraPosition.Builder().target(LatLng(last.first, last.second)).zoom(last.third.coerceIn(minZoom, pack.maxZoom)).build()
        } else {
            val (lng, lat) = pack.projection.toLngLat(pack.centerX, pack.centerY)
            CameraPosition.Builder().target(LatLng(lat, lng)).zoom(pack.zoom).build()
        }
        boundCamera(m, pack, mapView, m.cameraPosition.zoom)
        boundZoom = m.cameraPosition.zoom
        cameraFor.set(pack.id)
        m.setStyle(Style.Builder().fromJson(styleJson(pack, layerId))) { s ->
            s.addImage("done", pinBitmap(context, R.drawable.ic_check, 0, true))
            for (col in pack.collections) {
                val blip = Blips.get(context, col)
                if (blip != null) {
                    s.addImage("c:${col.id}", blipPin(context, blip, false))
                    s.addImage("d:${col.id}", blipPin(context, blip, true))
                    s.addImage("g:${col.id}", blipPin(context, blip, false, dim = true))
                } else {
                    s.addImage("c:${col.id}", pinBitmap(context, iconRes(context, col.icon), col.color, false))
                    s.addImage("g:${col.id}", pinBitmap(context, iconRes(context, col.icon), col.color, false, dim = true))
                }
            }
            s.addSource(GeoJsonSource(PINS_SOURCE))
            s.addLayer(
                SymbolLayer(PINS, PINS_SOURCE).withProperties(
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconAnchor(Expression.get("a")),
                    PropertyFactory.iconIgnorePlacement(true),
                    *pinLook(pack, null),
                ),
            )
            // Rings and numbers round a thing's spots, above the pins.
            s.addSource(GeoJsonSource(SPOTS_SOURCE))
            s.addLayer(
                SymbolLayer(SPOTS, SPOTS_SOURCE).withProperties(
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconImage(Expression.get("r")),
                    PropertyFactory.iconSize(ringSize(pack)),
                    // A pin standing on its tip has its middle above the point.
                    PropertyFactory.iconOffset(Expression.switchCase(
                        Expression.eq(Expression.get("a"), Expression.literal("bottom")),
                        Expression.literal(arrayOf(0f, -BLIP_DP * 1.25f / 2)), Expression.literal(arrayOf(0f, 0f)),
                    )),
                ),
            )
            style = s
        }
    }
    // Pins follow progress and filters.
    // Only an open item that would be left out changes them (its collection hidden, or found and found ones hidden).
    val openExtra = (spotKeys.ifEmpty { listOfNotNull(selectedKey) }).filter { k ->
        val it = pack.item(k)
        it != null && (!visible(it.collectionId) || (!showCollected && it.done(collected)))
    }.toSet()
    LaunchedEffect(style, collected, visible, showCollected, openExtra) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(PINS_SOURCE) as? GeoJsonSource)?.setGeoJson(pins(pack, collected, visible, showCollected, openExtra))
    }
    // The open item's pin: bigger and on top, the others grey but for the same thing's other spots.
    LaunchedEffect(style, selectedKey, spotKeys, shown) {
        val s = style ?: return@LaunchedEffect
        s.getLayer(PINS)?.setProperties(*pinLook(pack, spotKeys.getOrNull(shown) ?: selectedKey, spotKeys))
    }
    // Those spots get a ring and their number, nearest first, the open one too (1, owner 2026-12-21); the shown one
    // is big.
    val numbered = showAll != null
    LaunchedEffect(style, spots, numbered, ringColor, shown) {
        val s = style ?: return@LaunchedEffect
        val features = spots.mapIndexedNotNull { i, spot ->
            val name = "s:${i + 1}"
            s.addImage(name, ringBitmap(context, i + 1, ringColor, onRingColor))
            val col = pack.collection(spot.item.collectionId)
            val (lng, lat) = pack.projection.toLngLat(spot.item.x, spot.item.y)
            Feature.fromGeometry(Point.fromLngLat(lng, lat)).apply {
                addStringProperty("r", name)
                addBooleanProperty("big", i == shown)
                addStringProperty("a", if (col?.anchorBottom == true && col.blip != null) "bottom" else "center")
            }
        }
        (s.getSource(SPOTS_SOURCE) as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }
    // The chosen map layer.
    LaunchedEffect(style, layerId) {
        val s = style ?: return@LaunchedEffect
        for (l in pack.layers) {
            s.getLayer("raster-${l.id}")?.setProperties(PropertyFactory.visibility(if (l.id == layerId) Property.VISIBLE else Property.NONE))
        }
        pack.layers.firstOrNull { it.id == layerId }?.let { l ->
            s.getLayer("background")?.setProperties(PropertyFactory.backgroundColor(l.background))
        }
    }
    var boxTop by remember { mutableFloatStateOf(0f) }
    var headerBottom by remember { mutableFloatStateOf(0f) }
    var hopZoom by remember { mutableStateOf<Double?>(null) }
    val hopScope = rememberCoroutineScope()
    var hopJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // While a hop moves the camera frame by frame, the camera listeners neither save it nor count it as stopped.
    val hopping = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    // From one spot to another: out a little and across, then back in, the spot in the clear part above the sheet.
    suspend fun hop(m: MapLibreMap, lat: Double, lng: Double) {
        val density = context.resources.displayMetrics.density
        val heightDp = mapView.height / density
        val top = headerBottom / density
        val bottom = sheetTop?.let { (it - boxTop) / density } ?: (heightDp * 0.6f)
        val at = ((top + bottom) / 2).toDouble().coerceIn(heightDp * 0.15, heightDp * 0.6)
        // A press during a hop keeps the zoom the hops started from, not the zoomed-out one of the hop in flight.
        val zoom = hopZoom ?: m.cameraPosition.zoom
        hopZoom = zoom
        val out = (zoom - 1.2).coerceAtLeast(pack.minZoom)
        val from = m.cameraPosition.target ?: return
        val target = LatLng(latBelow(lat, heightDp * 0.5 - at, zoom), lng)
        // One continuous move on a spring, set frame by frame (owner, 2026-12-21: the two eased legs it was made of
        // stopped and started again half-way, which looked jittery): across in a straight line while the zoom dips
        // out and back in, peaking half-way.
        val fromZoom = m.cameraPosition.zoom
        val dip = zoom - out
        hopping.set(true)
        MapMotion.moving = true
        try {
            androidx.compose.animation.core.animate(
                0f, 1f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 45f),
            ) { v, _ ->
                val t = v.toDouble()
                val z = fromZoom + (zoom - fromZoom) * t - dip * Math.sin(Math.PI * t)
                val ll = LatLng(from.latitude + (target.latitude - from.latitude) * t, from.longitude + (target.longitude - from.longitude) * t)
                m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(ll).zoom(z).build()))
            }
        } finally {
            hopping.set(false)
            MapMotion.moving = false
            m.cameraPosition.target?.let { Prefs.setCamera(pack.id, it.latitude, it.longitude, m.cameraPosition.zoom) }
        }
        hopZoom = null
        // Where it ended up, against where it was meant to (the smoke test reads this).
        val p = m.projection.toScreenLocation(LatLng(lat, lng))
        android.util.Log.d("MapHop", "spot at %.0f,%.0f dp, aimed at %.0f,%.0f dp, zoom %.1f".format(
            p.x / density, p.y / density, mapView.width / density / 2, at, m.cameraPosition.zoom))
    }

    // The open item's pin under the sheet or the cards once the sheet has settled (owner, 2026-12-21: opened from a
    // list, the sheet covered it): the map slides it into the clear part between them.
    val sheetTopNow by rememberUpdatedState(sheetTop)
    LaunchedEffect(selectedKey, map) {
        val m = map ?: return@LaunchedEffect
        val item = selectedKey?.let { pack.item(it) } ?: return@LaunchedEffect
        if (showAll != null) return@LaunchedEffect
        // the sheet in place (its top still for a moment) and the camera stopped
        snapshotFlow { sheetTopNow }.filterNotNull().debounce(300).first()
        snapshotFlow { MapMotion.moving }.first { !it }
        val top = sheetTopNow ?: return@LaunchedEffect
        val density = context.resources.displayMetrics.density
        val (lng, lat) = pack.projection.toLngLat(item.x, item.y)
        val p = m.projection.toScreenLocation(LatLng(lat, lng))
        val clearTop = headerBottom + 24 * density
        val clearBottom = top - boxTop - 32 * density
        if (clearBottom <= clearTop) return@LaunchedEffect
        val margin = 24 * density
        if (p.y in clearTop..clearBottom && p.x in margin..(mapView.width - margin)) return@LaunchedEffect
        val aimX = mapView.width / 2f
        val aimY = (clearTop + clearBottom) / 2
        val centre = m.projection.fromScreenLocation(android.graphics.PointF(mapView.width / 2f + (p.x - aimX), mapView.height / 2f + (p.y - aimY)))
        m.animateCamera(CameraUpdateFactory.newLatLng(centre), 450)
    }

    // An item asked for from Collections or search: fly there and open it.
    LaunchedEffect(map, style, focus) {
        val m = map ?: return@LaunchedEffect
        if (style == null) return@LaunchedEffect
        val f = focus ?: return@LaunchedEffect
        if (f.packId != pack.id) return@LaunchedEffect
        val item = pack.item(f.key) ?: return@LaunchedEffect onFocusHandled()
        val (lng, lat) = pack.projection.toLngLat(item.x, item.y)
        if (f.hop) {
            // Its own scope: clearing the request (below) restarts this effect, which would cancel a hop run here
            // after its first leg, leaving the map zoomed out half-way.
            hopJob?.cancel()
            hopJob = hopScope.launch { hop(m, lat, lng) }
            onFocusHandled()
            return@LaunchedEffect
        }
        val zoom = maxOf(m.cameraPosition.zoom, pack.zoom + 2).coerceAtMost(pack.maxZoom - 1)
        // The sheet covers the lower part of the screen: put the item in the free part above it, under the chips.
        val heightDp = mapView.height / context.resources.displayMetrics.density
        val target = latBelow(lat, heightDp * (0.5 - ITEM_AT), zoom)
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(target, lng), zoom), 600)
        if (f.open) openItem(item)
        onFocusHandled()
    }
    // The map's own area, and the part the top cards cover, for fitting spots and placing chips.
    // "Show all": every spot of the thing on screen, clear of the cards above and the small sheet below.
    LaunchedEffect(map, style, showAll) {
        val m = map ?: return@LaunchedEffect
        if (style == null || showAll == null || spots.size < 2) return@LaunchedEffect
        val bounds = org.maplibre.android.geometry.LatLngBounds.Builder().apply {
            spots.forEach { sp -> val (lng, lat) = pack.projection.toLngLat(sp.item.x, sp.item.y); include(LatLng(lat, lng)) }
        }.build()
        val d = context.resources.displayMetrics.density
        val pad = (40 * d).toInt()
        // The small sheet that stays up while they're all shown.
        val bottom = (200 * d).toInt() + pad
        val top = headerBottom.toInt() + pad
        m.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad, top, pad, bottom), 700)
    }

    var boxHeight by remember { mutableStateOf(0) }
    var boxWidth by remember { mutableStateOf(0) }
    // The view's size known or changed (turned, split screen): zoom out as far as the whole map fits, no further.
    LaunchedEffect(map, pack, boxWidth, boxHeight) {
        val m = map ?: return@LaunchedEffect
        if (boxWidth > 0 && boxHeight > 0) limitCamera(m, pack, mapView)
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        boxTop = it.positionInWindow().y; boxHeight = it.size.height; boxWidth = it.size.width
    }) {
        AndroidView(
            factory = {
                mapView.also { v ->
                    v.getMapAsync { m ->
                        m.uiSettings.isAttributionEnabled = false
                        m.uiSettings.isLogoEnabled = false
                        m.uiSettings.isCompassEnabled = false
                        m.uiSettings.isRotateGesturesEnabled = false
                        m.uiSettings.isTiltGesturesEnabled = false
                        m.addOnMapClickListener { ll -> onTap(m, ll, long = false) }
                        m.addOnMapLongClickListener { ll -> onTap(m, ll, long = true) }
                        m.addOnCameraMoveListener {
                            cameraTick++
                            // Zooming changes how much shows, so how far the middle may go (see boundCamera).
                            val z = m.cameraPosition.zoom
                            if (kotlin.math.abs(z - boundZoom) > 0.02) { boundZoom = z; boundCamera(m, packNow, mapView, z) }
                        }
                        m.addOnCameraMoveStartedListener { reason ->
                            MapMotion.moving = true
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                hopJob?.cancel() // a finger on the map stops a hop in flight
                                hopZoom = null; mapTouched()
                            }
                        }
                        m.addOnCameraIdleListener {
                            cameraTick++
                            if (hopping.get()) return@addOnCameraIdleListener
                            MapMotion.moving = false
                            if (cameraFor.get() == currentPack.id) {
                                m.cameraPosition.target?.let { Prefs.setCamera(currentPack.id, it.latitude, it.longitude, m.cameraPosition.zoom) }
                            }
                        }
                        map = m
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Counts every collectible in the game, whatever the map is showing.
        val allKeys = remember(pack) { pack.collections.flatMapTo(HashSet()) { it.keys } }
        val done = allKeys.count { it in collected }
        // Spots of the open thing that are off screen (or under the sheet): a chip at the edge points to them.
        map?.let { m ->
            OffScreenSpots(m, pack, spots, { cameraTick }, headerBottom, sheetTop?.let { it - boxTop }, numbered, shown)
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp).onGloballyPositioned { headerBottom = it.boundsInParent().bottom }) {
            // The game (40%) and the progress (60%) on one row, the same height, above the filter chips.
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GameCard(pack, onPickGame, Modifier.weight(0.4f).fillMaxHeight())
                ProgressCard(done, allKeys.size, Modifier.weight(0.6f).fillMaxHeight())
            }
            FilterChips(pack, visible, onFilters)
        }

        // The buttons sit above the dock, or above an open sheet when there's room for them between it and the cards.
        val density = androidx.compose.ui.platform.LocalDensity.current
        val underSheet = sheetTop?.let { with(density) { (boxTop + boxHeight - it).coerceAtLeast(0f).toDp() } }
        val roomy = underSheet == null || with(density) { (sheetTop - boxTop - headerBottom).toDp() } > 240.dp
        // Straight from the sheet's top, which moves on its own spring: the buttons ride on it without lagging.
        val lift = maxOf(LocalDockInset.current, underSheet ?: 0.dp)
        androidx.compose.animation.AnimatedVisibility(
            visible = roomy,
            enter = androidx.compose.animation.fadeIn(io.github.stephenjoy98.common.theme.effectsSpring()),
            exit = androidx.compose.animation.fadeOut(io.github.stephenjoy98.common.theme.effectsSpring()),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
        Column(
            Modifier.padding(bottom = lift).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            ZoomButtons(
                onZoomIn = { map?.animateCamera(CameraUpdateFactory.zoomBy(1.0), 250) },
                onZoomOut = { map?.animateCamera(CameraUpdateFactory.zoomBy(-1.0), 250) },
            )
            if (pack.layers.size > 1) {
                val i = pack.layers.indexOfFirst { it.id == layerId }.coerceAtLeast(0)
                val next = pack.layers[(i + 1) % pack.layers.size]
                val icon = when (next.id) {
                    "night" -> R.drawable.ic_dark_mode
                    "day" -> R.drawable.ic_light_mode
                    "satellite" -> R.drawable.ic_terrain
                    else -> R.drawable.ic_map
                }
                SmallFloatingActionButton(
                    onClick = { haptic(Haptic.SELECT); Prefs.setLayer(pack.id, next.id) },
                    containerColor = dockColor(),
                    modifier = Modifier.size(56.dp).snowCap(16.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { MaterialIcon(icon, "Show the ${next.name.lowercase()} map") }
            }
            SmallFloatingActionButton(
                onClick = tapped(onClick = onFilters),
                containerColor = dockColor(),
                modifier = Modifier.size(56.dp).snowCap(16.dp),
                shape = RoundedCornerShape(16.dp),
            ) { MaterialIcon(R.drawable.ic_layers, "What the map shows") }
        }
        }
    }
}

/**
 * Chips at the edge of the map for the open thing's spots that are out of sight: an arrow pointing their way and
 * their numbers ("5–7"). Tapping one brings the nearest of them into view. [top] and [bottom] (pixels in the map)
 * bound the clear part of the map, between the cards and the sheet.
 */
@Composable
private fun OffScreenSpots(
    m: MapLibreMap, pack: MapPack, spots: List<io.github.stephenjoy98.waypoint.pack.Spot>, tick: () -> Int,
    top: Float, bottom: Float?, numbered: Boolean, shown: Int = 0,
) {
    if (spots.size < 2) return
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        if (size.width == 0) return@Box
        tick() // read here, so only the chips follow the camera
        val margin = 28 * density
        val left = margin; val right = size.width - margin
        val topY = top + margin; val bottomY = (bottom ?: size.height.toFloat()) - margin - if (bottom == null) 96 * density else 0f
        if (bottomY <= topY) return@Box
        val cx = (left + right) / 2; val cy = (topY + bottomY) / 2
        data class Off(val n: Int, val spot: io.github.stephenjoy98.waypoint.pack.Spot, val angle: Double)
        val off = spots.mapIndexedNotNull { i, sp ->
            // The shown spot is in the middle; the open one gets a chip once the arrows have left it.
            if (i == shown && !numbered) return@mapIndexedNotNull null
            val (lng, lat) = pack.projection.toLngLat(sp.item.x, sp.item.y)
            val p = m.projection.toScreenLocation(LatLng(lat, lng))
            if (p.x in left..right && p.y in topY..bottomY) null
            else Off(i + 1, sp, Math.atan2((p.y - cy).toDouble(), (p.x - cx).toDouble()))
        }
        // Eight ways round the edge; each gets one chip.
        val groups = off.groupBy { Math.floorMod(Math.round(it.angle / (Math.PI / 4)).toInt(), 8) }
        class Chip(val dir: Int, val x: Float, val y: Float, val label: String, val nearest: Off)
        val chips = groups.map { (dir, list) ->
            val a = dir * Math.PI / 4
            val dx = Math.cos(a); val dy = Math.sin(a)
            // Where that way meets the edge of the clear part.
            val tx = if (dx != 0.0) ((if (dx > 0) right else left) - cx) / dx else Double.MAX_VALUE
            val ty = if (dy != 0.0) ((if (dy > 0) bottomY else topY) - cy) / dy else Double.MAX_VALUE
            val t = minOf(Math.abs(tx), Math.abs(ty))
            Chip(dir, (cx + dx * t).toFloat(), (cy + dy * t).toFloat(), spotLabel(list.map { it.n }), list.minBy { it.n })
        }.sortedBy { it.nearest.n }
        // All the chips in one layout, so none covers another: the nearest spots' chip goes where it points, and a
        // chip that would overlap one already placed slides along the edge until it's clear.
        androidx.compose.ui.layout.Layout(
            content = {
                for (chip in chips) {
                    Surface(
                        onClick = tapped {
                            val (lng, lat) = pack.projection.toLngLat(chip.nearest.spot.item.x, chip.nearest.spot.item.y)
                            val zoom = m.cameraPosition.zoom
                            val shift = (cy - size.height / 2f) / density
                            m.animateCamera(CameraUpdateFactory.newLatLng(LatLng(latBelow(lat, -shift.toDouble(), zoom), lng)), 600)
                        },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 3.dp,
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            MaterialIcon(
                                R.drawable.ic_arrow_upward, "Towards spot ${chip.label}",
                                Modifier.size(16.dp).graphicsLayer { rotationZ = (chip.dir * 45 + 90).toFloat() },
                            )
                            Text(chip.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val gap = 6 * density
            val minX = 4 * density; val minY = topY - margin + 4 * density; val maxY = bottomY + margin - 4 * density
            val placed = mutableListOf<RectF>()
            // The spot on show (big, in the middle) is kept clear: chips slide off it like off each other, and when
            // the map is too short for that, a chip may overlap another chip but still not the spot.
            val keepClear = spots.getOrNull(shown)?.let { sp ->
                val (lng, lat) = pack.projection.toLngLat(sp.item.x, sp.item.y)
                val p = m.projection.toScreenLocation(LatLng(lat, lng))
                val r = 30 * density
                RectF(p.x - r, p.y - r, p.x + r, p.y + r)
            }
            keepClear?.let { placed += it }
            val rects = placeables.mapIndexed { i, pl ->
                val chip = chips[i]
                val w = pl.width.toFloat(); val h = pl.height.toFloat()
                fun rect(x: Float, y: Float): RectF {
                    val px = (x - w / 2).coerceIn(minX, size.width - w - minX)
                    val py = (y - h / 2).coerceIn(minY, (maxY - h).coerceAtLeast(minY))
                    return RectF(px, py, px + w, py + h)
                }
                fun clear(r: RectF) = placed.none { RectF.intersects(RectF(it.left - gap, it.top - gap, it.right + gap, it.bottom + gap), r) }
                // Along a top or bottom edge, slide sideways; along a side, slide up and down; then anywhere near.
                val alongX = chip.dir == 2 || chip.dir == 6 || (chip.dir % 2 == 1 && Math.abs(chip.y - cy) > Math.abs(chip.x - cx))
                var best = rect(chip.x, chip.y)
                if (!clear(best)) {
                    val step = if (alongX) w + gap else h + gap
                    val tries = (1..12).flatMap { k -> listOf(k, -k) }.map { k ->
                        if (alongX) rect(chip.x + k * step, chip.y) else rect(chip.x, chip.y + k * step)
                    } + (1..6).flatMap { k -> listOf(k, -k) }.map { k ->
                        if (alongX) rect(chip.x, chip.y + k * (h + gap)) else rect(chip.x + k * (w + gap), chip.y)
                    }
                    best = tries.firstOrNull(::clear)
                        ?: keepClear?.let { k -> (listOf(best) + tries).firstOrNull { !RectF.intersects(it, k) } }
                        ?: best
                }
                placed += best
                best
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeables.forEachIndexed { i, pl -> pl.place(rects[i].left.toInt(), rects[i].top.toInt()) }
            }
        }
    }
}

/**
 * What a chip says about the spots it points to: their numbers as short ranges ("5–7", "2, 9") when there are a
 * few, else the nearest and how many more ("2 +14").
 */
internal fun spotLabel(numbers: List<Int>): String {
    val sorted = numbers.sorted()
    val ranges = numberRanges(sorted)
    return if (sorted.size <= 3 || !ranges.contains(",") && !ranges.endsWith("…")) ranges else "${sorted.first()} +${sorted.size - 1}"
}

/** Spot numbers as short ranges: [5, 6, 7, 9] → "5–7, 9"; past three parts, "…". */
internal fun numberRanges(numbers: List<Int>): String {
    val parts = mutableListOf<String>()
    var start = -1; var prev = -1
    for (n in numbers.sorted()) {
        if (start < 0) { start = n; prev = n; continue }
        if (n == prev + 1) { prev = n; continue }
        parts += if (start == prev) "$start" else "$start–$prev"
        start = n; prev = n
    }
    if (start >= 0) parts += if (start == prev) "$start" else "$start–$prev"
    return if (parts.size > 3) parts.take(3).joinToString(", ") + "…" else parts.joinToString(", ")
}

@Composable
private fun FilterChips(pack: MapPack, visible: (String) -> Boolean, onFilters: () -> Unit) {
    val shown = pack.collections.count { visible(it.id) }
    val haptic = rememberHaptic()
    Row(
        // A little more room above the chips with the winter theme on, for the snow on them (the row clips). The chips
    // are drawn 8 dp down their 48 dp touch areas, so their snow is too.
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)
            .padding(top = if (LocalSnow.current) 10.dp else 8.dp, bottom = if (LocalSnow.current) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val colors = FilterChipDefaults.filterChipColors(
            containerColor = dockColor(),
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        )
        // Like the dock: no outline, and lifted off the map.
        val border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = Color.Transparent)
        val elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp)
        FilterChip(
            selected = true, onClick = tapped(onClick = onFilters), colors = colors, border = null, elevation = elevation,
            modifier = Modifier.snowCap(8.dp, top = 8.dp),
            label = { Text(if (shown == pack.collections.size) "Showing all" else "Showing $shown of ${pack.collections.size}") },
            leadingIcon = { MaterialIcon(R.drawable.ic_tune, null, Modifier.size(18.dp)) },
        )
        // One chip per section: on when every collection in it shows.
        for (section in pack.sections) {
            val on = section.collections.all { visible(it.id) }
            FilterChip(
                selected = on, colors = colors, border = if (on) null else border, elevation = elevation,
                modifier = Modifier.snowCap(8.dp, top = 8.dp),
                onClick = { haptic(if (on) Haptic.OFF else Haptic.ON); section.collections.forEach { Prefs.setVisible(pack.id, it.id, it.visibleByDefault, !on) } },
                label = { Text(section.name) },
            )
        }
    }
}

/** The game, to change it: the search is the dock's search button, which says "Search Leonida" here. */
@Composable
private fun GameCard(pack: MapPack, onPickGame: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = tapped(onClick = onPickGame), shape = RoundedCornerShape(16.dp),
        color = dockColor(), shadowElevation = 3.dp, modifier = modifier.snowCap(16.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MaterialIcon(R.drawable.ic_sports_esports, null, Modifier.size(20.dp))
            Text(
                pack.short, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            MaterialIcon(R.drawable.ic_expand_more, "Change game", Modifier.size(20.dp))
        }
    }
}

/** Found of every collectible in the game, with a bar. */
@Composable
private fun ProgressCard(done: Int, total: Int, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = dockColor(), shadowElevation = 3.dp, modifier = modifier.snowCap(16.dp)) {
        Column(Modifier.fillMaxHeight().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
            Text("%,d of %,d found".format(done, total), style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done.toFloat() / total },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                drawStopIndicator = {},
            )
        }
    }
}

/** Zoom in above zoom out, in one pill, as in Location Ticker (heat-map). */
@Composable
private fun ZoomButtons(onZoomIn: () -> Unit, onZoomOut: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = dockColor(), shadowElevation = 3.dp, modifier = Modifier.snowCap(16.dp)) {
        Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = tapped(onClick = onZoomIn), modifier = Modifier.size(56.dp)) { MaterialIcon(R.drawable.ic_add, "Zoom in") }
            HorizontalDivider(Modifier.width(28.dp), color = MaterialTheme.colorScheme.outlineVariant)
            IconButton(onClick = tapped(onClick = onZoomOut), modifier = Modifier.size(56.dp)) { MaterialIcon(R.drawable.ic_remove, "Zoom out") }
        }
    }
}

/** A colour from a pack (ARGB int) for Compose. */
fun packColor(argb: Int) = Color(argb)

/** Whether the map is moving, for the winter theme's snow, which fades meanwhile so panning stays smooth. */
object MapMotion {
    var moving by mutableStateOf(false)
}
