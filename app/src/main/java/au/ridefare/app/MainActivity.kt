package au.ridefare.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import au.ridefare.app.data.AppTime
import au.ridefare.app.ui.*
import au.ridefare.app.widget.WidgetUpdater
import au.ridefare.app.work.RefreshScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RefreshScheduler.apply(this, vm.settings.value)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by vm.settings.collectAsState()
            RideTheme(settings.theme) {
                val p = LocalPal.current
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var showInfo by remember { mutableStateOf(false) }
                // Widgets can ask us to open the calculator.
                LaunchedEffect(openCalcTick.value) { if (openCalcTick.value > 0) tab = 0 }
                Surface(Modifier.fillMaxSize(), color = p.bg) {
                    Column(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f)) {
                            when (tab) {
                                0 -> CalculatorScreen(vm, onOpenTrips = { tab = 2 }, onInfo = { showInfo = true })
                                1 -> HistoryScreen(vm, onReopen = { e ->
                                    vm.openJourney(e.from, e.to, e.departureMillis, e.passengers, e.tripName); tab = 0
                                })
                                2 -> TripsScreen(vm, onUse = { t -> vm.selectTrip(t); tab = 0 })
                                else -> SettingsScreen(vm, onTrips = { tab = 2 })
                            }
                        }
                        BottomBar(tab) { tab = it }
                    }
                }
                if (showInfo) AlertDialog(
                    onDismissRequest = { showInfo = false }, containerColor = p.bg,
                    title = { Text("About these prices", color = p.text, style = androidx.compose.material3.MaterialTheme.typography.titleLarge) },
                    text = { Text(ABOUT, color = p.text, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge) },
                    confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Got it", color = p.text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge) } },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        openCalcTick.value++
    }

    override fun onStart() {
        super.onStart()
        if (vm.settings.value.refreshOnOpen) WidgetUpdater.refreshAll(applicationContext)
    }

    private fun handleIntent(i: Intent?) {
        val tripId = i?.getStringExtra(EXTRA_TRIP_ID) ?: return
        val trip = vm.store.trip(tripId) ?: return
        val dep = i.getLongExtra(EXTRA_DEPARTURE, 0L)
        vm.selectTrip(trip, dep, calculate = true)
    }

    companion object {
        const val EXTRA_TRIP_ID = "tripId"
        const val EXTRA_DEPARTURE = "departureMillis"
        val openCalcTick = mutableIntStateOf(0)
        const val ABOUT = "Uber and DiDi don't offer a free public live-price service, so every fare here is an ESTIMATE built from their published rate cards, your distance and travel time, the day and time, and typical busy periods.\n\nThe real price is only shown in the Uber or DiDi app. Tolls, airport fees, events and weather can change it."
    }
}
