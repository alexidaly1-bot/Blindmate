package au.ridefare.app.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import au.ridefare.app.data.AppTime
import au.ridefare.app.data.Store
import au.ridefare.app.ui.DatePickerDlg
import au.ridefare.app.ui.RideTheme
import au.ridefare.app.ui.TimePickerDlg
import java.time.LocalDateTime

/**
 * The smallest possible "native" screen for a widget: a see-through activity that shows only the
 * date or time dialog. Picking applies straight to the widget and closes, so users never land in the full app.
 * (Android widgets can't host pickers themselves.)
 */
class PickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val wid = intent.getIntExtra("widgetId", -1)
        val kind = intent.getStringExtra("kind") ?: "date"
        val store = Store.get(this)
        if (wid < 0) { finish(); return }
        setContent {
            val s by store.settings.collectAsState()
            RideTheme(s.theme) {
                val (cur, _) = WidgetLogic.effectiveDeparture(store.widgetConfig(wid), store.settings.value)
                fun apply(dt: LocalDateTime) {
                    WidgetLogic.setDeparture(this@PickerActivity, wid, dt)
                    WidgetUpdater.updateAll(applicationContext)
                    finish()
                }
                if (kind == "date") DatePickerDlg(cur.toLocalDate(), { finish() }) { apply(LocalDateTime.of(it, cur.toLocalTime())) }
                else TimePickerDlg(cur.toLocalTime(), { finish() }) { t ->
                    var dt = LocalDateTime.of(cur.toLocalDate(), t)
                    // picking an earlier time for today means "tomorrow at that time"
                    if (dt.isBefore(AppTime.now().minusMinutes(1))) dt = dt.plusDays(1)
                    apply(dt)
                }
            }
        }
    }
}
