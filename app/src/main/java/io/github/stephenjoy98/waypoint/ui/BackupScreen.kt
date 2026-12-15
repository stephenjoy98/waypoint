package io.github.stephenjoy98.waypoint.ui

import io.github.stephenjoy98.common.haptics.*
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.waypoint.cloud.Account
import io.github.stephenjoy98.waypoint.cloud.Backup
import io.github.stephenjoy98.waypoint.cloud.FirebaseGate
import io.github.stephenjoy98.waypoint.cloud.SyncWorker
import io.github.stephenjoy98.waypoint.data.Prefs
import io.github.stephenjoy98.waypoint.pack.Packs
import io.github.stephenjoy98.waypoint.progress.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val BLUE = Color(0xFF4285F4)
private val AMBER = Color(0xFFFFB300)
private val MAGENTA = Color(0xFFD81B60)
private val GREY = Color(0xFF5F6368)

fun formatBytes(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "${b / 1024} KB"
    b < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", b / 1048576.0).replace(".0 MB", " MB")
    else -> String.format(Locale.getDefault(), "%.2f GB", b / 1073741824.0)
}

private fun frequencyText(hours: Int) = when (hours) {
    6 -> "Every 6 hours"
    12 -> "Every 12 hours"
    168 -> "Once a week"
    else -> "Once a day"
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val configured = remember { FirebaseGate.isConfigured(context) }
    val user by Account.user.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    PageScaffold("Backup", onBack, snackbar) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val u = user
            when {
                !configured -> Card {
                    Text("Backup isn't set up in this build", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "This copy of the app was built without its Firebase project, so it can't sign in. Your progress is kept on this phone.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                u == null -> {
                    var busy by remember { mutableStateOf(false) }
                    Card {
                        Text("Back up your progress", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sign in with Google to keep a copy of everything you've ticked off, so it's safe if you lose or change your phone, and the same on every phone you sign in on. Only you can see your backup.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                        )
                        Button(enabled = !busy, onClick = tapped {
                            busy = true
                            scope.launch {
                                runCatching { Account.signIn(context as Activity) }
                                    .onSuccess { SyncWorker.runNow(context, changed = true) }
                                    .onFailure { snackbar.showSnackbar("Couldn't sign in: ${it.message ?: it.javaClass.simpleName}") }
                                busy = false
                            }
                        }) { Text("Sign in with Google") }
                    }
                }
                else -> {
                    Text(
                        "Backing up to ${u.email ?: "your Google account"}. Only you can see your backup.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    BackupCard(snackbar)
                }
            }
            StorageCard(signedIn = u != null)
            if (u != null) {
                TextButton(onClick = tapped { scope.launch { Account.signOut(context) } }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Sign out")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) { content() }
    }
}

@Composable
private fun BackupCard(snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val count by Prefs.backupCount.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val every by Prefs.backupEveryHours.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Backup.Preview?>(null) }

    Card {
        Text("Backup", style = MaterialTheme.typography.titleMedium)
        Text(
            if (last == 0L) "Not backed up yet"
            else "Last backup: ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last))} · " +
                if (count == 1) "1 item ticked off" else "$count items ticked off",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = busy == null, onClick = tapped {
                busy = "Backing up…"
                scope.launch {
                    runCatching { Backup.backUp() }
                        .onSuccess {
                            haptic(Haptic.CONFIRM)
                            snackbar.showSnackbar(
                                when {
                                    it.nothing -> "Already up to date"
                                    it.toPhone > 0 -> "Backed up, and brought ${it.toPhone} newer changes from your backup"
                                    else -> if (it.toBackup == 1) "Backed up 1 game" else "Backed up ${it.toBackup} games"
                                },
                            )
                        }
                        .onFailure { haptic(Haptic.REJECT); snackbar.showSnackbar("Backup failed: ${it.message}") }
                    busy = null
                }
            }) { Text("Back up now") }
            OutlinedButton(enabled = busy == null, onClick = tapped {
                busy = "Checking your backup…"
                scope.launch {
                    runCatching { Backup.preview() }
                        .onSuccess { if (it.isEmpty) snackbar.showSnackbar("There's nothing in your backup yet") else preview = it }
                        .onFailure { snackbar.showSnackbar("Couldn't read your backup: ${it.message}") }
                    busy = null
                }
            }) { Text("Restore…") }
        }
        busy?.let {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        ToggleRow("Back up automatically", "${frequencyText(every)} when online, and soon after you tick something off", auto) {
            Prefs.setAutoBackup(it)
        }
        if (auto) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
                val options = listOf(6 to "6 hours", 12 to "12 hours", 24 to "Daily", 168 to "Weekly")
                options.forEachIndexed { i, (hours, label) ->
                    SegmentedButton(
                        selected = every == hours,
                        onClick = { haptic(Haptic.SELECT); Prefs.setBackupEveryHours(hours); SyncWorker.schedule(context) },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    ) { Text(label, maxLines = 1) }
                }
            }
        }
    }

    preview?.let { p ->
        WideAlertDialog(
            onDismiss = { preview = null },
            title = "Restore from backup?",
            text = {
                val names = p.newOnPhone.entries.joinToString(", ") { (pack, n) ->
                    "$n in ${runCatching { Packs.get(context, pack).short }.getOrDefault(pack)}"
                }
                Text(
                    if (p.total == 0) "Your backup has ${p.inBackup} items ticked off, and this phone already has all of them."
                    else "Your backup has ${p.inBackup} items ticked off. ${p.total} of them aren't ticked off on this phone " +
                        "($names) and will be. Anything newer on this phone stays as it is.",
                )
            },
            confirm = {
                TextButton(enabled = p.total > 0, onClick = tapped {
                    preview = null
                    busy = "Restoring…"
                    scope.launch {
                        runCatching { Backup.restore(p) }
                            .onSuccess { haptic(Haptic.CONFIRM); snackbar.showSnackbar(if (it == 1) "Restored 1 item" else "Restored $it items") }
                            .onFailure { haptic(Haptic.REJECT); snackbar.showSnackbar("Restore failed: ${it.message}") }
                        busy = null
                    }
                }) { Text("Restore") }
            },
            dismiss = { TextButton(onClick = tapped { preview = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val haptic = rememberHaptic()
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked && enabled, onCheckedChange = haptic.switch(onChange), enabled = enabled)
    }
}

@Composable
private fun StorageCard(signedIn: Boolean) {
    val context = LocalContext.current
    val marks by Progress.marks.collectAsStateWithLifecycle()
    val cloud by Prefs.cloudBytes.collectAsStateWithLifecycle()
    val counts = remember(marks) {
        Packs.IDS.map { id -> Packs.get(context, id).short to Progress.collected(marks, id).size }
    }
    Card {
        Text("Storage", style = MaterialTheme.typography.titleMedium)
        Text("On this phone", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        val colors = listOf(BLUE, AMBER, MAGENTA)
        val total = counts.sumOf { it.second }.toLong().coerceAtLeast(1)
        UsageBar(counts.mapIndexed { i, (_, n) -> n.toLong() to colors[i % colors.size] }, total)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            counts.forEachIndexed { i, (name, n) ->
                UsageKey(colors[i % colors.size], name, if (n == 1) "1 ticked off" else "$n ticked off")
            }
        }
        Text(
            "Maps and pictures you've looked at are kept on the phone too, so they open without a connection.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (signedIn) {
            Text("In your backup", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            val free = 1024L * 1024 * 1024
            UsageBar(listOf(cloud to BLUE, (free - cloud).coerceAtLeast(0) to GREY.copy(alpha = 0.4f)), free)
            Text(
                "About ${formatBytes(cloud)} of the free 1 GB",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun UsageBar(parts: List<Pair<Long, Color>>, total: Long) {
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        for ((bytes, color) in parts) {
            val w = (bytes.toDouble() / total).toFloat().coerceIn(0f, 1f)
            if (w > 0f) Box(Modifier.weight(w).fillMaxHeight().background(color))
        }
        val rest = 1f - parts.sumOf { it.first.toDouble() / total }.toFloat().coerceIn(0f, 1f)
        if (rest > 0.001f) Spacer(Modifier.weight(rest))
    }
}

@Composable
private fun UsageKey(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 10.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
