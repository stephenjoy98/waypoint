package io.github.stephenjoy98.waypoint.ui

import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import io.github.stephenjoy98.common.theme.LocalExpressive
import androidx.compose.ui.window.PopupProperties
import io.github.stephenjoy98.waypoint.R
import io.github.stephenjoy98.waypoint.pack.Collection
import io.github.stephenjoy98.waypoint.pack.MapPack
import kotlinx.coroutines.delay
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.emitter.Emitter
import java.util.concurrent.TimeUnit

/** A category just finished: what to say in the toast, and its collection (badge and confetti colour). */
class Celebration(val title: String, val subtitle: String, val collection: Collection, val id: Long = System.nanoTime()) {
    val color: Int get() = collection.color
}

/**
 * Celebrations waiting to be shown, and which overlay shows them. The item sheet and other bottom sheets are windows
 * of their own, above the app's, so while one is open it shows the confetti (on top of itself) and the app's own
 * overlay stays quiet.
 */
object Celebrations {
    var current by mutableStateOf<Celebration?>(null)
        private set
    internal var sheetHosts by mutableIntStateOf(0)

    fun show(c: Celebration) { current = c }
    internal fun done(c: Celebration) { if (current?.id == c.id) current = null }

    /**
     * The biggest category of [col] that [after] finishes and [before] didn't: the whole collection, else a type
     * (Cars), else a kind (Supercars). Null when nothing new is complete, or when nothing was ticked.
     */
    fun finished(pack: MapPack, col: Collection, before: Set<String>, after: Set<String>): Celebration? {
        fun complete(keys: Set<String>, s: Set<String>) = keys.isNotEmpty() && keys.all { it in s }
        fun newly(keys: Set<String>) = complete(keys, after) && !complete(keys, before)
        fun found(n: Int) = if (n == 1) "Found the only one" else "All $n found"
        if (newly(col.keys)) return Celebration("${col.name} complete", "${found(col.total)} in ${pack.short}", col)
        for (type in col.groups) {
            if (newly(type.keys)) return Celebration("${type.name} complete", "${found(type.keys.size)} · ${col.name}", col)
        }
        for (type in col.groups) for (kind in type.subgroups) {
            if (newly(kind.keys)) return Celebration("${kind.name} complete", "${found(kind.keys.size)} · ${type.name}", col)
        }
        return null
    }
}

private val LocalInSheet = compositionLocalOf { false }

/** Wraps a bottom sheet's content so a celebration shows above the sheet while it's open. */
@Composable
fun SheetCelebrations(content: @Composable () -> Unit) {
    DisposableEffect(Unit) {
        Celebrations.sheetHosts++
        onDispose { Celebrations.sheetHosts-- }
    }
    CompositionLocalProvider(LocalInSheet provides true) { content() }
    CelebrationOverlay()
}

/**
 * Confetti (Konfetti) from the top of the screen in the collection's colours, and a toast with a trophy for a few
 * seconds. Shown in a popup window that ignores touches, so the app stays usable under it. With animations turned
 * off on the phone (Settings → Accessibility), only the toast shows.
 */
@Composable
fun CelebrationOverlay() {
    val inSheet = LocalInSheet.current
    val c = Celebrations.current ?: return
    if (!inSheet && Celebrations.sheetHosts > 0) return
    val context = LocalContext.current
    // Measured in the app's window: the popup's own window may not be told about the status bar.
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val animations = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var toast by remember(c.id) { mutableStateOf(false) }
    LaunchedEffect(c.id) {
        toast = true
        delay(3500)
        toast = false
        delay(1500) // let the last confetti fall
        Celebrations.done(c)
    }
    Popup(
        // Always the whole window from its top left: in a bottom sheet the anchor sits below the sheet's content.
        popupPositionProvider = remember {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize,
                ) = IntOffset.Zero
            }
        },
        properties = PopupProperties(
            flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            inheritSecurePolicy = true, dismissOnBackPress = false, dismissOnClickOutside = false,
            excludeFromSystemGesture = false, usePlatformDefaultWidth = false,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (animations) {
                val scheme = MaterialTheme.colorScheme
                val colors = remember(c.id) {
                    listOf(c.color, scheme.primary.toArgb(), scheme.tertiary.toArgb(), 0xFFFFC107.toInt(), 0xFF4CAF50.toInt(), 0xFFE91E63.toInt())
                }
                KonfettiView(
                    modifier = Modifier.fillMaxSize(),
                    parties = remember(c.id) { parties(colors) },
                )
            }
            AnimatedVisibility(
                visible = toast,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = top + 12.dp, start = 16.dp, end = 16.dp),
            ) {
                CelebrationToast(c)
            }
        }
    }
}

/** The toast: a card like the app's own, with the collection's badge, what's complete and a green tick. */
@Composable
private fun CelebrationToast(c: Celebration) {
    val corner = if (LocalExpressive.current) 24.dp else 16.dp
    Surface(
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CollectionBadge(c.collection, 40)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    c.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            MaterialIcon(R.drawable.ic_check_circle, "Complete", Modifier.padding(start = 8.dp).size(24.dp), DONE_GREEN)
        }
    }
}

/** Two bursts from the top corners and a shower from the top edge. */
private fun parties(colors: List<Int>): List<Party> {
    val corner = Party(
        speed = 30f, maxSpeed = 50f, damping = 0.9f, spread = 45, colors = colors,
        emitter = Emitter(duration = 150, TimeUnit.MILLISECONDS).max(80),
    )
    return listOf(
        corner.copy(angle = 45, position = Position.Relative(0.0, 0.15)),
        corner.copy(angle = 135, position = Position.Relative(1.0, 0.15)),
        Party(
            speed = 0f, maxSpeed = 15f, damping = 0.9f, angle = 90, spread = 90, colors = colors, timeToLive = 3000,
            emitter = Emitter(duration = 1200, TimeUnit.MILLISECONDS).perSecond(120),
            position = Position.Relative(0.0, 0.0).between(Position.Relative(1.0, 0.0)),
        ),
    )
}
