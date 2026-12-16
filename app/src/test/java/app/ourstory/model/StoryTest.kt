package app.ourstory.model

import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class StoryTest {
    private val now = ZonedDateTime.parse("2026-12-14T07:15:00+03:00[Europe/Moscow]")

    @Test fun daysFromStartIncludingLeapDayAndFutureGuard() {
        assertEquals(0L, StoryClock.daysTogether(RELATIONSHIP_START.minusDays(1)))
        assertEquals(0L, StoryClock.daysTogether(RELATIONSHIP_START))
        assertEquals(1L, StoryClock.daysTogether(LocalDate.of(2026, 10, 27)))
        assertEquals(49L, StoryClock.daysTogether(now.toLocalDate()))
        assertEquals(1L, StoryClock.daysTogether(LocalDate.of(2028, 3, 1)) -
            StoryClock.daysTogether(LocalDate.of(2028, 2, 29)))
    }

    @Test fun boundariesFollowLocalTimeAtAllIntervals() {
        val times = WordInterval.entries.map { it.nextBoundary(now).toLocalTime().toString() }
        assertEquals(listOf("07:30", "08:00", "09:00", "12:00", "12:00", "00:00"), times)
        assertEquals(now.toLocalDate().plusDays(1), WordInterval.DAY.nextBoundary(now).toLocalDate())
        assertEquals(WordInterval.HOUR.slot(now), WordInterval.HOUR.slot(now.plusMinutes(44)))
        assertEquals(WordInterval.HOUR.slot(now) + 1, WordInterval.HOUR.slot(now.plusMinutes(45)))
    }

    @Test fun nextBoundaryWorksAcrossDst() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2027, 3, 28, 0, 0, 0, 0, zone)
        assertEquals(23L, Duration.between(start, WordInterval.DAY.nextBoundary(start)).toHours())
        val before = start.withHour(1).withMinute(55)
        assertEquals(3, WordInterval.HOUR.nextBoundary(before).hour)
        val overlap = ZonedDateTime.of(2027, 10, 31, 2, 55, 0, 0, zone).withEarlierOffsetAtOverlap()
        val next = WordInterval.HOUR.nextBoundary(overlap)
        assertTrue(next.isAfter(overlap)); assertEquals(2, next.hour); assertEquals(0, next.minute)
    }

    @Test fun russianDayDeclensions() {
        assertEquals(listOf("дней", "день", "дня", "дней", "дней", "дней", "день", "дня", "дней"),
            listOf(0L, 1, 2, 5, 11, 12, 21, 104, 114).map(StoryClock::dayNoun))
    }

    @Test fun staysInSlotAndRotatesHourAfterHour() {
        val words = listOf(StoryWord("a", "Тепло"), StoryWord("b", "Звезда"))
        val hour = WordInterval.HOUR
        val pick = requireNotNull(StoryWords.choose(now, hour, words, null))
        assertEquals(pick, StoryWords.choose(now.plusMinutes(1), hour, words + StoryWord("c", "Вместе"), pick))
        assertNotEquals(pick.id, StoryWords.choose(now.plusHours(1), hour, words, pick)?.id)
        assertEquals(pick.id, StoryWords.choose(now.plusHours(2), hour, words, pick)?.id)
        assertEquals(pick.id, StoryWords.choose(now, WordInterval.DAY, words, pick)?.id)
        assertNull(StoryWords.choose(now, hour, emptyList(), pick))
    }
}
