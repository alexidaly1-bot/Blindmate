# Ride Fare Estimator (Android)

Compare **estimated** Uber and DiDi fares in Australia, from the app or from home-screen widgets.
Kotlin, Jetpack Compose (app) and Jetpack Glance (widgets). Light and dark themes, Lexend font, AUD, Sydney time.

## Build
```
./gradlew :app:testDebugUnitTest     # fare engine tests
./gradlew :app:assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
```
Needs JDK 17+ and the Android SDK (`local.properties` -> `sdk.dir=...`). Install the APK, then add a widget:
long-press the home screen > Widgets > Ride Fare Estimator (Small / Medium / Large), or use Settings > Widgets.

## Where the numbers come from (honest version)
| Piece | Source | Live? |
|---|---|---|
| Uber / DiDi fares | Published rate cards (base + per km + per min + booking fee + minimum) x a demand model (hour, weekday, public holidays, NYE) | **Estimate, never live** |
| Distance / time | OSRM routing (OpenStreetMap), saved per route | Live, cached |
| Address search | Photon (OpenStreetMap), Nominatim fallback | Live |

Uber and DiDi have no free public live-price API. Real prices need an approved partner API from them.
The app always labels fares as estimates and says when the route is a straight-line guess (wider ranges).
Tolls, events and weather are not included. XL (5-6 passengers) rate cards are rougher guesses.

## If data goes wrong, how to fix it
- **"Couldn't reach the routing service"**: check internet, tap *Try the live route again*. Settings > Data sources > *Reset to defaults*.
- **Public servers busy or blocked**: run your own OSRM / Photon and paste the URLs in Settings > Data sources.
- **Prices drift from what the apps show**: History > open a check > *Record the real fare*. The app learns a per-service correction (0.6x-1.6x).
- **Rate cards change**: edit `RateCards` in `engine/FareEngine.kt`.
- **Want real live prices**: get partner API access, then add a provider next to `Estimator` in `engine/Estimator.kt`.

## Widgets
Small (2x2): trip, date, time, Uber + DiDi likely, refresh. Medium: trip selector, date +/- day, time, quick buttons
(Now, +30 min, +1 hr, Tomorrow), low/likely/high for both, cheaper service, demand flag, last updated, open app.
Large: all of that plus extra quick times, other saved trips at the chosen time, best-time hint.
Android widgets can't show pickers, so tapping the date or time opens a tiny see-through dialog (not the app).
Changing anything recomputes instantly from saved routes (no network needed). Background refresh uses WorkManager (Settings > Estimate refresh).

## Privacy
Trips, history and settings stay on the phone. Typed addresses go to the address server, and route coordinates go to the routing server. No analytics. Location only when you tap "Use my location".
