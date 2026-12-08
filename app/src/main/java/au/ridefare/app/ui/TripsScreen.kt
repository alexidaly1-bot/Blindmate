package au.ridefare.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import au.ridefare.app.data.AppSettings
import au.ridefare.app.data.Place
import au.ridefare.app.data.Trip

@Composable
fun TripsScreen(vm: AppViewModel, onUse: (Trip) -> Unit) {
    val trips by vm.trips.collectAsState()
    val settings by vm.settings.collectAsState()
    val p = LocalPal.current
    var editing by remember { mutableStateOf<Trip?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Trip?>(null) }

    Column(Modifier.fillMaxSize()) {
        AppHeader("Saved trips", "Your regular journeys, one tap away")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (trips.isEmpty()) {
                InfoBanner("No saved trips yet", "Add journeys like \"Home to work\" or \"Studio to shops\". They also show up on your home-screen widgets.")
            }
            trips.forEach { t ->
                Column(Modifier.fillMaxWidth().clip(Card).background(p.field).border(1.dp, p.fieldBorder, Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Favorite, null, tint = p.navSettings, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t.name, color = p.text, style = MaterialTheme.typography.titleMedium)
                    }
                    Text("From: ${t.from.label}", color = p.text, style = MaterialTheme.typography.bodyMedium)
                    Text("To: ${t.to.label}", color = p.text, style = MaterialTheme.typography.bodyMedium)
                    if (t.notes.isNotBlank()) Text(t.notes, color = p.sub, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    BigButton("Check fares", { onUse(t) }, icon = Icons.Filled.Calculate)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton("Edit", { editing = t }, Modifier.weight(1f), icon = Icons.Filled.Edit, secondary = true)
                        BigButton("Delete", { deleting = t }, Modifier.weight(1f), icon = Icons.Filled.Delete, secondary = true)
                    }
                }
            }
            BigButton("Add a trip", { creating = true }, icon = Icons.Filled.Add)
        }
    }

    if (creating || editing != null) {
        TripEditDialog(editing, settings, vm, null, null, { creating = false; editing = null }) { name, f, t, notes ->
            vm.saveTrip(editing?.id, name, f, t, notes); creating = false; editing = null
        }
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = p.bg,
            title = { Text("Delete \"${t.name}\"?", color = p.text, style = MaterialTheme.typography.titleLarge) },
            text = { Text("It will also disappear from your widgets. Past history stays.", color = p.text, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { vm.deleteTrip(t.id); deleting = null }) { Text("Delete", color = p.warn, style = MaterialTheme.typography.labelLarge) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep it", color = p.text, style = MaterialTheme.typography.labelLarge) } },
        )
    }
}

/** Create or edit a trip: name, pickup, destination, optional notes. */
@Composable
fun TripEditDialog(
    initial: Trip?, settings: AppSettings, vm: AppViewModel,
    presetFrom: Place?, presetTo: Place?,
    onDismiss: () -> Unit, onSave: (String, Place, Place, String) -> Unit,
) {
    val p = LocalPal.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var from by remember { mutableStateOf(initial?.from ?: presetFrom ?: settings.defaultPickup) }
    var to by remember { mutableStateOf(initial?.to ?: presetTo) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = p.bg) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(52.dp)) { Icon(Icons.Filled.ArrowBack, "Back", tint = p.text, modifier = Modifier.size(30.dp)) }
                    Text(if (initial == null) "New trip" else "Edit trip", color = p.text, style = MaterialTheme.typography.titleLarge)
                }
                LabeledField("Trip name", name, "e.g. Home to studio") { name = it }
                FieldCard(Icons.Filled.LocationOn, "Pickup address", from?.label, "Tap to search", { pickFrom = true })
                FieldCard(Icons.Filled.Flag, "Destination address", to?.label, "Tap to search", { pickTo = true })
                LabeledField("Notes (optional)", notes, "e.g. Take the side gate", singleLine = false) { notes = it }
                BigButton("Save trip", { onSave(name.ifBlank { "${from?.title} to ${to?.title}" }, from!!, to!!, notes) }, icon = Icons.Filled.Check, enabled = from != null && to != null)
            }
        }
    }
    if (pickFrom) AddressSearchDialog("Pickup address", settings, vm.recentPlaces(), to, true, { pickFrom = false }) { from = it; pickFrom = false }
    if (pickTo) AddressSearchDialog("Destination address", settings, vm.recentPlaces(), from, false, { pickTo = false }) { to = it; pickTo = false }
}

@Composable
fun LabeledField(label: String, value: String, hint: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    val p = LocalPal.current
    Column {
        Text(label, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(hint, style = MaterialTheme.typography.bodyLarge) },
            textStyle = MaterialTheme.typography.bodyLarge, singleLine = singleLine, minLines = if (singleLine) 1 else 3, shape = Card,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = p.field, unfocusedContainerColor = p.field,
                focusedBorderColor = p.mint, unfocusedBorderColor = p.fieldBorder,
                focusedTextColor = p.text, unfocusedTextColor = p.text,
                focusedPlaceholderColor = p.sub, unfocusedPlaceholderColor = p.sub, cursorColor = p.text,
            ),
        )
    }
}
