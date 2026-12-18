package org.alter.plugins.content.runeclash

import java.util.Locale
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Deterministic seasonal weather simulation synced to ColonyClock (pauses with Space).
 * Drives server combat/visibility modifiers, chat forecasts, and 3D scene visuals.
 */
internal class ColonyWeather(seedValue: Long = 20261218L) {
    enum class Type(val label: String) {
        CLEAR("Clear"),
        OVERCAST("Overcast"),
        RAIN("Rain"),
        STORM("Storm"),
        FOG("Fog"),
        SNOW("Snow"),
        ;

        companion object {
            fun parse(raw: String): Type? =
                entries.firstOrNull {
                    it.name.equals(raw.trim(), true) || it.label.equals(raw.trim(), true)
                }
        }
    }

    private val rng = Random(seedValue)
    var current: Type = Type.CLEAR
        private set
    var next: Type = Type.OVERCAST
        private set
    var remainingTicks: Long = 900L
        private set

    init {
        next = rollFor("Spring", exclude = current)
    }

    /** Advances 1 tick. Returns the new weather Type if a transition occurred, else null. */
    fun advance(season: String): Type? {
        if (remainingTicks > 0L) remainingTicks--
        if (remainingTicks > 0L) return null
        current = next
        next = rollFor(season, exclude = current)
        remainingTicks = rng.nextLong(750L, 1401L)
        return current
    }

    fun setWeather(type: Type, season: String) {
        current = type
        next = rollFor(season, exclude = current)
        remainingTicks = rng.nextLong(750L, 1401L)
    }

    fun etaText(): String {
        val secs = (remainingTicks * 0.6).roundToLong().coerceAtLeast(0L)
        return if (secs >= 60L) "${secs / 60L}m ${secs % 60L}s" else "${secs}s"
    }

    fun summary(): String = "${current.label} (Next: ${next.label} in ${etaText()})"

    fun snapshot(): String = "${current.label},${next.label},$remainingTicks"

    fun exportState(): String = "${current.name},${next.name},$remainingTicks"

    fun restoreState(raw: String?, season: String) {
        if (raw.isNullOrBlank()) return
        val parts = raw.split(",")
        if (parts.size >= 3) {
            current = Type.parse(parts[0]) ?: Type.CLEAR
            next = Type.parse(parts[1]) ?: rollFor(season, current)
            remainingTicks = parts[2].toLongOrNull()?.coerceIn(50L, 3000L) ?: 900L
        }
    }

    private fun rollFor(season: String, exclude: Type): Type {
        val weights = when (season.lowercase(Locale.ROOT)) {
            "summer" -> listOf(Type.CLEAR to 50, Type.OVERCAST to 20, Type.STORM to 15, Type.RAIN to 10, Type.FOG to 5)
            "autumn" -> listOf(Type.OVERCAST to 30, Type.RAIN to 25, Type.FOG to 25, Type.CLEAR to 15, Type.STORM to 5)
            "winter" -> listOf(Type.SNOW to 42, Type.OVERCAST to 24, Type.FOG to 16, Type.CLEAR to 10, Type.STORM to 8)
            else -> listOf(Type.CLEAR to 40, Type.RAIN to 30, Type.OVERCAST to 20, Type.FOG to 5, Type.STORM to 5)
        }.filter { it.first != exclude }
        val total = weights.sumOf { it.second }
        var roll = rng.nextInt(total)
        for ((type, weight) in weights) {
            roll -= weight
            if (roll < 0) return type
        }
        return weights.first().first
    }
}
