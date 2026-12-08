package au.ridefare.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.ridefare.app.engine.*

val Card = RoundedCornerShape(22.dp)

@Composable
fun AppHeader(title: String, subtitle: String, onInfo: (() -> Unit)? = null) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth()
            .background(p.header, RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DirectionsCar, null, tint = Color(0xFF17174A), modifier = Modifier.size(34.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = p.onHeader, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, color = p.onHeader.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium)
        }
        if (onInfo != null) {
            IconButton(onClick = onInfo, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Info, "About these prices", tint = p.onHeader, modifier = Modifier.size(30.dp))
            }
        }
    }
}

/** A big tappable card showing a label and a value or hint (pickup, destination, date, time). */
@Composable
fun FieldCard(
    icon: ImageVector, label: String, value: String?, hint: String,
    onClick: () -> Unit, modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val p = LocalPal.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp)
            .clip(Card).background(p.field).border(1.dp, p.fieldBorder, Card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = if (p.dark) p.mint else p.text, modifier = Modifier.size(32.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = p.text, style = MaterialTheme.typography.titleMedium)
            Text(
                value ?: hint, color = if (value == null) p.sub else p.text,
                style = MaterialTheme.typography.bodyMedium, maxLines = if (singleLine) 1 else 2, softWrap = !singleLine, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, enabled: Boolean = true, loading: Boolean = false, secondary: Boolean = false,
) {
    val p = LocalPal.current
    val container = if (secondary) p.field else p.button
    val content = if (secondary) p.text else p.onButton
    Button(
        onClick = onClick, enabled = enabled && !loading, modifier = modifier.fillMaxWidth().heightIn(min = 62.dp),
        shape = RoundedCornerShape(32.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container, contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.45f), disabledContentColor = content.copy(alpha = 0.7f),
        ),
        border = if (secondary) BorderStroke(1.dp, p.fieldBorder) else null,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(26.dp), color = content, strokeWidth = 3.dp)
            Spacer(Modifier.width(12.dp))
            Text("Working it out…", style = MaterialTheme.typography.labelLarge)
        } else {
            if (icon != null) { Icon(icon, null, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(12.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun SmallChip(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
            .background(if (selected) p.mint else p.field)
            .border(1.dp, if (selected) p.mint else p.fieldBorder, RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, maxLines = 1, color = if (selected) Color(0xFF17174A) else p.text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalPal.current.text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 8.dp))
}

@Composable
fun InfoBanner(title: String, body: String, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Row(
        modifier.fillMaxWidth().clip(Card).background(p.infoBg).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Info, null, tint = p.lavender, modifier = Modifier.size(30.dp))
        Column {
            Text(title, color = p.infoText, style = MaterialTheme.typography.titleSmall)
            Text(body, color = p.infoText.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun BrandTile(service: Service, size: Dp = 54.dp) {
    // Plain text tiles: deliberately not the companies' real logos.
    val (bg, fg) = if (service == Service.UBER) Color(0xFF000000) to Color.White else Color.White to Color(0xFFFF6A1A)
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(service.label, color = fg, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.30f).sp)
    }
}

/** Fare card matching the concept art: brand header + Low / Likely / High columns. */
@Composable
fun FareCard(e: ServiceEstimate, cheaper: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val isUber = e.service == Service.UBER
    val bg = if (isUber) p.uberBg else p.didiBg
    val border = if (isUber) p.uberBorder else p.didiBorder
    val chip = if (isUber) p.uberChip else p.didiChip
    val onChip = if (isUber) p.onUberChip else p.onDidiChip
    val accent = if (isUber) p.uberAccent else p.didiAccent
    Column(modifier.fillMaxWidth().clip(Card).border(1.5.dp, border, Card).background(bg)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BrandTile(e.service)
            Column(Modifier.weight(1f)) {
                Text(e.service.label, color = p.text, style = MaterialTheme.typography.headlineSmall)
                Text("Estimated fare (AUD) · ${e.product}", color = if (p.dark) accent else p.sub, style = MaterialTheme.typography.bodySmall)
            }
            if (cheaper) {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(chip).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Cheaper", color = onChip, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(if (p.dark) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.55f))
                .padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BandColumn("Low", Money.range(e.band.low), false, chip, onChip, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(54.dp).background(border))
            BandColumn("Likely", Money.range(e.band.likely), true, chip, onChip, Modifier.weight(1.25f))
            Box(Modifier.width(1.dp).height(54.dp).background(border))
            BandColumn("High", Money.range(e.band.high), false, chip, onChip, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BandColumn(label: String, value: String, highlight: Boolean, chip: Color, onChip: Color, modifier: Modifier) {
    val p = LocalPal.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = p.sub, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        if (highlight) {
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(chip).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text(value, color = onChip, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        } else {
            Text(value, color = p.text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

@Composable
fun DemandPill(d: Demand) {
    val p = LocalPal.current
    val (bg, fg) = when (d) {
        Demand.LOW -> p.mint to Color(0xFF17174A)
        Demand.NORMAL -> p.lavender to Color(0xFF17174A)
        Demand.HIGH -> p.didiChip to Color(0xFF17174A)
    }
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (d == Demand.HIGH) Icons.Filled.Warning else Icons.Filled.Bolt, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Demand: ${d.label}", color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPal.current
    val items = listOf(
        Triple("Home", Icons.Filled.Home, p.navSel),
        Triple("History", Icons.Filled.History, p.navUnsel),
        Triple("Trips", Icons.Filled.Favorite, p.navUnsel),
        Triple("Settings", Icons.Filled.Settings, p.navSettings),
    )
    Row(
        Modifier.fillMaxWidth().background(p.nav, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding().padding(top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        items.forEachIndexed { i, (label, icon, tint) ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).heightIn(min = 60.dp).clickable(role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, label, tint = if (sel) p.navSel else tint, modifier = Modifier.size(32.dp))
                Text(label, color = if (sel) p.navSel else Color(0xFFD9D4F0), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.padding(top = 3.dp).width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) p.navSel else Color.Transparent))
            }
        }
    }
}

@Composable
fun StepperRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(Card).background(p.field).border(1.dp, p.fieldBorder, Card).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Filled.Groups, null, tint = if (p.dark) p.mint else p.text, modifier = Modifier.size(32.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = p.text, style = MaterialTheme.typography.titleMedium)
            if (value > 4) Text("XL vehicle", color = p.sub, style = MaterialTheme.typography.bodySmall)
        }
        RoundIcon(Icons.Filled.Remove, "Fewer passengers", enabled = value > min) { onChange(value - 1) }
        Text("$value", color = p.text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.widthIn(min = 26.dp))
        RoundIcon(Icons.Filled.Add, "More passengers", enabled = value < max) { onChange(value + 1) }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (enabled) p.button else p.button.copy(alpha = 0.3f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = p.onButton, modifier = Modifier.size(28.dp)) }
}

@Composable
fun ToggleRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, style = MaterialTheme.typography.titleSmall)
            if (sub != null) Text(sub, color = p.sub, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = p.onButton, checkedTrackColor = if (p.dark) p.mint else p.button,
            uncheckedThumbColor = p.sub, uncheckedTrackColor = p.field, uncheckedBorderColor = p.sub,
        ))
    }
}
