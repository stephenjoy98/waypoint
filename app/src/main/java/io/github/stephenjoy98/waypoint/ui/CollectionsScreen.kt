package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.*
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
fun CollectionsScreen(pack: MapPack, onPickGame: () -> Unit, onShow: (Item) -> Unit, onOpen: (Collection) -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val hidden by Prefs.hidden.collectAsStateWithLifecycle()
    // The overall count follows the map: collections hidden there don't count.
    val counted = remember(hidden, pack.id) {
        pack.collections.filter { Prefs.isVisible(hidden, pack.id, it.id, it.visibleByDefault) }.ifEmpty { pack.collections }
    }
    var query by rememberSaveable(pack.id) { mutableStateOf("") }
    val q = query.trim()
    val found = remember(pack.id, q) { pack.search(q, emptyList()) }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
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
        Scaffold(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            bottomBar = { BottomSearch(query, { query = it }, searchHint(pack, null)) },
        ) { inner ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = inner.calculateBottomPadding() + 16.dp)) {
                if (q.isNotEmpty()) {
                    searchResults(pack, q, found, null, collected, onShow)
                    return@LazyColumn
                }
                item { OverallCard(pack, counted, collected, counted.size < pack.collections.size) }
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
private fun OverallCard(pack: MapPack, counted: List<Collection>, collected: Set<String>, someHidden: Boolean) {
    val keys = remember(counted) { counted.flatMapTo(HashSet()) { it.keys } }
    val total = keys.size
    val done = keys.count { it in collected }
    val complete = counted.count { c -> c.total > 0 && c.found(collected) == c.total }
    Surface(
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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
                if (someHidden) {
                    Text(
                        "Collections on the map",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
        shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp).clip(shape).clickable(onClick = tapped(onClick = onClick)),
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
        shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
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
fun CollectionScreen(pack: MapPack, col: Collection, onBack: () -> Unit, onShow: (Item) -> Unit) {
    if (col.groups.isNotEmpty()) return GroupedCollectionScreen(pack, col, onBack, onShow)
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    var confirmAll by remember { mutableStateOf<Boolean?>(null) }
    val haptic = rememberHaptic()
    val done = col.found(collected)
    var query by rememberSaveable(col.id) { mutableStateOf("") }
    val q = query.trim()
    val found = remember(col.id, q) { pack.search(q, col.items) }
    // With a search, tick / un-tick all act on what it found here.
    val shownKeys = remember(found, q) { if (q.isEmpty()) col.keys else found.here.flatMapTo(LinkedHashSet()) { it.keys } }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    PageScaffold(col.name, onBack, actions = {
        TipIconButton(R.drawable.ic_check_circle, "Tick them all", { confirmAll = true })
        TipIconButton(R.drawable.ic_undo, "Un-tick them all", { confirmAll = false })
    }) { padding ->
        Scaffold(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            bottomBar = { BottomSearch(query, { query = it }, searchHint(pack, col.name)) },
        ) { inner ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = inner.calculateBottomPadding() + 16.dp)) {
                if (q.isNotEmpty()) searchResults(pack, q, found, col.name, collected, onShow)
                else {
                    item(key = "header") { CollectionHeader(col, done) }
                    items(col.items, key = { it.key }) { item -> ItemRow(pack, col, item, item.done(collected)) { onShow(item) } }
                }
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
