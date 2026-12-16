package app.ourstory.model

import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

val RELATIONSHIP_START: LocalDate = LocalDate.of(2026, 10, 26)
const val MAX_WORD_LENGTH = 100

object StoryClock {
    fun daysTogether(today: LocalDate): Long =
        ChronoUnit.DAYS.between(RELATIONSHIP_START, today).coerceAtLeast(0L)

    fun nextDay(now: ZonedDateTime): ZonedDateTime =
        now.toLocalDate().plusDays(1).atStartOfDay(now.zone)

    fun dayNoun(days: Long): String = when {
        days % 100 in 11L..14L -> "дней"
        days % 10 == 1L -> "день"
        days % 10 in 2L..4L -> "дня"
        else -> "дней"
    }
}

data class StoryWord(val id: String, val text: String)
internal data class TimedPick(val slot: Long, val interval: WordInterval, val id: String)
internal data class StoryData(val words: List<StoryWord>, val pick: TimedPick?, val settings: StorySettings)

internal data class StoryDay(
    val date: LocalDate,
    val daysTogether: Long,
    val words: List<StoryWord>,
    val currentWord: StoryWord?,
    val settings: StorySettings,
    val nextChange: ZonedDateTime,
)

internal object StoryWords {
    fun choose(now: ZonedDateTime, interval: WordInterval, words: List<StoryWord>, previous: TimedPick?): TimedPick? {
        if (words.isEmpty()) return null
        val slot = interval.slot(now)
        val previousIndex = previous?.let { pick -> words.indexOfFirst { it.id == pick.id } } ?: -1
        if (previous != null && previousIndex >= 0) {
            // Preserve the currently shown word when switching intervals. A repeated or skipped
            // civil-time slot is handled without rapidly advancing through the album.
            if (previous.interval != interval) return TimedPick(slot, interval, previous.id)
            if (previous.slot == slot) return previous
            val gap = slot - previous.slot
            if (gap > 0) {
                val position = ((previousIndex + gap % words.size) % words.size).toInt()
                return TimedPick(slot, interval, words[position].id)
            }
        }
        val index = Math.floorMod(slot, words.size.toLong()).toInt()
        return TimedPick(slot, interval, words[index].id)
    }
}

internal fun StoryData.asDay(now: ZonedDateTime): StoryDay {
    val date = now.toLocalDate()
    val activeId = StoryWords.choose(now, settings.interval, words, pick)?.id
    return StoryDay(date, StoryClock.daysTogether(date), words, words.firstOrNull { it.id == activeId },
        settings, settings.interval.nextBoundary(now))
}
