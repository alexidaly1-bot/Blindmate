package au.ridefare.app.engine

import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Service(val label: String) { UBER("Uber"), DIDI("DiDi") }

enum class Demand(val label: String) {
    LOW("Low"), NORMAL("Normal"), HIGH("Potentially high")
}

/** Published-style rate card: base + per km + per minute + booking fee, floored at a minimum. */
data class RateCard(
    val product: String,
    val base: Double,
    val perKm: Double,
    val perMin: Double,
    val booking: Double,
    val minimum: Double,
    /** How much of the Uber surge swing this service passes on (DiDi tends to dampen it). */
    val surgeSensitivity: Double,
    val approximate: Boolean = false,
)

object RateCards {
    // Source: published off-peak rate cards listed at taxi-fare.com.au (last verified 2026-07-11).
    val uberX = RateCard("UberX", 2.55, 1.65, 0.40, 0.85, 9.00, 1.00)
    val didiExpress = RateCard("DiDi Express", 1.60, 1.30, 0.35, 0.75, 8.00, 0.85)
    // XL cards are our own approximations (no public card) - flagged as lower confidence.
    val uberXL = RateCard("UberXL", 3.80, 2.35, 0.55, 0.85, 14.00, 1.00, approximate = true)
    val didiXL = RateCard("DiDi XL", 3.00, 1.95, 0.50, 0.75, 12.00, 0.85, approximate = true)

    fun forService(s: Service, passengers: Int): RateCard = when (s) {
        Service.UBER -> if (passengers > 4) uberXL else uberX
        Service.DIDI -> if (passengers > 4) didiXL else didiExpress
    }
}

/** A price range in whole AUD. */
data class Range(val lo: Int, val hi: Int) {
    val mid: Double get() = (lo + hi) / 2.0
}

data class FareBand(
    val low: Range,
    val likely: Range,
    val high: Range,
    /** Single most-likely dollar figure (before range rounding). */
    val likelyPoint: Double,
    val lowPoint: Double,
    val highPoint: Double,
)

data class ServiceEstimate(
    val service: Service,
    val product: String,
    val band: FareBand,
    val surge: Double,
)

data class FareInput(
    val distanceKm: Double,
    /** Free-flow driving minutes (e.g. straight from the routing engine). */
    val freeFlowMin: Double,
    val departure: LocalDateTime,
    val passengers: Int = 1,
    val uberCalibration: Double = 1.0,
    val didiCalibration: Double = 1.0,
    /** True when distance came from a straight-line fallback rather than a real route. */
    val distanceIsRough: Boolean = false,
    val airportFee: Boolean = false,
    val mayUseTolls: Boolean = false,
)

data class FareResult(
    val uber: ServiceEstimate,
    val didi: ServiceEstimate,
    val distanceKm: Double,
    val durationMin: Double,
    val demand: Demand,
    val cheaper: Service,
    /** How much cheaper (dollars, on likely mid-points). */
    val savingDollars: Double,
    val factors: List<String>,
    val notes: List<String>,
) {
    fun estimate(s: Service) = if (s == Service.UBER) uber else didi
}

data class BestTime(val departure: LocalDateTime, val service: Service, val likely: Range, val savingPct: Int)

object FareEngine {

    // ---- Demand (surge) pattern, hourly Uber multipliers by day type, linearly interpolated. ----
    // Built from commonly reported rideshare demand patterns for Australian capitals: weekday
    // commute peaks, Friday/Saturday late-night peaks, quiet Sunday daytime. Not live data.
    private val monThu = doubleArrayOf(
        1.10, 1.10, 1.10, 1.10, 1.05, 1.08, 1.20, 1.35, 1.35, 1.20, 1.02, 1.00,
        1.00, 1.00, 1.02, 1.10, 1.25, 1.40, 1.35, 1.15, 1.05, 1.00, 1.05, 1.10)
    private val fri = doubleArrayOf(
        1.15, 1.15, 1.10, 1.10, 1.05, 1.08, 1.20, 1.35, 1.35, 1.20, 1.05, 1.02,
        1.05, 1.05, 1.08, 1.15, 1.30, 1.45, 1.40, 1.25, 1.20, 1.30, 1.45, 1.55)
    private val sat = doubleArrayOf(
        1.75, 1.80, 1.70, 1.40, 1.15, 1.05, 1.00, 1.00, 1.00, 1.00, 1.02, 1.05,
        1.08, 1.08, 1.05, 1.05, 1.10, 1.20, 1.25, 1.25, 1.30, 1.45, 1.55, 1.65)
    private val sun = doubleArrayOf(
        1.65, 1.70, 1.55, 1.30, 1.10, 1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.02,
        1.05, 1.05, 1.02, 1.02, 1.05, 1.10, 1.10, 1.05, 1.00, 1.00, 1.02, 1.05)

    // Traffic: multiplier on free-flow driving time (Sydney-like congestion).
    private val trafficWeekday = doubleArrayOf(
        1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.15, 1.40, 1.50, 1.30, 1.15, 1.10,
        1.10, 1.10, 1.15, 1.30, 1.45, 1.55, 1.45, 1.20, 1.05, 1.00, 1.00, 1.00)
    private val trafficWeekend = doubleArrayOf(
        1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.00, 1.05, 1.10, 1.15,
        1.15, 1.15, 1.15, 1.15, 1.10, 1.10, 1.05, 1.00, 1.00, 1.00, 1.00, 1.00)

    /** Routing engines report optimistic free-flow time; real stop-start city driving is longer. */
    private const val REAL_WORLD_TIME_FACTOR = 1.12

    private fun interp(t: DoubleArray, hour: Int, minute: Int): Double {
        val a = t[hour]; val b = t[(hour + 1) % 24]
        return a + (b - a) * (minute / 60.0)
    }

    private fun isWeekendLike(d: LocalDateTime) =
        d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || Holidays.isHoliday(d.toLocalDate())

    fun trafficFactor(dt: LocalDateTime): Double =
        interp(if (isWeekendLike(dt)) trafficWeekend else trafficWeekday, dt.hour, dt.minute)

    /** Uber-equivalent demand multiplier for a departure time. */
    fun demandMultiplier(dt: LocalDateTime): Double {
        val table = when {
            Holidays.isHoliday(dt.toLocalDate()) -> sun
            dt.dayOfWeek == DayOfWeek.FRIDAY -> fri
            dt.dayOfWeek == DayOfWeek.SATURDAY -> sat
            dt.dayOfWeek == DayOfWeek.SUNDAY -> sun
            else -> monThu
        }
        var s = interp(table, dt.hour, dt.minute)
        if (Holidays.isHoliday(dt.toLocalDate())) s += 0.05
        // New Year's Eve: extreme, well-known demand spike.
        if (dt.monthValue == 12 && dt.dayOfMonth == 31 && dt.hour >= 20) s = max(s, 1.8 + (dt.hour - 20) * 0.15)
        if (dt.monthValue == 1 && dt.dayOfMonth == 1 && dt.hour < 3) s = max(s, 2.4 - dt.hour * 0.3)
        return s
    }

    fun demandLevel(surge: Double): Demand = when {
        surge < 1.12 -> Demand.LOW
        surge < 1.35 -> Demand.NORMAL
        else -> Demand.HIGH
    }

    private fun core(card: RateCard, km: Double, min: Double) = card.base + card.perKm * km + card.perMin * min

    private fun fare(card: RateCard, km: Double, min: Double, surge: Double, extra: Double): Double =
        max(card.minimum, core(card, km, min) * surge + card.booking) + extra

    private fun range(point: Double, spread: Double): Range =
        Range(floor(point * (1 - spread)).toInt(), ceil(point * (1 + spread)).toInt())

    private fun serviceEstimate(
        service: Service, input: FareInput, durationMin: Double, uberSurge: Double,
    ): ServiceEstimate {
        val card = RateCards.forService(service, input.passengers)
        val surge = 1.0 + (uberSurge - 1.0) * card.surgeSensitivity
        val cal = if (service == Service.UBER) input.uberCalibration else input.didiCalibration
        val extra = if (input.airportFee) AIRPORT_FEE else 0.0
        val km = input.distanceKm

        val likelyPt = fare(card, km, durationMin, surge, extra) * cal
        val lowSurge = max(1.0, 1.0 + (surge - 1.0) * 0.5)
        val lowPt = min(likelyPt * 0.97, fare(card, km, durationMin / trafficFactorFor(input) * 1.0, lowSurge, extra) * 0.95 * cal)
        val highSurge = max(surge * 1.18, surge + 0.2)
        val highPt = max(likelyPt * 1.05, fare(card, km, durationMin * 1.10, highSurge, extra) * cal)

        val sp = 0.07 + (if (input.distanceIsRough) 0.06 else 0.0) + (if (card.approximate) 0.04 else 0.0)
        val likely = range(likelyPt, sp)
        val low = Range(floor(lowPt * (1 - sp)).toInt(), max(ceil(lowPt * (1 + sp)).toInt(), floor(lowPt).toInt() + 1))
        val high = range(highPt, sp)
        return ServiceEstimate(
            service, card.product,
            FareBand(
                low = low,
                likely = likely,
                high = Range(max(high.lo, likely.hi), max(high.hi, likely.hi + 1)),
                likelyPoint = likelyPt, lowPoint = lowPt, highPoint = highPt,
            ),
            surge,
        )
    }

    private fun trafficFactorFor(input: FareInput) = trafficFactor(input.departure).coerceAtLeast(1.0)

    const val AIRPORT_FEE = 5.0

    fun estimate(input: FareInput): FareResult {
        val tf = trafficFactor(input.departure)
        val durationMin = input.freeFlowMin * REAL_WORLD_TIME_FACTOR * tf
        val s = demandMultiplier(input.departure)
        val uber = serviceEstimate(Service.UBER, input, durationMin, s)
        val didi = serviceEstimate(Service.DIDI, input, durationMin, s)
        val cheaper = if (didi.band.likelyPoint <= uber.band.likelyPoint) Service.DIDI else Service.UBER
        val saving = kotlin.math.abs(uber.band.likelyPoint - didi.band.likelyPoint)

        val factors = ArrayList<String>()
        factors += "%.1f km, about %d min".format(input.distanceKm, durationMin.roundToInt())
        if (tf >= 1.15) factors += "Heavy traffic expected (+${((tf - 1) * 100).roundToInt()}% time)"
        if (s >= 1.12) factors += "Higher demand expected (about ${"%.1f".format(s)}x)"
        else factors += "Normal demand expected"
        if (Holidays.isHoliday(input.departure.toLocalDate())) factors += "Public holiday"
        if (input.passengers > 4) factors += "${input.passengers} passengers: XL vehicles"
        if (input.airportFee) factors += "Airport fee included (about $${AIRPORT_FEE.roundToInt()})"

        val notes = ArrayList<String>()
        if (input.mayUseTolls) notes += "Route may use toll roads. Tolls are not included."
        if (input.distanceIsRough) notes += "Distance is a rough straight-line guess, so ranges are wider."
        if (RateCards.forService(Service.UBER, input.passengers).approximate) notes += "XL prices are rougher guesses."
        if (input.uberCalibration != 1.0 || input.didiCalibration != 1.0) notes += "Adjusted using fares you recorded."

        return FareResult(uber, didi, input.distanceKm, durationMin, demandLevel(s), cheaper, saving, factors, notes)
    }

    /** Looks across the next [hoursAhead] hours for a clearly cheaper departure time. */
    fun bestTime(input: FareInput, hoursAhead: Int = 4): BestTime? {
        fun cheapest(r: FareResult) = minOf(r.uber.band.likelyPoint, r.didi.band.likelyPoint)
        val here = estimate(input)
        val hereCheapest = cheapest(here)
        var best: BestTime? = null
        var bestPt = hereCheapest
        var step = 1
        while (step <= hoursAhead * 2) {
            val dt = input.departure.plusMinutes(30L * step)
            val r = estimate(input.copy(departure = dt))
            val pt = cheapest(r)
            if (pt < bestPt) {
                bestPt = pt
                val svc = r.cheaper
                best = BestTime(dt, svc, r.estimate(svc).band.likely, ((1 - pt / hereCheapest) * 100).roundToInt())
            }
            step++
        }
        return best?.takeIf { it.savingPct >= 8 }
    }
}
