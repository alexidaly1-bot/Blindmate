package au.ridefare.app.ui

import android.content.Intent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import au.ridefare.app.data.*
import au.ridefare.app.widget.LargeWidgetReceiver
import au.ridefare.app.widget.MediumWidgetReceiver
import au.ridefare.app.widget.SmallWidgetReceiver
import java.time.LocalTime

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().clip(Card).background(p.field).border(1.dp, p.fieldBorder, Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = p.text, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, onTrips: () -> Unit) {
    val s by vm.settings.collectAsState()
    val trips by vm.trips.collectAsState()
    val p = LocalPal.current
    val ctx = LocalContext.current
    var pickPickup by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var showGeo by remember { mutableStateOf(s.geocoderUrl) }
    var showRoute by remember { mutableStateOf(s.routerUrl) }
    var notice by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        AppHeader("Settings", "Make it work your way")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            notice?.let { InfoBanner("Done", it) }

            Section("Appearance") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallChip("Match phone", s.theme == ThemeMode.SYSTEM) { vm.updateSettings { it.copy(theme = ThemeMode.SYSTEM) } }
                    SmallChip("Light", s.theme == ThemeMode.LIGHT) { vm.updateSettings { it.copy(theme = ThemeMode.LIGHT) } }
                    SmallChip("Dark", s.theme == ThemeMode.DARK) { vm.updateSettings { it.copy(theme = ThemeMode.DARK) } }
                }
            }

            Section("Defaults") {
                FieldCard(Icons.Filled.Home, "Default pickup", s.defaultPickup?.label, "Not set (tap to choose)", { pickPickup = true }) {
                    if (s.defaultPickup != null) IconButton(onClick = { vm.updateSettings { it.copy(defaultPickup = null) } }) { Icon(Icons.Filled.Close, "Clear", tint = p.text) }
                }
                Text("Default travel time", color = p.text, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallChip("Right now", s.defaultTimeNow) { vm.updateSettings { it.copy(defaultTimeNow = true) } }
                    SmallChip(if (s.defaultTimeNow) "A set time" else AppTime.timeFmt.format(LocalTime.of(s.fixedMinutes / 60, s.fixedMinutes % 60)), !s.defaultTimeNow) {
                        vm.updateSettings { it.copy(defaultTimeNow = false) }; pickTime = true
                    }
                }
                Text("Currency", color = p.text, style = MaterialTheme.typography.titleSmall)
                SmallChip("AUD – Australian dollar", true) {}
                Text("Only Australian dollars for now.", color = p.sub, style = MaterialTheme.typography.bodySmall)
            }

            Section("Saved trips") {
                Text("${trips.size} saved. Add, edit or delete them on the Trips tab.", color = p.text, style = MaterialTheme.typography.bodyMedium)
                BigButton("Manage saved trips", onTrips, icon = Icons.Filled.Favorite, secondary = true)
            }

            Section("Widgets") {
                Text("Add a widget: touch and hold your home screen, tap Widgets, then pick \"Ride Fare Estimator\". Or tap a size below.", color = p.text, style = MaterialTheme.typography.bodyMedium)
                val mgr = AppWidgetManager.getInstance(ctx)
                fun pin(cls: Class<*>, label: String) {
                    notice = if (mgr.isRequestPinAppWidgetSupported) { mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null); null }
                    else "Your launcher can't add widgets from here. Touch and hold the home screen > Widgets > Ride Fare Estimator ($label)."
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallChip("Small") { pin(SmallWidgetReceiver::class.java, "small") }
                    SmallChip("Medium") { pin(MediumWidgetReceiver::class.java, "medium") }
                    SmallChip("Large") { pin(LargeWidgetReceiver::class.java, "large") }
                }
                ToggleRow("Jump back to \"Now\"", "If a widget's chosen time has passed, switch it back to the current time.", s.widgetResetToNow) { v -> vm.updateSettings { it.copy(widgetResetToNow = v) } }
            }

            Section("Estimate refresh") {
                Text("How often widgets update in the background", color = p.text, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Manual", 30 to "30 min", 60 to "1 hour", 180 to "3 hours").forEach { (m, label) ->
                        SmallChip(label, s.refreshMinutes == m) { vm.updateSettings { it.copy(refreshMinutes = m) } }
                    }
                }
                Text("Android decides the exact timing to save battery. You can always tap the refresh button on a widget.", color = p.sub, style = MaterialTheme.typography.bodySmall)
                ToggleRow("Refresh when I open the app", null, s.refreshOnOpen) { v -> vm.updateSettings { it.copy(refreshOnOpen = v) } }
            }

            Section("Data sources") {
                Text("Fares are estimates. Addresses and routes come from free OpenStreetMap-based services. You can swap in your own servers if the public ones stop working.", color = p.text, style = MaterialTheme.typography.bodyMedium)
                LabeledField("Address search server", showGeo, AppSettings.DEFAULT_GEOCODER) { showGeo = it }
                LabeledField("Routing server", showRoute, AppSettings.DEFAULT_ROUTER) { showRoute = it }
                BigButton("Save servers", {
                    vm.updateSettings { it.copy(geocoderUrl = showGeo.trim().ifBlank { AppSettings.DEFAULT_GEOCODER }, routerUrl = showRoute.trim().ifBlank { AppSettings.DEFAULT_ROUTER }) }
                    notice = "Servers saved."
                }, secondary = true)
                BigButton("Reset to defaults", {
                    showGeo = AppSettings.DEFAULT_GEOCODER; showRoute = AppSettings.DEFAULT_ROUTER
                    vm.updateSettings { it.copy(geocoderUrl = AppSettings.DEFAULT_GEOCODER, routerUrl = AppSettings.DEFAULT_ROUTER) }
                    notice = "Back to the default servers."
                }, secondary = true)
                Text("Price corrections learned from fares you record: Uber ×${"%.2f".format(s.uberCal)}, DiDi ×${"%.2f".format(s.didiCal)}", color = p.text, style = MaterialTheme.typography.bodyMedium)
                BigButton("Reset price corrections", { vm.updateSettings { it.copy(uberCal = 1.0, didiCal = 1.0) }; notice = "Corrections cleared." }, secondary = true)
            }

            Section("Data and privacy") {
                Text("Everything is stored only on this phone: trips, history and settings. No account, no ads, no tracking. When you search, the text you type goes to the address server. When you calculate, the two places' coordinates go to the routing server. Location is only used if you tap \"Use my location\".", color = p.text, style = MaterialTheme.typography.bodyMedium)
                ToggleRow("Save history", "Turn off to stop saving new calculations.", s.saveHistory) { v -> vm.updateSettings { it.copy(saveHistory = v) } }
                BigButton("Share a copy of my data", {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "application/json"; putExtra(Intent.EXTRA_TEXT, vm.store.exportJson()); putExtra(Intent.EXTRA_SUBJECT, "Ride Fare Estimator data") }
                    ctx.startActivity(Intent.createChooser(send, "Share data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, icon = Icons.Filled.Share, secondary = true)
                BigButton("Clear history", { vm.store.clearHistory(); notice = "History cleared." }, secondary = true)
                BigButton("Clear saved routes", { vm.store.clearRouteCache(); notice = "Saved routes cleared." }, secondary = true)
                BigButton("Delete all my data", { confirmWipe = true }, icon = Icons.Filled.Delete, secondary = true)
            }
            Text("Estimates only. Not affiliated with Uber or DiDi.", color = p.sub, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (pickPickup) AddressSearchDialog("Default pickup", s, vm.recentPlaces(), s.defaultPickup, true, { pickPickup = false }) { pl ->
        vm.updateSettings { it.copy(defaultPickup = pl) }; pickPickup = false
    }
    if (pickTime) TimePickerDlg(LocalTime.of(s.fixedMinutes / 60, s.fixedMinutes % 60), { pickTime = false }) { t ->
        vm.updateSettings { it.copy(fixedMinutes = t.hour * 60 + t.minute, defaultTimeNow = false) }; pickTime = false
    }
    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false }, containerColor = p.bg,
        title = { Text("Delete everything?", color = p.text, style = MaterialTheme.typography.titleLarge) },
        text = { Text("This removes all trips, history and settings from this phone. It can't be undone.", color = p.text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = { vm.wipe(); confirmWipe = false; notice = "All data deleted." }) { Text("Delete all", color = p.warn, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Keep my data", color = p.text, style = MaterialTheme.typography.labelLarge) } },
    )
}
