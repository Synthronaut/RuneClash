package org.alter.plugins.content.runeclash

import org.alter.api.ext.npc
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.combat.CombatClass
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.strategy.magic.CombatSpell

/**
 * Assigns authentic ranged and magic combat styles + spells on spawn to bestiary NPCs
 * in Survival Mode so mages and rangers fight at range instead of walking into melee.
 */
class ColonyNpcCombatPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                for (npc in world.npcs.entries) {
                    if (npc != null && npc.isSpawned()) applyStyle(npc)
                }
            }
            onGlobalNpcSpawn {
                applyStyle(npc)
            }
        }
    }

    private fun applyStyle(npc: org.alter.game.model.entity.Npc) {
        val profile = ColonyBestiaryLoader.combatProfiles[npc.id] ?: return
        val styles = profile.attackTypes
        val hasMelee = styles.any { it == "melee" || it == "crush" || it == "slash" || it == "stab" }
        val hasMagic = "magic" in styles
        val hasRanged = "ranged" in styles

        when {
            hasMagic && !hasMelee && !hasRanged -> {
                npc.combatClass = CombatClass.MAGIC
                npc.attr[Combat.CASTING_SPELL] = pickSpell(profile.maxHit, npc.def.combatLevel)
            }
            hasRanged && !hasMelee -> {
                npc.combatClass = CombatClass.RANGED
            }
        }
    }

    private fun pickSpell(maxHit: Int, combatLvl: Int): CombatSpell = when {
        maxHit >= 16 || combatLvl >= 120 -> CombatSpell.FIRE_WAVE
        maxHit >= 13 || combatLvl >= 75 -> CombatSpell.FIRE_BLAST
        maxHit >= 9 || combatLvl >= 40 -> CombatSpell.FIRE_BOLT
        else -> CombatSpell.FIRE_STRIKE
    }
}
