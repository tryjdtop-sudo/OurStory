package app.ourstory.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.DataStore
import app.ourstory.model.StoryEffect
import app.ourstory.model.StoryThemeId
import app.ourstory.model.WordInterval
import app.ourstory.data.StoryRepository.AddResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoryRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val date = ZonedDateTime.parse("2026-12-14T07:20:00+03:00[Europe/Moscow]")

    @Test fun wordsAndPickSurviveClosingAndReopeningStorage() = runBlocking {
        val file = File(temp.newFolder(), "album.preferences_pb")
        val firstId = withRepository(file) { repo ->
            assertNull(repo.snapshot(date).currentWord)
            assertEquals(AddResult.SAVED, repo.add("  Наша\n звезда ✦  ", date))
            val first = requireNotNull(repo.snapshot(date).currentWord)
            assertEquals("Наша звезда ✦", first.text)
            assertEquals(AddResult.SAVED, repo.add("Вдвоём", date))
            assertEquals(first, repo.snapshot(date).currentWord)
            first.id
        }
        withRepository(file) { reopened ->
            assertEquals(firstId, reopened.observe(date).first().currentWord?.id)
            assertEquals(2, reopened.snapshot(date).words.size)
            assertTrue(reopened.delete(firstId, date))
            assertEquals("Вдвоём", reopened.snapshot(date).currentWord?.text)
        }
        withRepository(file) { reopened ->
            val day = reopened.snapshot(date)
            assertEquals(listOf("Вдвоём"), day.words.map { it.text })
            assertTrue(reopened.delete(day.words.single().id, date))
            assertFalse(reopened.delete(firstId, date))
            assertNull(reopened.snapshot(date).currentWord)
        }
        withRepository(file) { reopened -> assertTrue(reopened.snapshot(date).words.isEmpty()) }
    }

    @Test fun validatesAndKeepsConcurrentEdits() = runBlocking {
        withRepository(File(temp.newFolder(), "album.preferences_pb")) { repo ->
            assertEquals(AddResult.EMPTY, repo.add(" \t\n ", date))
            assertEquals(AddResult.TOO_LONG, repo.add("а".repeat(101), date))
            assertEquals(AddResult.SAVED, repo.add("Секрет", date))
            assertEquals(AddResult.DUPLICATE, repo.add(" секрет ", date))
            (1..10).map { n -> async { repo.add("Фраза $n", date) } }.awaitAll()
            val state = repo.observe(date).first()
            assertEquals(11, state.words.size)
            assertEquals("Секрет", state.currentWord?.text)
            assertNotEquals(state.currentWord, repo.snapshot(date.plusHours(1)).currentWord)
        }
    }

    @Test fun upgradesLegacyAlbumAndPersistsSettings() = runBlocking {
        val file = File(temp.newFolder(), "our_story.preferences_pb")
        withStore(file) { store ->
            store.edit {
                it[stringPreferencesKey("words_json")] = """[{"id":"a","text":"Маяк"},{"id":"b","text":"Дом"}]"""
                it[stringPreferencesKey("daily_date")] = "2026-12-07"
                it[stringPreferencesKey("daily_id")] = "b"
            }
        }
        withRepository(file) { repo ->
            val initial = repo.snapshot(date)
            assertEquals(listOf("a", "b"), initial.words.map { it.id })
            assertEquals("Дом", initial.currentWord?.text)
            assertEquals(WordInterval.HOUR, initial.settings.interval)
            repo.changeSettings(date) {
                it.copy(theme = StoryThemeId.MIDNIGHT, interval = WordInterval.HOURS_3,
                    motion = false, effect = StoryEffect.PULSE)
            }
            assertEquals("Дом", repo.snapshot(date).currentWord?.text)
        }
        withRepository(file) { repo ->
            val state = repo.snapshot(date)
            assertEquals(StoryThemeId.MIDNIGHT, state.settings.theme)
            assertEquals(WordInterval.HOURS_3, state.settings.interval)
            assertFalse(state.settings.motion)
            assertEquals(StoryEffect.PULSE, state.settings.effect)
            assertEquals(9, state.nextChange.hour)
            assertEquals("Маяк", repo.snapshot(state.nextChange).currentWord?.text)
        }
    }

    private suspend fun <T> withRepository(file: File, block: suspend (StoryRepository) -> T): T =
        withStore(file) { block(StoryRepository(it)) }

    private suspend fun <T> withStore(file: File, block: suspend (DataStore<Preferences>) -> T): T {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        return try {
            block(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
        } finally {
            job.cancelAndJoin()
        }
    }
}
