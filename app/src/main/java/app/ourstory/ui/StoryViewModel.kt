package app.ourstory.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ourstory.data.StoryRepository.AddResult
import app.ourstory.model.StoryDay
import app.ourstory.model.StorySettings
import app.ourstory.model.tickDelay
import app.ourstory.storyApp
import app.ourstory.widget.WidgetRefresh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal sealed interface StoryContent {
    data object Loading : StoryContent
    data object Unavailable : StoryContent
    data class Ready(val story: StoryDay) : StoryContent
}

class StoryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repository = app.storyApp.repository
    private data class Refresh(val time: ZonedDateTime = ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES), val retry: Long = 0)
    private val clock = MutableStateFlow(Refresh())
    private val _busy = MutableStateFlow(false)
    internal val busy = _busy.asStateFlow()
    private val _problem = MutableStateFlow<String?>(null)
    internal val problem = _problem.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val content = clock.flatMapLatest { tick ->
        repository.observe(tick.time)
            .map<StoryDay, StoryContent> { StoryContent.Ready(it) }
            .onStart { repository.snapshot(tick.time) }
            .catch { emit(StoryContent.Unavailable) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoryContent.Loading)

    fun refreshClock(retry: Boolean = false) {
        val old = clock.value
        clock.value = Refresh(ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES), old.retry + if (retry) 1 else 0)
    }

    suspend fun followClock() {
        while (true) {
            refreshClock()
            delay(tickDelay(ZonedDateTime.now()))
        }
    }

    internal fun clearProblem() { _problem.value = null }

    internal fun add(text: String, onSaved: () -> Unit) = edit {
        when (repository.add(text, ZonedDateTime.now())) {
            AddResult.SAVED -> { onSaved(); refreshWidgets() }
            AddResult.EMPTY -> _problem.value = "Введите слово или фразу."
            AddResult.TOO_LONG -> _problem.value = "Сократите запись до 100 символов."
            AddResult.DUPLICATE -> _problem.value = "Такая запись уже есть в альбоме."
        }
    }

    internal fun delete(id: String, onDeleted: () -> Unit) = edit {
        val removed = repository.delete(id, ZonedDateTime.now())
        onDeleted()
        if (removed) refreshWidgets()
    }

    internal fun changeSettings(transform: (StorySettings) -> StorySettings) = edit {
        repository.changeSettings(ZonedDateTime.now(), transform)
        refreshWidgets()
    }

    private fun refreshWidgets() {
        refreshClock()
        WidgetRefresh.afterEdit(app)
    }

    private fun edit(block: suspend () -> Unit) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        _problem.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _problem.value = "Не удалось сохранить изменение. Попробуйте ещё раз."
            } finally {
                _busy.value = false
            }
        }
    }
}
