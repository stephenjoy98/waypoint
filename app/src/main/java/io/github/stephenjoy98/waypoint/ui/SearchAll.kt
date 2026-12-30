package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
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
import io.github.stephenjoy98.waypoint.pack.alphabetical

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
    val inHere = here.filter { matches(it, q) }.distinctBy { it.title + it.group + it.collectionId }.alphabetical()
    val all = items.filter { it.key !in hereKeys && matches(it, q) }.distinctBy { it.title + it.group + it.collectionId }.alphabetical()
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

/** The search field's hint: the page and the game, or only the game (the Collections tab, the map, Settings). */
fun searchHint(pack: MapPack, here: String?): String =
    if (here == null) "Search ${pack.region}" else "Search ${here.lowercase()} and all of ${pack.region}"

/**
 * A category that matches a search: a section of the game (Vehicles), a collection (Standout vehicles), or a type or
 * kind of a collection's items (Cars, Muscle cars). Tapping one opens it.
 */
class CategoryHit(
    val section: io.github.stephenjoy98.waypoint.pack.Section,
    val collection: io.github.stephenjoy98.waypoint.pack.Collection? = null,
    val type: String? = null,
    val kind: String? = null,
    val found: Int,
    val total: Int,
) {
    val name: String get() = kind ?: type ?: collection?.name ?: section.name
    val what: String get() = when {
        kind != null -> "${collection!!.name} › $type"
        type != null -> collection!!.name
        collection != null -> section.name
        else -> "Section · ${section.collections.size} collections"
    }
}

/** How many categories the search lists at most. */
private const val CATEGORIES_MAX = 6

/**
 * The sections, collections and item types whose names contain [q], best first: names that start with it, then
 * sections, collections, types and kinds. One-letter searches list none, as nearly everything would match.
 */
fun MapPack.searchCategories(q: String, collected: Set<String>): List<CategoryHit> {
    if (q.length < 2) return emptyList()
    val hits = ArrayList<Pair<Int, CategoryHit>>()
    fun rank(name: String, level: Int) = (if (name.startsWith(q, true)) 0 else 10) + level
    for (s in sections) {
        if (s.name.contains(q, true)) {
            val keys = s.collections.flatMapTo(HashSet()) { it.keys }
            hits += rank(s.name, 0) to CategoryHit(s, found = keys.count { it in collected }, total = keys.size)
        }
        for (c in s.collections) {
            if (c.name.contains(q, true)) hits += rank(c.name, 1) to CategoryHit(s, c, found = c.found(collected), total = c.total)
            for (t in c.groups) {
                if (t.name.contains(q, true) && t.name != "Other") {
                    hits += rank(t.name, 2) to CategoryHit(s, c, t.name, found = t.found(collected), total = t.keys.size)
                }
                for (k in t.subgroups) if (k.name.contains(q, true) && k.name != "Other") {
                    hits += rank(k.name, 3) to CategoryHit(s, c, t.name, k.name, found = k.found(collected), total = k.keys.size)
                }
            }
        }
    }
    return hits.sortedBy { it.first }.map { it.second }.take(CATEGORIES_MAX)
}

/** The categories as list items under a "Categories" header; tapping one opens it. */
fun LazyListScope.categoryResults(hits: List<CategoryHit>, onOpen: (CategoryHit) -> Unit) {
    if (hits.isEmpty()) return
    item(key = "h-cat") {
        Text(
            "Categories", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
    }
    items(hits, key = { "c:" + it.section.id + "/" + it.collection?.id + "/" + it.type + "/" + it.kind }) { hit ->
        CategoryRow(hit) { onOpen(hit) }
    }
}

@Composable
private fun CategoryRow(hit: CategoryHit, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable(onClick = tapped(onClick = onClick)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        val col = hit.collection
        if (col != null) CollectionBadge(col, 32)
        else androidx.compose.foundation.layout.Box(
            Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) { MaterialIcon(R.drawable.ic_category, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSecondaryContainer) }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(hit.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hit.what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${hit.found} / ${hit.total}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MaterialIcon(R.drawable.ic_chevron_right, null, Modifier.padding(start = 8.dp).size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
