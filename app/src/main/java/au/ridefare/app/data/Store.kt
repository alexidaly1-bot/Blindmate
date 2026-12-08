package au.ridefare.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Single on-device store shared by the app and the widgets (same process, same SharedPreferences),
 * so a trip saved in the app is instantly selectable on a widget. Nothing leaves the device.
 */
class Store private constructor(ctx: Context) {
    private val prefs: SharedPreferences = ctx.applicationContext.getSharedPreferences("ridefare", Context.MODE_PRIVATE)

    private val _trips = MutableStateFlow(loadTrips())
    private val _history = MutableStateFlow(loadHistory())
    private val _settings = MutableStateFlow(loadSettings())
    val trips: StateFlow<List<Trip>> = _trips
    val history: StateFlow<List<HistoryEntry>> = _history
    val settings: StateFlow<AppSettings> = _settings

    // ---- trips ----
    private fun loadTrips(): List<Trip> = runCatching {
        val a = JSONArray(prefs.getString("trips", "[]"))
        (0 until a.length()).map { Trip.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun saveTrips(l: List<Trip>) {
        prefs.edit().putString("trips", JSONArray(l.map { it.toJson() }).toString()).apply()
        _trips.value = l
    }

    fun upsertTrip(t: Trip) {
        val cur = _trips.value
        saveTrips(if (cur.any { it.id == t.id }) cur.map { if (it.id == t.id) t else it } else cur + t)
    }

    fun deleteTrip(id: String) = saveTrips(_trips.value.filterNot { it.id == id })
    fun trip(id: String?): Trip? = _trips.value.firstOrNull { it.id == id }
    fun newId(): String = UUID.randomUUID().toString()

    // ---- history ----
    private fun loadHistory(): List<HistoryEntry> = runCatching {
        val a = JSONArray(prefs.getString("history", "[]"))
        (0 until a.length()).map { HistoryEntry.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun saveHistory(l: List<HistoryEntry>) {
        prefs.edit().putString("history", JSONArray(l.map { it.toJson() }).toString()).apply()
        _history.value = l
    }

    fun addHistory(e: HistoryEntry) {
        if (!_settings.value.saveHistory) return
        saveHistory((listOf(e) + _history.value).take(MAX_HISTORY))
    }

    fun updateHistory(e: HistoryEntry) = saveHistory(_history.value.map { if (it.id == e.id) e else it })
    fun deleteHistory(id: String) = saveHistory(_history.value.filterNot { it.id == id })
    fun clearHistory() = saveHistory(emptyList())

    // ---- settings ----
    private fun loadSettings(): AppSettings = runCatching {
        AppSettings.fromJson(JSONObject(prefs.getString("settings", "{}")))
    }.getOrDefault(AppSettings())

    fun updateSettings(f: (AppSettings) -> AppSettings) {
        val n = f(_settings.value)
        prefs.edit().putString("settings", n.toJson().toString()).apply()
        _settings.value = n
    }

    // ---- widgets ----
    fun widgetConfig(widgetId: Int): WidgetConfig {
        val s = prefs.getString("w_$widgetId", null)
        return runCatching {
            val o = JSONObject(s!!)
            WidgetConfig(if (o.isNull("trip")) null else o.getString("trip"), o.optLong("dep", 0L), o.optLong("upd", 0L))
        }.getOrDefault(WidgetConfig(null, 0L))
    }

    fun setWidgetConfig(widgetId: Int, c: WidgetConfig) {
        prefs.edit().putString(
            "w_$widgetId",
            JSONObject().put("trip", c.tripId ?: JSONObject.NULL).put("dep", c.departureMillis).put("upd", c.lastUpdatedMillis).toString(),
        ).apply()
    }

    fun deleteWidgetConfig(widgetId: Int) = prefs.edit().remove("w_$widgetId").apply()

    // ---- route cache ----
    fun cachedRoute(key: String): CachedRoute? = runCatching {
        val o = JSONObject(prefs.getString("routes", "{}")).optJSONObject(key) ?: return null
        CachedRoute(o.getDouble("km"), o.getDouble("min"), o.optBoolean("toll"), o.optLong("ts"))
    }.getOrNull()

    fun cacheRoute(key: String, r: CachedRoute) {
        val all = runCatching { JSONObject(prefs.getString("routes", "{}")) }.getOrDefault(JSONObject())
        all.put(key, JSONObject().put("km", r.km).put("min", r.min).put("toll", r.toll).put("ts", r.savedAt))
        if (all.length() > 150) {
            // drop the oldest entries
            val keys = all.keys().asSequence().sortedBy { all.getJSONObject(it).optLong("ts") }.take(all.length() - 150).toList()
            keys.forEach { all.remove(it) }
        }
        prefs.edit().putString("routes", all.toString()).apply()
    }

    fun clearRouteCache() = prefs.edit().remove("routes").apply()

    fun wipeEverything() {
        prefs.edit().clear().apply()
        _trips.value = emptyList(); _history.value = emptyList(); _settings.value = AppSettings()
    }

    fun exportJson(): String = JSONObject()
        .put("trips", JSONArray(_trips.value.map { it.toJson() }))
        .put("history", JSONArray(_history.value.map { it.toJson() }))
        .put("settings", _settings.value.toJson()).toString(2)

    data class CachedRoute(val km: Double, val min: Double, val toll: Boolean, val savedAt: Long)

    companion object {
        const val MAX_HISTORY = 200
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx).also { inst = it } }
    }
}
