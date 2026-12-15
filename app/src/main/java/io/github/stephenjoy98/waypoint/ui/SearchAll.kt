package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.MapPack

/** How many results from elsewhere in the game are listed, so a one-letter search stays quick. */
private const val ELSEWHERE_MAX = 200

/**
 * Whether [item] matches [q]: its name, description, checklist, type and kind, or its collection's name. The same
 * rules as the map's search.
 */
fun MapPack.matches(item: Item, q: String): Boolean =
    item.title.contains(q, true) || item.description?.contains(q, true) == true ||
        item.group.any { it.contains(q, true) } ||
        collection(item.collectionId)?.name?.contains(q, true) == true ||
        item.checks.any { g -> g.entries.any { it.label.contains(q, true) } }

/** Search results for one page: matches on it ([here]) and matches everywhere else in the game. */
class SearchResults(val here: List<Item>, val elsewhere: List<Item>, val elsewhereMore: Int)

/** Searches [here] (the page's items; empty on the Collections tab) and the rest of [pack] for [q]. */
fun MapPack.search(q: String, here: List<Item>): SearchResults {
    if (q.isBlank()) return SearchResults(emptyList(), emptyList(), 0)
    val hereKeys = here.mapTo(HashSet()) { it.key }
    val inHere = here.filter { matches(it, q) }.distinctBy { it.title + it.group + it.collectionId }
    val all = items.filter { it.key !in hereKeys && matches(it, q) }.distinctBy { it.title + it.group + it.collectionId }
    return SearchResults(inHere, all.take(ELSEWHERE_MAX), (all.size - ELSEWHERE_MAX).coerceAtLeast(0))
}

/**
 * The results as list items: "In [hereName]" first (left out on the Collections tab, where [hereName] is null), then
 * "Everywhere else in GTA VI", each item with its collection and kind under its name. Tapping one shows it on the map.
 */
fun LazyListScope.searchResults(
    pack: MapPack, q: String, r: SearchResults, hereName: String?, collected: Set<String>, onShow: (Item) -> Unit,
) {
    fun header(key: String, text: String) = item(key = key) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
    }
    fun rows(prefix: String, list: List<Item>) = items(list, key = { prefix + it.key }) { item ->
        val col = pack.collection(item.collectionId) ?: return@items
        ItemRow(pack, col, item, item.done(collected), subtitle = (listOf(col.name) + item.group).joinToString(" › ")) { onShow(item) }
    }
    if (r.here.isEmpty() && r.elsewhere.isEmpty()) return header("none", "Nothing in ${pack.short} matches “$q”")
    if (hereName != null) {
        header("h-here", if (r.here.isEmpty()) "Nothing in $hereName matches “$q”" else "${r.here.size} in $hereName")
        rows("h:", r.here)
    }
    if (r.elsewhere.isNotEmpty()) {
        val n = r.elsewhere.size + r.elsewhereMore
        header("h-else", if (hereName == null) "$n found in ${pack.short}" else "$n elsewhere in ${pack.short}")
        rows("e:", r.elsewhere)
        if (r.elsewhereMore > 0) header("h-more", "And ${r.elsewhereMore} more: type a little more to narrow it down")
    }
}

/**
 * The search bar at the bottom of every Collections page: always in the same place, above the keyboard while typing.
 * It searches the page first, then the whole game.
 */
@Composable
fun BottomSearch(query: String, onQuery: (String) -> Unit, hint: String) {
    val haptic = rememberHaptic()
    Surface(color = MaterialTheme.colorScheme.surface) {
        TextField(
            value = query, onValueChange = onQuery,
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            leadingIcon = { MaterialIcon(R.drawable.ic_search, null) },
            trailingIcon = if (query.isNotEmpty()) ({
                IconButton(onClick = { haptic(Haptic.TAP); onQuery("") }) { MaterialIcon(R.drawable.ic_close, "Clear search") }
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

/** The search bar's hint: the page and the game, or only the game on the Collections tab. */
fun searchHint(pack: MapPack, here: String?): String =
    if (here == null) "Search all of ${pack.short}" else "Search ${here.lowercase()} and all of ${pack.short}"
