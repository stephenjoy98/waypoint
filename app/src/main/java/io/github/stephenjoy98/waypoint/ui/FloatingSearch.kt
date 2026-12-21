package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.winter.Snow
import io.github.stephenjoy98.common.winter.snowCap
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.IntOffset
import io.github.stephenjoy98.common.theme.LocalExpressive
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.theme.fastSpatialSpring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.MapPack
import io.github.stephenjoy98.waypoint.progress.Progress

/**
 * What the page on screen holds, for the search: its name ("Cars") and items. Null name: the whole game. [hint] is the
 * field's hint when the page wants its own ("Search Leonida" on the map).
 */
class SearchScope(val name: String?, val items: List<Item>, val hint: String? = null)

/** The pages' search scopes, newest last; the search uses the last one (the page on top). */
val LocalSearchScopes = compositionLocalOf<SnapshotStateList<SearchScope>?> { null }

/** How much room the floating dock takes at the bottom: lists add it so their last rows scroll clear of it. */
val LocalDockInset = compositionLocalOf { 0.dp }

/** The dock's height and its gap to the bottom edge, without the navigation bar. */
private val DOCK_HEIGHT = 64.dp
private val DOCK_GAP = 12.dp

/** The room to leave under a page for the dock: dock, gaps and the navigation bar. */
@Composable
fun dockInset(): Dp = DOCK_HEIGHT + DOCK_GAP * 2 + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Tells the search what this page holds while it's on screen. */
@Composable
fun SearchScopeEffect(name: String?, items: List<Item>, hint: String? = null) {
    val scopes = LocalSearchScopes.current ?: return
    DisposableEffect(scopes, name, items, hint) {
        val scope = SearchScope(name, items, hint)
        scopes.add(scope)
        onDispose { scopes.remove(scope) }
    }
}

/**
 * The dock's colour: a step lighter than the cards it floats over (they're surfaceContainer, as Settings' tiles), so
 * it stands out from them without the contrast of black; in a light theme a step darker than the page. Everything
 * floating on the map uses it too (cards, chips, buttons), with the dock's selected colour, secondaryContainer.
 */
@Composable
fun dockColor(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.background.luminance() < 0.5f) c.surfaceContainerHigh else c.surfaceContainerHighest
}

/**
 * The floating dock: a pill with the three tabs, and a round search button beside it. It floats over the page, which
 * scrolls on behind it (pages leave [LocalDockInset] free at the bottom).
 */
@Composable
fun FloatingDock(tab: Tab, onTab: (Tab) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = rememberHaptic()
    val container = dockColor()
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = DOCK_GAP),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp), color = container, shadowElevation = 8.dp,
            modifier = Modifier.weight(1f, fill = false).widthIn(max = 320.dp).height(DOCK_HEIGHT).snowCap(32.dp),
        ) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (t in Tab.entries) {
                    val selected = t == tab
                    // The chosen tab's pill fades in and its icon pops (Material 3 expressive springs).
                    val pill by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f),
                        effectsSpring(), label = "pill",
                    )
                    val pop by animateFloatAsState(if (selected) 1.1f else 1f, fastSpatialSpring(), label = "pop")
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp))
                            .background(pill)
                            .clickable { haptic(if (selected) Haptic.TAP else Haptic.SELECT); onTab(t) }
                            .semantics { contentDescription = t.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        MaterialIcon(
                            t.icon, null, Modifier.scale(pop),
                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        // The snow button: the winter theme on or off (the same as Settings → Look → Winter).
        val context = androidx.compose.ui.platform.LocalContext.current
        val snowing = Snow.on
        val snowTint by animateColorAsState(
            if (snowing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, effectsSpring(), label = "snow",
        )
        Surface(
            onClick = { haptic(if (snowing) Haptic.OFF else Haptic.ON); Snow.set(context, !snowing) },
            shape = CircleShape, color = container, shadowElevation = 8.dp,
            modifier = Modifier.size(DOCK_HEIGHT).snowCap(DOCK_HEIGHT / 2)
                .semantics { contentDescription = if (snowing) "Snow off" else "Snow on" },
        ) {
            Box(contentAlignment = Alignment.Center) { MaterialIcon(R.drawable.ic_ac_unit, null, tint = snowTint) }
        }
        // The shadow is the Surface's own: clipping the Surface (as a clickable modifier would need) cuts it off.
        Surface(
            onClick = tapped(onClick = onSearch),
            shape = CircleShape, color = container, shadowElevation = 8.dp,
            modifier = Modifier.size(DOCK_HEIGHT).snowCap(DOCK_HEIGHT / 2).semantics { contentDescription = "Search" },
        ) {
            Box(contentAlignment = Alignment.Center) { MaterialIcon(R.drawable.ic_search, null) }
        }
    }
}

/**
 * Search in a floating card at the top, over whatever is on screen (like a launcher's app search): the keyboard opens
 * at once, results appear under the field as you type and the card grows with them, up to the keyboard. It searches
 * the page on screen first ([scope]), then the whole game. Tapping a result shows it on the map; tapping outside the
 * card, the back arrow or Back closes it.
 */
@Composable
fun SearchPanel(
    visible: Boolean, pack: MapPack, scope: SearchScope?, onClose: () -> Unit, onShow: (Item) -> Unit,
    onCategory: (CategoryHit) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Closing takes the keyboard with it, so the next Back acts on the page.
    val close = { keyboard?.hide(); onClose() }
    // Predictive back: the card shrinks and fades with the gesture, and closes when it's let go.
    var back by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = visible) { events ->
        try {
            events.collect { back = it.progress }
            close()
        } finally {
            back = 0f
        }
    }
    // Material 3 expressive motion: the scrim fades on the effects spring, the card grows in on the spatial spring.
    val expressive = LocalExpressive.current
    val grow = if (expressive) spring<Float>(dampingRatio = 0.8f, stiffness = 380f) else spring(stiffness = 600f)
    val drop = if (expressive) spring<IntOffset>(dampingRatio = 0.8f, stiffness = 380f) else spring(stiffness = 600f)
    val quick = spring<Float>(stiffness = 3800f)
    AnimatedVisibility(visible, enter = fadeIn(effectsSpring()), exit = fadeOut(effectsSpring())) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
        )
    }
    AnimatedVisibility(
        visible,
        enter = fadeIn(effectsSpring()) + scaleIn(grow, initialScale = 0.92f) + slideInVertically(drop) { -it / 12 },
        exit = fadeOut(quick) + scaleOut(quick, targetScale = 0.96f),
    ) {
        Box(Modifier.graphicsLayer {
            val s = 1f - 0.1f * back
            scaleX = s; scaleY = s
            alpha = 1f - 0.5f * back
            transformOrigin = TransformOrigin(0.5f, 0f)
        }) { SearchCard(pack, scope, close, onShow) { keyboard?.hide(); onCategory(it) } }
    }
}

@Composable
private fun SearchCard(
    pack: MapPack, scope: SearchScope?, onClose: () -> Unit, onShow: (Item) -> Unit, onCategory: (CategoryHit) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val collected = remember(marks, pack.id) { Progress.collected(marks, pack.id) }
    val here = scope?.takeIf { it.name != null }
    val found = remember(pack, q, here) { pack.search(q, here?.items.orEmpty()) }
    val categories = remember(pack, q, collected) { pack.searchCategories(q, collected) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = rememberHaptic()
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp, shadowElevation = 8.dp,
            // Only as tall as what it shows, up to the keyboard.
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        ) {
            Column {
                TextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text(scope?.hint ?: searchHint(pack, here?.name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    leadingIcon = {
                        IconButton(onClick = tapped(onClick = onClose)) { MaterialIcon(R.drawable.ic_arrow_back, "Close search") }
                    },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { haptic(Haptic.TAP); query = "" }) { MaterialIcon(R.drawable.ic_close, "Clear search") }
                    }) else null,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).focusRequester(focus),
                )
                if (q.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    // Back to the top as the search changes: categories appear above the items once the search is
                    // two letters long, and the list mustn't stay anchored on the item it showed before.
                    val listState = rememberLazyListState()
                    LaunchedEffect(q) { listState.scrollToItem(0) }
                    LazyColumn(Modifier.weight(1f, fill = false), state = listState, contentPadding = PaddingValues(bottom = 8.dp)) {
                        categoryResults(categories, onCategory)
                        searchResults(pack, q, found, here?.name, collected) { item -> keyboard?.hide(); onShow(item) }
                    }
                }
            }
        }
    }
}
