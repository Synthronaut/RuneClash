package org.alter.plugins.content.runeclash

/**
 * Self-contained campaign clock and 4-season calendar (6,000 ticks = 1 real-time hour/day).
 * Day starts at 06:00 (30m day from 06:00–17:59, 30m night from 18:00–05:59).
 */
class ColonyClock(var ticks: Long = START_TICKS) {
    companion object {
        const val TICKS_PER_DAY = 6000L
        const val DAY_TICKS = 3000L
        const val DAYS_PER_SEASON = 15
        val SEASONS = listOf("Spring", "Summer", "Autumn", "Winter")
        const val START_TICKS = 125L // 06:30 on Day 1 (dawn has just begun)
    }

    fun advance() {
        ticks++
    }

    fun tickOfDay(): Long = ((ticks % TICKS_PER_DAY) + TICKS_PER_DAY) % TICKS_PER_DAY

    fun minuteOfDay(): Int = ((360L + (tickOfDay() * 1440L) / TICKS_PER_DAY) % 1440L).toInt()

    fun totalDay(): Int = (maxOf(0L, ticks) / TICKS_PER_DAY).toInt() + 1

    fun seasonIndex(): Int = ((totalDay() - 1) % (DAYS_PER_SEASON * SEASONS.size)) / DAYS_PER_SEASON

    fun season(): String = SEASONS[seasonIndex()]

    fun dayOfSeason(): Int = ((totalDay() - 1) % DAYS_PER_SEASON) + 1

    fun year(): Int = ((totalDay() - 1) / (DAYS_PER_SEASON * SEASONS.size)) + 1

    fun phase(): String {
        val tod = tickOfDay()
        return when {
            tod < 375L -> "Dawn"   // 06:00–07:29
            tod < 2625L -> "Day"   // 07:30–16:29
            tod < 3000L -> "Dusk"  // 16:30–17:59
            else -> "Night"        // 18:00–05:59
        }
    }

    fun isNight(): Boolean = tickOfDay() >= DAY_TICKS

    fun isDay(): Boolean = !isNight()

    fun ticksUntilTransition(): Long {
        val tod = tickOfDay()
        return when {
            tod < 375L -> 375L - tod
            tod < 2625L -> 2625L - tod
            tod < 3000L -> 3000L - tod
            else -> TICKS_PER_DAY - tod
        }
    }

    fun setMinute(targetMinute: Int) {
        val m = ((targetMinute % 1440) + 1440) % 1440
        val sinceDawn = (m - 360 + 1440) % 1440
        val targetTick = (sinceDawn.toLong() * TICKS_PER_DAY) / 1440L
        val dayIndex = maxOf(0L, ticks) / TICKS_PER_DAY
        ticks = dayIndex * TICKS_PER_DAY + targetTick
    }

    fun addDays(days: Int) {
        ticks = maxOf(0L, ticks + days.toLong() * TICKS_PER_DAY)
    }

    fun timeText(): String {
        val m = minuteOfDay()
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun summary(): String =
        "Day ${totalDay()} - ${season()} ${dayOfSeason()}, Yr ${year()} - ${timeText()} ${phase()}"

    fun snapshot(): String =
        "${ticks},${minuteOfDay()},${totalDay()},${season()},${dayOfSeason()},${year()},${phase()}"
}
