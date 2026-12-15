package io.github.stephenjoy98.waypoint.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.pack.Collection
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.ItemGroup
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

/** The icon of a kind of vehicle (or of its type), for the tiles; the collection's own badge colour. */
private fun kindIcon(name: String): Int = when (name) {
    "Motorcycles", "Motorcycles and bicycles" -> R.drawable.ic_two_wheeler
    "Bicycles" -> R.drawable.ic_pedal_bike
    "Boats", "Boats and aircraft" -> R.drawable.ic_directions_boat
    "Planes", "Helicopters" -> R.drawable.ic_flight
    "Pickup trucks" -> R.drawable.ic_local_shipping
    "Vans" -> R.drawable.ic_airport_shuttle
    else -> R.drawable.ic_directions_car
}

/**
 * A collection whose items have types and kinds ([Collection.groups]; GTA VI's standout vehicles), browsed in two
 * levels so no kind is far away:
 *
 * - **Tiles**: the header, then for every type ("Cars") a heading with its count and a tile for each kind
 *   ("Supercars 3 / 21"). A type without kinds is one tile.
 * - **A type's page**: its kinds as chips (All, Supercars, Sports cars…), the chosen one's vehicles below, or every
 *   kind under its heading for All. Tapping a tile opens its type's page with that kind's chip picked.
 *
 * The search bar stays at the bottom of both, above the keyboard when it's open, and searches what the page holds:
 * the whole collection on the tiles, the type on its page. Tick / un-tick all act on what the page shows.
 */
@Composable
fun GroupedCollectionScreen(pack: MapPack, col: Collection, onBack: () -> Unit, onShow: (Item) -> Unit) {
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    var typeName by rememberSaveable(col.id) { mutableStateOf<String?>(null) }
    var kindName by rememberSaveable(col.id) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(col.id) { mutableStateOf("") }
    var confirmAll by remember { mutableStateOf<Boolean?>(null) }
    val haptic = rememberHaptic()
    val type = col.groups.firstOrNull { it.name == typeName }
    val kind = type?.subgroups?.firstOrNull { it.name == kindName }

    fun openType(t: ItemGroup, k: ItemGroup?) {
        typeName = t.name; kindName = k?.name; query = ""
    }
    fun closeType() {
        typeName = null; kindName = null; query = ""
    }
    BackHandler(enabled = type != null || query.isNotEmpty()) {
        if (query.isNotEmpty()) query = "" else closeType()
    }

    // What the page holds: the search looks in it, and tick / un-tick all act on what's shown of it.
    val scope: List<Item> = type?.items ?: col.items
    val q = query.trim()
    val results = remember(scope, q) {
        if (q.isEmpty()) emptyList()
        else scope.filter { it.title.contains(q, true) || it.description?.contains(q, true) == true }.distinctBy { it.title + it.group }
    }
    val shown: List<Item> = when {
        q.isNotEmpty() -> results
        kind != null -> kind.items
        else -> scope
    }
    val shownKeys = remember(shown) { shown.flatMapTo(LinkedHashSet()) { it.keys } }
    val shownName = (kind ?: type)?.name ?: col.name

    val listState = rememberLazyListState()
    LaunchedEffect(typeName, kindName) { listState.scrollToItem(0) }

    PageScaffold(
        type?.name ?: col.name,
        onBack = { if (type != null) closeType() else onBack() },
        actions = {
            TipIconButton(R.drawable.ic_check_circle, "Tick them all", { confirmAll = true })
            TipIconButton(R.drawable.ic_undo, "Un-tick them all", { confirmAll = false })
        },
    ) { padding ->
        Scaffold(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            bottomBar = {
                BottomSearch(
                    query, { query = it },
                    if (type == null) "Search ${col.total} ${col.name.lowercase()}" else "Search ${type.keys.size} ${type.name.lowercase()}",
                )
            },
        ) { inner ->
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = inner.calculateBottomPadding() + 16.dp)) {
                if (type != null) {
                    item(key = "chips") {
                        Text(
                            "${col.name} · ${type.found(collected)} of ${type.keys.size} found",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        if (type.subgroups.isNotEmpty()) KindChips(type, kind, collected) { haptic(Haptic.SELECT); kindName = it?.name }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                }
                when {
                    q.isNotEmpty() -> {
                        item(key = "count") {
                            Text(
                                if (results.isEmpty()) "Nothing matches “$q”" else "${results.size} found for “$q”",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                        items(results, key = { "r:" + it.key }) { item ->
                            ItemRow(pack, col, item, item.done(collected), subtitle = item.group.joinToString(" › ")) { onShow(item) }
                        }
                    }
                    type == null -> {
                        item(key = "header") { CollectionHeader(col, col.found(collected)) }
                        for (t in col.groups) {
                            item(key = "t:" + t.name) { CountHeader(t.name, t.found(collected), t.keys.size) }
                            item(key = "tiles:" + t.name) {
                                KindTiles(col, t.subgroups.ifEmpty { listOf(t) }, collected) { k -> openType(t, k.takeIf { it !== t }) }
                            }
                        }
                    }
                    kind != null -> {
                        item(key = "k:" + kind.name) { CountHeader(kind.name, kind.found(collected), kind.keys.size) }
                        items(kind.items, key = { it.key }) { item -> ItemRow(pack, col, item, item.done(collected)) { onShow(item) } }
                    }
                    else -> for (k in type.subgroups.ifEmpty { listOf(type) }) {
                        if (k !== type) item(key = "k:" + k.name) { CountHeader(k.name, k.found(collected), k.keys.size) }
                        items(k.items, key = { it.key }) { item -> ItemRow(pack, col, item, item.done(collected)) { onShow(item) } }
                    }
                }
            }
        }
    }
    confirmAll?.let { tick ->
        WideAlertDialog(
            onDismiss = { confirmAll = null },
            title = if (tick) "Tick off all ${shownKeys.size}?" else "Un-tick all ${shownKeys.size}?",
            text = {
                Text(
                    (if (q.isNotEmpty()) "Every one found for “$q”" else "Every one in ${shownName.lowercase()}") +
                        if (tick) " will be marked as found." else " will be marked as not found.",
                )
            },
            confirm = {
                TextButton(onClick = { haptic(if (tick) Haptic.CONFIRM else Haptic.REJECT); Progress.setAll(pack.id, shownKeys, tick); confirmAll = null }) {
                    Text(if (tick) "Tick all" else "Un-tick all")
                }
            },
            dismiss = { TextButton(onClick = { confirmAll = null }) { Text("Cancel") } },
        )
    }
}

/** A type's kinds as chips with their counts, "All" first; one is always picked (null = All). */
@Composable
private fun KindChips(type: ItemGroup, picked: ItemGroup?, collected: Set<String>, onPick: (ItemGroup?) -> Unit) {
    val state = rememberLazyListState()
    // The picked chip is brought into view when the page opens on it (Utility is far to the right).
    LaunchedEffect(type.name) { picked?.let { state.scrollToItem(maxOf(0, type.subgroups.indexOf(it))) } }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            FilterChip(picked == null, { onPick(null) }, label = { ChipLabel("All", type.keys.size) },
                leadingIcon = if (picked == null) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null)
        }
        items(type.subgroups, key = { it.name }) { k ->
            val on = picked?.name == k.name
            FilterChip(on, { onPick(k) }, label = { ChipLabel(k.name, k.keys.size) },
                leadingIcon = if (on) ({ MaterialIcon(R.drawable.ic_check, null, Modifier.size(18.dp)) }) else null)
        }
    }
}

@Composable
private fun ChipLabel(name: String, count: Int) {
    Text(name)
    Text("  $count", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Two tiles a row, one per kind: its icon, name and "found / total". */
@Composable
private fun KindTiles(col: Collection, kinds: List<ItemGroup>, collected: Set<String>, onOpen: (ItemGroup) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        kinds.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { k ->
                    val done = k.found(collected)
                    val total = k.keys.size
                    Surface(
                        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onOpen(k) },
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            MaterialIcon(kindIcon(k.name), null, Modifier.size(22.dp), Color(col.color))
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(k.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$done of $total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (done == total && total > 0) {
                                MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.size(18.dp), DONE_GREEN)
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The search bar at the bottom of the page: always in the same place, and above the keyboard while typing. */
@Composable
private fun BottomSearch(query: String, onQuery: (String) -> Unit, hint: String) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        TextField(
            value = query, onValueChange = onQuery,
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            leadingIcon = { MaterialIcon(R.drawable.ic_search, null) },
            trailingIcon = if (query.isNotEmpty()) ({
                IconButton(onClick = { onQuery("") }) { MaterialIcon(R.drawable.ic_close, "Clear search") }
            }) else null,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
