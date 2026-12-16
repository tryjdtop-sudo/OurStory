package app.ourstory.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.widget.FrameLayout
import android.widget.TextView
import android.os.Looper
import android.view.View.MeasureSpec
import app.ourstory.model.StoryEffect
import app.ourstory.model.StoryThemeId
import app.ourstory.model.WordInterval
import org.robolectric.Robolectric
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.testing.WorkManagerTestInitHelper
import app.ourstory.R
import app.ourstory.storyApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoryWidgetTest {
    private val date = ZonedDateTime.parse("2026-12-14T07:20:00+03:00[Europe/Moscow]")

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    @Config(sdk = [26, 34])
    fun widgetInflatesAndReflectsStoredChangesAtAllSizes() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val repo = app.storyApp.repository
        val sizes = listOf(DpSize(145.dp, 96.dp), DpSize(220.dp, 96.dp), DpSize(220.dp, 150.dp))
        val renderer = GlanceRemoteViews()
        suspend fun texts(size: DpSize): List<String> {
            val story = repo.snapshot(date)
            val remoteViews = renderer.compose(app, size) { StoryWidgetContent(story) }.remoteViews
            val host = FrameLayout(app)
            val view = remoteViews.apply(app, host)
            return view.texts()
        }
        for (size in sizes) {
            val initial = texts(size)
            assertTrue(initial.toString(), "49" in initial)
            assertTrue(initial.toString(), app.getString(R.string.widget_empty) in initial)
            assertTrue(initial.any { it.contains("OUR STORY", ignoreCase = true) })
        }
        repo.add("Пусть будет тепло", date)
        repo.add("Отсюда и дальше", date)
        for (size in sizes) assertTrue("Пусть будет тепло" in texts(size))
        val current = requireNotNull(repo.snapshot(date).currentWord)
        repo.delete(current.id, date)
        for (size in sizes) assertTrue("Отсюда и дальше" in texts(size))
    }

    @Test fun widgetQueuesBoundaryPeriodicAndEditRefreshWithoutInternet() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(cm).setActiveNetworkInfo(null)
        @Suppress("DEPRECATION")
        val packageInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse("android.permission.INTERNET" in packageInfo.requestedPermissions.orEmpty())
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build())
        val manager = WorkManager.getInstance(app)
        assertNull(WidgetRefresh.afterEdit(app))
        val widgetManager = AppWidgetManager.getInstance(app)
        val component = ComponentName(app, StoryWidgetReceiver::class.java)
        shadowOf(widgetManager).addBoundWidget(17, AppWidgetProviderInfo().apply { provider = component })
        assertTrue(WidgetRefresh.hasWidgets(app))
        WidgetRefresh.schedule(app).forEach { it.await() }
        // A separate synthetic date avoids KEEP coalescing with the worker's real clock boundary.
        val simulated = date.minusDays(3)
        val boundary = WordInterval.HOUR.nextBoundary(simulated)
        WidgetRefresh.planBoundary(manager, simulated, boundary).await()
        fun unique(name: String): WorkInfo = manager.getWorkInfosForUniqueWork(name).get(5, TimeUnit.SECONDS).single()
        val periodic = unique(WidgetRefresh.PERIODIC)
        val edits = unique(WidgetRefresh.IMMEDIATE)
        val midnight = unique("${WidgetRefresh.MIDNIGHT_TAG}-${boundary.toEpochSecond()}")
        assertEquals(30 * 60_000L, periodic.periodicityInfo?.repeatIntervalMillis)
        assertEquals(WorkInfo.State.ENQUEUED, midnight.state)
        assertEquals(40 * 60_000L + 1_000L, midnight.initialDelayMillis)
        assertEquals(androidx.work.NetworkType.NOT_REQUIRED, midnight.constraints.requiredNetworkType)
        assertEquals(androidx.work.NetworkType.NOT_REQUIRED, edits.constraints.requiredNetworkType)
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    @Config(sdk = [26, 34])
    fun redesignedWidgetUsesCleanStaticCompositionWithoutJarringFrameFlips() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val repo = app.storyApp.repository
        val renderer = GlanceRemoteViews()
        suspend fun render(): View {
            val story = repo.snapshot(date)
            return renderer.compose(app, DpSize(220.dp, 150.dp)) { StoryWidgetContent(story) }
                .remoteViews.apply(app, FrameLayout(app))
        }
        repo.add("Пусть будет тепло", date)
        val root = render()
        val labels = root.texts()
        assertTrue(labels.any { it == "OUR STORY" })
        assertTrue(labels.any { it.contains("Пусть будет тепло") })
        repo.changeSettings(date) { it.copy(theme = StoryThemeId.PLUM, effect = StoryEffect.PULSE, motion = true) }
        assertTrue(render().texts().any { it.contains("OUR STORY", ignoreCase = true) })
        repo.changeSettings(date) { it.copy(motion = false) }
        assertTrue(render().texts().any { it.contains("Пусть будет тепло") })
    }

    private fun View.texts(): List<String> = when (this) {
        is TextView -> listOf(text.toString())
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }
}
