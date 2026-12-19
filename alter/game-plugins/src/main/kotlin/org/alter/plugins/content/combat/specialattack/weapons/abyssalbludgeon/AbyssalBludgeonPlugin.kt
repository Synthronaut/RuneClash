package org.alter.plugins.content.combat.specialattack.weapons.abyssalbludgeon

import org.alter.api.Skills
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.AreaSound
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.plugins.content.combat.specialattack.SpecialAttacks

class AbyssalBludgeonPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        val SPECIAL_REQUIREMENT = 50

        SpecialAttacks.register("item.abyssal_bludgeon", SPECIAL_REQUIREMENT) {
            player.animate(id = 3299)
            player.graphic(id = 1284)

            world.spawn(AreaSound(tile = player.tile, id = 2715, radius = 10, volume = 1, delay = 10))
            world.spawn(AreaSound(tile = player.tile, id = 1930, radius = 10, volume = 1, delay = 30))

            val missingPrayer = (player.getSkills().getBaseLevel(Skills.PRAYER) - player.getSkills().getCurrentLevel(Skills.PRAYER)).coerceAtLeast(0)
            val dmgBonus = missingPrayer * 0.5 / 100.0
            val maxHit = MeleeCombatFormula.getMaxHit(player, target, specialAttackMultiplier = 1.0 + dmgBonus)
            val landHit = MeleeCombatFormula.getAccuracy(player, target) >= world.randomDouble()
            player.dealHit(target = target, maxHit = maxHit, landHit = landHit, delay = 1)
        }
    }
}
