package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.*
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.waypoint.BuildConfig
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.data.Changelog
import io.github.stephenjoy98.waypoint.data.Release
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.stephenjoy98.common.apps.*
import io.github.stephenjoy98.common.about.*

/** Everything Waypoint currently does. Keep this in step with every release (see CLAUDE.md). */
private val FEATURES = listOf(
    R.drawable.ic_map to "Game maps you can zoom and pan: GTA VI's Leonida by day or night, GTA V's satellite and road maps, and GTA IV's Liberty City",
    R.drawable.ic_place to "Every collectible as a pin, with the icons of jeanropke's maps: GTA VI, GTA V, GTA IV, The Lost and Damned and The Ballad of Gay Tony",
    R.drawable.ic_explore to "GTA VI from GTABase too: hidden packages, easter eggs, the Vice City portal, side missions, random events, gang compounds, fishing spots, car meets, parking garages and nightclubs",
    R.drawable.ic_check_circle to "Tick things off as you find them: from the pin's sheet, with a long-press on the pin, or from a collection's list",
    R.drawable.ic_place to "A tap opens the pin nearest your finger; pins on the same spot show a list to pick from",
    R.drawable.ic_map to "The sheet leaves the map usable: touch the map and the sheet goes small; swipe it up for more, down to close",
    R.drawable.ic_place to "The pin you open grows and the others turn grey, so you can see which one the sheet is about",
    R.drawable.ic_zoom_out_map to "Things found at several spots list them nearest first, with how far and which way; arrows hop the map from one to the next in one smooth move, the map rings and numbers them, and Show all fits them on screen",
    R.drawable.ic_map to "The map opens where you left it, for each game",
    R.drawable.ic_update to "New collectibles arrive by themselves once a day, without an app update: only what changed is downloaded, and checked first",
    R.drawable.ic_checklist to "Checklists for pins with several things to do: a contact's missions, a friend's activities, a mission's parts",
    R.drawable.ic_image to "A collectible's sheet shows a picture of where it is or of the car (GTA VI and IV), what it is, and the nearest one you haven't found",
    R.drawable.ic_checklist to "Collections: how much you've found in each game, section and collection, and which collections are complete",
    R.drawable.ic_directions_car to "Each collection says what it is; GTA VI's standout vehicles open on a tile for every kind, with chips to switch",
    R.drawable.ic_search to "A floating dock with a search button: search in a card over any page, the page first, then the whole game; sections, collections and kinds (Cars) open from it",
    R.drawable.ic_layers to "Choose what the map shows, collection by collection or a whole section at once, with a search, and whether found items stay on it",
    R.drawable.ic_search to "Search a game's items by name",
    R.drawable.ic_sports_esports to "Several games in one app, each with its own progress and logo in the game picker; more come as map packs",
    R.drawable.ic_backup to "Backs up your progress to your Google account, automatically or by hand, and keeps phones signed in to it in step",
    R.drawable.ic_file_download to "Saves your progress to a file and imports it again, or imports GTAVIMap's own export",
    R.drawable.ic_wifi to "Maps and pictures you've looked at stay on your phone, so they open without a connection",
    R.drawable.ic_touch_app to "Confetti and a toast when you finish a collection, a type or a kind, and a different vibration for each kind of action",
    R.drawable.ic_touch_app to "Progress you can feel: downloads tick as they fill, spinners tick while they work, and a vibration of its own when an update or new collectibles are ready",
    R.drawable.ic_palette to "Light and dark themes, colours from your wallpaper, and Material expressive",
    R.drawable.ic_ac_unit to "A winter theme from December to February: snow falls over the map and the pages and settles on the cards; the snow button in the dock turns it off or on",
    R.drawable.ic_open_in_new to "Lists my other apps: open the ones you have, read about and install the others",
    R.drawable.ic_system_update to "Updates itself from GitHub releases: stable, new features only, or beta, by hand or automatically",
)

private fun Release.dateLabel(): String? =
    date?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(it) }

@Composable
fun AboutScreen(onBack: () -> Unit, openPage: (Page) -> Unit) {
    // LinkRow, FeaturesCard, CreditsCard and MadeWith buzz by themselves (app-common).
    fun open(page: Page) = openPage(page)
    val context = LocalContext.current
    fun browse(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    PageScaffold("About", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Icon at the side, as in every app by @stephenjoy98 (see CLAUDE.md, "About page").
            Row(verticalAlignment = Alignment.CenterVertically) {
                // painterResource can't draw adaptive icons, so the launcher icon's two layers are drawn here.
                androidx.compose.foundation.layout.Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                        .then(Modifier.background(androidx.compose.ui.res.colorResource(R.color.ic_launcher_background))),
                ) {
                    // The 108 dp foreground, scaled so its 72 dp visible part fills the tile.
                    Image(
                        painterResource(R.mipmap.ic_launcher_foreground), null,
                        Modifier.size(64.dp).graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
                    )
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("Waypoint", style = MaterialTheme.typography.headlineSmall)
                    val channel = when (BuildConfig.CHANNEL) {
                        "beta" -> " · beta ${BuildConfig.BUILD_NUMBER}"
                        "dev" -> " · development build"
                        else -> ""
                    }
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}$channel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Waypoint keeps track of what you've found in your games: every collectible on the game's map, " +
                    "ticked off as you go, with your progress kept on your phone and in your own backup.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeaturesCard(FEATURES, onSeeAll = { open(Page.Features) })

            // Links: icon, title, grey line; GitHub, Changelog, the app's own links, Licence. Same in every app.
            AboutCard(padding = 0.dp) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    LinkRow(R.drawable.ic_code, "GitHub", "@$GITHUB_USER") { browse(GITHUB_PROFILE) }
                    LinkRow(R.drawable.ic_history, "Changelog", "Everything that changed, version by version") { open(Page.Changelog) }
                    LinkRow(R.drawable.ic_code, "Source code", "github.com/$GITHUB_USER/waypoint") {
                        browse("https://github.com/$GITHUB_USER/waypoint")
                    }
                    LinkRow(R.drawable.ic_description, "Licence", "GNU GPL 3.0 or later") {
                        browse("https://github.com/$GITHUB_USER/waypoint/blob/main/LICENSE")
                    }
                }
            }

            // The maps and data Waypoint is built on: inspiration and permission first, then the open data.
            AboutCard(padding = 0.dp) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "Maps and data", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                    LinkRow(R.drawable.ic_favorite, "Inspired by GTAVIMap", "by jeanropke · GTA VI maps, collectibles and pictures") {
                        browse("https://jeanropke.github.io/GTAVIMap/")
                    }
                    LinkRow(R.drawable.ic_sports_esports, "GTAIVMap", "by jeanropke · GTA IV and its episodes: collectibles, missions, icons and pictures") {
                        browse("https://jeanropke.github.io/GTAIVMap/")
                    }
                    LinkRow(R.drawable.ic_sports_esports, "GTAVMap", "by jeanropke · GTA V: collectibles, missions and icons") {
                        browse("https://jeanropke.github.io/GTAVMap/")
                    }
                    LinkRow(R.drawable.ic_directions_car, "GTABase", "GTA VI: standout vehicles, hidden packages, easter eggs, random events and more") {
                        browse("https://www.gtabase.com/gta-6/map/")
                    }
                    LinkRow(R.drawable.ic_public, "gtadb.org", "The GTA IV and GTA V maps · CC BY 4.0, gtadb.org and all contributors") {
                        browse("https://gtadb.org/")
                    }
                }
            }

            CreditsCard("Open-source libraries", LIBRARIES) { browse(it) }

            AppsSection(Modifier.fillMaxWidth())
            // Privacy line, then the credit: the same order and look in every app.
            Text(
                "Your progress stays on your phone, and in your own backup if you sign in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            MadeWith(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) { browse(GITHUB_PROFILE) }
        }
    }
}


/** Everything Waypoint is built with, with its licence (see THIRD_PARTY_NOTICES.md). */
private val LIBRARIES = listOf(
    Credit("app-common (shared look of @stephenjoy98's apps)", "GNU GPL 3.0 or later", "https://github.com/stephenjoy98/app-common"),
    Credit("MapLibre Native for Android", "BSD 2-Clause License", "https://github.com/maplibre/maplibre-native"),
    Credit("multihaptic", "MIT License", "https://github.com/xfqwdsj/multihaptic"),
    Credit("Konfetti", "ISC License", "https://github.com/DanielMartinus/Konfetti"),
    Credit("Jetpack Compose, Material 3 and AndroidX (incl. WorkManager, Credential Manager)", "Apache License 2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Kotlin and kotlinx.coroutines", "Apache License 2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Credit("Firebase Authentication and Cloud Firestore", "Apache License 2.0 (SDK); Firebase Terms of Service", "https://firebase.google.com/terms"),
    Credit("Sign in with Google (Google Identity Services)", "Google APIs Terms of Service", "https://developers.google.com/terms"),
    Credit("Material icons", "Apache License 2.0", "https://github.com/google/material-design-icons"),
    Credit("JoyPixels emoji artwork (flag)", "JoyPixels Free License, with attribution", "https://www.joypixels.com/licenses"),
)

/** Every feature on its own page (opened from "See all" on About), so the About page itself never shifts. */
@Composable
fun FeaturesScreen(onBack: () -> Unit) {
    PageScaffold("What it does", onBack) { padding ->
        LazyColumn(
            contentPadding = padding,
            modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            item {
                Text(
                    "${FEATURES.size} features",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(FEATURES) { (icon, text) -> FeatureRow(icon, text) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { Changelog.load(context) }
    PageScaffold("Changelog", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            releases.forEach { ReleaseNotes(it) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReleaseNotes(release: Release) {
    Text(
        "Version ${release.version}" + (release.dateLabel()?.let { " · $it" } ?: ""),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
    )
    release.sections.forEach { section ->
        Text(section.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        section.items.forEach { item ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", modifier = Modifier.padding(end = 10.dp))
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** "What's new" after an update, as a sheet sliding up from the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(releases: List<Release>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
            Text("What's new", style = MaterialTheme.typography.headlineSmall)
            releases.forEach { ReleaseNotes(it) }
            Button(onClick = tapped(onClick = onDismiss), modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) { Text("Got it") }
        }
    }
}
