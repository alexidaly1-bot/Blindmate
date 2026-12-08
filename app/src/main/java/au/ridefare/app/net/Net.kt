package au.ridefare.app.net

import au.ridefare.app.data.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Http {
    // Generic client name only: nothing about the user goes in headers.
    private const val UA = "RideFareEstimator/1.0 (Android)"

    suspend fun get(url: String, timeoutMs: Int = 8000): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/** Address search + geocoding. Default: Photon (OpenStreetMap), falling back to Nominatim. */
object Geocoder {
    private val states = mapOf(
        "New South Wales" to "NSW", "Victoria" to "VIC", "Queensland" to "QLD", "Western Australia" to "WA",
        "South Australia" to "SA", "Tasmania" to "TAS", "Australian Capital Territory" to "ACT", "Northern Territory" to "NT",
    )

    suspend fun search(baseUrl: String, query: String, near: Place?): List<Place> {
        val q = query.trim()
        if (q.length < 3) return emptyList()
        val lat = near?.lat ?: -33.8688; val lon = near?.lon ?: 151.2093
        return try {
            val url = "${baseUrl.trimEnd('/')}/api/?q=${Http.enc(q)}&limit=10&lang=en&lat=$lat&lon=$lon" +
                "&bbox=112.9,-43.9,154.0,-9.0"
            parsePhoton(Http.get(url)).take(6)
        } catch (e: Exception) {
            nominatim(q)   // single fallback request
        }
    }

    suspend fun reverse(baseUrl: String, lat: Double, lon: Double): Place? = try {
        parsePhoton(Http.get("${baseUrl.trimEnd('/')}/reverse?lat=$lat&lon=$lon&lang=en")).firstOrNull()
            ?.copy(lat = lat, lon = lon)
    } catch (e: Exception) { null }

    private fun parsePhoton(body: String): List<Place> {
        val f = JSONObject(body).getJSONArray("features")
        val out = ArrayList<Place>()
        for (i in 0 until f.length()) {
            val ft = f.getJSONObject(i)
            val p = ft.getJSONObject("properties")
            if (p.optString("countrycode") != "AU") continue
            val c = ft.getJSONObject("geometry").getJSONArray("coordinates")
            val name = p.optString("name"); val hn = p.optString("housenumber"); val street = p.optString("street")
            val first = when {
                hn.isNotEmpty() && street.isNotEmpty() -> "$hn $street"
                street.isNotEmpty() && name.isNotEmpty() && name != street -> "$name, $street"
                name.isNotEmpty() -> name
                else -> street
            }
            val suburb = listOf("district", "locality", "city").map { p.optString(it) }.firstOrNull { it.isNotEmpty() } ?: ""
            val st = states[p.optString("state")] ?: p.optString("state")
            val tail = listOf(suburb, listOf(st, p.optString("postcode")).filter { it.isNotEmpty() }.joinToString(" "))
                .filter { it.isNotEmpty() }.joinToString(", ")
            val label = listOf(first, tail).filter { it.isNotEmpty() }.joinToString(", ")
            if (label.isNotBlank()) out += Place(label, c.getDouble(1), c.getDouble(0))
        }
        return out.distinctBy { it.label }
    }

    private suspend fun nominatim(q: String): List<Place> = try {
        val body = Http.get("https://nominatim.openstreetmap.org/search?q=${Http.enc(q)}&format=jsonv2&countrycodes=au&limit=5&addressdetails=0")
        val a = org.json.JSONArray(body)
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Place(o.getString("display_name").split(",").take(4).joinToString(",") { s -> s.trim() },
                o.getString("lat").toDouble(), o.getString("lon").toDouble())
        }
    } catch (e: Exception) { throw IOException("Address search is unavailable") }
}

data class RouteInfo(
    val km: Double,
    val freeFlowMin: Double,
    val usesToll: Boolean,
    /** LIVE (just fetched), CACHED (saved earlier), FALLBACK (straight-line guess). */
    val source: Source,
    val problem: String? = null,
) {
    enum class Source { LIVE, CACHED, FALLBACK }
}

/** Distance + duration. Default: OSRM (OpenStreetMap). Falls back to a straight-line guess. */
object Router {
    fun key(a: Place, b: Place) = "%.4f,%.4f>%.4f,%.4f".format(a.lat, a.lon, b.lat, b.lon)

    suspend fun fetch(baseUrl: String, a: Place, b: Place): RouteInfo {
        val url = "${baseUrl.trimEnd('/')}/route/v1/driving/${a.lon},${a.lat};${b.lon},${b.lat}?overview=false&steps=true"
        val o = JSONObject(Http.get(url, 10000))
        if (o.optString("code") != "Ok") throw IOException("No route found")
        val r = o.getJSONArray("routes").getJSONObject(0)
        var toll = false
        val legs = r.getJSONArray("legs")
        loop@ for (i in 0 until legs.length()) {
            val steps = legs.getJSONObject(i).optJSONArray("steps") ?: continue
            for (j in 0 until steps.length()) {
                val ints = steps.getJSONObject(j).optJSONArray("intersections") ?: continue
                for (k in 0 until ints.length()) {
                    val cl = ints.getJSONObject(k).optJSONArray("classes") ?: continue
                    for (m in 0 until cl.length()) if (cl.getString(m) == "toll") { toll = true; break@loop }
                }
            }
        }
        return RouteInfo(r.getDouble("distance") / 1000.0, r.getDouble("duration") / 60.0, toll, RouteInfo.Source.LIVE)
    }

    fun fallback(a: Place, b: Place, why: String): RouteInfo {
        val straight = haversineKm(a, b)
        val km = max1(straight * 1.35)
        val speed = when { km < 5 -> 30.0; km < 20 -> 42.0; else -> 60.0 }
        return RouteInfo(km, km / speed * 60.0, false, RouteInfo.Source.FALLBACK, why)
    }

    private fun max1(v: Double) = if (v < 0.5) 0.5 else v

    fun haversineKm(a: Place, b: Place): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat); val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }
}
