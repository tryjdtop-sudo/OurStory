package app.ourstory.model

import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.min

// Codes are storage contracts; labels may change without discarding preferences.
internal enum class StoryThemeId(val code: String, val label: String) {
    MERLOT("merlot", "Бордо"), PLUM("plum", "Слива"), MIDNIGHT("midnight", "Сумерки");
}

internal enum class StoryEffect(val code: String, val label: String) {
    STARS("stars", "Искры"), PULSE("pulse", "Сердце"), NONE("none", "Без декора");
}

internal enum class WordInterval(val code: String, val label: String, val minutes: Int) {
    HALF_HOUR("30m", "30 мин", 30), HOUR("1h", "1 час", 60), HOURS_3("3h", "3 часа", 180),
    HOURS_6("6h", "6 часов", 360), HOURS_12("12h", "12 часов", 720), DAY("1d", "Раз в день", 1440);

    /** Local civil-time slot: hours start at :00, and half-hour mode also ticks at :30. */
    fun slot(now: ZonedDateTime): Long = now.toLocalDate().toEpochDay() * (1440 / minutes) +
        (now.hour * 60 + now.minute) / minutes

    /** An offset change can skip or repeat a wall-clock hour; use the next real boundary. */
    fun nextBoundary(now: ZonedDateTime): ZonedDateTime {
        if (this == DAY) return StoryClock.nextDay(now)
        val minute = now.hour * 60 + now.minute
        val next = now.toLocalDateTime().withSecond(0).withNano(0).plusMinutes((minutes - minute % minutes).toLong())
        val candidate = ZonedDateTime.ofLocal(next, now.zone, now.offset)
        val transition = now.zone.rules.nextTransition(now.toInstant())?.instant
        val nextInstant = transition?.let { min(it.toEpochMilli(), candidate.toInstant().toEpochMilli()) }
            ?: candidate.toInstant().toEpochMilli()
        return java.time.Instant.ofEpochMilli(nextInstant).atZone(now.zone)
    }
}

internal data class StorySettings(
    val theme: StoryThemeId = StoryThemeId.MERLOT,
    val effect: StoryEffect = StoryEffect.STARS,
    val motion: Boolean = true,
    val interval: WordInterval = WordInterval.HOUR,
)

internal fun tickDelay(now: ZonedDateTime): Long = Duration.between(now, WordInterval.HALF_HOUR.nextBoundary(now))
    .toMillis().coerceIn(1L, 15_000L)
