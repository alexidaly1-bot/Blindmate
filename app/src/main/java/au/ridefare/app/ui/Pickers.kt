package au.ridefare.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import au.ridefare.app.data.AppSettings
import au.ridefare.app.data.AppTime
import au.ridefare.app.data.Place
import au.ridefare.app.net.Geocoder
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerDlg(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = AppTime.now().toLocalDate()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                return !d.isBefore(today)          // today or the future only
            }
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    val p = LocalPal.current
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let {
                    onPick(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                } ?: onDismiss()
            }) { Text("OK", style = MaterialTheme.typography.labelLarge, color = p.text) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = p.sub) } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDlg(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = false)
    val p = LocalPal.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.bg,
        title = { Text("Pick a time", color = p.text, style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state, colors = TimePickerDefaults.colors(
                    clockDialColor = p.field, selectorColor = p.button, containerColor = p.bg,
                    clockDialSelectedContentColor = p.onButton, clockDialUnselectedContentColor = p.text,
                    periodSelectorSelectedContainerColor = p.mint, periodSelectorSelectedContentColor = androidx.compose.ui.graphics.Color(0xFF17174A),
                    periodSelectorUnselectedContentColor = p.text,
                    timeSelectorSelectedContainerColor = p.mint, timeSelectorSelectedContentColor = androidx.compose.ui.graphics.Color(0xFF17174A),
                    timeSelectorUnselectedContainerColor = p.field, timeSelectorUnselectedContentColor = p.text,
                ))
            }
        },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK", style = MaterialTheme.typography.labelLarge, color = p.text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = p.sub) } },
    )
}

/**
 * Full-screen address search with autocomplete. Shows recent places and (optionally)
 * "my location" / default pickup shortcuts before the user types.
 */
@Composable
fun AddressSearchDialog(
    title: String,
    settings: AppSettings,
    recent: List<Place>,
    near: Place?,
    allowMyLocation: Boolean,
    onDismiss: () -> Unit,
    onPick: (Place) -> Unit,
) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var locNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query, settings.geocoderUrl) {
        error = null
        if (query.trim().length < 3) { results = emptyList(); searching = false; return@LaunchedEffect }
        searching = true
        delay(400)   // be kind to the free search server: wait until typing pauses
        try {
            results = Geocoder.search(settings.geocoderUrl, query, near)
            if (results.isEmpty()) error = "No Australian addresses found. Try adding the suburb."
        } catch (e: Exception) {
            results = emptyList()
            error = "Address search is offline right now. Check your internet, or see Settings > Data sources."
        }
        searching = false
    }
    LaunchedEffect(locNonce) {
        if (locNonce == 0) return@LaunchedEffect
        locating = true
        val loc = lastKnown(ctx)
        val place = loc?.let { au.ridefare.app.net.Geocoder.reverse(settings.geocoderUrl, it.latitude, it.longitude) }
        locating = false
        if (place != null) onPick(place) else error = "Couldn't work out where you are. Type the address instead."
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locNonce++ else error = "Location permission is off. Type the address instead."
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = p.bg) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Filled.ArrowBack, "Back", tint = p.text, modifier = Modifier.size(30.dp))
                    }
                    Text(title, color = p.text, style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text("Start typing an address…", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = true, shape = Card,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear") }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = p.field, unfocusedContainerColor = p.field,
                        focusedBorderColor = p.mint, unfocusedBorderColor = p.fieldBorder,
                        focusedTextColor = p.text, unfocusedTextColor = p.text,
                        focusedLeadingIconColor = p.text, unfocusedLeadingIconColor = p.text,
                        focusedTrailingIconColor = p.text, unfocusedTrailingIconColor = p.text,
                        focusedPlaceholderColor = p.sub, unfocusedPlaceholderColor = p.sub, cursorColor = p.text,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                if (searching || locating) LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.mint, trackColor = p.field)
                error?.let { Text(it, color = p.warn, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp)) }
                LazyColumn(Modifier.weight(1f)) {
                    if (query.trim().length < 3) {
                        if (allowMyLocation) item {
                            ResultRow(Icons.Filled.MyLocation, "Use my location", "Only when you tap this") {
                                val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (granted) locNonce++ else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        }
                        settings.defaultPickup?.let { d -> if (allowMyLocation) item { ResultRow(Icons.Filled.Home, "Default pickup", d.label) { onPick(d) } } }
                        if (recent.isNotEmpty()) item { Text("Recent places", color = p.sub, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                        items(recent) { r -> ResultRow(Icons.Filled.History, r.title, r.subtitle) { onPick(r) } }
                    } else {
                        items(results) { r -> ResultRow(Icons.Filled.Place, r.title, r.subtitle) { onPick(r) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = if (p.dark) p.mint else p.text, modifier = Modifier.size(28.dp))
        Column {
            Text(title, color = p.text, style = MaterialTheme.typography.titleSmall)
            if (sub.isNotBlank()) Text(sub, color = p.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@SuppressLint("MissingPermission")
private fun lastKnown(ctx: Context): Location? {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return try {
        lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (e: SecurityException) { null }
}
