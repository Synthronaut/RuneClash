package org.alter.plugins.content.runeclash

import org.alter.game.model.ExamineEntityType
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Unified `/command` and `::command` router for Survival player utilities
 * and admin/testing commands inside the chat box.
 */
internal class ColonyCommands(
    private val world: World,
    private val clock: ColonyClock,
    private val weather: ColonyWeather,
    private val log: ColonyLog,
    private val examine: ColonyExamine,
    private val rosterProvider: () -> List<RosterEntry>,
    private val isPaused: () -> Boolean,
    private val onTogglePause: () -> Unit,
    private val onSave: () -> Unit,
    private val onHealAll: () -> Int,
    private val onWeatherChanged: () -> Unit = {},
    private val onGiveScroll: (Int) -> Boolean = { false },
    private val onGiveItem: (Int, Int) -> Boolean = { _, _ -> false },
    private val onTestDrop: (Int) -> Int = { 0 },
    private val onTestHit: (Int, String?) -> Boolean = { _, _ -> false },
    private val onTestPoison: (Int) -> Boolean = { false },
    private val onAdvanceDays: (Int) -> Unit = {},
    private val onHandoff: (targetName: String, slot1Based: Int, qty: Int?) -> Unit = { _, _, _ -> },
    private val onSwap: (targetName: String, mySlot1Based: Int, theirSlot1Based: Int) -> Unit = { _, _, _ -> },
    private val onSlayer: (subcmd: String?) -> Unit = {},
) {
    data class RosterEntry(
        val name: String,
        val hp: Int,
        val maxHp: Int,
        val task: String,
        val manual: Boolean,
        val x: Int,
        val z: Int,
        val weapon: String,
    )

    fun execute(caller: Player, rawInput: String): Boolean {
        val trimmed = rawInput.trim().removePrefix("/").removePrefix("::")
        if (trimmed.isEmpty()) return false
        val tokens = trimmed.split(Regex("\\s+"))
        val cmd = tokens[0].lowercase(Locale.ROOT)
        val args = tokens.drop(1)

        when (cmd) {
            "help", "commands" -> {
                log.raw("<col=ffd382>== Survival Commands ==</col>")
                log.cmd("<col=7ce88c>Player:</col> /help | /time | /weather | /roster | /save | /pause | /examine <item|npc|obj> <id>")
                log.cmd("<col=7ce88c>Party:</col>  /handoff <name> <slot> [qty] | /swap <name> <mySlot> <theirSlot> | /slayer [task|cancel]")
                log.cmd("<col=9cd8ff>Admin:</col>  /settime <HH:MM|dawn|day|dusk|night> | /setweather <type> | /addday <N> | /heal | /givescroll <prayer> | /testdrop <npcId> | /deathnote <name> <cause>")
            }

            "weather" -> {
                log.weather("Current: <col=ffd382>${weather.current.label}</col> | Next: ${weather.next.label} in <col=ffd382>${weather.etaText()}</col> (${clock.season()}).")
            }

            "setweather" -> {
                val rawType = args.firstOrNull()
                val parsed = rawType?.let { ColonyWeather.Type.parse(it) }
                if (parsed == null) {
                    log.warn("Usage: /setweather <clear|overcast|rain|storm|fog|snow>")
                    return true
                }
                weather.setWeather(parsed, clock.season())
                onWeatherChanged()
                log.weather("Weather set to <col=ffd382>${weather.current.label}</col> (Next: ${weather.next.label} in ${weather.etaText()}).")
            }

            "time" -> {
                val nextSeason = ColonyClock.SEASONS[(clock.seasonIndex() + 1) % ColonyClock.SEASONS.size]
                val daysLeft = ColonyClock.DAYS_PER_SEASON - clock.dayOfSeason() + 1
                val secs = (clock.ticksUntilTransition() * 0.6).roundToLong()
                val eta = if (secs >= 60) "${secs / 60}m ${secs % 60}s" else "${secs}s"
                val pauseTag = if (isPaused()) " <col=ff7a5c>[PAUSED]</col>" else ""
                log.time(
                    "${clock.summary()}$pauseTag | Next phase in <col=ffd382>$eta</col> | " +
                        "$daysLeft day(s) until <col=ffe680>$nextSeason</col>."
                )
            }

            "roster", "party" -> {
                log.raw("<col=ffd382>== Survivor Roster ==</col>")
                for (m in rosterProvider()) {
                    val mode = if (m.manual) "<col=ffd382>Hold</col>" else "<col=7ce88c>Auto</col>"
                    val hpCol = if (m.hp * 10 <= m.maxHp * 3) "ff7a5c" else "7ce88c"
                    log.cmd(
                        "<col=ffd382>${m.name}</col> <col=$hpCol>${m.hp}/${m.maxHp} HP</col> [$mode] " +
                            "| ${m.task} | ${m.weapon} (${m.x}, ${m.z})"
                    )
                }
            }

            "save" -> onSave()

            "pause" -> onTogglePause()

            "examine" -> {
                if (args.size < 2) {
                    log.warn("Usage: /examine <item|npc|obj> <id>")
                    return true
                }
                val kind = when (args[0].lowercase(Locale.ROOT)) {
                    "item", "i" -> ExamineEntityType.ITEM
                    "npc", "n", "mob" -> ExamineEntityType.NPC
                    "obj", "object", "loc", "o" -> ExamineEntityType.OBJECT
                    else -> {
                        log.warn("Unknown examine type '${args[0]}'. Use item, npc, or obj.")
                        return true
                    }
                }
                val id = args[1].toIntOrNull()
                if (id == null || id < 0) {
                    log.warn("Invalid id '${args[1]}'.")
                    return true
                }
                examine.handle(caller, id, kind)
            }

            "settime" -> {
                val arg = args.firstOrNull()?.lowercase(Locale.ROOT)
                val targetMin = when (arg) {
                    "dawn" -> 360
                    "day" -> 450
                    "noon" -> 720
                    "dusk" -> 990
                    "night" -> 1080
                    "midnight" -> 0
                    null -> null
                    else -> {
                        val m = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(arg)
                        if (m != null) {
                            val h = m.groupValues[1].toInt()
                            val min = m.groupValues[2].toInt()
                            if (h in 0..23 && min in 0..59) h * 60 + min else null
                        } else null
                    }
                }
                if (targetMin == null) {
                    log.warn("Usage: /settime <HH:MM|dawn|day|dusk|night>")
                    return true
                }
                clock.setMinute(targetMin)
                log.time("Clock set to ${clock.summary()}.")
            }

            "addday", "nextday" -> {
                val n = args.firstOrNull()?.toIntOrNull()?.coerceIn(1, 365) ?: 1
                val beforeSeason = clock.season()
                clock.addDays(n)
                onAdvanceDays(n)
                if (clock.season() != beforeSeason) {
                    val nextSeason = ColonyClock.SEASONS[(clock.seasonIndex() + 1) % ColonyClock.SEASONS.size]
                    log.season("${clock.season()} has arrived! (${clock.summary()}) - ${ColonyClock.DAYS_PER_SEASON} days until $nextSeason.")
                } else {
                    log.time("Advanced +$n day(s) to ${clock.summary()}.")
                }
            }

            "heal" -> {
                val count = onHealAll()
                log.colony("Restored $count survivor(s) to full Hitpoints.")
            }

            "givescroll" -> {
                val scrollId = when (args.firstOrNull()?.lowercase(Locale.ROOT)) {
                    "preserve", "torn" -> ColonyBestiaryLoader.SCROLL_PRESERVE
                    "piety", "chivalry", "book" -> ColonyBestiaryLoader.SCROLL_PIETY
                    "rigour", "dex", "dexterous" -> ColonyBestiaryLoader.SCROLL_RIGOUR
                    "augury", "arcane" -> ColonyBestiaryLoader.SCROLL_AUGURY
                    else -> null
                }
                if (scrollId == null) {
                    log.warn("Usage: /givescroll <preserve|piety|rigour|augury>")
                    return true
                }
                if (!onGiveScroll(scrollId)) {
                    log.warn("Active survivor's backpack is full.")
                }
            }

            "give" -> {
                val itemId = args.firstOrNull()?.toIntOrNull()
                val qty = args.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 10000) ?: 1
                if (itemId == null || itemId < 0) {
                    log.warn("Usage: /give <itemId> [qty]")
                    return true
                }
                if (!onGiveItem(itemId, qty)) {
                    log.warn("Could not add item #$itemId (backpack full or invalid id).")
                }
            }

            "testdrop" -> {
                val npcId = args.firstOrNull()?.toIntOrNull()
                if (npcId == null || npcId < 0) {
                    log.warn("Usage: /testdrop <npcId>")
                    return true
                }
                val count = onTestDrop(npcId)
                log.colony("Rolled $count ground drop(s) for NPC #$npcId.")
            }

            "deathnote" -> {
                if (args.isEmpty()) {
                    log.warn("Usage: /deathnote <name> <cause>")
                    return true
                }
                val name = args[0]
                val cause = if (args.size > 1) args.drop(1).joinToString(" ").replace('_', ' ') else "Slain in the wilds"
                log.death(name, cause, clock)
            }

            "testhit" -> {
                val dmg = args.firstOrNull()?.toIntOrNull()?.coerceIn(1, 999) ?: 10
                val src = args.getOrNull(1)?.replace('_', ' ')
                if (!onTestHit(dmg, src)) {
                    log.warn("No active survivor to hit.")
                }
            }

            "testpoison" -> {
                val dmg = args.firstOrNull()?.toIntOrNull()?.coerceIn(1, 20) ?: 6
                if (!onTestPoison(dmg)) {
                    log.warn("No active survivor to poison.")
                }
            }

            "handoff", "giveitem" -> {
                val targetName = args.getOrNull(0)
                val slot = args.getOrNull(1)?.toIntOrNull()
                val qty = args.getOrNull(2)?.toIntOrNull()
                if (targetName == null || slot == null || slot !in 1..28) {
                    log.warn("Usage: /handoff <survivor> <slot 1-28> [qty]")
                    return true
                }
                if (args.size >= 3 && (qty == null || qty <= 0)) {
                    log.warn("Quantity must be a positive integer.")
                    return true
                }
                onHandoff(targetName, slot, qty)
            }

            "swap" -> {
                val targetName = args.getOrNull(0)
                val mySlot = args.getOrNull(1)?.toIntOrNull()
                val theirSlot = args.getOrNull(2)?.toIntOrNull()
                if (targetName == null || mySlot == null || theirSlot == null || mySlot !in 1..28 || theirSlot !in 1..28) {
                    log.warn("Usage: /swap <survivor> <mySlot 1-28> <theirSlot 1-28>")
                    return true
                }
                onSwap(targetName, mySlot, theirSlot)
            }

            "slayer" -> {
                onSlayer(args.firstOrNull()?.lowercase(Locale.ROOT))
            }

            else -> {
                log.warn("Unknown command '/$cmd'. Type <col=ffd382>/help</col> for available commands.")
            }
        }
        return true
    }
}
