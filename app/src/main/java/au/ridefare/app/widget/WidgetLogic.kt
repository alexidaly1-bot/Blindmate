package au.ridefare.app.widget

import android.content.Context
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import au.ridefare.app.data.*
import au.ridefare.app.engine.*
import au.ridefare.app.net.Router
import au.ridefare.app.work.RefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime

data class WidgetData(
    val trips: List<Trip>,
    val trip: Trip?,
    val tripIndex: Int,
    val departure: LocalDateTime,
    val isNow: Boolean,
    val computed: Computed?,
    val others: List<Pair<Trip, FareResult>>,
    val lastUpdated: Long,
    val mode: ThemeMode,
    val best: BestTime?,
)

object WidgetLogic {
    private val lastRouteAttempt = HashMap<String, Long>()

    /** Departure shown on a widget. Millis == 0 means "now" and follows the clock. */
    fun effectiveDeparture(cfg: WidgetConfig, s: AppSettings): Pair<LocalDateTime, Boolean> {
        val now = AppTime.nowRounded()
        if (cfg.departureMillis == 0L) return now to true
        val dt = AppTime.fromMillis(cfg.departureMillis)
        if (dt.isBefore(AppTime.now().minusMinutes(5))) {
            // The chosen time has passed.
            return if (s.widgetResetToNow) now to true else dt to false
        }
        return dt to false
    }

    fun load(ctx: Context, widgetId: Int, wantOthers: Boolean): WidgetData {
        val store = Store.get(ctx)
        val s = store.settings.value
        val trips = store.trips.value
        val cfg = store.widgetConfig(widgetId)
        val idx = trips.indexOfFirst { it.id == cfg.tripId }.let { if (it < 0 && trips.isNotEmpty()) 0 else it }
        val trip = trips.getOrNull(idx)
        val (dep, isNow) = effectiveDeparture(cfg, s)

        fun compute(t: Trip): Computed {
            val cached = Estimator.cachedRoute(ctx, t.from, t.to)
            val route = cached ?: Router.fallback(t.from, t.to, "route not saved yet").also { requestRoute(ctx, t) }
            return Estimator.compute(s, t.from, t.to, route, dep, 1)
        }

        val c = trip?.let(::compute)
        val others = if (wantOthers) trips.filter { it.id != trip?.id }.take(6).map { it to compute(it).result } else emptyList()
        val now = System.currentTimeMillis()
        store.setWidgetConfig(widgetId, cfg.copy(tripId = trip?.id, lastUpdatedMillis = now))
        return WidgetData(trips, trip, idx, dep, isNow, c, others, now, s.theme, c?.let { FareEngine.bestTime(it.input, 3) })
    }

    /** Fetch the real route in the background, at most once every 5 minutes per trip. */
    private fun requestRoute(ctx: Context, t: Trip) {
        val key = Router.key(t.from, t.to)
        val now = System.currentTimeMillis()
        synchronized(lastRouteAttempt) {
            if (now - (lastRouteAttempt[key] ?: 0L) < 5 * 60_000) return
            lastRouteAttempt[key] = now
        }
        RefreshScheduler.refreshNow(ctx)
    }

    fun setDeparture(ctx: Context, widgetId: Int, dt: LocalDateTime?) {
        val store = Store.get(ctx)
        val cfg = store.widgetConfig(widgetId)
        val ms = if (dt == null || dt.isBefore(AppTime.now().plusMinutes(2))) 0L else AppTime.toMillis(dt)
        store.setWidgetConfig(widgetId, cfg.copy(departureMillis = ms))
    }

    fun selectTrip(ctx: Context, widgetId: Int, tripId: String) {
        val store = Store.get(ctx)
        store.setWidgetConfig(widgetId, store.widgetConfig(widgetId).copy(tripId = tripId))
    }

    fun stepTrip(ctx: Context, widgetId: Int, dir: Int) {
        val store = Store.get(ctx)
        val trips = store.trips.value
        if (trips.isEmpty()) return
        val cfg = store.widgetConfig(widgetId)
        val cur = trips.indexOfFirst { it.id == cfg.tripId }.coerceAtLeast(0)
        val next = ((cur + dir) % trips.size + trips.size) % trips.size
        store.setWidgetConfig(widgetId, cfg.copy(tripId = trips[next].id))
    }

    fun shiftDays(ctx: Context, widgetId: Int, days: Int) {
        val store = Store.get(ctx)
        val (dep, _) = effectiveDeparture(store.widgetConfig(widgetId), store.settings.value)
        setDeparture(ctx, widgetId, dep.plusDays(days.toLong()))
    }

    fun quick(ctx: Context, widgetId: Int, kind: String) {
        val store = Store.get(ctx)
        val s = store.settings.value
        val now = AppTime.nowRounded()
        val (cur, _) = effectiveDeparture(store.widgetConfig(widgetId), s)
        val dt: LocalDateTime? = when (kind) {
            "now" -> null
            "+30" -> now.plusMinutes(30)
            "+60" -> now.plusHours(1)
            "+180" -> now.plusHours(3)
            "tonight" -> LocalDateTime.of(now.toLocalDate(), LocalTime.of(18, 0)).let { if (it.isBefore(now)) it.plusDays(1) else it }
            else -> { // tomorrow, same time of day (or the default time if the widget is on "now")
                val t = if (store.widgetConfig(widgetId).departureMillis == 0L) {
                    if (s.defaultTimeNow) now.toLocalTime() else LocalTime.of(s.fixedMinutes / 60, s.fixedMinutes % 60)
                } else cur.toLocalTime()
                LocalDateTime.of(now.toLocalDate().plusDays(1), t)
            }
        }
        setDeparture(ctx, widgetId, dt)
    }
}

object WidgetUpdater {
    private val scope = CoroutineScope(Dispatchers.Default)

    fun updateAll(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch {
            SmallWidget().updateAll(app); MediumWidget().updateAll(app); LargeWidget().updateAll(app)
        }
    }

    fun refreshAll(ctx: Context) = RefreshScheduler.refreshNow(ctx.applicationContext)

    /** Trips currently selected on any placed widget (or all trips when widgets exist but none chosen). */
    fun tripsOnWidgets(ctx: Context): List<Trip> {
        val store = Store.get(ctx)
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = listOf(SmallWidgetReceiver::class.java, MediumWidgetReceiver::class.java, LargeWidgetReceiver::class.java)
            .flatMap { mgr.getAppWidgetIds(ComponentName(ctx, it)).toList() }
        if (ids.isEmpty()) return emptyList()
        // Large widgets list several trips, so just warm every saved trip.
        return store.trips.value
    }
}
