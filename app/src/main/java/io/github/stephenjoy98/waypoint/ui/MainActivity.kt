package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.sharing.SharedSettings
import androidx.lifecycle.lifecycleScope
import io.github.stephenjoy98.common.ui.dockInset
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.ui.PredictiveBackPages

import io.github.stephenjoy98.common.haptics.*
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.compose.ui.Alignment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import io.github.stephenjoy98.common.theme.LocalExpressive
import androidx.compose.ui.unit.IntOffset
import io.github.stephenjoy98.common.theme.effectsSpring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.BuildConfig
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.common.changelog.Changelog
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.common.changelog.Release
import io.github.stephenjoy98.common.changelog.WhatsNewSheet
import io.github.stephenjoy98.waypoint.pack.Item
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import io.github.stephenjoy98.waypoint.update.UpdateWorker
import io.github.stephenjoy98.waypoint.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The pages above the three tabs. */
sealed interface Page {
    /** A collection's page; opened on one of its types ([type], then [kind]) when the search asked for it. */
    data class Collection(val packId: String, val id: String, val type: String? = null, val kind: String? = null) : Page
    data object Backup : Page
    data object Look : Page
    data object Account : Page
    data object MapSettings : Page
    data object Progress : Page
    data object About : Page
    data object Changelog : Page
    data object Features : Page
    data object Updates : Page
    data object Localization : Page

    fun key(): String = when (this) {
        is Collection -> "collection:$packId:$id" + if (type != null) "\n$type\n${kind.orEmpty()}" else ""
        Backup -> "backup"
        Look -> "look"
        Account -> "account"
        MapSettings -> "settings/map"
        Progress -> "settings/progress"
        About -> "about"
        Changelog -> "changelog"
        Features -> "features"
        Updates -> "updates"
        Localization -> "settings/localization"
    }

    companion object {
        fun fromKey(key: String): Page? = when {
            key.startsWith("collection:") -> {
                val parts = key.removePrefix("collection:").split("\n")
                parts[0].split(":", limit = 2).takeIf { it.size == 2 }?.let {
                    Collection(it[0], it[1], parts.getOrNull(1), parts.getOrNull(2)?.ifEmpty { null })
                }
            }
            key == "backup" -> Backup
            key == "look" -> Look
            key == "account" -> Account
            key == "settings/map" -> MapSettings
            key == "settings/progress" -> Progress
            key == "about" -> About
            key == "changelog" -> Changelog
            key == "features" -> Features
            key == "updates" -> Updates
            key == "settings/localization" -> Localization
            else -> null
        }
    }
}

enum class Tab(val label: String, val icon: Int) {
    MAP("Map", R.drawable.ic_map),
    COLLECTIONS("Collections", R.drawable.ic_checklist),
    SETTINGS("Settings", R.drawable.ic_settings),
}

class MainActivity : ComponentActivity() {
    private var stoppedAt = 0L
    private val requested = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requested.value = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            WaypointTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    App(requested.value) { requested.value = null }
                    // The winter theme's snow falls in front of everything, and fades while the map moves.
                    io.github.stephenjoy98.common.winter.Snowfall(falling = !MapMotion.moving)
                    BackgroundHaptics()
                    DriveAskAfterSignIn()
                    CelebrationOverlay()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.getStringExtra(EXTRA_OPEN)
    }

    override fun onResume() {
        super.onResume()
        Updater.inForeground = true
        // An update still "installing" when you come back means Android's confirmation was missed: offer it again.
        if (Updater.resumeMissedInstall()) UpdatePrompt.offeredThisSession = false
    }

    override fun onPause() {
        super.onPause()
        Updater.inForeground = false
    }

    override fun onStart() {
        super.onStart()
        // Back after a while away counts as opening the app again: a new version may be offered once more.
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > NEW_SESSION_AFTER_MS) UpdatePrompt.offeredThisSession = false
        UpdateWorker.runNow(this)
        SyncWorker.runNow(this)
        // What my other apps chose on their Localization page, when "Same in all my apps" is on (never from the Application).
        lifecycleScope.launch { SharedSettings.pull(this@MainActivity) }
        io.github.stephenjoy98.waypoint.pack.DataWorker.runIfDue(this)
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
        // An update downloaded while you were using the app installs once you leave it.
        if (Prefs.autoUpdate.value) {
            val app = applicationContext
            CoroutineScope(Dispatchers.IO).launch { Updater.installIfWaiting(app) }
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_UPDATES = "updates"
        private const val NEW_SESSION_AFTER_MS = 30 * 60_000L

        /** A tap target for notifications; each page gets its own request code so their intents stay distinct. */
        fun openIntent(context: Context, page: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .setAction("open.${page ?: "app"}")
                .apply { if (page != null) putExtra(EXTRA_OPEN, page) }
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(context, (page ?: "app").hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

private val stackSaver = listSaver<SnapshotStateList<Page>, String>(
    save = { list -> list.map { it.key() } },
    restore = { keys -> mutableStateListOf<Page>().apply { addAll(keys.mapNotNull(Page::fromKey)) } },
)

@Composable
private fun App(requested: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    val stack = rememberSaveable(saver = stackSaver) { mutableStateListOf() }
    var tab by rememberSaveable { mutableStateOf(Tab.MAP) }
    var popping by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf<List<Release>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var sheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Pins on one spot that were tapped together: the user picks one in StackSheet.
    var stackKeys by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var focus by remember { mutableStateOf<Focus?>(null) }
    // "Show all" from an item's sheet: every spot of that thing on the map, with a small sheet (SpotsPeek).
    var allKey by rememberSaveable { mutableStateOf<String?>(null) }
    var fitStamp by remember { mutableStateOf(0L) }
    // The top of the sheet over the map, so its chips for spots out of sight stay above it.
    var sheetTop by remember { mutableStateOf<Float?>(null) }
    // The item's sheet made small (a touch on the map, or a swipe down): the map bright and in full view.
    var sheetSmall by rememberSaveable { mutableStateOf(false) }
    // Which of the open thing's spots the map is at (the arrows and the list in its sheet).
    var spotIndex by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(sheetKey) { sheetSmall = false; spotIndex = 0 }
    // The floating search card, and what the page on screen holds for it.
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchScopes = remember { mutableStateListOf<SearchScope>() }
    // A section the Collections tab scrolls to, picked in the search.
    var jumpToSection by remember { mutableStateOf<String?>(null) }
    // Where "show on the map" came from (a collection, the search…): Back on the item sheet or the map goes there.
    var returnTo by remember { mutableStateOf<Pair<Tab, List<Page>>?>(null) }
    val packId by Prefs.pack.collectAsStateWithLifecycle()
    // Newer collectibles downloaded (PackData) reload the pack in place.
    val dataVersion by io.github.stephenjoy98.waypoint.pack.PackData.version.collectAsStateWithLifecycle()
    val pack = remember(packId, dataVersion) { Packs.get(context, packId) }
    // The spot the arrows went to, drawn big on the map.
    val shownKey = remember(pack, sheetKey, spotIndex) {
        sheetKey?.let(pack::item)?.let { pack.spotsOf(it).getOrNull(spotIndex)?.item?.key }
    }
    val saved = rememberSaveableStateHolder()

    /** Forgets [returnTo], and the saved state of its pages that aren't open any more. */
    fun forgetReturn() {
        returnTo?.second?.filter { it !in stack }?.forEach { saved.removeState(it.key()) }
        returnTo = null
    }

    fun open(page: Page) {
        if (stack.isEmpty()) forgetReturn()
        popping = false
        if (stack.lastOrNull() != page) stack.add(page)
    }

    fun pop() {
        popping = true
        if (stack.isNotEmpty()) {
            val gone = stack.removeAt(stack.lastIndex)
            if (gone !in stack) saved.removeState(gone.key())
        }
    }

    /** Shows [item] on the map: back to the Map tab, fly there, open its sheet. */
    fun showOnMap(item: Item) {
        // From a page or another tab, remember it (keeping its pages' scroll); from the map (Next nearby), keep what
        // was remembered before.
        if (stack.isNotEmpty() || tab != Tab.MAP) {
            forgetReturn()
            returnTo = tab to stack.toList()
        }
        stack.clear()
        tab = Tab.MAP
        focus = Focus(pack.id, item.key)
    }

    val haptic = rememberHaptic()
    fun toggle(item: Item) =
        mark(pack, item.keys, !item.keys.all { Progress.isCollected(pack.id, it) }, item.collectionId, haptic)

    LaunchedEffect(requested) {
        if (requested == MainActivity.OPEN_UPDATES) {
            stack.toList().forEach { saved.removeState(it.key()) }
            stack.clear()
            tab = Tab.SETTINGS
            open(Page.Updates)
        }
        if (requested != null) onHandled()
    }
    LaunchedEffect(Unit) {
        val last = Prefs.lastSeenVersion
        if (last != null && last != BuildConfig.VERSION_NAME) {
            whatsNew = Changelog.whatsNew(Changelog.load(context), last, BuildConfig.VERSION_NAME).ifEmpty { null }
        }
        Prefs.lastSeenVersion = BuildConfig.VERSION_NAME
    }

    fun goBackToReturn() {
        val (t, pages) = returnTo ?: return
        returnTo = null
        popping = true
        tab = t
        stack.addAll(pages)
    }
    /** Leaves "Show all": back to the one spot it was opened on, its sheet open again. */
    fun justThis() {
        val key = allKey ?: return
        allKey = null
        focus = Focus(pack.id, key)
    }
    // On the map after "show on the map", back goes where that came from.
    BackHandler(enabled = stack.isEmpty() && tab == Tab.MAP && returnTo != null && sheetKey == null && allKey == null) { goBackToReturn() }
    BackHandler(enabled = stack.isEmpty() && tab == Tab.MAP && allKey != null) { justThis() }
    // On Collections or Settings, back goes to the map first.
    BackHandler(enabled = stack.isEmpty() && tab != Tab.MAP) { tab = Tab.MAP }

    // The pages, with Material 3 expressive motion and predictive back (app-common): the back gesture shrinks the
    // page over the one it goes back to (the tabs, when it's the last page).
    CompositionLocalProvider(LocalSearchScopes provides searchScopes, LocalDockInset provides dockInset()) {
    PredictiveBackPages(
        current = stack.lastOrNull(),
        previous = stack.getOrNull(stack.size - 2),
        canGoBack = stack.isNotEmpty(),
        backwards = popping,
        onBack = ::pop,
    ) { page ->
        Box(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                saved.SaveableStateProvider(page?.key() ?: "tabs") {
                    when (page) {
                        null -> Tabs(
                            tab = tab,
                            onTab = { forgetReturn(); tab = it },
                            map = {
                                MapScreen(
                                    pack = pack,
                                    focus = focus,
                                    onFocusHandled = { focus = null },
                                    onPickGame = { picking = true },
                                    onFilters = { filters = true },
                                    onOpenItem = { allKey = null; sheetKey = it.key },
                                    onToggleItem = ::toggle,
                                    onOpenStack = { items -> stackKeys = items.map { it.key } },
                                    selectedKey = sheetKey ?: allKey,
                                    showAll = if (allKey != null) fitStamp else null,
                                    sheetTop = sheetTop.takeIf { sheetKey != null || allKey != null },
                                    shownKey = shownKey,
                                    onMapTouch = { if (sheetKey != null) sheetSmall = true },
                                )
                            },
                            collections = {
                                CollectionsScreen(
                                    pack, onPickGame = { picking = true }, jumpTo = jumpToSection, onJumped = { jumpToSection = null },
                                ) { open(Page.Collection(pack.id, it.id)) }
                            },
                            settings = { SettingsScreen(::open) },
                        )
                        is Page.Collection -> {
                            val p = remember(page.packId, dataVersion) { Packs.get(context, page.packId) }
                            p.collection(page.id)?.let { col ->
                                CollectionScreen(p, col, { if (stack.lastOrNull() == page) pop() }, ::showOnMap, page.type, page.kind)
                            }
                        }
                        Page.Backup -> BackupScreen(::pop)
                        Page.Look -> LookScreen(::pop)
                        Page.Account -> AccountScreen(::pop, ::open)
                        Page.MapSettings -> MapSettingsScreen(::pop)
                        Page.Progress -> ProgressScreen(::pop)
                        Page.About -> AboutScreen(::pop, ::open)
                        Page.Changelog -> ChangelogScreen(::pop)
                        Page.Features -> FeaturesScreen(::pop)
                        Page.Updates -> UpdatesScreen(::pop)
                        Page.Localization -> LocalizationScreen(::pop)
                    }
                }
            }
        }
    }

    // The floating dock on the tabs and on a collection's pages; a tab from a collection's page closes it.
    val top = stack.lastOrNull()
    // While every spot of a thing is shown, its small sheet takes the dock's place.
    val peek = allKey?.takeIf { top == null && tab == Tab.MAP }?.let(pack::item)
    if (peek != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.onGloballyPositioned { sheetTop = it.boundsInWindow().top }) {
                SpotsPeek(pack, peek, onFit = { fitStamp = System.nanoTime() }, onJustThis = ::justThis)
            }
        }
    } else if (top == null || top is Page.Collection) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            FloatingDock(
                tab = tab,
                onTab = { t ->
                    forgetReturn()
                    allKey = null
                    if (stack.isNotEmpty()) {
                        popping = true
                        stack.toList().forEach { saved.removeState(it.key()) }
                        stack.clear()
                    }
                    tab = t
                },
                onSearch = { searching = true },
            )
        }
    }
    }
    SearchPanel(
        visible = searching, pack = pack, scope = searchScopes.lastOrNull(),
        onClose = { searching = false },
        onShow = { item -> searching = false; showOnMap(item) },
        onCategory = { hit ->
            searching = false
            forgetReturn()
            val col = hit.collection
            if (col == null) {
                // A section: the Collections tab, scrolled to it.
                if (stack.isNotEmpty()) {
                    stack.toList().forEach { saved.removeState(it.key()) }
                    stack.clear()
                }
                tab = Tab.COLLECTIONS
                jumpToSection = hit.section.id
            } else {
                // A collection, or one of its types: its page, on top of the Collections tab.
                if (stack.isEmpty()) tab = Tab.COLLECTIONS
                open(Page.Collection(pack.id, col.id, hit.type, hit.kind))
            }
        },
    )

    // At its regular size the sheet dims the map; the map still takes touches, and the first one brightens it.
    val dim by animateFloatAsState(if (sheetKey != null && !sheetSmall) 0.32f else 0f, effectsSpring(), label = "dim")
    if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    sheetKey?.let { key ->
        val item = pack.item(key)
        if (item == null) sheetKey = null
        else ItemSheet(
            pack, item, onDismiss = { sheetKey = null }, onGoTo = { next -> sheetKey = null; showOnMap(next) },
            onBack = if (returnTo != null) ({ sheetKey = null; goBackToReturn() }) else null,
            onShowAll = { fitStamp = System.nanoTime(); allKey = item.key; sheetKey = null },
            onTop = { sheetTop = it },
            small = sheetSmall, onSmallChange = { sheetSmall = it },
            spotIndex = spotIndex,
            onSpot = { i ->
                pack.spotsOf(item).getOrNull(i)?.let { spot ->
                    spotIndex = i
                    focus = Focus(pack.id, spot.item.key, open = false, hop = true)
                }
            },
        )
    }
    stackKeys?.let { keys ->
        val items = keys.mapNotNull(pack::item)
        if (items.size < 2) stackKeys = null
        else StackSheet(pack, items, onPick = { stackKeys = null; sheetKey = it.key }, onDismiss = { stackKeys = null })
    }
    if (picking) {
        GamePickerSheet(pack.id, onPick = { Prefs.setPack(it); allKey = null; picking = false }, onDismiss = { picking = false })
    }
    if (filters) FilterSheet(pack) { filters = false }
    whatsNew?.let { WhatsNewSheet(it) { whatsNew = null } }
    // A newer version slides up on the map, once per session, never over What's new or another sheet.
    UpdateSheet(onHome = stack.isEmpty() && whatsNew == null && sheetKey == null && allKey == null && stackKeys == null && !picking && !filters)
}

/** The Map, Collections and Settings tabs, with the navigation bar. */
@Composable
private fun Tabs(
    tab: Tab,
    onTab: (Tab) -> Unit,
    map: @Composable () -> Unit,
    collections: @Composable () -> Unit,
    settings: @Composable () -> Unit,
) {
    // Switching tabs: the new one fades in and grows a touch (Material 3 expressive's fade through).
    val expressive = LocalExpressive.current
    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            val grow = if (expressive) spring<Float>(dampingRatio = 0.8f, stiffness = 380f) else spring(stiffness = 600f)
            (fadeIn(effectsSpring()) + androidx.compose.animation.scaleIn(grow, initialScale = 0.96f)).togetherWith(fadeOut(effectsSpring()))
        },
        modifier = Modifier.fillMaxSize(),
        label = "tabs",
    ) { t ->
        when (t) {
            Tab.MAP -> map()
            Tab.COLLECTIONS -> collections()
            Tab.SETTINGS -> settings()
        }
    }
}
