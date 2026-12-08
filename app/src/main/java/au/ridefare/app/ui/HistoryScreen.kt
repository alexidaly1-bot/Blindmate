package au.ridefare.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import au.ridefare.app.data.*
import au.ridefare.app.engine.*

private fun stamp(ms: Long) = AppTime.fromMillis(ms).format(AppTime.stampFmt)
private fun depart(ms: Long) = AppTime.fromMillis(ms).let { "${it.format(AppTime.dateFmt)} ${it.format(AppTime.timeFmt)}" }

@Composable
fun HistoryScreen(vm: AppViewModel, onReopen: (HistoryEntry) -> Unit) {
    val list by vm.history.collectAsState()
    val cmp by vm.compare.collectAsState()
    val p = LocalPal.current
    var detail by remember { mutableStateOf<String?>(null) }
    val entry = list.firstOrNull { it.id == detail }

    BackHandler(enabled = entry != null) { vm.closeCompare(); detail = null }

    if (entry != null) { HistoryDetail(entry, vm, cmp, onBack = { vm.closeCompare(); detail = null }, onReopen = onReopen); return }

    Column(Modifier.fillMaxSize()) {
        AppHeader("History", "Your past fare checks")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (list.isEmpty()) InfoBanner("Nothing here yet", "Every fare you calculate is saved here so you can compare it later.")
            list.forEach { e ->
                Column(
                    Modifier.fillMaxWidth().clip(Card).background(p.field).border(1.dp, p.fieldBorder, Card)
                        .clickable { detail = e.id }.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(e.tripName ?: "${e.from.title} to ${e.to.title}", color = p.text, style = MaterialTheme.typography.titleMedium)
                    Text("${e.from.title} → ${e.to.title}", color = p.sub, style = MaterialTheme.typography.bodySmall)
                    Text("Travel: ${depart(e.departureMillis)}", color = p.text, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniFare("Uber", Money.range(e.uber.band.likely), p.uberBg, Modifier.weight(1f))
                        MiniFare("DiDi", Money.range(e.didi.band.likely), p.didiBg, Modifier.weight(1f))
                    }
                    Text("Lowest: ${Money.point(e.lowestPoint)} (${if (e.cheaperIsUber) "Uber" else "DiDi"})", color = p.text, style = MaterialTheme.typography.titleSmall)
                    Text("Calculated ${stamp(e.calculatedAtMillis)}", color = p.sub, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MiniFare(name: String, value: String, bg: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val p = LocalPal.current
    Column(modifier.clip(RoundedCornerShapeSmall).background(bg).padding(10.dp)) {
        Text(name, color = p.sub, style = MaterialTheme.typography.bodySmall)
        Text(value, color = p.text, style = MaterialTheme.typography.titleSmall)
    }
}

private val RoundedCornerShapeSmall = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)

@Composable
private fun HistoryDetail(e: HistoryEntry, vm: AppViewModel, cmp: CompareUi?, onBack: () -> Unit, onReopen: (HistoryEntry) -> Unit) {
    val p = LocalPal.current
    var enterFor by remember { mutableStateOf<Service?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        AppHeader("Past check", e.tripName ?: "${e.from.title} to ${e.to.title}")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Back to history", onBack, icon = Icons.Filled.ArrowBack, secondary = true)
            Text("From: ${e.from.label}\nTo: ${e.to.label}", color = p.text, style = MaterialTheme.typography.bodyLarge)
            Text("Travel: ${depart(e.departureMillis)} · ${e.passengers} passenger${if (e.passengers > 1) "s" else ""}", color = p.text, style = MaterialTheme.typography.bodyLarge)
            Text("Calculated ${stamp(e.calculatedAtMillis)} · %.1f km".format(e.distanceKm), color = p.sub, style = MaterialTheme.typography.bodyMedium)
            if (e.routeSource == "route-fallback") Text("That check used a rough distance guess.", color = p.warn, style = MaterialTheme.typography.bodyMedium)

            SectionTitle("Then")
            PastFare("Uber", e.uber, e.actualUber, p.uberBg) { enterFor = Service.UBER }
            PastFare("DiDi", e.didi, e.actualDidi, p.didiBg) { enterFor = Service.DIDI }
            Text("Lowest predicted: ${Money.point(e.lowestPoint)} (${if (e.cheaperIsUber) "Uber" else "DiDi"})", color = p.text, style = MaterialTheme.typography.titleSmall)

            BigButton("Open in calculator", { onReopen(e) }, icon = Icons.Filled.Calculate)
            BigButton("Compare with a new estimate", { vm.startCompare(e) }, icon = Icons.Filled.CompareArrows, secondary = true, loading = cmp?.loading == true)

            cmp?.fresh?.let { f ->
                SectionTitle("Now")
                Text("For ${f.input.departure.format(AppTime.dateFmt)} ${f.input.departure.format(AppTime.timeFmt)}", color = p.sub, style = MaterialTheme.typography.bodyMedium)
                FareCard(f.result.uber, f.result.cheaper == Service.UBER)
                FareCard(f.result.didi, f.result.cheaper == Service.DIDI)
                val du = f.result.uber.band.likelyPoint - e.uber.band.likelyPoint
                val dd = f.result.didi.band.likelyPoint - e.didi.band.likelyPoint
                InfoBanner("Change since then", "Uber ${delta(du)} · DiDi ${delta(dd)} (likely prices).")
                DataStatusCard(f.route, onRetry = { vm.startCompare(e) })
            }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete this entry", color = p.warn, style = MaterialTheme.typography.labelLarge) }
        }
    }
    enterFor?.let { svc ->
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { enterFor = null }, containerColor = p.bg,
            title = { Text("What did ${svc.label} really quote?", color = p.text, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type the price you saw in the ${svc.label} app. The app uses it to correct its future estimates for ${svc.label}.", color = p.text, style = MaterialTheme.typography.bodyMedium)
                    LabeledField("Price in AUD", text, "e.g. 29.50") { text = it.filter { c -> c.isDigit() || c == '.' }.take(7) }
                }
            },
            confirmButton = { TextButton(onClick = { text.toDoubleOrNull()?.let { vm.recordActual(e, svc, it) }; enterFor = null }) { Text("Save", color = p.text, style = MaterialTheme.typography.labelLarge) } },
            dismissButton = { TextButton(onClick = { enterFor = null }) { Text("Cancel", color = p.sub, style = MaterialTheme.typography.labelLarge) } },
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = p.bg,
        title = { Text("Delete this entry?", color = p.text, style = MaterialTheme.typography.titleLarge) },
        confirmButton = { TextButton(onClick = { vm.store.deleteHistory(e.id); confirmDelete = false; onBack() }) { Text("Delete", color = p.warn, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep", color = p.text, style = MaterialTheme.typography.labelLarge) } },
    )
}

private fun delta(v: Double): String = when {
    kotlin.math.abs(v) < 0.5 -> "about the same"
    v > 0 -> "up $${"%.0f".format(v)}"
    else -> "down $${"%.0f".format(-v)}"
}

@Composable
private fun PastFare(name: String, s: ServiceSnapshot, actual: Double?, bg: androidx.compose.ui.graphics.Color, onRecord: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().clip(Card).background(bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$name · ${s.product}", color = p.text, style = MaterialTheme.typography.titleMedium)
        Text("Low ${Money.range(s.band.low)}   Likely ${Money.range(s.band.likely)}   High ${Money.range(s.band.high)}", color = p.text, style = MaterialTheme.typography.bodyMedium)
        if (actual != null) Text("Real fare you recorded: ${Money.point(actual)}", color = p.text, style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = onRecord) { Text(if (actual == null) "Record the real $name fare" else "Change recorded fare", color = p.text, style = MaterialTheme.typography.labelMedium) }
    }
}
