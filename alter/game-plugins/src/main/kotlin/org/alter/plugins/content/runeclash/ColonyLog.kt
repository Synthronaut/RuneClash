package org.alter.plugins.content.runeclash

import org.alter.api.ext.message
import org.alter.game.model.entity.Player

/**
 * Color-coded narrative, colony, alert, death-note, and command feed writer
 * for Survival's multifunctional chat box. Uses CP1252-safe glyphs for OSRS fonts.
 */
internal class ColonyLog(private val observer: Player) {
    fun colony(text: String) = observer.message("<col=7ce88c>[Colony]</col> $text")

    fun narrative(text: String) = observer.message("<col=ffd382>[Chronicle]</col> $text")

    fun time(text: String) = observer.message("<col=9cd8ff>[Time]</col> $text")

    fun season(text: String) = observer.message("<col=ffe680>[Season]</col> $text")

    fun weather(text: String) = observer.message("<col=9cd8ff>[Weather]</col> $text")

    fun warn(text: String) = observer.message("<col=ff9d4d>[Alert]</col> $text")

    fun discovery(text: String) = observer.message("<col=ffe680>[Discovered]</col> $text")

    fun milestone(text: String) = observer.message("<col=ffe680>[Milestone]</col> $text")

    fun memorial(text: String) = observer.message("<col=ffd382>[Memorial]</col> $text")

    fun death(survivor: String, cause: String, clock: ColonyClock) =
        observer.message(
            "<col=ff5c5c>[Fallen]</col> <col=ffaaaa>$survivor</col> fell on Day ${clock.totalDay()} " +
                "(${clock.season()} ${clock.dayOfSeason()}, Yr ${clock.year()} at ${clock.timeText()}) - $cause."
        )

    fun note(text: String) = observer.message("<col=d8e0e5>[Journal]</col> $text")

    fun cmd(text: String) = observer.message("<col=d8e0e5>$text</col>")

    fun raw(text: String) = observer.message(text)
}
