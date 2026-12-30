package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.winter.LocalSnow
import io.github.stephenjoy98.common.winter.snowCap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.PaddingValues
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Collection
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

internal val DONE_GREEN = Color(0xFF81C784)

/** The Collections tab: overall progress for the game, then every collection by section, as tiles. */
@Composable
fun CollectionsScreen(
    pack: MapPack, onPickGame: () -> Unit, jumpTo: String? = null, onJumped: () -> Unit = {}, onOpen: (Collection) -> Unit,
) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    SearchScopeEffect(null, emptyList())
    PageScaffold(
        "Collections", onBack = {},
        navIcon = {},
        actions = {
            TextButton(onClick = tapped(onClick = onPickGame)) {
                Text(pack.short)
                MaterialIcon(R.drawable.ic_expand_more, "Change game", Modifier.size(18.dp))
            }
        },
    ) { padding ->
        Box(Modifier.padding(top = padding.calculateTopPadding())) {
            val listState = rememberLazyListState()
            // A section picked in the search: scrolled to the top.
            LaunchedEffect(jumpTo, pack.id) {
                val id = jumpTo ?: return@LaunchedEffect
                var index = 1
                for (s in pack.sections) {
                    if (s.id == id) break
                    index += 1 + s.collections.size
                }
                listState.animateScrollToItem(index)
                onJumped()
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = if (LocalSnow.current) 6.dp else 0.dp, bottom = LocalDockInset.current + 8.dp)) {
                item { OverallCard(pack, collected) }
                for (section in pack.sections) {
                    item(key = "s:" + section.id) {
                        val keys = remember(section) { section.collections.flatMapTo(HashSet()) { it.keys } }
                        CountHeader(section.name, keys.count { it in collected }, keys.size)
                    }
                    itemsIndexed(section.collections, key = { _, c -> c.id }) { i, col ->
                        CollectionTile(col, col.found(collected), i, section.collections.size) { onOpen(col) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverallCard(pack: MapPack, collected: Set<String>) {
    // Every collectible in the game, whatever the map is showing.
    val counted = pack.collections
    val keys = remember(pack) { counted.flatMapTo(HashSet()) { it.keys } }
    val total = keys.size
    val done = keys.count { it in collected }
    val complete = counted.count { c -> c.total > 0 && c.found(collected) == c.total }
    Surface(
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).snowCap(24.dp),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            val fraction = if (total == 0) 0f else done.toFloat() / total
            val track = MaterialTheme.colorScheme.outlineVariant
            val bar = MaterialTheme.colorScheme.primary
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(72.dp)) {
                    val w = 8.dp.toPx()
                    val inset = w / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
                    drawArc(bar, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
                }
                Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.padding(start = 20.dp)) {
                Text("%,d of %,d found".format(done, total), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (complete == 1) "1 collection complete" else "$complete collections complete",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${pack.name} · ${pack.region}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CollectionTile(col: Collection, done: Int, index: Int, count: Int, onClick: () -> Unit) {
    val shape = tileShape(index, count)
    Surface(
        shape = shape, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp)
            .let { if (index == 0) it.snowCap(if (io.github.stephenjoy98.common.theme.LocalExpressive.current) 24.dp else 16.dp) else it }
            .clip(shape).clickable(onClick = tapped(onClick = onClick)),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CollectionBadge(col)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(col.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$done / ${col.total}", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { if (col.total == 0) 0f else done.toFloat() / col.total },
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        drawStopIndicator = {},
                    )
                    if (done == col.total && done > 0) {
                        MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.padding(start = 8.dp).size(20.dp), DONE_GREEN)
                    }
                }
            }
        }
    }
}

/**
 * A heading with how much of it is found on the right: the sections of the Collections tab and the types of a
 * grouped collection ([small] for its sub-types).
 */
@Composable
internal fun CountHeader(title: String, done: Int, total: Int, modifier: Modifier = Modifier, small: Boolean = false) {
    Row(
        modifier.padding(start = 16.dp, end = 16.dp, top = if (small) 12.dp else 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (small) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            color = if (small) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        )
        if (done == total && total > 0) {
            MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.padding(end = 6.dp).size(16.dp), DONE_GREEN)
        }
        Text("$done / $total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The top of a collection's page: what they are and how many are found. */
@Composable
internal fun CollectionHeader(col: Collection, done: Int) {
    Surface(
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).snowCap(24.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CollectionBadge(col, 48)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text("$done of ${col.total} found", style = MaterialTheme.typography.titleMedium)
                }
                if (done == col.total && done > 0) {
                    MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.size(24.dp), DONE_GREEN)
                }
            }
            col.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))
            }
            LinearProgressIndicator(
                progress = { if (col.total == 0) 0f else done.toFloat() / col.total },
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                drawStopIndicator = {},
            )
            Text(
                "Tap one to see it on the map", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * One collection: what it is, then its items with tick boxes. One with types and kinds (GTA VI's standout vehicles)
 * is browsed by tiles and a page per type instead ([GroupedCollectionScreen]). Tapping an item shows it on the map.
 */
@Composable
fun CollectionScreen(
    pack: MapPack, col: Collection, onBack: () -> Unit, onShow: (Item) -> Unit, type: String? = null, kind: String? = null,
) {
    if (col.groups.isNotEmpty()) return GroupedCollectionScreen(pack, col, onBack, onShow, type, kind)
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    var confirmAll by remember { mutableStateOf<Boolean?>(null) }
    val haptic = rememberHaptic()
    val done = col.found(collected)
    val shownKeys = col.keys
    SearchScopeEffect(col.name, col.items)
    PageScaffold(col.name, onBack, actions = {
        TipIconButton(R.drawable.ic_check_circle, "Tick them all", { confirmAll = true })
        TipIconButton(R.drawable.ic_undo, "Un-tick them all", { confirmAll = false })
    }) { padding ->
        Box(Modifier.padding(top = padding.calculateTopPadding())) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = if (LocalSnow.current) 6.dp else 0.dp, bottom = LocalDockInset.current + 8.dp)) {
                item(key = "header") { CollectionHeader(col, done) }
                val list = col.sortedItems
                itemsIndexed(list, key = { _, it -> it.key }) { i, item -> ItemRow(pack, col, item, item.done(collected), tile = i to list.size) { onShow(item) } }
            }
        }
    }
    confirmAll?.let { tick ->
        WideAlertDialog(
            onDismiss = { confirmAll = null },
            title = if (tick) "Tick off all ${shownKeys.size}?" else "Un-tick all ${shownKeys.size}?",
            text = { Text(if (tick) "Every ${col.name.lowercase()} will be marked as found." else "Every ${col.name.lowercase()} will be marked as not found.") },
            confirm = {
                TextButton(onClick = { tickAll(pack, shownKeys, tick, col.id, haptic); confirmAll = null }) {
                    Text(if (tick) "Tick all" else "Un-tick all")
                }
            },
            dismiss = { TextButton(onClick = tapped { confirmAll = null }) { Text("Cancel") } },
        )
    }
}
