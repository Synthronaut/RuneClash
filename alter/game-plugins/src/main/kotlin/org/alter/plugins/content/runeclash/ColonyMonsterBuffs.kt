package org.alter.plugins.content.runeclash

import org.alter.game.model.combat.NpcCombatDef
import java.util.Locale

/**
 * Computes and explains Day/Night and dynamic Weather combat modifiers for monsters/NPCs.
 * Shared between Alter's combat formulas, NPC aggro rules, and ColonyExamine cards.
 */
internal class ColonyMonsterBuffs(
    private val clock: ColonyClock,
    private val weather: ColonyWeather,
) {
    enum class Archetype {
        NOCTURNAL,
        STORM_ATTUNED,
        DIURNAL,
        PASSIVE,
    }

    data class BuffProfile(
        val archetype: Archetype,
        val atkMultiplier: Double,
        val dmgMultiplier: Double,
        val rangedPenalty: Boolean,
        val nocturnalAggro: Boolean,
        val activeLabels: List<String>,
        val ruleSummary: String,
    )

    private val nocturnalKeywords = listOf(
        "zombie", "skeleton", "ghost", "shade", "vampyre", "vampire", "spider", "bat",
        "scorpion", "dark wizard", "demon", "imp", "hellhound", "revenant", "ankou",
        "gargoyle", "werewolf", "shadow", "wraith", "mummy", "banshee", "ghoul",
        "dragon", "aberrant", "nechryael", "bloodveld",
    )

    private val stormKeywords = listOf(
        "wizard", "mage", "mage", "elemental", "waterfiend", "kraken", "dragon",
        "wyvern", "demon", "hydra", "dagannoth", "sea snake",
    )

    fun classify(name: String, combatLevel: Int, def: NpcCombatDef?): Archetype {
        if (combatLevel <= 0 && def == null) return Archetype.PASSIVE
        val lower = name.lowercase(Locale.ROOT)
        val speciesText = def?.species?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        if (speciesText.contains("undead") || speciesText.contains("demon") || speciesText.contains("draconic") ||
            nocturnalKeywords.any { lower.contains(it) }
        ) {
            return Archetype.NOCTURNAL
        }
        if (stormKeywords.any { lower.contains(it) }) {
            return Archetype.STORM_ATTUNED
        }
        return if (combatLevel > 0) Archetype.DIURNAL else Archetype.PASSIVE
    }

    fun evaluate(name: String, combatLevel: Int, def: NpcCombatDef?): BuffProfile {
        val arch = classify(name, combatLevel, def)
        if (arch == Archetype.PASSIVE) {
            return BuffProfile(
                archetype = arch,
                atkMultiplier = 1.0,
                dmgMultiplier = 1.0,
                rangedPenalty = false,
                nocturnalAggro = false,
                activeLabels = emptyList(),
                ruleSummary = "Non-combat NPC (unaffected by day/night or weather).",
            )
        }

        var atk = 1.0
        var dmg = 1.0
        val active = mutableListOf<String>()
        val isNight = clock.isNight()
        val phase = clock.phase()

        when (arch) {
            Archetype.NOCTURNAL -> {
                if (isNight) {
                    atk *= 1.20
                    dmg *= 1.20
                    active += "<col=8cb4ff>Night Empowered (+20% Atk/Dmg, Aggro)</col>"
                } else if (phase == "Day") {
                    atk *= 0.90
                    dmg *= 0.90
                    active += "<col=ffd382>Sunlight Weakened (-10% Atk/Dmg)</col>"
                }
            }
            Archetype.STORM_ATTUNED, Archetype.DIURNAL -> {
                if (isNight) {
                    atk *= 1.10
                    dmg *= 1.10
                    active += "<col=8cb4ff>Night Prowl (+10% Atk/Dmg)</col>"
                } else if (phase == "Day" && arch == Archetype.DIURNAL) {
                    atk *= 1.10
                    active += "<col=ffe680>Daylight Alert (+10% Atk)</col>"
                }
            }
            Archetype.PASSIVE -> Unit
        }

        var rangedPenalty = false
        val w = weather.current
        if (w == ColonyWeather.Type.STORM && (arch == Archetype.STORM_ATTUNED || name.contains("dragon", true))) {
            atk *= 1.15
            dmg *= 1.15
            active += "<col=9cd8ff>Storm Surge (+15% Atk/Dmg)</col>"
        } else if (w == ColonyWeather.Type.FOG && arch != Archetype.NOCTURNAL) {
            rangedPenalty = true
            active += "<col=b8b09c>Fog Mist (-10% Ranged Acc)</col>"
        } else if (w == ColonyWeather.Type.SNOW && arch == Archetype.DIURNAL && combatLevel < 50) {
            atk *= 0.95
            active += "<col=9cd8ff>Winter Chill (-5% Atk)</col>"
        }

        val rule = when (arch) {
            Archetype.NOCTURNAL -> "Nocturnal: +20% Atk/Dmg & aggressive at Night; -10% in bright Day."
            Archetype.STORM_ATTUNED -> "Storm-attuned: +15% Atk/Dmg in Storms; +10% Atk/Dmg at Night."
            Archetype.DIURNAL -> "Diurnal: +10% Atk in Day; +10% Atk/Dmg at Night; -10% Rng in Fog."
            Archetype.PASSIVE -> ""
        }

        return BuffProfile(
            archetype = arch,
            atkMultiplier = atk,
            dmgMultiplier = dmg,
            rangedPenalty = rangedPenalty,
            nocturnalAggro = isNight && arch == Archetype.NOCTURNAL,
            activeLabels = active,
            ruleSummary = rule,
        )
    }
}
