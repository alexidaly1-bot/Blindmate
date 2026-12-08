package au.ridefare.app.work

import android.content.Context
import androidx.work.*
import au.ridefare.app.data.AppSettings
import au.ridefare.app.data.Store
import au.ridefare.app.engine.Estimator
import au.ridefare.app.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

/** Background refresh of widget estimates. Android decides exact timing to save battery. */
object RefreshScheduler {
    private const val PERIODIC = "widget-refresh-periodic"
    private const val ONCE = "widget-refresh-once"
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun apply(ctx: Context, s: AppSettings) {
        val wm = WorkManager.getInstance(ctx)
        if (s.refreshMinutes <= 0) { wm.cancelUniqueWork(PERIODIC); return }
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(maxOf(15, s.refreshMinutes).toLong(), TimeUnit.MINUTES)
            .setConstraints(net).build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun refreshNow(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, req)
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = Store.get(applicationContext)
        // Make sure every trip shown on a widget has a real route saved, so widgets can recompute offline.
        for (t in WidgetUpdater.tripsOnWidgets(applicationContext)) {
            if (Estimator.cachedRoute(applicationContext, t.from, t.to) == null) {
                Estimator.route(applicationContext, t.from, t.to)
            }
        }
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }
}
