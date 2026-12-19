package org.alter.plugins.content.combat.specialattack.weapons.abyssaldagger

import kotlin.math.roundToInt
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.AreaSound
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.plugins.content.combat.specialattack.SpecialAttacks

class AbyssalDaggerPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        // Standard Abyssal dagger variants (25% in rev 228 Enum 906, 0.85x dmg per hit).
        val standardIds = listOf(13265, 13267, 13269, 13271)
        SpecialAttacks.registerAll(standardIds, energy = 25) {
            player.animate(id = 3300)
            player.graphic(id = 1283)
            world.spawn(AreaSound(tile = player.tile, id = 2537, radius = 10, volume = 1))

            val accuracy = MeleeCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.25)
            val landHit = accuracy >= world.randomDouble()
            for (i in 0 until 2) {
                val maxHit = MeleeCombatFormula.getMaxHit(player, target) * 0.85
                player.dealHit(target = target, maxHit = maxHit.roundToInt(), landHit = landHit, delay = 1)
            }
        }

        // Bounty Hunter variants (35% in rev 228 Enum 906, 0.95x dmg per hit).
        val bhIds = listOf(27861, 27863, 27865, 27867)
        SpecialAttacks.registerAll(bhIds, energy = 35) {
            player.animate(id = 3300)
            player.graphic(id = 1283)
            world.spawn(AreaSound(tile = player.tile, id = 2537, radius = 10, volume = 1))

            val accuracy = MeleeCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.25)
            val landHit = accuracy >= world.randomDouble()
            for (i in 0 until 2) {
                val maxHit = MeleeCombatFormula.getMaxHit(player, target) * 0.95
                player.dealHit(target = target, maxHit = maxHit.roundToInt(), landHit = landHit, delay = 1)
            }
        }
    }
}
