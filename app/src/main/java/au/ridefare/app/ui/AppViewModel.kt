package au.ridefare.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import au.ridefare.app.data.*
import au.ridefare.app.engine.*
import au.ridefare.app.widget.WidgetUpdater
import au.ridefare.app.work.RefreshScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class CalcUi(
    val from: Place? = null,
    val to: Place? = null,
    val date: LocalDate = AppTime.now().toLocalDate(),
    val time: LocalTime = AppTime.nowRounded().toLocalTime(),
    val passengers: Int = 1,
    val tripName: String? = null,
    val loading: Boolean = false,
    val computed: Computed? = null,
    val bestTime: BestTime? = null,
    val message: String? = null,
) {
    val departure: LocalDateTime get() = LocalDateTime.of(date, time)
}

data class CompareUi(val entry: HistoryEntry, val fresh: Computed?, val loading: Boolean)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)
    val trips = store.trips
    val history = store.history
    val settings = store.settings

    private val _ui = MutableStateFlow(initialUi())
    val ui: StateFlow<CalcUi> = _ui
    private val _compare = MutableStateFlow<CompareUi?>(null)
    val compare: StateFlow<CompareUi?> = _compare

    private fun initialUi(): CalcUi {
        val s = store.settings.value
        val dt = defaultDeparture(s)
        return CalcUi(from = s.defaultPickup, date = dt.toLocalDate(), time = dt.toLocalTime())
    }

    private fun defaultDeparture(s: AppSettings): LocalDateTime {
        if (s.defaultTimeNow) return AppTime.nowRounded()
        val t = LocalTime.of(s.fixedMinutes / 60, s.fixedMinutes % 60)
        val now = AppTime.now()
        val today = LocalDateTime.of(now.toLocalDate(), t)
        return if (today.isBefore(now)) today.plusDays(1) else today
    }

    // ---- calculator inputs ----
    fun setFrom(p: Place?) = _ui.update { it.copy(from = p, tripName = null, computed = null, message = null) }
    fun setTo(p: Place?) = _ui.update { it.copy(to = p, tripName = null, computed = null, message = null) }
    fun swap() = _ui.update { it.copy(from = it.to, to = it.from, tripName = null, computed = null) }
    fun setDate(d: LocalDate) = _ui.update { it.copy(date = d, computed = null, message = null) }
    fun setTime(t: LocalTime) = _ui.update { it.copy(time = t, computed = null, message = null) }
    fun setPassengers(n: Int) = _ui.update { it.copy(passengers = n, computed = null) }

    fun quickTime(kind: String) {
        val now = AppTime.nowRounded()
        val dt = when (kind) {
            "now" -> now
            "+30" -> now.plusMinutes(30)
            "+60" -> now.plusHours(1)
            else -> { // tomorrow at the default time (or the same time if default is "now")
                val s = store.settings.value
                val t = if (s.defaultTimeNow) now.toLocalTime() else LocalTime.of(s.fixedMinutes / 60, s.fixedMinutes % 60)
                LocalDateTime.of(now.toLocalDate().plusDays(1), t)
            }
        }
        _ui.update { it.copy(date = dt.toLocalDate(), time = dt.toLocalTime(), computed = null, message = null) }
    }

    fun selectTrip(t: Trip, departureMillis: Long? = null, calculate: Boolean = false) {
        _ui.update {
            val dt = departureMillis?.takeIf { m -> m > 0 }?.let(AppTime::fromMillis)
            it.copy(
                from = t.from, to = t.to, tripName = t.name, computed = null, message = null,
                date = dt?.toLocalDate() ?: it.date, time = dt?.toLocalTime() ?: it.time,
            )
        }
        if (calculate) calculate()
    }

    fun openJourney(from: Place, to: Place, departureMillis: Long?, pax: Int, name: String?) {
        _ui.update {
            val dt = departureMillis?.takeIf { m -> m > 0 }?.let(AppTime::fromMillis)
            // Past departures can't be quoted: fall back to the same time today/tomorrow.
            val fixed = dt?.let { d -> if (d.isBefore(AppTime.now())) nextOccurrence(d) else d }
            it.copy(from = from, to = to, passengers = pax, tripName = name, computed = null, message = null,
                date = fixed?.toLocalDate() ?: it.date, time = fixed?.toLocalTime() ?: it.time)
        }
    }

    private fun nextOccurrence(d: LocalDateTime): LocalDateTime {
        val now = AppTime.now()
        val today = LocalDateTime.of(now.toLocalDate(), d.toLocalTime())
        return if (today.isBefore(now)) today.plusDays(1) else today
    }

    fun calculate(forceLiveRoute: Boolean = false) {
        val s = _ui.value
        val from = s.from; val to = s.to
        if (from == null || to == null) {
            _ui.update { it.copy(message = "Choose a pickup and a destination first.") }; return
        }
        if (s.departure.isBefore(AppTime.now().minusMinutes(2))) {
            _ui.update { it.copy(message = "That time has already passed. Pick now or a later time.") }; return
        }
        _ui.update { it.copy(loading = true, message = null) }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val route = Estimator.route(app, from, to, forceLiveRoute)
            val c = Estimator.compute(store.settings.value, from, to, route, s.departure, s.passengers)
            val best = FareEngine.bestTime(c.input)
            store.addHistory(Estimator.toHistory(store.newId(), from, to, s.tripName, c, s.passengers))
            _ui.update { it.copy(loading = false, computed = c, bestTime = best) }
            WidgetUpdater.updateAll(app)   // route is now cached, so widgets for this trip can compute offline
        }
    }

    // ---- trips ----
    fun saveTrip(id: String?, name: String, from: Place, to: Place, notes: String) {
        store.upsertTrip(Trip(id ?: store.newId(), name.trim(), from, to, notes.trim()))
        WidgetUpdater.updateAll(getApplication())
    }

    fun deleteTrip(id: String) { store.deleteTrip(id); WidgetUpdater.updateAll(getApplication()) }

    fun recentPlaces(): List<Place> =
        (store.history.value.flatMap { listOf(it.to, it.from) } + store.trips.value.flatMap { listOf(it.from, it.to) })
            .distinctBy { it.label }.take(8)

    // ---- history ----
    fun startCompare(e: HistoryEntry) {
        _compare.value = CompareUi(e, null, true)
        viewModelScope.launch {
            val app = getApplication<Application>()
            val route = Estimator.route(app, e.from, e.to, forceLive = true)
            var dep = AppTime.fromMillis(e.departureMillis)
            if (dep.isBefore(AppTime.now())) dep = nextOccurrence(dep)
            val c = Estimator.compute(store.settings.value, e.from, e.to, route, dep, e.passengers)
            _compare.value = CompareUi(e, c, false)
        }
    }

    fun closeCompare() { _compare.value = null }

    fun recordActual(e: HistoryEntry, service: Service, amount: Double) {
        val estWithCal = if (service == Service.UBER) e.uber.band.likelyPoint else e.didi.band.likelyPoint
        Estimator.calibrate(store, service, amount, estWithCal)
        store.updateHistory(if (service == Service.UBER) e.copy(actualUber = amount) else e.copy(actualDidi = amount))
    }

    // ---- settings ----
    fun updateSettings(f: (AppSettings) -> AppSettings) {
        store.updateSettings(f)
        RefreshScheduler.apply(getApplication(), store.settings.value)
        WidgetUpdater.updateAll(getApplication())
    }

    fun wipe() {
        store.wipeEverything()
        RefreshScheduler.apply(getApplication(), store.settings.value)
        _ui.value = initialUi()
        WidgetUpdater.updateAll(getApplication())
    }
}
