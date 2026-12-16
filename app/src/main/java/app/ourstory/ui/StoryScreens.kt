package app.ourstory.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ourstory.R
import app.ourstory.model.MAX_WORD_LENGTH
import app.ourstory.model.RELATIONSHIP_START
import app.ourstory.model.StoryClock
import app.ourstory.model.StoryDay
import app.ourstory.model.StoryEffect
import app.ourstory.model.StorySettings
import app.ourstory.model.WordInterval
import app.ourstory.model.StoryWord
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CardShape = RoundedCornerShape(28.dp)
private enum class Page { HOME, ALBUM, SETTINGS }
private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val DateFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)

@Composable
fun OurStoryApp(viewModel: StoryViewModel) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val settings = (content as? StoryContent.Ready)?.story?.settings ?: StorySettings()
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    val goHome = { viewModel.clearProblem(); page = Page.HOME }
    BackHandler(enabled = page != Page.HOME, onBack = goHome)
    StoryTheme(settings.theme) {
        val background = Background
        val glow = Glow
        Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.radialGradient(listOf(glow, background),
                    center = Offset(0.82f * size.width, 0.06f * size.height), radius = size.width * 1.17f))
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                val narrow = Modifier.widthIn(max = 540.dp).fillMaxWidth()
                when (val state = content) {
                    is StoryContent.Ready -> when (page) {
                        Page.ALBUM -> AlbumScreen(state.story, busy, problem, goHome, viewModel, narrow)
                        Page.SETTINGS -> SettingsScreen(state.story, busy, problem, goHome, viewModel::changeSettings, narrow)
                        Page.HOME -> HomeScreen(state.story, { page = Page.ALBUM }, { page = Page.SETTINGS }, narrow)
                    }
                    StoryContent.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), strokeWidth = 2.dp)
                    StoryContent.Unavailable -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Не удалось открыть альбом", color = Cream, style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { viewModel.refreshClock(retry = true) }) { Text("Попробовать ещё раз") }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(story: StoryDay, openAlbum: () -> Unit, openSettings: () -> Unit, modifier: Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val entrance by animateFloatAsState(if (visible || !story.settings.motion) 1f else 0f, tween(620), label = "intro")
    Column(modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 22.dp)
        .graphicsLayer { val phase = if (story.settings.motion) entrance else 1f; alpha = 0.65f + 0.35f * phase; translationY = 8.dp.toPx() * (1f - phase) },
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeartBadge()
            Eyebrow("ДЛЯ НАС ДВОИХ", Modifier.weight(1f))
            IconButton(onClick = openSettings, modifier = Modifier.clip(CircleShape).border(1.dp, Border, CircleShape)) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = "Настройки", tint = Petal, modifier = Modifier.size(21.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Our Story", fontFamily = FontFamily.Serif, fontSize = 48.sp, lineHeight = 53.sp,
                color = Cream, letterSpacing = (-1.6).sp, modifier = Modifier.semantics { heading() })
            Text("История, которую мы пишем вдвоём", color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        DaysCard(story.daysTogether, story.settings)
        PhraseCard(story, openAlbum = openAlbum)
        if (story.currentWord != null) AlbumButton("Открыть альбом слов", onClick = openAlbum, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            Spacer(Modifier.width(20.dp).height(1.dp).background(Border))
            Text("Только для нас", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp))
            Spacer(Modifier.width(20.dp).height(1.dp).background(Border))
        }
    }
}

@Composable
private fun DaysCard(days: Long, settings: StorySettings) {
    BoxWithConstraints(Modifier.fillMaxWidth().clip(CardShape).background(
        Brush.linearGradient(listOf(Elevated, Surface, Background)),
    ).border(1.dp, Border, CardShape)) {
        if (maxWidth >= 245.dp && settings.effect != StoryEffect.NONE) {
            if (settings.effect == StoryEffect.PULSE) {
                val reveal = effectPhase(settings.motion)
                Icon(painterResource(R.drawable.ic_heart), contentDescription = null, tint = Petal.copy(alpha = .49f),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 23.dp).size(64.dp)
                        .graphicsLayer { scaleX = reveal; scaleY = reveal })
            } else Orbits(Modifier.matchParentSize(), settings.motion)
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 17.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Eyebrow("С НАШЕГО ПЕРВОГО ДНЯ")
            Crossfade(days, animationSpec = tween(520), label = "days counter") { animatedDays ->
                Text(animatedDays.toString(), fontFamily = FontFamily.Serif,
                    fontSize = (if (animatedDays < 10_000) 72 else 53).sp,
                    lineHeight = (if (animatedDays < 10_000) 76 else 61).sp,
                    letterSpacing = (-3).sp, color = Cream)
            }
            Text("${StoryClock.dayNoun(days)} вместе", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(7.dp))
            Text("С ${RELATIONSHIP_START.format(DateFormat)}", color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Orbits(modifier: Modifier, motion: Boolean) {
    val phase = effectPhase(motion)
    val accent = Petal
    Canvas(modifier) {
        val point = Offset(size.width * 0.82f, size.height * 0.55f)
        drawCircle(brush = Brush.radialGradient(listOf(Color(0x488E4E72), Color.Transparent),
            center = point, radius = size.height * .56f), radius = size.height * .56f, center = point)
        val orbitColor = accent.copy(alpha = .30f)
        val center = Offset(size.width * .86f, size.height * .69f)
        for (ratio in listOf(.28f, .40f, .53f)) {
            val r = size.height * ratio
            drawArc(orbitColor, 150f, 230f, false, topLeft = center - Offset(r, r), size = Size(2 * r, 2 * r),
                style = Stroke(width = .8.dp.toPx(), cap = StrokeCap.Round))
        }
        listOf(Triple(.78f, .45f, 6f), Triple(.91f, .32f, 4f), Triple(.91f, .72f, 8f), Triple(.69f, .70f, 3f)).forEach { (x, y, radius) ->
            val at = Offset(size.width * x, size.height * y)
            val r = radius.dp.toPx() * phase
            drawLine(accent.copy(alpha = (.75f * phase).coerceIn(0f, 1f)), at - Offset(r, 0f), at + Offset(r, 0f), 1.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accent.copy(alpha = (.75f * phase).coerceIn(0f, 1f)), at - Offset(0f, r), at + Offset(0f, r), 1.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun effectPhase(motion: Boolean): Float {
    if (!motion) return 1f
    val transition = rememberInfiniteTransition(label = "story decoration")
    val value by transition.animateFloat(.97f, 1.03f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Reverse), label = "breath")
    return value
}

@Composable
private fun PhraseCard(story: StoryDay, modifier: Modifier = Modifier, openAlbum: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(Surface).border(1.dp, Border, CardShape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(if (story.settings.interval == WordInterval.DAY) "ФРАЗА ДНЯ" else "НАША ФРАЗА")
        val word = story.currentWord
        if (word != null) {
            if (story.settings.motion) Crossfade(word.text, animationSpec = tween(520), label = "phrase") { PhraseText(it) }
            else PhraseText(word.text)
            if (story.words.size > 1) {
                val next = story.nextChange
                val whenText = if (next.toLocalDate() == story.date) "в ${next.format(TimeFormat)}"
                    else "${next.format(DateFormat)} в ${next.format(TimeFormat)}"
                Text("Следующая фраза — $whenText", color = Muted, fontSize = 12.sp)
            }
        } else {
            Text("Здесь будет ваша фраза", color = Cream, fontFamily = FontFamily.Serif, fontSize = 22.sp, lineHeight = 28.sp)
            Text("Добавьте слово или фразу, которую понимаете только вы двое.", color = Muted,
                style = MaterialTheme.typography.bodyMedium)
            if (openAlbum != null) AlbumButton("Добавить первое слово", openAlbum, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PhraseText(text: String) {
    Text("«$text»", color = Cream, fontFamily = FontFamily.Serif,
        fontStyle = FontStyle.Italic, fontSize = 25.sp, lineHeight = 34.sp)
}

@Composable
private fun AlbumScreen(story: StoryDay, busy: Boolean, problem: String?, goHome: () -> Unit,
    viewModel: StoryViewModel, modifier: Modifier,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var confirmId by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val canSave = !busy && draft.isNotBlank()
    val save: () -> Unit = {
        if (canSave) viewModel.add(draft) { draft = ""; focus.clearFocus(); keyboard?.hide() }
    }
    LazyColumn(modifier, contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("header") {
            Column {
                TextButton(onClick = goHome, contentPadding = PaddingValues(end = 14.dp)) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Главная")
                }
                Text("Наши слова", color = Cream, fontFamily = FontFamily.Serif, fontSize = 38.sp,
                    lineHeight = 44.sp, modifier = Modifier.semantics { heading() })
                Text("Маленькие фразы с большим смыслом", color = Muted, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp, bottom = 3.dp))
            }
        }
        item("new") {
            Column(Modifier.fillMaxWidth().clip(CardShape).background(Surface).border(1.dp, Border, CardShape).padding(16.dp)) {
                OutlinedTextField(value = draft, onValueChange = { value ->
                    if (value.length <= MAX_WORD_LENGTH) { draft = value; viewModel.clearProblem() }
                }, modifier = Modifier.fillMaxWidth(), label = { Text("Новое слово или фраза") },
                    shape = RoundedCornerShape(16.dp), isError = problem != null,
                    supportingText = {
                        Text(problem ?: "${draft.length} / $MAX_WORD_LENGTH", color = if (problem != null) MaterialTheme.colorScheme.error else Muted)
                    }, enabled = !busy, maxLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }))
                AlbumButton("Сохранить в альбом", save, Modifier.fillMaxWidth(), enabled = canSave)
            }
        }
        item("daily") { PhraseCard(story) }
        if (story.words.isNotEmpty()) item("label") {
            Eyebrow("СОХРАНЁННЫЕ ЗАПИСИ · ${story.words.size}", Modifier.padding(start = 3.dp, top = 6.dp).semantics { heading() })
        }
        items(story.words.asReversed(), key = { it.id }) { word ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Surface)
                .border(1.dp, Border, RoundedCornerShape(19.dp)).padding(start = 15.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(word.text, Modifier.weight(1f).padding(vertical = 9.dp), color = Cream, style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { viewModel.clearProblem(); confirmId = word.id }, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_delete), contentDescription = "Удалить: ${word.text}", tint = Petal)
                }
            }
        }
    }
    story.words.firstOrNull { it.id == confirmId }?.let { word ->
        AlertDialog(onDismissRequest = { if (!busy) { confirmId = null; viewModel.clearProblem() } },
            title = { Text("Удалить запись?") }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("«${word.text}»")
                    if (word.id == story.currentWord?.id) Text("Слово дня обновится.")
                    if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
                }
            }, confirmButton = {
                TextButton(enabled = !busy, onClick = { viewModel.delete(word.id) { confirmId = null } }) { Text("Удалить") }
            }, dismissButton = {
                TextButton(enabled = !busy, onClick = { confirmId = null; viewModel.clearProblem() }) { Text("Отмена") }
            })
    }
}

@Composable
private fun AlbumButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Petal, contentColor = TextOnPetal)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeartBadge() {
    Box(Modifier.size(33.dp).clip(CircleShape).background(Elevated)
        .border(1.dp, Border, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_heart), contentDescription = null, tint = Petal, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Petal, fontSize = 10.sp, lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 1.35.sp)
}
