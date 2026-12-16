package app.ourstory.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.workDataOf
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import app.ourstory.model.StoryClock
import app.ourstory.storyApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.Duration
import java.util.concurrent.TimeUnit

internal object WidgetRefresh {
    const val PERIODIC = "our-story-widget-periodic"
    const val IMMEDIATE = "our-story-widget-refresh"
    const val MIDNIGHT_TAG = "our-story-widget-midnight"
    const val RESET = "reset_boundary"
    const val ALARM_ACTION = "app.ourstory.action.REFRESH_WIDGET_BOUNDARY"
    private const val ALARM_REQUEST = 4107
    private val signals = MutableStateFlow(0L)
    val clockSignals = signals.asStateFlow()

    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, StoryWidgetReceiver::class.java))

    fun hasWidgets(context: Context): Boolean = ids(context).isNotEmpty()

    fun schedule(context: Context, resetClock: Boolean = false): List<Operation> {
        val manager = WorkManager.getInstance(context)
        val periodic = manager.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<StoryWidgetWorker>(30, TimeUnit.MINUTES).build(),
        )
        return listOfNotNull(periodic, afterEdit(context, resetClock))
    }

    fun planBoundary(manager: WorkManager, now: ZonedDateTime, boundary: ZonedDateTime,
        resetClock: Boolean = false,
    ): Operation {
        val request = OneTimeWorkRequestBuilder<StoryWidgetWorker>()
            .setInitialDelay(Duration.between(now, boundary).toMillis().coerceAtLeast(0L) + 1_000L, TimeUnit.MILLISECONDS)
            .addTag(MIDNIGHT_TAG)
            .build()
        return manager.enqueueUniqueWork("$MIDNIGHT_TAG-${boundary.toEpochSecond()}",
            if (resetClock) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    fun afterEdit(context: Context, resetClock: Boolean = false): Operation? {
        if (!hasWidgets(context)) return null
        return WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<StoryWidgetWorker>()
                .setInputData(workDataOf(RESET to resetClock)).build(),
        )
    }

    fun signalNewDate() { signals.update { it + 1 } }

    /** AlarmManager is a second, launcher-independent trigger for the next day/phrase boundary.
     * WorkManager remains as a battery-friendly recovery path if the OEM delays the alarm. */
    fun scheduleBoundaryAlarm(context: Context, boundary: ZonedDateTime) {
        val intent = Intent(context, WidgetBoundaryReceiver::class.java).setAction(ALARM_ACTION)
        val pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary.toInstant().toEpochMilli() + 1_000L, pending)
    }

    fun stop(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, WidgetBoundaryReceiver::class.java).setAction(ALARM_ACTION)
        val pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pending != null) {
            alarm.cancel(pending)
            pending.cancel()
        }
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(PERIODIC)
        manager.cancelUniqueWork(IMMEDIATE)
        manager.cancelAllWorkByTag(MIDNIGHT_TAG)
    }
}

class StoryWidgetWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        val ids = WidgetRefresh.ids(applicationContext)
        if (ids.isNotEmpty()) {
            val now = ZonedDateTime.now()
            val story = applicationContext.storyApp.repository.snapshot(now)
            val midnight = StoryClock.nextDay(now)
            val next = if (story.nextChange.isBefore(midnight)) story.nextChange else midnight
            WidgetRefresh.planBoundary(WorkManager.getInstance(applicationContext), now, next,
                inputData.getBoolean(WidgetRefresh.RESET, false)).await()
            WidgetRefresh.scheduleBoundaryAlarm(applicationContext, next)
            WidgetRefresh.signalNewDate()
            val widgets = GlanceAppWidgetManager(applicationContext)
            ids.forEach { id ->
                val glanceId = try { widgets.getGlanceIdBy(id) } catch (_: IllegalArgumentException) { null }
                if (glanceId != null) StoryWidget.update(applicationContext, glanceId)
            }
        }
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w("OurStoryWidget", "Could not refresh the widget", error)
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

class ClockChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        val result = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (WidgetRefresh.hasWidgets(app)) {
                    WidgetRefresh.signalNewDate()
                    WidgetRefresh.schedule(app, resetClock = true).forEach { it.await() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("OurStoryWidget", "Could not replan widget work", error)
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val actions = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED)
    }
}


/** Fired at the next civil-time boundary even when Our Story is not open. */
class WidgetBoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WidgetRefresh.ALARM_ACTION) return
        if (!WidgetRefresh.hasWidgets(context)) return
        WidgetRefresh.signalNewDate()
        WidgetRefresh.afterEdit(context, resetClock = true)
    }
}
