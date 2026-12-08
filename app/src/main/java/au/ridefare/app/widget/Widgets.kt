package au.ridefare.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import au.ridefare.app.MainActivity
import au.ridefare.app.R
import au.ridefare.app.data.*
import au.ridefare.app.engine.*
import au.ridefare.app.ui.DarkPal
import au.ridefare.app.ui.LightPal
import au.ridefare.app.ui.Pal
import androidx.glance.color.ColorProvider as DayNight

// ---------------------------------------------------------------- colours (same palette as the app)
private class W(val mode: ThemeMode) {
    private fun c(sel: (Pal) -> Color): ColorProvider = when (mode) {
        ThemeMode.LIGHT -> ColorProvider(sel(LightPal))
        ThemeMode.DARK -> ColorProvider(sel(DarkPal))
        ThemeMode.SYSTEM -> DayNight(day = sel(LightPal), night = sel(DarkPal))
    }
    val bg = c { it.bg }; val header = c { it.header }; val onHeader = ColorProvider(Color.White)
    val field = c { it.field }; val text = c { it.text }; val sub = c { it.sub }
    val button = c { it.button }; val onButton = c { it.onButton }
    val uberBg = c { it.uberBg }; val didiBg = c { it.didiBg }
    val uberChip = c { it.uberChip }; val didiChip = c { it.didiChip }; val onChip = ColorProvider(Color(0xFF17174A))
    val mint = c { it.mint }; val lavender = c { it.lavender }; val info = c { it.infoBg }
    val iconOnField = c { if (it.dark) it.mint else it.text }
}

// ---------------------------------------------------------------- actions
private object K {
    val widgetId = ActionParameters.Key<Int>("widgetId")
    val kind = ActionParameters.Key<String>("kind")
    val dir = ActionParameters.Key<Int>("dir")
    val tripId = ActionParameters.Key<String>("tripId")
    val dep = ActionParameters.Key<Long>("departureMillis")
}

private suspend fun widgetIdOf(ctx: Context, id: GlanceId) = GlanceAppWidgetManager(ctx).getAppWidgetId(id)
private fun refreshUi(ctx: Context) = WidgetUpdater.updateAll(ctx)

class QuickTimeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetLogic.quick(context, widgetIdOf(context, glanceId), parameters[K.kind] ?: "now"); refreshUi(context)
    }
}

class ShiftDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetLogic.shiftDays(context, widgetIdOf(context, glanceId), parameters[K.dir] ?: 1); refreshUi(context)
    }
}

class StepTripAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetLogic.stepTrip(context, widgetIdOf(context, glanceId), parameters[K.dir] ?: 1); refreshUi(context)
    }
}

class PickTripAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[K.tripId]?.let { WidgetLogic.selectTrip(context, widgetIdOf(context, glanceId), it) }; refreshUi(context)
    }
}

/** Re-fetches the live route for this widget's trip, then recomputes. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val wid = widgetIdOf(context, glanceId)
        val store = Store.get(context)
        store.trip(store.widgetConfig(wid).tripId)?.let { au.ridefare.app.engine.Estimator.route(context, it.from, it.to, forceLive = true) }
        refreshUi(context)
    }
}

private fun openApp(d: WidgetData) = actionStartActivity<MainActivity>(
    actionParametersOf(
        K.tripId to (d.trip?.id ?: ""),
        K.dep to (if (d.isNow) 0L else AppTime.toMillis(d.departure)),
    ),
)

private fun pick(kind: String, wid: Int) =
    actionStartActivity<PickerActivity>(actionParametersOf(K.kind to kind, K.widgetId to wid))

private fun quick(kind: String): Action = actionRunCallback<QuickTimeAction>(actionParametersOf(K.kind to kind))
private fun shift(dir: Int): Action = actionRunCallback<ShiftDayAction>(actionParametersOf(K.dir to dir))
private fun stepTrip(dir: Int): Action = actionRunCallback<StepTripAction>(actionParametersOf(K.dir to dir))

// ---------------------------------------------------------------- building blocks
private fun Demand.short() = when (this) { Demand.LOW -> "Low"; Demand.NORMAL -> "Normal"; Demand.HIGH -> "High" }

@Composable
private fun IconBtn(res: Int, desc: String, w: W, action: Action, filled: Boolean = true, size: Dp = 36.dp) {
    Box(
        GlanceModifier.size(size).cornerRadius(size / 2).background(if (filled) w.button else w.field).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(ImageProvider(res), desc, GlanceModifier.size(size * 0.62f), colorFilter = ColorFilter.tint(if (filled) w.onButton else w.iconOnField))
    }
}

@Composable
private fun Pill(text: String, w: W, action: Action, selected: Boolean = false, modifier: GlanceModifier = GlanceModifier, size: Int = 13) {
    Box(
        modifier.height(34.dp).cornerRadius(17.dp).background(if (selected) w.mint else w.field).clickable(action).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = TextStyle(color = if (selected) w.onChip else w.text, fontSize = size.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun DemandChip(d: Demand, w: W) {
    val bg = when (d) { Demand.LOW -> w.mint; Demand.NORMAL -> w.lavender; Demand.HIGH -> w.didiChip }
    Box(GlanceModifier.height(28.dp).cornerRadius(14.dp).background(bg).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
        Text(
            if (d == Demand.HIGH) "! High demand" else "Demand: ${d.short()}",
            style = TextStyle(color = w.onChip, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1,
        )
    }
}

@Composable
private fun TripHeader(d: WidgetData, w: W, showSteppers: Boolean, openAction: Action, refresh: Boolean = true, demand: Boolean = true, openBtn: Boolean = true) {
    Row(
        GlanceModifier.fillMaxWidth().cornerRadius(18.dp).background(w.header).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showSteppers && d.trips.size > 1) IconBtn(R.drawable.ic_chevron_left, "Previous trip", w, stepTrip(-1), filled = false, size = 32.dp)
        Column(GlanceModifier.defaultWeight().padding(horizontal = 6.dp).clickable(if (d.trips.size > 1) stepTrip(1) else openAction)) {
            Text(d.trip?.name ?: "No saved trips", style = TextStyle(color = w.onHeader, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        if (showSteppers && d.trips.size > 1) IconBtn(R.drawable.ic_chevron_right, "Next trip", w, stepTrip(1), filled = false, size = 32.dp)
        if (demand) d.computed?.let { Spacer(GlanceModifier.width(4.dp)); DemandChip(it.result.demand, w) }
        if (refresh) { Spacer(GlanceModifier.width(4.dp)); IconBtn(R.drawable.ic_refresh, "Refresh estimate", w, actionRunCallback<RefreshAction>(), size = 32.dp) }
        if (openBtn) { Spacer(GlanceModifier.width(4.dp)); IconBtn(R.drawable.ic_open, "Open full calculator", w, openAction, size = 32.dp) }
    }
}

@Composable
private fun DateTimeRow(d: WidgetData, w: W, wid: Int, modifier: GlanceModifier = GlanceModifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(R.drawable.ic_chevron_left, "Previous day", w, shift(-1), filled = false, size = 34.dp)
        Pill(d.departure.format(AppTime.shortDateFmt), w, pick("date", wid), modifier = GlanceModifier.defaultWeight().padding(horizontal = 3.dp), size = 14)
        IconBtn(R.drawable.ic_chevron_right, "Next day", w, shift(1), filled = false, size = 34.dp)
        Spacer(GlanceModifier.width(6.dp))
        Pill(AppTime.timeFmt.format(d.departure), w, pick("time", wid), selected = d.isNow, modifier = GlanceModifier.defaultWeight(), size = 14)
    }
}

@Composable
private fun QuickRow(w: W, d: WidgetData, items: List<Pair<String, String>>) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (kind, label) ->
            Pill(label, w, quick(kind), selected = kind == "now" && d.isNow, modifier = GlanceModifier.defaultWeight().padding(end = if (i == items.lastIndex) 0.dp else 4.dp), size = 12)
        }
    }
}

@Composable
private fun FareBox(e: ServiceEstimate, cheaper: Boolean, w: W, modifier: GlanceModifier, detail: Boolean) {
    val bg = if (e.service == Service.UBER) w.uberBg else w.didiBg
    Column(modifier.cornerRadius(16.dp).background(bg).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.service.label, style = TextStyle(color = w.text, fontSize = 14.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.defaultWeight())
            if (cheaper) Text("Cheaper", style = TextStyle(color = w.text, fontSize = 12.sp, fontWeight = FontWeight.Bold))
        }
        Text(Money.compact(e.band.likely), style = TextStyle(color = w.text, fontSize = 20.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        if (detail) {
            Text("Low ${Money.compact(e.band.low)}", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1)
            Text("High ${Money.compact(e.band.high)}", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1)
        } else {
            Text("Low ${e.band.low.lo} · High ${e.band.high.hi}", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1)
        }
    }
}

@Composable
private fun Footer(d: WidgetData, w: W, open: Action) {
    val c = d.computed ?: return
    val rough = c.route.source == au.ridefare.app.net.RouteInfo.Source.FALLBACK
    val upd = AppTime.timeFmt.format(AppTime.fromMillis(d.lastUpdated))
    Text(
        (if (rough) "Rough estimate, route not live. " else "Estimate. ") + "Updated $upd",
        style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.fillMaxWidth().clickable(open),
    )
}

@Composable
private fun Empty(w: W, open: Action) {
    Column(GlanceModifier.fillMaxSize().padding(14.dp).clickable(open), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No saved trips yet", style = TextStyle(color = w.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
        Spacer(GlanceModifier.height(6.dp))
        Text("Tap to open the app and save one.", style = TextStyle(color = w.sub, fontSize = 13.sp, textAlign = TextAlign.Center))
    }
}

private fun root(w: W) = GlanceModifier.fillMaxSize().appWidgetBackground().background(w.bg).cornerRadius(24.dp).padding(8.dp)

// ---------------------------------------------------------------- SMALL
class SmallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val wid = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val d = WidgetLogic.load(context, wid, wantOthers = false)
        provideContent {
            val w = W(d.mode); val open = openApp(d)
            Column(root(w)) {
                if (d.trip == null || d.computed == null) { Empty(w, open); return@Column }
                val r = d.computed.result
                Row(GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(w.header).padding(start = 8.dp, top = 3.dp, bottom = 3.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.trip.name, style = TextStyle(color = w.onHeader, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1,
                        modifier = GlanceModifier.defaultWeight().clickable(if (d.trips.size > 1) stepTrip(1) else open))
                    IconBtn(R.drawable.ic_refresh, "Refresh estimate", w, actionRunCallback<RefreshAction>(), size = 30.dp)
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.departure.format(AppTime.shortDateFmt), style = TextStyle(color = w.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1,
                        modifier = GlanceModifier.defaultWeight().clickable(pick("date", wid)))
                    Text(if (d.isNow) "Now" else AppTime.timeFmt.format(d.departure), style = TextStyle(color = w.text, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1,
                        modifier = GlanceModifier.clickable(pick("time", wid)))
                }
                Spacer(GlanceModifier.height(4.dp))
                FareBox(r.uber, r.cheaper == Service.UBER, w, GlanceModifier.fillMaxWidth().defaultWeight(), detail = false)
                Spacer(GlanceModifier.height(4.dp))
                FareBox(r.didi, r.cheaper == Service.DIDI, w, GlanceModifier.fillMaxWidth().defaultWeight(), detail = false)
            }
        }
    }
}

// ---------------------------------------------------------------- MEDIUM
class MediumWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val wid = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val d = WidgetLogic.load(context, wid, wantOthers = false)
        provideContent {
            val w = W(d.mode); val open = openApp(d)
            val compact = LocalSize.current.height < 150.dp
            Column(root(w)) {
                if (d.trip == null || d.computed == null) { Empty(w, open); return@Column }
                val r = d.computed.result
                TripHeader(d, w, showSteppers = true, openAction = open)
                if (!compact) {
                    Text("${d.trip.from.title}  →  ${d.trip.to.title}", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp, horizontal = 4.dp))
                } else Spacer(GlanceModifier.height(4.dp))
                DateTimeRow(d, w, wid)
                Spacer(GlanceModifier.height(4.dp))
                QuickRow(w, d, listOf("now" to "Now", "+30" to "+30 min", "+60" to "+1 hr", "tomorrow" to "Tomorrow"))
                Spacer(GlanceModifier.height(4.dp))
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    FareBox(r.uber, r.cheaper == Service.UBER, w, GlanceModifier.defaultWeight().fillMaxHeight(), detail = !compact)
                    Spacer(GlanceModifier.width(6.dp))
                    FareBox(r.didi, r.cheaper == Service.DIDI, w, GlanceModifier.defaultWeight().fillMaxHeight(), detail = !compact)
                }
                if (!compact) { Spacer(GlanceModifier.height(3.dp)); Footer(d, w, open) }
            }
        }
    }
}

// ---------------------------------------------------------------- LARGE
class LargeWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val wid = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val d = WidgetLogic.load(context, wid, wantOthers = true)
        provideContent {
            val w = W(d.mode); val open = openApp(d)
            val h = LocalSize.current.height
            Column(root(w)) {
                if (d.trip == null || d.computed == null) { Empty(w, open); return@Column }
                val c = d.computed; val r = c.result
                TripHeader(d, w, showSteppers = true, openAction = open)
                Text("${d.trip.from.title}  →  ${d.trip.to.title}", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp, horizontal = 4.dp))
                DateTimeRow(d, w, wid)
                Spacer(GlanceModifier.height(4.dp))
                QuickRow(w, d, listOf("now" to "Now", "+30" to "+30m", "+60" to "+1h", "+180" to "+3h", "tonight" to "6 pm", "tomorrow" to "Tmrw"))
                Spacer(GlanceModifier.height(5.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    FareBox(r.uber, r.cheaper == Service.UBER, w, GlanceModifier.defaultWeight(), detail = true)
                    Spacer(GlanceModifier.width(6.dp))
                    FareBox(r.didi, r.cheaper == Service.DIDI, w, GlanceModifier.defaultWeight(), detail = true)
                }
                Spacer(GlanceModifier.height(4.dp))
                val gap = "${r.cheaper.label} is cheaper by about $${"%.0f".format(r.savingDollars)}. ${"%.1f".format(r.distanceKm)} km, ~${"%.0f".format(r.durationMin)} min."
                Text(gap, style = TextStyle(color = w.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp))
                d.best?.let { b ->
                    Text("Leave at ${AppTime.timeFmt.format(b.departure)}: about ${b.savingPct}% less (${b.service.label}).", style = TextStyle(color = w.sub, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp))
                }
                if (d.others.isNotEmpty() && h > 330.dp) {
                    Spacer(GlanceModifier.height(6.dp))
                    Text("Other saved trips at this time", style = TextStyle(color = w.text, fontSize = 13.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.padding(horizontal = 4.dp))
                    val rows = (((h - 330.dp).value) / 42f).toInt().coerceIn(1, 4)
                    d.others.take(rows).forEach { (t, res) ->
                        Row(
                            GlanceModifier.fillMaxWidth().height(38.dp).padding(top = 3.dp).clickable(actionRunCallback<PickTripAction>(actionParametersOf(K.tripId to t.id))),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(GlanceModifier.fillMaxSize().cornerRadius(14.dp).background(w.field).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.name, style = TextStyle(color = w.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                                Text("U ${Money.compact(res.uber.band.likely)}", style = TextStyle(color = w.text, fontSize = 12.sp), maxLines = 1)
                                Spacer(GlanceModifier.width(8.dp))
                                Text("D ${Money.compact(res.didi.band.likely)}", style = TextStyle(color = w.text, fontSize = 12.sp), maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                Footer(d, w, open)
            }
        }
    }
}

// ---------------------------------------------------------------- receivers
abstract class BaseReceiver : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { Store.get(context).deleteWidgetConfig(it) }
    }
}
class SmallWidgetReceiver : BaseReceiver() { override val glanceAppWidget: GlanceAppWidget = SmallWidget() }
class MediumWidgetReceiver : BaseReceiver() { override val glanceAppWidget: GlanceAppWidget = MediumWidget() }
class LargeWidgetReceiver : BaseReceiver() { override val glanceAppWidget: GlanceAppWidget = LargeWidget() }
