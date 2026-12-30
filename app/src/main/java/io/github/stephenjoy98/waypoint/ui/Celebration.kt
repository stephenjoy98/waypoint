package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import android.provider.Settings
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.ComposeView
import androidx.activity.ComponentActivity
import android.os.Build
import android.graphics.PixelFormat
import android.content.ContextWrapper
import android.content.Context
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import io.github.stephenjoy98.common.theme.LocalExpressive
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

/** Celebrations waiting to be shown. [CelebrationOverlay] shows each one in a window of its own. */
object Celebrations {
    var current by mutableStateOf<Celebration?>(null)
        private set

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

/**
 * Confetti (Konfetti) from the top of the screen in the collection's colours, and a toast for a few seconds.
 *
 * Each celebration gets a window of its own, added to the activity when it starts: app windows stack in the order
 * they're added, so it sits above an open bottom sheet (a dialog window) as well as the app. The window ignores
 * touches, so everything stays usable under it. A new celebration replaces the window, so its confetti always starts
 * afresh. With animations turned off on the phone (Settings → Accessibility), only the toast shows.
 */
@Composable
fun CelebrationOverlay() {
    val c = Celebrations.current ?: return
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() } ?: return
    // Measured in the app's window, which is told about the status bar.
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val expressive = LocalExpressive.current
    LaunchedEffect(c.id) {
        delay(5000) // 3.5 s of toast, then the last confetti falls
        Celebrations.done(c)
    }
    DisposableEffect(c.id) {
        val view = ComposeView(activity).apply {
            setViewTreeLifecycleOwner(activity)
            setViewTreeSavedStateRegistryOwner(activity)
            setViewTreeViewModelStoreOwner(activity)
            setContent {
                WaypointTheme {
                    CompositionLocalProvider(LocalExpressive provides expressive) { CelebrationContent(c, top) }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "Celebration"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching { activity.windowManager.addView(view, params) }.isSuccess
        onDispose { if (added) runCatching { activity.windowManager.removeViewImmediate(view) } }
    }
}

/** The confetti and the toast, filling the celebration's window. */
@Composable
private fun CelebrationContent(c: Celebration, top: Dp) {
    val context = LocalContext.current
    val animations = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var toast by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        toast = true
        delay(3500)
        toast = false
    }
    Box(Modifier.fillMaxSize()) {
        if (animations) {
            val scheme = MaterialTheme.colorScheme
            val colors = remember {
                listOf(c.color, scheme.primary.toArgb(), scheme.tertiary.toArgb(), 0xFFFFC107.toInt(), 0xFF4CAF50.toInt(), 0xFFE91E63.toInt())
            }
            KonfettiView(modifier = Modifier.fillMaxSize(), parties = remember { parties(colors) })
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

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
