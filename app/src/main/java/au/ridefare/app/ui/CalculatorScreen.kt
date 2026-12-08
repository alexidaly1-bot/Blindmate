package au.ridefare.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import au.ridefare.app.data.*
import au.ridefare.app.engine.*
import au.ridefare.app.net.RouteInfo

@Composable
fun CalculatorScreen(vm: AppViewModel, onOpenTrips: () -> Unit, onInfo: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val trips by vm.trips.collectAsState()
    val settings by vm.settings.collectAsState()
    val p = LocalPal.current
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var saveTripDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        AppHeader("Ride Fare Estimator", "Get a rough idea of your Uber or DiDi fare", onInfo)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (trips.isNotEmpty()) {
                Text("Saved trips", color = p.text, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    trips.forEach { t -> SmallChip(t.name, selected = ui.tripName == t.name) { vm.selectTrip(t) } }
                }
            }

            FieldCard(Icons.Filled.LocationOn, "Pickup Location", ui.from?.label, "e.g. 10 Porter St, Ryde", { pickFrom = true }) {
                if (ui.from != null) IconButton(onClick = { vm.setFrom(null) }) { ClearDot() }
            }
            FieldCard(Icons.Filled.Flag, "Destination", ui.to?.label, "e.g. 39 Burwood Rd, Concord", { pickTo = true }) {
                if (ui.to != null) IconButton(onClick = { vm.setTo(null) }) { ClearDot() }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FieldCard(Icons.Filled.CalendarMonth, "Date", ui.date.format(AppTime.dateFmt), "", { pickDate = true }, Modifier.weight(1.1f), singleLine = true)
                FieldCard(Icons.Filled.Schedule, "Time", AppTime.timeFmt.format(ui.time), "", { pickTime = true }, Modifier.weight(0.9f), singleLine = true)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallChip("Now") { vm.quickTime("now") }
                SmallChip("+30 min") { vm.quickTime("+30") }
                SmallChip("+1 hour") { vm.quickTime("+60") }
                SmallChip("Tomorrow") { vm.quickTime("tomorrow") }
            }
            StepperRow("Passengers", ui.passengers, 1, 6) { vm.setPassengers(it) }

            BigButton("Calculate Fare", { vm.calculate() }, icon = Icons.Filled.Calculate, loading = ui.loading)
            ui.message?.let { Text(it, color = p.warn, style = MaterialTheme.typography.bodyLarge) }

            ui.computed?.let { c -> Results(c, ui, vm, onSaveTrip = { saveTripDialog = true }, alreadySaved = trips.any { it.from.label == ui.from?.label && it.to.label == ui.to?.label }) }
            if (ui.computed == null) InfoBanner("Prices can change", "Final fares may vary due to demand, traffic and route.")
            Spacer(Modifier.height(8.dp))
        }
    }

    if (pickFrom) AddressSearchDialog("Pickup location", settings, vm.recentPlaces(), ui.to ?: settings.defaultPickup, true, { pickFrom = false }) { vm.setFrom(it); pickFrom = false }
    if (pickTo) AddressSearchDialog("Destination", settings, vm.recentPlaces(), ui.from ?: settings.defaultPickup, false, { pickTo = false }) { vm.setTo(it); pickTo = false }
    if (pickDate) DatePickerDlg(ui.date, { pickDate = false }) { vm.setDate(it); pickDate = false }
    if (pickTime) TimePickerDlg(ui.time, { pickTime = false }) { vm.setTime(it); pickTime = false }
    if (saveTripDialog && ui.from != null && ui.to != null) {
        TripEditDialog(
            initial = null, settings = settings, vm = vm, presetFrom = ui.from, presetTo = ui.to,
            onDismiss = { saveTripDialog = false },
        ) { name, f, t, notes -> vm.saveTrip(null, name, f, t, notes); saveTripDialog = false }
    }
}

@Composable
private fun ClearDot() {
    val p = LocalPal.current
    Box(Modifier.size(34.dp).background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF0E1020) else p.text, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, "Clear", tint = if (p.dark) p.text else p.bg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Results(c: Computed, ui: CalcUi, vm: AppViewModel, onSaveTrip: () -> Unit, alreadySaved: Boolean) {
    val p = LocalPal.current
    val r = c.result
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DemandPill(r.demand)
        }
        Text(
            "${r.cheaper.label} looks cheaper by about $${"%.0f".format(r.savingDollars)} at this time.",
            color = p.text, style = MaterialTheme.typography.titleSmall,
        )
        FareCard(r.uber, cheaper = r.cheaper == Service.UBER)
        FareCard(r.didi, cheaper = r.cheaper == Service.DIDI)

        // Why these numbers
        Column(Modifier.fillMaxWidth().clip(Card).background(p.field).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("What this is based on", color = p.text, style = MaterialTheme.typography.titleSmall)
            r.factors.forEach { Text("• $it", color = p.text, style = MaterialTheme.typography.bodyMedium) }
            r.notes.forEach { Text("• $it", color = p.sub, style = MaterialTheme.typography.bodyMedium) }
        }

        ui.bestTime?.let { b ->
            val day = if (b.departure.toLocalDate() == ui.date) "" else "${b.departure.format(AppTime.shortDateFmt)} "
            InfoBanner(
                "Cheaper if you leave later",
                "About ${b.savingPct}% less with ${b.service.label} at $day${AppTime.timeFmt.format(b.departure)} (likely ${Money.range(b.likely)}).",
            )
        }

        DataStatusCard(c.route, onRetry = { vm.calculate(forceLiveRoute = true) })

        if (!alreadySaved) BigButton("Save this journey as a trip", onSaveTrip, icon = Icons.Filled.Favorite, secondary = true)
        InfoBanner("Prices can change", "Final fares may vary due to demand, traffic and route. Tolls and extras may be added in the app.")
    }
}

/** Tells the user honestly what is live vs estimated, and how to repair it if a data source is down. */
@Composable
fun DataStatusCard(route: RouteInfo, onRetry: () -> Unit) {
    val p = LocalPal.current
    var open by remember(route.source) { mutableStateOf(route.source == RouteInfo.Source.FALLBACK) }
    val bad = route.source == RouteInfo.Source.FALLBACK
    Column(
        Modifier.fillMaxWidth().clip(Card).background(if (bad) (if (p.dark) androidx.compose.ui.graphics.Color(0xFF4A2530) else androidx.compose.ui.graphics.Color(0xFFFFE0DC)) else p.infoBg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (bad) Icons.Filled.Warning else Icons.Filled.Storage, null, tint = if (bad) p.warn else p.lavender, modifier = Modifier.size(28.dp))
            Text("Where these numbers come from", color = p.infoText.takeUnless { bad } ?: p.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
        val tc = if (bad) p.text else p.infoText
        Text("Fares: ESTIMATED. Uber and DiDi don't offer a free public live-price service, so prices come from their published rate cards plus typical demand for the day and time. Not live.", color = tc, style = MaterialTheme.typography.bodyMedium)
        Text(
            when (route.source) {
                RouteInfo.Source.LIVE -> "Route: LIVE distance and time from OpenStreetMap routing."
                RouteInfo.Source.CACHED -> "Route: saved from an earlier live lookup (distance doesn't change)."
                RouteInfo.Source.FALLBACK -> "Route: COULDN'T REACH the routing service (${route.problem}). I guessed the distance from a straight line, so these prices are rougher and the ranges are wider."
            }, color = tc, style = MaterialTheme.typography.bodyMedium,
        )
        if (bad) BigButton("Try the live route again", onRetry, icon = Icons.Filled.Refresh)
        TextButton(onClick = { open = !open }) {
            Text(if (open) "Hide how to fix this" else "How to get accurate data back", color = tc, style = MaterialTheme.typography.labelMedium)
        }
        if (open) Text(FIX_STEPS, color = tc, style = MaterialTheme.typography.bodyMedium)
    }
}

const val FIX_STEPS = "1. Check your internet or mobile data, then tap \"Try the live route again\".\n" +
    "2. If you changed servers, go to Settings > Data sources > Reset to defaults.\n" +
    "3. The free public servers can be busy or blocked. You can point the app at your own routing or address server in Settings > Data sources.\n" +
    "4. For the most accurate prices: open Uber or DiDi, note the real quote, then record it in History. The app learns and corrects its estimates for you.\n" +
    "5. Live Uber/DiDi prices need an approved partner API key from the companies. There is no free one."
