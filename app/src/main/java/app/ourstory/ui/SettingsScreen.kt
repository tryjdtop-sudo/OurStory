package app.ourstory.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourstory.R
import app.ourstory.model.StoryDay
import app.ourstory.model.StoryEffect
import app.ourstory.model.StorySettings
import app.ourstory.model.StoryThemeId
import app.ourstory.model.WordInterval

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(story: StoryDay, busy: Boolean, problem: String?, goHome: () -> Unit,
    change: ((StorySettings) -> StorySettings) -> Unit, modifier: Modifier,
) {
    val settings = story.settings
    Column(modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            TextButton(onClick = goHome) {
                Icon(painterResource(R.drawable.ic_back), null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(5.dp))
                Text("Главная")
            }
            Text("Настройки", color = Cream, fontFamily = FontFamily.Serif, fontSize = 38.sp,
                lineHeight = 44.sp, modifier = Modifier.semantics { heading() })
            Text("Для приложения и виджета", color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
        SettingsCard("Цветовая тема") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                StoryThemeId.entries.forEach { theme ->
                    val preview = theme.palette()
                    FilterChip(selected = settings.theme == theme, enabled = !busy,
                        onClick = { change { it.copy(theme = theme) } }, label = { Text(theme.label) },
                        leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(preview.petal)) })
                }
            }
        }
        SettingsCard("Декор главного экрана") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                StoryEffect.entries.forEach { effect ->
                    FilterChip(selected = settings.effect == effect, enabled = !busy,
                        onClick = { change { it.copy(effect = effect) } }, label = { Text(effect.label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Анимация", color = Cream, fontWeight = FontWeight.Medium)
                    Text("Плавные переходы и мягкое движение декора", color = Muted, fontSize = 12.sp)
                }
                Switch(checked = settings.motion, enabled = !busy, onCheckedChange = { motion -> change { it.copy(motion = motion) } })
            }
        }
        SettingsCard("Когда менять фразу") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                WordInterval.entries.forEach { interval ->
                    FilterChip(selected = settings.interval == interval, enabled = !busy,
                        onClick = { change { it.copy(interval = interval) } }, label = { Text(interval.label) })
                }
            }
            Text("По времени телефона. Фразы идут по очереди. В фоне HyperOS может отложить обновление виджета.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Border, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = Cream, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        content()
    }
}
