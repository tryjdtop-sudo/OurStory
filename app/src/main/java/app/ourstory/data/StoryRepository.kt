package app.ourstory.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.ourstory.model.MAX_WORD_LENGTH
import app.ourstory.model.StoryData
import app.ourstory.model.StoryDay
import app.ourstory.model.StoryEffect
import app.ourstory.model.StorySettings
import app.ourstory.model.StoryThemeId
import app.ourstory.model.StoryWord
import app.ourstory.model.StoryWords
import app.ourstory.model.TimedPick
import app.ourstory.model.WordInterval
import app.ourstory.model.asDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

// A single DataStore transaction commits the list, preferences, and the selected word.
internal class StoryRepository(private val store: DataStore<Preferences>) {
    enum class AddResult { SAVED, EMPTY, TOO_LONG, DUPLICATE }

    fun observe(now: ZonedDateTime): Flow<StoryDay> = store.data
        .map { decode(it).asDay(now) }
        .distinctUntilChanged()

    suspend fun snapshot(now: ZonedDateTime): StoryDay = store.edit { prefs ->
        val data = decode(prefs)
        writePick(prefs, StoryWords.choose(now, data.settings.interval, data.words, data.pick))
    }.let { decode(it).asDay(now) }

    suspend fun changeSettings(now: ZonedDateTime, transform: (StorySettings) -> StorySettings) {
        store.edit { prefs ->
            val data = decode(prefs)
            val settings = transform(data.settings)
            val current = StoryWords.choose(now, data.settings.interval, data.words, data.pick)
            prefs[THEME] = settings.theme.code
            prefs[EFFECT] = settings.effect.code
            prefs[MOTION] = settings.motion
            prefs[INTERVAL] = settings.interval.code
            writePick(prefs, StoryWords.choose(now, settings.interval, data.words, current))
        }
    }

    suspend fun add(text: String, now: ZonedDateTime): AddResult {
        val clean = text.trim().replace(Whitespace, " ")
        if (clean.isBlank()) return AddResult.EMPTY
        if (clean.length > MAX_WORD_LENGTH) return AddResult.TOO_LONG
        var result = AddResult.DUPLICATE
        store.edit { prefs ->
            val data = decode(prefs)
            if (data.words.none { it.text.equals(clean, ignoreCase = true) }) {
                val words = data.words + StoryWord(UUID.randomUUID().toString(), clean)
                val current = StoryWords.choose(now, data.settings.interval, data.words, data.pick)
                prefs[WORDS] = encode(words)
                writePick(prefs, StoryWords.choose(now, data.settings.interval, words, current))
                result = AddResult.SAVED
            }
        }
        return result
    }

    suspend fun delete(id: String, now: ZonedDateTime): Boolean {
        var removed = false
        store.edit { prefs ->
            val data = decode(prefs)
            val remaining = data.words.filterNot { it.id == id }
            if (remaining.size != data.words.size) {
                val current = StoryWords.choose(now, data.settings.interval, data.words, data.pick)
                prefs[WORDS] = encode(remaining)
                writePick(prefs, StoryWords.choose(now, data.settings.interval, remaining, current))
                removed = true
            }
        }
        return removed
    }

    private fun decode(prefs: Preferences): StoryData {
        val words = prefs[WORDS]?.let { raw ->
            val json = JSONArray(raw)
            List(json.length()) { index ->
                json.getJSONObject(index).let { StoryWord(it.getString("id"), it.getString("text")) }
            }
        }.orEmpty()
        val settings = StorySettings(
            theme = StoryThemeId.entries.firstOrNull { it.code == prefs[THEME] } ?: StorySettings().theme,
            effect = StoryEffect.entries.firstOrNull { it.code == prefs[EFFECT] } ?: StorySettings().effect,
            motion = prefs[MOTION] ?: StorySettings().motion,
            interval = WordInterval.entries.firstOrNull { it.code == prefs[INTERVAL] } ?: StorySettings().interval,
        )
        val id = prefs[PICK_ID]
        val slot = prefs[PICK_SLOT]
        val interval = WordInterval.entries.firstOrNull { it.code == prefs[PICK_INTERVAL] }
        // 1.0 stored only a date and ID: keep both the phrases and the last selected phrase.
        val migratedSlot = if (slot == null) prefs[LEGACY_DATE]?.let {
            try { LocalDate.parse(it).toEpochDay() } catch (_: DateTimeParseException) { null }
        } else null
        val pick = when {
            id != null && slot != null && interval != null -> TimedPick(slot, interval, id)
            id != null && migratedSlot != null -> TimedPick(migratedSlot, WordInterval.DAY, id)
            else -> null
        }
        return StoryData(words, pick, settings)
    }

    private fun encode(words: List<StoryWord>): String = JSONArray().apply {
        words.forEach { word -> put(JSONObject().put("id", word.id).put("text", word.text)) }
    }.toString()

    private fun writePick(prefs: MutablePreferences, pick: TimedPick?) {
        prefs.remove(LEGACY_DATE)
        if (pick == null) {
            prefs.remove(PICK_SLOT)
            prefs.remove(PICK_INTERVAL)
            prefs.remove(PICK_ID)
        } else {
            prefs[PICK_SLOT] = pick.slot
            prefs[PICK_INTERVAL] = pick.interval.code
            prefs[PICK_ID] = pick.id
        }
    }

    private companion object {
        val WORDS = stringPreferencesKey("words_json")
        val LEGACY_DATE = stringPreferencesKey("daily_date")
        val PICK_SLOT = longPreferencesKey("pick_slot")
        val PICK_INTERVAL = stringPreferencesKey("pick_interval")
        val PICK_ID = stringPreferencesKey("daily_id")
        val THEME = stringPreferencesKey("design_theme")
        val EFFECT = stringPreferencesKey("design_effect")
        val MOTION = booleanPreferencesKey("design_motion")
        val INTERVAL = stringPreferencesKey("rotation_interval")
        val Whitespace = Regex("[\\s\\p{Z}]+")
    }
}
