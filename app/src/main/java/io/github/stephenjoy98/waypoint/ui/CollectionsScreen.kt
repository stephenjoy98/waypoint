package io.github.stephenjoy98.waypoint.ui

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

private val DONE_GREEN = Color(0xFF81C784)

/** The Collections tab: overall progress for the game, then every collection by section, as tiles. */
@Composable
fun CollectionsScreen(pack: MapPack, onPickGame: () -> Unit, onOpen: (Collection) -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val hidden by Prefs.hidden.collectAsStateWithLifecycle()
    // The overall count follows the map: collections hidden there (landmarks, by default) don't count.
    val counted = remember(hidden, pack.id) {
        pack.collections.filter { Prefs.isVisible(hidden, pack.id, it.id, it.visibleByDefault) }.ifEmpty { pack.collections }
    }
    PageScaffold(
        "Collections", onBack = {},
        navIcon = {},
        actions = {
            TextButton(onClick = onPickGame) {
                Text(pack.short)
                MaterialIcon(R.drawable.ic_expand_more, "Change game", Modifier.size(18.dp))
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item { OverallCard(pack, counted, collected, counted.size < pack.collections.size) }
            for (section in pack.sections) {
                item(key = "s:" + section.id) { SectionHeader(section.name, Modifier.padding(start = 16.dp)) }
                itemsIndexed(section.collections, key = { _, c -> c.id }) { i, col ->
                    CollectionTile(col, col.items.count { it.key in collected }, i, section.collections.size) { onOpen(col) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun OverallCard(pack: MapPack, counted: List<Collection>, collected: Set<String>, someHidden: Boolean) {
    val total = counted.sumOf { it.items.size }
    val done = counted.sumOf { c -> c.items.count { it.key in collected } }
    val complete = counted.count { c -> c.items.isNotEmpty() && c.items.all { it.key in collected } }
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp).clip(shape).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CollectionBadge(col)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(col.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$done / ${col.items.size}", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { if (col.items.isEmpty()) 0f else done.toFloat() / col.items.size },
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        drawStopIndicator = {},
                    )
                    if (done == col.items.size && done > 0) {
                        MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.padding(start = 8.dp).size(20.dp), DONE_GREEN)
                    }
                }
            }
        }
    }
}

/** One collection: its items with tick boxes; tapping one shows it on the map. */
@Composable
fun CollectionScreen(pack: MapPack, col: Collection, onBack: () -> Unit, onShow: (Item) -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    var confirmAll by remember { mutableStateOf<Boolean?>(null) }
    val done = col.items.count { it.key in collected }
    PageScaffold(col.name, onBack, actions = {
        TipIconButton(R.drawable.ic_check_circle, "Tick them all", { confirmAll = true })
        TipIconButton(R.drawable.ic_undo, "Un-tick them all", { confirmAll = false })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Text(
                    "$done of ${col.items.size} found · tap one to see it on the map",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
            items(col.items, key = { it.key }) { item -> ItemRow(pack, col, item, item.key in collected) { onShow(item) } }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    confirmAll?.let { tick ->
        WideAlertDialog(
            onDismiss = { confirmAll = null },
            title = if (tick) "Tick off all ${col.items.size}?" else "Un-tick all ${col.items.size}?",
            text = { Text(if (tick) "Every ${col.name.lowercase()} will be marked as found." else "Every ${col.name.lowercase()} will be marked as not found.") },
            confirm = {
                TextButton(onClick = { Progress.setAll(pack.id, col.items.map { it.key }, tick); confirmAll = null }) {
                    Text(if (tick) "Tick all" else "Un-tick all")
                }
            },
            dismiss = { TextButton(onClick = { confirmAll = null }) { Text("Cancel") } },
        )
    }
}
