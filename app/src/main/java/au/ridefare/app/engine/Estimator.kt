package au.ridefare.app.engine

import android.content.Context
import au.ridefare.app.data.AppSettings
import au.ridefare.app.data.AppTime
import au.ridefare.app.data.HistoryEntry
import au.ridefare.app.data.Place
import au.ridefare.app.data.ServiceSnapshot
import au.ridefare.app.data.Store
import au.ridefare.app.net.RouteInfo
import au.ridefare.app.net.Router
import java.time.LocalDateTime

data class Computed(val route: RouteInfo, val input: FareInput, val result: FareResult)

/** Glue between place -> route -> fare estimate. Used by the app, the widgets and the refresh worker. */
object Estimator {
    private val airports = listOf(
        Triple(-33.9395, 151.1830, 2.6),   // Sydney
        Triple(-37.6690, 144.8410, 2.5),   // Melbourne
        Triple(-27.3942, 153.1218, 2.5),   // Brisbane
        Triple(-31.9385, 115.9672, 2.5),   // Perth
        Triple(-34.9450, 138.5306, 2.0),   // Adelaide
        Triple(-35.3069, 149.1950, 2.0),   // Canberra
        Triple(-28.1644, 153.5047, 2.0),   // Gold Coast
        Triple(-42.8361, 147.5103, 2.0),   // Hobart
        Triple(-12.4147, 130.8770, 2.0),   // Darwin
    )

    fun nearAirport(p: Place): Boolean = airports.any { (la, lo, r) ->
        Router.haversineKm(p, Place("", la, lo)) <= r
    }

    /** Route from cache only (no network). Null if never fetched. */
    fun cachedRoute(ctx: Context, from: Place, to: Place): RouteInfo? {
        val c = Store.get(ctx).cachedRoute(Router.key(from, to)) ?: return null
        return RouteInfo(c.km, c.min, c.toll, RouteInfo.Source.CACHED)
    }

    /** Cache -> live routing -> straight-line fallback. Never throws. */
    suspend fun route(ctx: Context, from: Place, to: Place, forceLive: Boolean = false): RouteInfo {
        val store = Store.get(ctx)
        if (!forceLive) cachedRoute(ctx, from, to)?.let { return it }
        return try {
            val r = Router.fetch(store.settings.value.routerUrl, from, to)
            store.cacheRoute(Router.key(from, to), Store.CachedRoute(r.km, r.freeFlowMin, r.usesToll, System.currentTimeMillis()))
            r
        } catch (e: Exception) {
            // A stale cached route is better than a guess.
            cachedRoute(ctx, from, to) ?: Router.fallback(from, to, e.message ?: "Routing service unreachable")
        }
    }

    fun compute(settings: AppSettings, from: Place, to: Place, route: RouteInfo, departure: LocalDateTime, passengers: Int): Computed {
        val input = FareInput(
            distanceKm = route.km, freeFlowMin = route.freeFlowMin, departure = departure, passengers = passengers,
            uberCalibration = settings.uberCal, didiCalibration = settings.didiCal,
            distanceIsRough = route.source == RouteInfo.Source.FALLBACK,
            airportFee = nearAirport(from) || nearAirport(to),
            mayUseTolls = route.usesToll,
        )
        return Computed(route, input, FareEngine.estimate(input))
    }

    fun toHistory(id: String, from: Place, to: Place, tripName: String?, c: Computed, passengers: Int): HistoryEntry =
        HistoryEntry(
            id = id, from = from, to = to, tripName = tripName,
            departureMillis = AppTime.toMillis(c.input.departure), passengers = passengers,
            calculatedAtMillis = System.currentTimeMillis(), distanceKm = c.result.distanceKm, durationMin = c.result.durationMin,
            uber = ServiceSnapshot(c.result.uber.product, c.result.uber.band),
            didi = ServiceSnapshot(c.result.didi.product, c.result.didi.band),
            routeSource = when (c.route.source) {
                RouteInfo.Source.LIVE -> "route-live"; RouteInfo.Source.CACHED -> "route-cached"; RouteInfo.Source.FALLBACK -> "route-fallback"
            },
        )

    /**
     * Learns from a fare the user actually saw in the app. Nudges that service's correction factor
     * toward (actual / uncalibrated estimate), smoothed so one odd surge doesn't swing it.
     */
    fun calibrate(store: Store, service: Service, actual: Double, estimateIncludingCal: Double) {
        if (actual <= 0 || estimateIncludingCal <= 0) return
        store.updateSettings { s ->
            val cur = if (service == Service.UBER) s.uberCal else s.didiCal
            val implied = cur * (actual / estimateIncludingCal)
            val next = (cur * 0.6 + implied * 0.4).coerceIn(0.6, 1.6)
            if (service == Service.UBER) s.copy(uberCal = next) else s.copy(didiCal = next)
        }
    }
}

/** Formatting helpers shared by app and widgets. */
object Money {
    fun d(v: Int) = "$$v"
    fun range(r: Range) = if (r.lo == r.hi) "$${r.lo}" else "$${r.lo} – $${r.hi}"
    fun compact(r: Range) = if (r.lo == r.hi) "$${r.lo}" else "$${r.lo}–${r.hi}"
    fun point(v: Double) = "$" + "%.0f".format(v)
}
