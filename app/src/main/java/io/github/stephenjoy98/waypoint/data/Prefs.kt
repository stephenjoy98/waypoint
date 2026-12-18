package io.github.stephenjoy98.waypoint.data

import android.content.Context
import android.content.SharedPreferences
import io.github.stephenjoy98.common.haptics.Haptics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Which releases the updater offers: every build, stable ones, or stable ones with new features only. */
enum class UpdateFrequency { BETA, STABLE, STABLE_FEATURES }

/** App settings as StateFlows, saved in SharedPreferences. Call [init] once from the Application. */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme
    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor
    private val _expressive = MutableStateFlow(true)
    val expressive: StateFlow<Boolean> = _expressive

    // Updates (see update/Updater): off by default, as in heat-map; the sheet offers each new version instead.
    private val _autoUpdate = MutableStateFlow(false)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    private val _updateWifiOnly = MutableStateFlow(true)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly
    private val _updateFrequency = MutableStateFlow(UpdateFrequency.STABLE)
    val updateFrequency: StateFlow<UpdateFrequency> = _updateFrequency

    // Backup (see cloud/Backup).
    private val _autoBackup = MutableStateFlow(true)
    val autoBackup: StateFlow<Boolean> = _autoBackup
    private val _backupEveryHours = MutableStateFlow(24)
    val backupEveryHours: StateFlow<Int> = _backupEveryHours
    private val _lastBackup = MutableStateFlow(0L)
    val lastBackup: StateFlow<Long> = _lastBackup
    private val _backupCount = MutableStateFlow(0)
    /** Items ticked off in the backup after the last backup. */
    val backupCount: StateFlow<Int> = _backupCount
    private val _cloudBytes = MutableStateFlow(0L)
    /** About how much the backup holds, counted as it's written (Firestore can't be asked). */
    val cloudBytes: StateFlow<Long> = _cloudBytes

    val BACKUP_FREQUENCIES = listOf(6, 12, 24, 168)

    // The map (see ui/MapScreen).
    private val _pack = MutableStateFlow("gta6")
    /** The game shown on the Map and Collections tabs. */
    val pack: StateFlow<String> = _pack
    private val _showCollected = MutableStateFlow(true)
    /** Whether pins you've ticked off stay on the map (greyed, with a tick). */
    val showCollected: StateFlow<Boolean> = _showCollected
    private val _hidden = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    /** packId → collections hidden on the map (or shown, for those hidden by default: stored as "+id"). */
    val hidden: StateFlow<Map<String, Set<String>>> = _hidden
    private val _layer = MutableStateFlow<Map<String, String>>(emptyMap())
    /** packId → the map layer shown (Day, Night, Satellite…). */
    val layer: StateFlow<Map<String, String>> = _layer

    fun init(context: Context) {
        prefs = context.getSharedPreferences("waypoint", Context.MODE_PRIVATE)
        _theme.value = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM)
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
        _autoUpdate.value = prefs.getBoolean("auto_update", false)
        _updateWifiOnly.value = prefs.getBoolean("update_wifi_only", true)
        _updateFrequency.value = enumOr(prefs.getString("update_frequency", null), UpdateFrequency.STABLE)
        _autoBackup.value = prefs.getBoolean("auto_backup", true)
        _backupEveryHours.value = prefs.getInt("backup_every_hours", 24).takeIf { it in BACKUP_FREQUENCIES } ?: 24
        _lastBackup.value = prefs.getLong("last_backup", 0L)
        _backupCount.value = prefs.getInt("backup_count", 0)
        _cloudBytes.value = prefs.getLong("cloud_bytes", 0L)
        // 1.7.0 kept the Vibration setting here; it now lives in app-common's haptics engine.
        if (prefs.contains("haptics")) {
            Haptics.migrate(context, prefs.getBoolean("haptics", true), prefs.getBoolean("haptics_tried", false))
            prefs.edit().remove("haptics").remove("haptics_tried").apply()
        }
        _pack.value = prefs.getString("pack", "gta6") ?: "gta6"
        _showCollected.value = prefs.getBoolean("show_collected", true)
        _hidden.value = prefs.all.filterKeys { it.startsWith("hidden_") }
            .mapNotNull { (k, v) -> (v as? Set<*>)?.let { k.removePrefix("hidden_") to it.filterIsInstance<String>().toSet() } }.toMap()
        _layer.value = prefs.all.filterKeys { it.startsWith("layer_") }
            .mapNotNull { (k, v) -> (v as? String)?.let { k.removePrefix("layer_") to it } }.toMap()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; prefs.edit().putBoolean("auto_update", v).apply() }
    fun setUpdateWifiOnly(v: Boolean) { _updateWifiOnly.value = v; prefs.edit().putBoolean("update_wifi_only", v).apply() }
    fun setUpdateFrequency(v: UpdateFrequency) { _updateFrequency.value = v; prefs.edit().putString("update_frequency", v.name).apply() }
    fun setAutoBackup(v: Boolean) { _autoBackup.value = v; prefs.edit().putBoolean("auto_backup", v).apply() }
    fun setBackupEveryHours(v: Int) { _backupEveryHours.value = v; prefs.edit().putInt("backup_every_hours", v).apply() }
    fun setPack(v: String) { _pack.value = v; prefs.edit().putString("pack", v).apply() }
    fun setShowCollected(v: Boolean) { _showCollected.value = v; prefs.edit().putBoolean("show_collected", v).apply() }
    fun setLayer(pack: String, layer: String) {
        _layer.value = _layer.value + (pack to layer); prefs.edit().putString("layer_$pack", layer).apply()
    }

    /** Whether [collection] of [pack] shows on the map; [default] is the pack's own choice for it. */
    fun isVisible(hidden: Map<String, Set<String>>, pack: String, collection: String, default: Boolean): Boolean {
        val set = hidden[pack].orEmpty()
        return if (default) collection !in set else "+$collection" in set
    }

    fun setVisible(pack: String, collection: String, default: Boolean, visible: Boolean) {
        val set = _hidden.value[pack].orEmpty().toMutableSet()
        if (default) { if (visible) set -= collection else set += collection }
        else { if (visible) set += "+$collection" else set -= "+$collection" }
        _hidden.value = _hidden.value + (pack to set)
        prefs.edit().putStringSet("hidden_$pack", set).apply()
    }

    fun setBackupDone(time: Long, count: Int, cloudBytes: Long) {
        _lastBackup.value = time; _backupCount.value = count; _cloudBytes.value = cloudBytes
        prefs.edit().putLong("last_backup", time).putInt("backup_count", count).putLong("cloud_bytes", cloudBytes).apply()
    }

    /**
     * Where the map was last left for [pack]: (latitude, longitude, zoom), or null before it was first moved. The Map
     * tab opens there again after Collections, Settings or a restart, rather than at the game's default view.
     */
    fun camera(pack: String): Triple<Double, Double, Double>? =
        prefs.getString("camera_$pack", null)?.split(",")?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == 3 }?.let { Triple(it[0], it[1], it[2]) }

    fun setCamera(pack: String, lat: Double, lng: Double, zoom: Double) {
        prefs.edit().putString("camera_$pack", "$lat,$lng,$zoom").apply()
    }

    /** When newer collectibles were last looked for (pack/DataWorker). */
    var dataCheckedAt: Long
        get() = prefs.getLong("data_checked_at", 0L)
        set(v) { prefs.edit().putLong("data_checked_at", v).apply() }

    /** The release (label + build) last announced in a notification, so each is announced once. */
    var lastUpdateNotified: String?
        get() = prefs.getString("update_notified", null)
        set(v) { prefs.edit().putString("update_notified", v).apply() }

    // "What's new": the version the user last saw, and whether this is the first run.
    var lastSeenVersion: String?
        get() = prefs.getString("last_seen_version", null)
        set(v) { prefs.edit().putString("last_seen_version", v).apply() }
}
