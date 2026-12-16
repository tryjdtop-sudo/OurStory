package app.ourstory.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.ourstory.MainActivity
import app.ourstory.R
import app.ourstory.model.StoryClock
import app.ourstory.model.StoryDay
import app.ourstory.model.StoryThemeId
import app.ourstory.model.WordInterval
import app.ourstory.storyApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class StoryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StoryWidget

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isNotEmpty()) WidgetRefresh.schedule(context)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        WidgetRefresh.stop(context)
        super.onDisabled(context)
    }
}

object StoryWidget : GlanceAppWidget(errorUiLayout = R.layout.widget_error) {
    override val stateDefinition = null
    override val sizeMode = SizeMode.Responsive(setOf(
        DpSize(145.dp, 96.dp), DpSize(220.dp, 96.dp), DpSize(220.dp, 150.dp),
    ))

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = context.storyApp.repository
        val initial = repository.snapshot(ZonedDateTime.now())
        // Refreshes are event-driven: the boundary alarm/worker signals this flow.
        // Avoid a permanent 15-second polling loop in the widget process.
        val data = WidgetRefresh.clockSignals.map { ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
            .distinctUntilChanged().flatMapLatest { instant ->
                repository.observe(instant).onStart { repository.snapshot(instant) }
                    .catch { /* Retain the last valid display until the next session. */ }
            }
        provideContent {
            val state by remember { data }.collectAsState(initial)
            StoryWidgetContent(state)
        }
    }
}

private val Cream = ColorProvider(Color(0xFFFFF3F6))

@Composable
internal fun StoryWidgetContent(story: StoryDay) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= 220.dp
    val tall = LocalSize.current.height >= 150.dp
    val noun = StoryClock.dayNoun(story.daysTogether).uppercase()
    val word = story.currentWord?.text ?: context.getString(R.string.widget_empty)
    val decoration = when (story.settings.theme) {
        StoryThemeId.MERLOT -> R.drawable.widget_merlot to Color(0xFFF0B7C9)
        StoryThemeId.PLUM -> R.drawable.widget_plum to Color(0xFFE2C9FF)
        StoryThemeId.MIDNIGHT -> R.drawable.widget_midnight to Color(0xFFC9DDF7)
    }
    val accent = ColorProvider(decoration.second)
    val horizontal = if (wide) 18.dp else 13.dp
    val vertical = if (tall) 15.dp else 9.dp

    Box(
        GlanceModifier.fillMaxSize()
            .background(ImageProvider(decoration.first))
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = horizontal, vertical = vertical),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "OUR STORY",
                    style = TextStyle(color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.defaultWeight())
                Text("♥", style = TextStyle(color = accent, fontSize = 13.sp), maxLines = 1)
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    story.daysTogether.toString(),
                    style = TextStyle(color = Cream,
                        fontSize = (if (tall) 48 else if (wide) 40 else 34).sp,
                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.padding(bottom = if (tall) 8.dp else 5.dp)) {
                    Text(noun, style = TextStyle(color = accent, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold), maxLines = 1)
                    Text("вместе", style = TextStyle(color = Cream, fontSize = 11.sp), maxLines = 1)
                }
            }
            Box(GlanceModifier.fillMaxWidth().height(1.dp).background(accent)) {}
            Spacer(GlanceModifier.height(if (tall) 9.dp else 5.dp))
            Text(
                word,
                style = TextStyle(color = Cream, fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    fontSize = (if (tall) 17 else if (wide) 14 else 11).sp),
                maxLines = if (tall) 3 else 2,
            )
            if (tall) {
                Spacer(GlanceModifier.height(3.dp))
                Text(if (story.settings.interval == WordInterval.DAY) "ФРАЗА ДНЯ" else "НАША ФРАЗА",
                    style = TextStyle(color = accent, fontSize = 8.sp), maxLines = 1)
            }
        }
    }
}
