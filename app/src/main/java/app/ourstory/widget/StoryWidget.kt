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
        // The widget is refreshed by the next phrase/day boundary alarm, not by polling.
        val data = WidgetRefresh.clockSignals
            .map { ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
            .distinctUntilChanged()
            .flatMapLatest { instant ->
                repository.observe(instant).onStart { repository.snapshot(instant) }
                    .catch { /* Keep the last valid display until the next scheduled refresh. */ }
            }
        provideContent {
            val state by remember { data }.collectAsState(initial)
            StoryWidgetContent(state)
        }
    }
}

private val Cream = ColorProvider(Color(0xFFFFF5F7))

@Composable
internal fun StoryWidgetContent(story: StoryDay) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= 220.dp
    val tall = LocalSize.current.height >= 150.dp
    val noun = StoryClock.dayNoun(story.daysTogether).uppercase()
    val phrase = story.currentWord?.text ?: context.getString(R.string.widget_empty)
    val decoration = when (story.settings.theme) {
        StoryThemeId.MERLOT -> R.drawable.widget_merlot to Color(0xFFE9AFC2)
        StoryThemeId.PLUM -> R.drawable.widget_plum to Color(0xFFD8BCEB)
        StoryThemeId.MIDNIGHT -> R.drawable.widget_midnight to Color(0xFFB9D2EA)
    }
    val accent = ColorProvider(decoration.second)
    val horizontal = if (wide) 18.dp else 13.dp
    val vertical = if (tall) 15.dp else 10.dp
    val numberSize = when {
        tall -> 48
        wide -> 39
        else -> 32
    }
    val phraseSize = when {
        tall -> 17
        wide -> 13
        else -> 10
    }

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
                Text("♡", style = TextStyle(color = accent, fontSize = 17.sp), maxLines = 1)
            }

            Spacer(GlanceModifier.height(if (tall) 5.dp else 1.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    story.daysTogether.toString(),
                    style = TextStyle(
                        color = Cream,
                        fontSize = numberSize.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(9.dp))
                Column(GlanceModifier.padding(bottom = if (tall) 7.dp else 4.dp)) {
                    Text(noun, style = TextStyle(color = accent, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold), maxLines = 1)
                    Text("вместе", style = TextStyle(color = Cream, fontSize = 11.sp), maxLines = 1)
                }
            }

            Spacer(GlanceModifier.height(if (tall) 8.dp else 4.dp))
            Box(
                GlanceModifier.fillMaxWidth().height(1.dp).background(
                    ColorProvider(decoration.second.copy(alpha = 0.48f))
                )
            ) {}
            Spacer(GlanceModifier.height(if (tall) 8.dp else 4.dp))

            Text(
                if (story.settings.interval == WordInterval.DAY) "ФРАЗА ДНЯ" else "ВАША ФРАЗА",
                style = TextStyle(color = accent, fontSize = 8.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(
                phrase,
                style = TextStyle(
                    color = Cream,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    fontSize = phraseSize.sp,
                ),
                maxLines = if (tall) 2 else 1,
            )
        }
    }
}
