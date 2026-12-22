package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.winter.snowCap
import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.draw.drawWithContent
import io.github.stephenjoy98.common.settings.tileShape
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import io.github.stephenjoy98.common.theme.effectsSpring
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Blips
import io.github.stephenjoy98.waypoint.pack.Collection
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.pack.Spot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.stephenjoy98.waypoint.pack.alphabetical
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import io.github.stephenjoy98.common.theme.LocalExpressive

/** A collection's badge: its own marker picture when it has one, else its colour in a circle with its icon in white. */
@Composable
fun CollectionBadge(collection: Collection, size: Int = 40) {
    val context = LocalContext.current
    val blip = remember(collection.blip) { Blips.get(context, collection)?.asImageBitmap() }
    if (blip != null) {
        Image(blip, null, Modifier.size(size.dp))
        return
    }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(packColor(collection.color)),
        contentAlignment = Alignment.Center,
    ) {
        MaterialIcon(iconRes(context, collection.icon), null, Modifier.size((size * 0.5f).dp), Color.White)
    }
}

/**
 * Handles Back inside a bottom sheet. The sheet is a dialog with its own back dispatcher, which an ordinary
 * BackHandler (on the activity's) never hears; this one is added to the dialog's, ahead of the sheet's own
 * dismiss-on-back, so Back can mean something other than a swipe down or a tap outside.
 */
@Composable
fun SheetBackHandler(onBack: () -> Unit) {
    val view = LocalView.current
    val current by rememberUpdatedState(onBack)
    DisposableEffect(view) {
        var v: android.view.ViewParent? = view.parent
        while (v != null && v !is DialogWindowProvider) v = v.parent
        val dialog = (v as? DialogWindowProvider)?.window?.callback as? ComponentDialog
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = current()
        }
        dialog?.onBackPressedDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }
}

/** The nearest item of [item]'s collection that isn't ticked off yet. */
fun nextNearby(pack: MapPack, item: Item, collected: Set<String>): Item? {
    val col = pack.collection(item.collectionId) ?: return null
    return col.items.filter { it.key != item.key && !it.done(collected) }
        .minByOrNull { (it.x - item.x) * (it.x - item.x) + (it.y - item.y) * (it.y - item.y) }
}

/** The sheet for one item: its picture, where it belongs, Mark collected and Next nearby. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemSheet(
    pack: MapPack, item: Item, onDismiss: () -> Unit, onGoTo: (Item) -> Unit,
    /** Back pressed: by default the same as [onDismiss]; set to go back to the page the item was opened from. */
    onBack: (() -> Unit)? = null,
    /** "Show all" on the card of a thing found at several spots: fit them all on the map. */
    onShowAll: (() -> Unit)? = null,
    /** Where the sheet's top is, in window pixels, as it moves: the map keeps its chips above it. */
    onTop: (Float) -> Unit = {},
    /** Small: only the title and the buttons, the map in full view (after a touch on the map or a swipe down). */
    small: Boolean = false,
    onSmallChange: (Boolean) -> Unit = {},
    /** Which of a thing's spots the map is at (0: the one it was opened on), and going to another. */
    spotIndex: Int = 0,
    onSpot: (Int) -> Unit = {},
) {
    val haptic = rememberHaptic()
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val col = pack.collection(item.collectionId) ?: return
    val done = item.done(collected)
    val found = col.found(collected)
    val spots = remember(pack, item.key) { pack.spotsOf(item) }
    // A thing at several spots keeps the top of the map in sight, where its other spots are ringed and numbered.
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    // A thing at several spots gets a little more room, for its list under the still top.
    val maxHeight = (screen * if (spots.size > 1) 0.72f else 0.75f).dp
    val repeated = spots.size > 1
    // A thing's list of spots shows once the sheet is pulled up (owner, 2026-12-21): it opens lower, down to "At N
    // spots", so the map above it keeps the spot in sight.
    var grown by remember(item.key) { mutableStateOf(false) }
    LaunchedEffect(small) { if (small) grown = false }
    MapSheet(
        small = small, onSmallChange = onSmallChange, onClosed = onBack ?: onDismiss, onTop = onTop,
        maxHeight = maxHeight, key = item.key,
        canGrow = repeated, grown = grown, onGrownChange = { grown = it },
    ) { scroll ->
        // A thing at several spots keeps its top still and scrolls only its list of spots; anything else scrolls whole.
        Column(
            Modifier.fillMaxWidth()
                .then(if (repeated) Modifier else Modifier.nestedScroll(scroll).verticalScroll(rememberScrollState(), enabled = !small))
                .padding(horizontal = 16.dp).navigationBarsPadding(),
        ) {
            Expands(!small) {
                pack.pictureUrl(item)?.let { url ->
                    Column {
                        WebImage(url, Modifier.fillMaxWidth().aspectRatio(if (repeated) 2.4f else 16f / 9f).clip(RoundedCornerShape(16.dp)))
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CollectionBadge(col)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleLarge, maxLines = if (small) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${col.name} · $found of ${col.total} found",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Expands(!small) {
                Column {
                    item.description?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                    if (item.hasChecklist) Checklist(pack, item, collected)
                }
            }
            // Mark found on the left; on the right the arrows through a thing's spots, or Next nearby for anything else
            // (owner, 2026-12-21: a thing with a list of spots steps through it, so it needs no Next nearby). Each sits
            // in the middle of its half of the row (owner, 2026-12-22: the gap between them looked odd).
            val tight = ButtonDefaults.ContentPadding
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
              Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (done) {
                    OutlinedButton(onClick = { mark(pack, item.keys, false, item.collectionId, haptic) }, contentPadding = tight) {
                        MaterialIcon(R.drawable.ic_check_circle, null, Modifier.size(18.dp))
                        Text(if (item.hasChecklist) "All done" else "Found", Modifier.padding(start = 8.dp))
                    }
                } else {
                    Button(onClick = { mark(pack, item.keys, true, item.collectionId, haptic) }, contentPadding = tight) {
                        MaterialIcon(R.drawable.ic_check_circle, null, Modifier.size(18.dp))
                        Text(if (item.hasChecklist) "Tick all" else "Mark found", Modifier.padding(start = 8.dp))
                    }
                }
              }
              Spacer(Modifier.width(8.dp))
              Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (repeated) {
                    SpotArrows(
                        onPrevious = { onSpot((spotIndex - 1 + spots.size) % spots.size) },
                        onNext = { onSpot((spotIndex + 1) % spots.size) },
                    )
                } else {
                    val next = nextNearby(pack, item, collected)
                    OutlinedButton(enabled = next != null, onClick = tapped { next?.let(onGoTo) }, contentPadding = tight) {
                        MaterialIcon(R.drawable.ic_navigation, null, Modifier.size(18.dp))
                        Text("Next nearby", Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
              }
            }
            if (repeated) {
                SpotsHeader(spots.size, onShowAll, grown = grown && !small) { if (small) onSmallChange(false); grown = !(grown && !small) }
                Expands(!small && grown) {
                    SpotTiles(spots, spotIndex, onSpot, scroll) { Credit(pack, item, col, done, hint = false) }
                }
            } else {
                Expands(!small) { Credit(pack, item, col, done, hint = true) }
            }
            Spacer(Modifier.height(if (small || repeated) 16.dp else 24.dp))
        }
    }
}

/** The hint (how to un-tick, or tick from the map) and where it comes from. */
@Composable
private fun Credit(pack: MapPack, item: Item, col: io.github.stephenjoy98.waypoint.pack.Collection, done: Boolean, hint: Boolean) {
    Column {
        if (hint) {
            Text(
                when {
                    done && item.hasChecklist -> "Tap All done to un-tick everything here."
                    done -> "Tap Found to un-tick it."
                    item.hasChecklist -> "Long-press a pin on the map to tick off everything it has."
                    else -> "Long-press a pin on the map to tick it off without opening it."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        // Where it comes from: GTABase's own collections, or a picture from GTABase on another source's item.
        val fromGtaBase = col.id.startsWith("gtabase_")
        val pictureByGtaBase = !fromGtaBase && pack.pictureUrl(item)?.startsWith("https://www.gtabase.com/") == true
        (if (fromGtaBase) "GTABase" else pack.credits.firstOrNull()?.name)?.let { source ->
            Text(
                "From $source" + if (pictureByGtaBase) " · picture from GTABase" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = if (hint) 4.dp else 12.dp),
            )
        }
    }
}

/** ‹ › beside Mark found: the previous and the next of a thing's spots, as a connected pair of tonal buttons. */
@Composable
private fun SpotArrows(onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        FilledTonalIconButton(
            onClick = tapped(Haptic.SELECT, onPrevious),
            shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
            modifier = Modifier.size(width = 78.dp, height = 40.dp),
        ) { MaterialIcon(R.drawable.ic_chevron_left, "Previous spot", Modifier.size(24.dp)) }
        FilledTonalIconButton(
            onClick = tapped(Haptic.SELECT, onNext),
            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
            modifier = Modifier.size(width = 78.dp, height = 40.dp),
        ) { MaterialIcon(R.drawable.ic_chevron_right, "Next spot", Modifier.size(24.dp)) }
    }
}

/** "At N spots", "Ticking it here ticks them all", and Show all. */
@Composable
private fun SpotsHeader(count: Int, onShowAll: (() -> Unit)?, grown: Boolean = true, onToggle: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Tap (or pull the sheet up) to show the list of spots; the arrow turns over when it shows.
        val turn by androidx.compose.animation.core.animateFloatAsState(if (grown) 180f else 0f, sheetSpring(), label = "turn")
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = tapped(Haptic.SELECT, onToggle))
                .semantics { contentDescription = if (grown) "Hide the list of spots" else "Show the list of spots" }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f, fill = false)) {
                Text("At $count spots", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Ticking it here ticks them all",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MaterialIcon(R.drawable.ic_expand_more, null, Modifier.padding(start = 8.dp).size(24.dp).graphicsLayer { rotationZ = turn })
        }
        if (onShowAll != null) {
            TextButton(onClick = tapped(onClick = onShowAll)) {
                MaterialIcon(R.drawable.ic_zoom_out_map, null, Modifier.size(18.dp))
                Text("Show all", Modifier.padding(start = 8.dp))
            }
        }
    }
}

/**
 * Every spot of a thing as one group of tiles (the first and last rounded, 4 dp corners and 2 dp gaps between, as on
 * every page), nearest first after the one it was opened on. Only this list scrolls; a scrollbar shows where it is.
 * The spot the map is at is lit, and kept in view. A tile goes there. [footer] comes after the tiles.
 */
@Composable
private fun SpotTiles(
    spots: List<Spot>, current: Int, onSpot: (Int) -> Unit,
    scroll: androidx.compose.ui.input.nestedscroll.NestedScrollConnection, footer: @Composable () -> Unit,
) {
    val state = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme
    val outer = if (io.github.stephenjoy98.common.theme.LocalExpressive.current) 24.dp else 16.dp
    LaunchedEffect(current) {
        val shown = state.layoutInfo.visibleItemsInfo
        val whole = shown.any { it.index == current && it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }
        if (!whole) state.animateScrollToItem(current)
    }
    val track = scheme.surfaceContainerHighest
    val thumb = scheme.outline
    LazyColumn(
        state = state,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().nestedScroll(scroll).drawWithContent {
            drawContent()
            // The scrollbar: always there while the list is longer than its room, so it says where you are.
            val info = state.layoutInfo
            val items = info.visibleItemsInfo
            if (items.isEmpty()) return@drawWithContent
            val avg = items.sumOf { it.size + 2 } / items.size.toFloat()
            val total = avg * info.totalItemsCount
            val view = size.height
            if (total <= view + 1) return@drawWithContent
            val offset = state.firstVisibleItemIndex * avg + state.firstVisibleItemScrollOffset
            val w = 4.dp.toPx(); val x = size.width - w
            val th = (view * view / total).coerceAtLeast(24.dp.toPx())
            val ty = (view - th) * (offset / (total - view)).coerceIn(0f, 1f)
            drawRoundRect(track, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(w, view), androidx.compose.ui.geometry.CornerRadius(w / 2))
            drawRoundRect(thumb, androidx.compose.ui.geometry.Offset(x, ty), androidx.compose.ui.geometry.Size(w, th), androidx.compose.ui.geometry.CornerRadius(w / 2))
        },
    ) {
        itemsIndexed(spots, key = { _, s -> s.item.key }) { i, spot ->
            val lit = i == current
            val colour by androidx.compose.animation.animateColorAsState(
                if (lit) scheme.primaryContainer else scheme.surfaceContainerHighest, effectsSpring(), label = "tile",
            )
            Surface(
                onClick = tapped { onSpot(i) },
                shape = tileShape(i, spots.size, outer),
                color = colour,
                contentColor = if (lit) scheme.onPrimaryContainer else scheme.onSurface,
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpotNumber(i + 1)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(spot.where, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (i == 0) "Where you opened it" else spot.distanceText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lit) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item { footer() }
    }
}

/** Shows or hides a part of a sheet: it grows and fades in, or shrinks and fades out, on springs. */
@Composable
private fun Expands(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(sheetSpring()) + fadeIn(effectsSpring()),
        exit = shrinkVertically(sheetSpring()) + fadeOut(effectsSpring()),
    ) { content() }
}


/**
 * A bottom sheet over the map that leaves the map usable: it opens at its regular size (the map dimmed behind it,
 * still taking touches), goes small on a swipe down or a touch on the map, closes on a second swipe down, and grows
 * back on a swipe up. With [canGrow] (a thing's list of spots) a swipe up from the regular size makes it [grown]
 * (the list shows) and a swipe down goes back. Back closes it. [content] gets the connection to put on its scrolling
 * column, so a swipe that the column can't use moves the sheet. A new [key] (another item) slides it in again.
 */
@Composable
fun MapSheet(
    small: Boolean, onSmallChange: (Boolean) -> Unit, onClosed: () -> Unit, onTop: (Float) -> Unit,
    maxHeight: androidx.compose.ui.unit.Dp, key: Any?,
    canGrow: Boolean = false, grown: Boolean = false, onGrownChange: (Boolean) -> Unit = {},
    content: @Composable (androidx.compose.ui.input.nestedscroll.NestedScrollConnection) -> Unit,
) {
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val threshold = with(density) { 56.dp.toPx() }
    // Pixels moved by a finger (down is positive), set at once on every move so a quick swipe loses nothing.
    var drag by remember { mutableFloatStateOf(0f) }
    var springBack by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val enter = remember { Animatable(1f) } // 1 = hidden below the screen, 0 = in place
    var height by remember { mutableStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    val spec = sheetSpring<Float>()
    val isSmall by rememberUpdatedState(small)
    val smallChange by rememberUpdatedState(onSmallChange)
    val isGrown by rememberUpdatedState(grown)
    val mayGrow by rememberUpdatedState(canGrow)
    val grownChange by rememberUpdatedState(onGrownChange)
    // Whether a swipe up means something: small to regular, or regular to grown.
    fun canGoUp() = isSmall || (mayGrow && !isGrown)
    val closed by rememberUpdatedState(onClosed)

    fun release() {
        springBack?.cancel()
        springBack = scope.launch { animate(drag, 0f, animationSpec = spec) { v, _ -> drag = v } }
    }

    LaunchedEffect(key) { closing = false; drag = 0f; enter.animateTo(0f, spec) }

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            enter.animateTo(1f, spatialSpringFast)
            closed()
        }
    }

    fun settle(velocity: Float) {
        val down = drag > threshold || velocity > 1500f
        val up = drag < -threshold / 2 || velocity < -1500f
        when {
            down && isSmall -> { haptic(Haptic.SELECT); close(); return }
            down && isGrown -> { haptic(Haptic.SELECT); grownChange(false) }
            down -> { haptic(Haptic.SELECT); smallChange(true) }
            up && isSmall -> { haptic(Haptic.SELECT); smallChange(false) }
            up && mayGrow && !isGrown -> { haptic(Haptic.SELECT); grownChange(true) }
        }
        release()
    }

    fun move(dy: Float) {
        // Up past where it rests only stretches a little (and only where up means "bigger").
        springBack?.cancel()
        val next = drag + if (drag + dy < 0) dy / 3 else dy
        drag = if (!canGoUp()) next.coerceAtLeast(0f) else next
    }

    val connection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                val d = drag
                // The sheet moved: undo that before the column scrolls.
                val take = when {
                    d > 0 && available.y < 0 -> maxOf(available.y, -d)
                    d < 0 && available.y > 0 -> minOf(available.y, -d)
                    else -> 0f
                }
                if (take != 0f) drag = d + take
                return Offset(0f, take)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0 || canGoUp()) { move(available.y); return available }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag == 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }

    BackHandler { close() }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight + 40.dp)
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = drag.coerceAtLeast(0f) + enter.value * (height + 64.dp.toPx()) }
                .onGloballyPositioned { if (!closing) onTop(it.boundsInWindow().top) }
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { move(it) },
                    onDragStopped = { settle(it) },
                ),
        ) {
            Column {
                // The handle: tap it to switch between small and regular.
                Box(
                    Modifier.fillMaxWidth().clickable(onClick = tapped(Haptic.SELECT) { if (isGrown) grownChange(false) else smallChange(!isSmall) })
                        .semantics { contentDescription = if (small) "Make the sheet bigger" else "Make the sheet smaller" }
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(32.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                }
                content(connection)
            }
        }
    }
}

/**
 * The sheet's own motion: Material 3's spatial spring without the bounce (damping 1), so its edge stays on the
 * bottom of the screen while it grows, shrinks or settles, with no gap showing the map under it.
 */
private fun <T> sheetSpring(): androidx.compose.animation.core.FiniteAnimationSpec<T> =
    androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 500f)

/** Closing slides the sheet away a little quicker than it came. */
private val spatialSpringFast: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
    androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 800f)


/** A spot's number, as on its ring on the map. */
@Composable
fun SpotNumber(n: Int) {
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            n.toString(), color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * The small sheet while every spot of a thing is on the map: what it is, how many spots (tap to fit them again)
 * and Just this, back to the one it was opened on. It isn't modal, so the map can be moved and its pins tapped.
 */
@Composable
fun SpotsPeek(pack: MapPack, item: Item, onFit: () -> Unit, onJustThis: () -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val col = pack.collection(item.collectionId) ?: return
    val count = remember(pack, item.key) { pack.spotsOf(item).size }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Box(
                Modifier.padding(vertical = 12.dp).size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)).align(Alignment.CenterHorizontally),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CollectionBadge(col)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${col.name} · ${col.found(collected)} of ${col.total} found",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilledTonalButton(onClick = tapped(onClick = onFit)) {
                    MaterialIcon(R.drawable.ic_place, null, Modifier.size(18.dp))
                    Text("$count spots on the map", Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = tapped(onClick = onJustThis)) {
                    MaterialIcon(R.drawable.ic_close, null, Modifier.size(18.dp))
                    Text("Just this", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** Pick the game: every pack with its progress, and a row saying how more games come. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePickerSheet(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val hidden by Prefs.hidden.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Text("Your games", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, bottom = 16.dp))
            val packs = remember { Packs.all(context) }
            packs.forEachIndexed { i, p ->
                // As on the map and in Collections: what the shown collections have.
                val keys = remember(hidden, p.id) {
                    p.collections.filter { Prefs.isVisible(hidden, p.id, it.id, it.visibleByDefault) }.ifEmpty { p.collections }
                        .flatMapTo(HashSet()) { it.keys }
                }
                val found = Progress.collected(marks, p.id).count { it in keys }
                val selected = p.id == current
                Surface(
                    shape = tileShape(i, packs.size),
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(tileShape(i, packs.size)).clickable { if (p.id != current) haptic(Haptic.CONFIRM); onPick(p.id) },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        GameLogo(p)
                        Column(Modifier.padding(start = 16.dp).weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${p.region} · ${p.layers.size} ${if (p.layers.size == 1) "map" else "maps"} · ${p.collections.size} " +
                                    if (p.collections.size == 1) "collection" else "collections",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { if (keys.isEmpty()) 0f else found.toFloat() / keys.size },
                                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                                    drawStopIndicator = {},
                                )
                                Text("%,d / %,d".format(found, keys.size), style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                        if (selected) MaterialIcon(R.drawable.ic_check_circle, "Showing", Modifier.padding(start = 12.dp))
                    }
                }
            }
            Row(Modifier.padding(start = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(R.drawable.ic_add_location_alt, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "More games come as map packs in app updates.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

/**
 * The game's logo (assets/packs/<id>/logo.png, made by tools/make_game_logos.py) on a dark tile, or the map tile
 * in the pack's colour when the pack has no logo.
 */
@Composable
private fun GameLogo(pack: MapPack) {
    val context = LocalContext.current
    val logo = remember(pack) {
        runCatching { context.assets.open("packs/${pack.id}/logo.png").use(BitmapFactory::decodeStream)?.asImageBitmap() }.getOrNull()
    }
    if (logo != null) {
        Box(
            Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF141414)),
            contentAlignment = Alignment.Center,
        ) { Image(logo, pack.short, Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 5.dp), contentScale = ContentScale.Fit) }
    } else {
        Box(
            Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(12.dp)).background(packColor(pack.layers.first().background)),
            contentAlignment = Alignment.Center,
        ) { MaterialIcon(R.drawable.ic_map, null, tint = Color.White) }
    }
}

/** A list tile's shape, as app-common's settings tiles: outer corners 24 dp (16 dp without expressive), inner 4 dp. */
@Composable
fun tileShape(index: Int, count: Int): RoundedCornerShape =
    io.github.stephenjoy98.common.settings.tileShape(index, count, if (LocalExpressive.current) 24.dp else 16.dp)

/**
 * What the map shows: every collection with a switch, by section, and "Show found items". A search field finds a
 * collection by its name, its section's or its types' (searching "cars" lists Standout vehicles, which has Cars; "vehicles"
 * lists the whole Vehicles section), and chips limit the list to some sections. Each section has a switch for all of it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(pack: MapPack, onDismiss: () -> Unit) {
    val haptic = rememberHaptic()
    val hidden by Prefs.hidden.collectAsStateWithLifecycle()
    val showCollected by Prefs.showCollected.collectAsStateWithLifecycle()
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    var query by rememberSaveable { mutableStateOf("") }
    // The one section the list is limited to; empty: all of them.
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val q = query.trim()
    val keyboard = LocalSoftwareKeyboardController.current
    // Each section with the collections that match the search (all of them when its own name matches).
    val listed = remember(pack, q, picked) {
        pack.sections.filter { picked.isEmpty() || it.id in picked }.mapNotNull { s ->
            val cols = if (q.isEmpty() || s.name.contains(q, true)) s.collections
            else s.collections.filter { c -> c.name.contains(q, true) || c.groups.any { g -> g.matchesName(q) } }
            if (cols.isEmpty()) null else s to cols
        }
    }
    fun setVisible(cols: List<Collection>, on: Boolean) = cols.forEach { Prefs.setVisible(pack.id, it.id, it.visibleByDefault, on) }
    // The page's colour behind the cards, as on the Collections tab (white cards on grey in a light theme).
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        // Full height whatever the list holds, so picking a short section or searching doesn't drop the sheet.
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            item {
                Row(Modifier.padding(start = 24.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("On the map", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    // All / None act on what's listed: after a search, only the matches.
                    val cols = listed.flatMap { it.second }
                    TextButton(onClick = { haptic(Haptic.ON); setVisible(cols, true) }) { Text("All") }
                    TextButton(onClick = { haptic(Haptic.OFF); setVisible(cols, false) }) { Text("None") }
                }
            }
            item(key = "search") {
                TextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Search collections and types", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    leadingIcon = { MaterialIcon(R.drawable.ic_search, null) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { haptic(Haptic.TAP); query = ""; keyboard?.hide() }) { MaterialIcon(R.drawable.ic_close, "Clear search") }
                    }) else null,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item(key = "sections") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all") {
                        FilterChip(
                            picked.isEmpty(), { haptic(Haptic.SELECT); picked = emptyList() }, label = { Text("All sections") },
                            leadingIcon = if (picked.isEmpty()) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                    items(pack.sections, key = { it.id }) { s ->
                        val on = s.id in picked
                        FilterChip(
                            on, { haptic(Haptic.SELECT); picked = if (on) emptyList() else listOf(s.id) },
                            label = { Text(s.name) },
                            leadingIcon = if (on) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
            }
            if (q.isEmpty()) item(key = "found") {
                // A card of its own, like the collections' below.
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(tileShape(0, 1))
                    .background(sheetCard()).clickable { haptic.switch(Prefs::setShowCollected)(!showCollected) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(if (showCollected) R.drawable.ic_visibility else R.drawable.ic_visibility_off, null)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text("Show found items", style = MaterialTheme.typography.bodyLarge)
                        Text("Greyed out, with a tick", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = showCollected, onCheckedChange = haptic.switch(Prefs::setShowCollected))
                }
            }
            if (listed.isEmpty()) item(key = "none") {
                Text(
                    "No collection or type matches “$q”", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
            for ((section, cols) in listed) {
                item(key = "s:" + section.id) {
                    // The section's switch: on when every collection listed in it shows.
                    val allOn = cols.all { Prefs.isVisible(hidden, pack.id, it.id, it.visibleByDefault) }
                    Row(Modifier.fillMaxWidth().padding(end = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(section.name, Modifier.weight(1f))
                        Switch(
                            checked = allOn,
                            onCheckedChange = haptic.switch { setVisible(cols, it) },
                            modifier = Modifier.padding(top = 14.dp).semantics { contentDescription = "Show all of ${section.name}" },
                        )
                    }
                }
                // Each section's collections as tiled cards, as on the Collections tab.
                itemsIndexed(cols, key = { _, c -> c.id }) { i, col ->
                    val on = Prefs.isVisible(hidden, pack.id, col.id, col.visibleByDefault)
                    // When the search matched one of its types, say which.
                    val types = if (q.isEmpty() || col.name.contains(q, true) || section.name.contains(q, true)) emptyList()
                    else col.groups.flatMap { g -> listOf(g) + g.subgroups }.filter { it.name.contains(q, true) }.map { it.name }.distinct()
                    val shape = tileShape(i, cols.size)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp).clip(shape).background(sheetCard())
                            .clickable { haptic.switch { Prefs.setVisible(pack.id, col.id, col.visibleByDefault, it) }(!on) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CollectionBadge(col, 40)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(col.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (types.isEmpty()) "" else "Has ${types.take(3).joinToString(", ")} · ") + "${col.found(collected)} of ${col.total} found",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(checked = on, onCheckedChange = haptic.switch { Prefs.setVisible(pack.id, col.id, col.visibleByDefault, it) })
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** The "On the map" sheet's cards: the Collections tab's card colour, on the page colour (see [FilterSheet]). */
@Composable
private fun sheetCard() = MaterialTheme.colorScheme.surfaceContainer

/** Whether this type's name or one of its kinds' names contains [q] ("Other" doesn't count). */
private fun io.github.stephenjoy98.waypoint.pack.ItemGroup.matchesName(q: String): Boolean =
    (name != "Other" && name.contains(q, true)) || subgroups.any { it.name != "Other" && it.name.contains(q, true) }

/**
 * Several pins on the same spot (a vehicle and a mission start at one garage): one row for each, so every one of
 * them can be opened or ticked off, not only the one drawn on top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StackSheet(pack: MapPack, items: List<Item>, onPick: (Item) -> Unit, onDismiss: () -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "${items.size} here", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
            )
            Text(
                "These pins are on the same spot. Pick one.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            items.alphabetical().forEach { item ->
                val col = pack.collection(item.collectionId) ?: return@forEach
                ItemRow(pack, col, item, item.done(collected), showCollection = true) { onPick(item) }
            }
        }
    }
}

/** One item in a list: its collection's badge, name, a tick box. */
@Composable
fun ItemRow(
    pack: MapPack, col: Collection, item: Item, done: Boolean, showCollection: Boolean = false,
    /** The grey line under the name, in place of its description (a search result's kind). */
    subtitle: String? = null,
    /** Its place in a list drawn as a tile group (a collection's page): index and count. Null: a plain row. */
    tile: Pair<Int, Int>? = null,
    onClick: () -> Unit,
) {
    val haptic = rememberHaptic()
    // In a collection's list each row is a card, the list one group of tiles as on every page (owner, 2026-12-21).
    val card = tile?.let { (i, n) ->
        val shape = tileShape(i, n)
        Modifier.padding(horizontal = 16.dp).padding(bottom = 2.dp)
            .let { if (i == 0) it.snowCap(if (LocalExpressive.current) 24.dp else 16.dp) else it }
            .clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
    } ?: Modifier
    Row(
        Modifier.fillMaxWidth().then(card).clickable(onClick = tapped(onClick = onClick))
            .padding(start = 16.dp, end = 8.dp, top = if (tile != null) 10.dp else 6.dp, bottom = if (tile != null) 10.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CollectionBadge(col, 36)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = subtitle ?: if (showCollection) col.name else item.description ?: item.checks.takeIf { item.hasChecklist }
                ?.flatMap { g -> g.entries.map { it.label } }?.distinct()?.joinToString(" · ")
            sub?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        androidx.compose.material3.Checkbox(checked = done, onCheckedChange = { mark(pack, item.keys, it, item.collectionId, haptic) })
    }
}

/**
 * An item's checklist (a contact's missions, a friend's activities, a mission's parts): a tick box for each, under
 * its heading if it has one. A key shared with other items (the same friend at another diner) is ticked there too.
 */
@Composable
private fun Checklist(pack: MapPack, item: Item, collected: Set<String>) {
    val haptic = rememberHaptic()
    Column(Modifier.padding(top = 12.dp)) {
        Text(
            "${item.found(collected)} of ${item.keys.size} done",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        val seen = HashSet<String>()
        item.checks.forEach { g ->
            g.label?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            }
            g.entries.filter { seen.add(it.key) }.forEach { c ->
                val on = c.key in collected
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { mark(pack, listOf(c.key), !on, item.collectionId, haptic) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = on, onCheckedChange = { mark(pack, listOf(c.key), it, item.collectionId, haptic) })
                    Text(c.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
