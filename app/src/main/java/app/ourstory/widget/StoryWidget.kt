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
import app.ourstory.model.StoryEffect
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

@Composable
internal fun StoryWidgetContent(story: StoryDay) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= 220.dp
    val tall = LocalSize.current.height >= 150.dp
    val noun = StoryClock.dayNoun(story.daysTogether).uppercase()
    val phrase = story.currentWord?.text ?: context.getString(R.string.widget_empty)
    val palette = when (story.settings.theme) {
        StoryThemeId.MERLOT -> Triple(R.drawable.widget_merlot, Color(0xFFE7B4C4), Color(0xFFFFF3F0))
        StoryThemeId.PLUM -> Triple(R.drawable.widget_plum, Color(0xFFDCC5EA), Color(0xFFFFF5FF))
        StoryThemeId.MIDNIGHT -> Triple(R.drawable.widget_midnight, Color(0xFFBFD7E8), Color(0xFFF2F7FF))
    }
    val accent = ColorProvider(palette.second)
    val foreground = ColorProvider(palette.third)
    val horizontal = if (wide) 19.dp else 13.dp
    val vertical = if (tall) 12.dp else 8.dp
    val numberSize = when { tall -> 47; wide -> 38; else -> 31 }
    val phraseSize = when { tall -> 18; wide -> 13; else -> 10 }

    Box(
        GlanceModifier.fillMaxSize()
            .background(ImageProvider(palette.first))
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = horizontal, vertical = vertical),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(
                        context.getString(R.string.widget_verse),
                        style = TextStyle(
                            color = foreground,
                            fontSize = if (wide) 14.sp else 11.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 2,
                    )
                    Text(
                        context.getString(R.string.widget_verse_reference),
                        style = TextStyle(
                            color = accent,
                            fontSize = if (wide) 10.sp else 8.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.width(if (wide) 8.dp else 4.dp))
                when (story.settings.effect) {
                    StoryEffect.STARS -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("✧", style = TextStyle(color = accent, fontSize = 17.sp))
                        Spacer(GlanceModifier.width(3.dp))
                        Text("✦", style = TextStyle(color = accent, fontSize = 22.sp))
                        Spacer(GlanceModifier.width(3.dp))
                        Text("✧", style = TextStyle(color = accent, fontSize = 17.sp))
                    }
                    StoryEffect.PULSE -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("♡", style = TextStyle(
                            color = accent, fontSize = 19.sp, fontFamily = FontFamily.SansSerif
                        ))
                        Spacer(GlanceModifier.width(3.dp))
                        // U+FE0E forces a text glyph, avoiding the platform's red emoji heart.
                        Text("♥︎", style = TextStyle(
                            color = accent, fontSize = 25.sp, fontFamily = FontFamily.SansSerif
                        ))
                        Spacer(GlanceModifier.width(3.dp))
                        Text("♡", style = TextStyle(
                            color = accent, fontSize = 19.sp, fontFamily = FontFamily.SansSerif
                        ))
                    }
                    StoryEffect.NONE -> Unit
                }
            }

            Spacer(GlanceModifier.height(if (tall) 4.dp else 1.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    story.daysTogether.toString(),
                    style = TextStyle(
                        color = foreground,
                        fontSize = numberSize.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(10.dp))
                Column(GlanceModifier.padding(bottom = if (tall) 7.dp else 4.dp)) {
                    Text(noun, style = TextStyle(color = accent, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold), maxLines = 1)
                    Text("вместе", style = TextStyle(color = foreground, fontSize = 11.sp), maxLines = 1)
                }
            }

            Spacer(GlanceModifier.height(if (tall) 7.dp else 4.dp))
            Box(
                GlanceModifier.fillMaxWidth().height(1.dp).background(
                    ColorProvider(palette.second.copy(alpha = 0.34f))
                )
            ) {}
            Spacer(GlanceModifier.height(if (tall) 7.dp else 4.dp))

            Text(
                if (story.settings.interval == WordInterval.DAY) "СЕГОДНЯ" else "НАША ФРАЗА",
                style = TextStyle(color = accent, fontSize = 8.sp,
                    fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(
                phrase,
                style = TextStyle(
                    color = foreground,
                    fontWeight = FontWeight.Normal,
                    fontFamily = FontFamily.Serif,
                    fontSize = phraseSize.sp,
                ),
                maxLines = if (tall) 2 else 1,
            )
        }
    }
}
