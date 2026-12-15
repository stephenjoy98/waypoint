package io.github.stephenjoy98.waypoint.ui

import androidx.compose.material3.FloatingActionButtonDefaults
import io.github.stephenjoy98.common.haptics.*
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import io.github.stephenjoy98.waypoint.progress.Progress
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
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
data class Focus(val packId: String, val key: String, val stamp: Long = System.nanoTime())

private const val PINS = "pins"
private const val PINS_SOURCE = "pins-source"
private const val PIN_DP = 30
// Marker pictures are drawn a little larger: their outlines and tiles leave less room for the symbol.
private const val BLIP_DP = 34
// How far from a pin a tap still finds it (pins are then ranked by distance, so the nearest wins).
private const val TAP_RADIUS_DP = 20
// Pins closer than this on screen are on the same spot: a tap there offers all of them.
private const val SAME_SPOT_DP = 3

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
 * The pins as GeoJSON: visible collections only, ticked-off ones too unless they're hidden. The open item ([open]) is
 * always there, even when its collection is hidden or it's found, so the map shows where the sheet's item is.
 */
private fun pins(
    pack: MapPack, collected: Set<String>, visible: (String) -> Boolean, showCollected: Boolean, open: String? = null,
): FeatureCollection {
    val features = ArrayList<Feature>(pack.items.size)
    for (col in pack.collections) {
        val shown = visible(col.id)
        if (!shown && (open == null || col.items.none { it.key == open })) continue
        for (item in col.items) {
            if (!shown && item.key != open) continue
            val done = item.done(collected)
            if (done && !showCollected && item.key != open) continue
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
 * drawn on top, and every other pin shows its grey picture ("g"), so it's clear which one the sheet is about.
 */
private fun pinLook(pack: MapPack, selected: String?): Array<org.maplibre.android.style.layers.PropertyValue<*>> {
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
    return arrayOf(
        PropertyFactory.iconImage(Expression.switchCase(isSelected, Expression.get("img"), Expression.get("g"))),
        PropertyFactory.symbolSortKey(Expression.switchCase(isSelected, Expression.literal(2), Expression.get("o"))),
        PropertyFactory.iconSize(sizeByZoom),
    )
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
    val visible = remember(hidden, pack.id) {
        { id: String -> Prefs.isVisible(hidden, pack.id, id, pack.collection(id)?.visibleByDefault ?: true) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val openItem by rememberUpdatedState(onOpenItem)
    val toggleItem by rememberUpdatedState(onToggleItem)
    val openStack by rememberUpdatedState(onOpenStack)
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
            items.isEmpty() -> return false
            items.size > 1 -> { haptic(Haptic.TAP); openStack(items) }
            long -> toggleItem(items[0]) // buzzes as it ticks
            else -> { haptic(Haptic.TAP); openItem(items[0]) }
        }
        return true
    }

    // A new pack: its style, pins and camera.
    LaunchedEffect(map, pack.id) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setMinZoomPreference(pack.minZoom)
        m.setMaxZoomPreference(pack.maxZoom)
        val (lng, lat) = pack.projection.toLngLat(pack.centerX, pack.centerY)
        m.cameraPosition = CameraPosition.Builder().target(LatLng(lat, lng)).zoom(pack.zoom).build()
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
            style = s
        }
    }
    // Pins follow progress and filters.
    // Only an open item that would be left out changes them (its collection hidden, or found and found ones hidden).
    val openExtra = selectedKey?.takeIf { k ->
        val it = pack.item(k)
        it != null && (!visible(it.collectionId) || (!showCollected && it.done(collected)))
    }
    LaunchedEffect(style, collected, visible, showCollected, openExtra) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(PINS_SOURCE) as? GeoJsonSource)?.setGeoJson(pins(pack, collected, visible, showCollected, openExtra))
    }
    // The open item's pin: bigger and on top, the others grey.
    LaunchedEffect(style, selectedKey) {
        val s = style ?: return@LaunchedEffect
        s.getLayer(PINS)?.setProperties(*pinLook(pack, selectedKey))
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
    // An item asked for from Collections or search: fly there and open it.
    LaunchedEffect(map, style, focus) {
        val m = map ?: return@LaunchedEffect
        if (style == null) return@LaunchedEffect
        val f = focus ?: return@LaunchedEffect
        if (f.packId != pack.id) return@LaunchedEffect
        val item = pack.item(f.key) ?: return@LaunchedEffect onFocusHandled()
        val (lng, lat) = pack.projection.toLngLat(item.x, item.y)
        val zoom = maxOf(m.cameraPosition.zoom, pack.zoom + 2).coerceAtMost(pack.maxZoom - 1)
        // The sheet covers the lower part of the screen: put the item in the free part above it, under the chips.
        val heightDp = mapView.height / context.resources.displayMetrics.density
        val target = latBelow(lat, heightDp * (0.5 - ITEM_AT), zoom)
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(target, lng), zoom), 600)
        openItem(item)
        onFocusHandled()
    }

    Box(Modifier.fillMaxSize()) {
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
                        map = m
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Counts every collectible in the game, whatever the map is showing.
        val allKeys = remember(pack.id) { pack.collections.flatMapTo(HashSet()) { it.keys } }
        val done = allKeys.count { it in collected }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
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

        Column(
            Modifier.align(Alignment.BottomEnd).padding(bottom = LocalDockInset.current).padding(16.dp),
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
                    modifier = Modifier.size(56.dp).floatShadow(RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp), elevation = noFabShadow(),
                ) { MaterialIcon(icon, "Show the ${next.name.lowercase()} map") }
            }
            SmallFloatingActionButton(
                onClick = tapped(onClick = onFilters),
                containerColor = dockColor(),
                modifier = Modifier.size(56.dp).floatShadow(RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp), elevation = noFabShadow(),
            ) { MaterialIcon(R.drawable.ic_layers, "What the map shows") }
        }
    }
}

@Composable
private fun FilterChips(pack: MapPack, visible: (String) -> Boolean, onFilters: () -> Unit) {
    val shown = pack.collections.count { visible(it.id) }
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val colors = FilterChipDefaults.filterChipColors(
            containerColor = dockColor(),
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        )
        // Like the dock: no outline, and lifted off the map.
        val border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = Color.Transparent)
        val elevation = FilterChipDefaults.filterChipElevation(elevation = 0.dp)
        val chipShadow = Modifier.floatShadow(FilterChipDefaults.shape, 6.dp)
        FilterChip(
            selected = true, onClick = tapped(onClick = onFilters), colors = colors, border = null, elevation = elevation, modifier = chipShadow,
            label = { Text(if (shown == pack.collections.size) "Showing all" else "Showing $shown of ${pack.collections.size}") },
            leadingIcon = { MaterialIcon(R.drawable.ic_tune, null, Modifier.size(18.dp)) },
        )
        // One chip per section: on when every collection in it shows.
        for (section in pack.sections) {
            val on = section.collections.all { visible(it.id) }
            FilterChip(
                selected = on, colors = colors, border = if (on) null else border, elevation = elevation, modifier = chipShadow,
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
        color = dockColor(), modifier = modifier.floatShadow(RoundedCornerShape(16.dp)),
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
    Surface(shape = RoundedCornerShape(16.dp), color = dockColor(), modifier = modifier.floatShadow(RoundedCornerShape(16.dp))) {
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
    Surface(shape = RoundedCornerShape(16.dp), color = dockColor(), modifier = Modifier.floatShadow(RoundedCornerShape(16.dp))) {
        Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = tapped(onClick = onZoomIn), modifier = Modifier.size(56.dp)) { MaterialIcon(R.drawable.ic_add, "Zoom in") }
            HorizontalDivider(Modifier.width(28.dp), color = MaterialTheme.colorScheme.outlineVariant)
            IconButton(onClick = tapped(onClick = onZoomOut), modifier = Modifier.size(56.dp)) { MaterialIcon(R.drawable.ic_remove, "Zoom out") }
        }
    }
}

/** A colour from a pack (ARGB int) for Compose. */
fun packColor(argb: Int) = Color(argb)

/** No elevation of the button's own: [floatShadow] draws its shadow. */
@Composable
private fun noFabShadow() = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
