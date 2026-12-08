package au.ridefare.app.data

import au.ridefare.app.engine.FareBand
import au.ridefare.app.engine.Range
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** All dates/times in the app are shown in Sydney time, in Australian formats. */
object AppTime {
    val zone: ZoneId = ZoneId.of("Australia/Sydney")
    val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH)
    val shortDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    val stampFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)

    fun now(): LocalDateTime = LocalDateTime.now(zone)
    fun toMillis(dt: LocalDateTime): Long = dt.atZone(zone).toInstant().toEpochMilli()
    fun fromMillis(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)
    /** Rounds up to the next 5 minutes. */
    fun nowRounded(): LocalDateTime {
        val n = now().withSecond(0).withNano(0)
        return n.plusMinutes(((5 - n.minute % 5) % 5).toLong())
    }
}

data class Place(val label: String, val lat: Double, val lon: Double) {
    /** First line of the label, e.g. "39 Burwood Rd". */
    val title: String get() = label.substringBefore(",")
    val subtitle: String get() = label.substringAfter(",", "").trim()
    fun toJson() = JSONObject().put("label", label).put("lat", lat).put("lon", lon)

    companion object {
        fun fromJson(o: JSONObject?): Place? =
            if (o == null) null else Place(o.getString("label"), o.getDouble("lat"), o.getDouble("lon"))
    }
}

data class Trip(
    val id: String,
    val name: String,
    val from: Place,
    val to: Place,
    val notes: String = "",
) {
    fun toJson() = JSONObject().put("id", id).put("name", name)
        .put("from", from.toJson()).put("to", to.toJson()).put("notes", notes)

    companion object {
        fun fromJson(o: JSONObject) = Trip(
            o.getString("id"), o.getString("name"),
            Place.fromJson(o.getJSONObject("from"))!!, Place.fromJson(o.getJSONObject("to"))!!,
            o.optString("notes", ""),
        )
    }
}

data class ServiceSnapshot(val product: String, val band: FareBand) {
    fun toJson() = JSONObject().put("product", product)
        .put("low", rj(band.low)).put("likely", rj(band.likely)).put("high", rj(band.high))
        .put("lp", band.lowPoint).put("mp", band.likelyPoint).put("hp", band.highPoint)

    companion object {
        private fun rj(r: Range) = JSONArray().put(r.lo).put(r.hi)
        private fun jr(a: JSONArray) = Range(a.getInt(0), a.getInt(1))
        fun fromJson(o: JSONObject) = ServiceSnapshot(
            o.getString("product"),
            FareBand(
                jr(o.getJSONArray("low")), jr(o.getJSONArray("likely")), jr(o.getJSONArray("high")),
                likelyPoint = o.getDouble("mp"), lowPoint = o.getDouble("lp"), highPoint = o.getDouble("hp"),
            ),
        )
    }
}

data class HistoryEntry(
    val id: String,
    val from: Place,
    val to: Place,
    val tripName: String?,
    val departureMillis: Long,
    val passengers: Int,
    val calculatedAtMillis: Long,
    val distanceKm: Double,
    val durationMin: Double,
    val uber: ServiceSnapshot,
    val didi: ServiceSnapshot,
    /** "route-live", "route-cached" or "route-fallback" */
    val routeSource: String,
    val actualUber: Double? = null,
    val actualDidi: Double? = null,
) {
    val lowestPoint: Double get() = minOf(uber.band.likelyPoint, didi.band.likelyPoint)
    val cheaperIsUber: Boolean get() = uber.band.likelyPoint < didi.band.likelyPoint

    fun toJson() = JSONObject().put("id", id).put("from", from.toJson()).put("to", to.toJson())
        .put("tripName", tripName ?: JSONObject.NULL).put("dep", departureMillis).put("pax", passengers)
        .put("calc", calculatedAtMillis).put("km", distanceKm).put("min", durationMin)
        .put("uber", uber.toJson()).put("didi", didi.toJson()).put("src", routeSource)
        .put("aU", actualUber ?: JSONObject.NULL).put("aD", actualDidi ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = HistoryEntry(
            o.getString("id"), Place.fromJson(o.getJSONObject("from"))!!, Place.fromJson(o.getJSONObject("to"))!!,
            if (o.isNull("tripName")) null else o.getString("tripName"),
            o.getLong("dep"), o.getInt("pax"), o.getLong("calc"), o.getDouble("km"), o.getDouble("min"),
            ServiceSnapshot.fromJson(o.getJSONObject("uber")), ServiceSnapshot.fromJson(o.getJSONObject("didi")),
            o.optString("src", "route-live"),
            if (o.isNull("aU")) null else o.getDouble("aU"),
            if (o.isNull("aD")) null else o.getDouble("aD"),
        )
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val defaultPickup: Place? = null,
    /** true = open the calculator at "now"; false = at [fixedMinutes] (next occurrence). */
    val defaultTimeNow: Boolean = true,
    val fixedMinutes: Int = 8 * 60 + 30,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Background widget refresh in minutes; 0 = manual only. WorkManager minimum is 15. */
    val refreshMinutes: Int = 60,
    val refreshOnOpen: Boolean = true,
    /** If true, widgets whose time has passed jump back to "Now". */
    val widgetResetToNow: Boolean = true,
    val geocoderUrl: String = DEFAULT_GEOCODER,
    val routerUrl: String = DEFAULT_ROUTER,
    val uberCal: Double = 1.0,
    val didiCal: Double = 1.0,
    val saveHistory: Boolean = true,
) {
    fun toJson() = JSONObject()
        .put("pickup", defaultPickup?.toJson() ?: JSONObject.NULL)
        .put("timeNow", defaultTimeNow).put("fixedMin", fixedMinutes).put("theme", theme.name)
        .put("refresh", refreshMinutes).put("refreshOpen", refreshOnOpen).put("wReset", widgetResetToNow)
        .put("geo", geocoderUrl).put("route", routerUrl)
        .put("uCal", uberCal).put("dCal", didiCal).put("hist", saveHistory)

    companion object {
        const val DEFAULT_GEOCODER = "https://photon.komoot.io"
        const val DEFAULT_ROUTER = "https://router.project-osrm.org"

        fun fromJson(o: JSONObject) = AppSettings(
            defaultPickup = Place.fromJson(o.optJSONObject("pickup")),
            defaultTimeNow = o.optBoolean("timeNow", true),
            fixedMinutes = o.optInt("fixedMin", 510),
            theme = runCatching { ThemeMode.valueOf(o.optString("theme", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
            refreshMinutes = o.optInt("refresh", 60),
            refreshOnOpen = o.optBoolean("refreshOpen", true),
            widgetResetToNow = o.optBoolean("wReset", true),
            geocoderUrl = o.optString("geo", DEFAULT_GEOCODER).ifBlank { DEFAULT_GEOCODER },
            routerUrl = o.optString("route", DEFAULT_ROUTER).ifBlank { DEFAULT_ROUTER },
            uberCal = o.optDouble("uCal", 1.0), didiCal = o.optDouble("dCal", 1.0),
            saveHistory = o.optBoolean("hist", true),
        )
    }
}

/** Per-widget choices. departureMillis == 0 means "now" (follows the clock). */
data class WidgetConfig(val tripId: String?, val departureMillis: Long, val lastUpdatedMillis: Long = 0L)
