package org.alter.plugins.content.combat.specialattack

import dev.openrune.cache.CacheManager
import org.alter.api.EquipmentType
import org.alter.api.ext.getEquipment
import org.alter.game.model.World
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.plugins.content.interfaces.attack.AttackTab
import org.alter.rscm.RSCM.getRSCM

/**
 * Authoritative registry of special attack weapons, aligned 1:1 with rev 228 Enum 906.
 *
 * @author Tom <rspsmods@gmail.com>
 */
object SpecialAttacks {

    val attacks = mutableMapOf<Int, SpecialAttack>()

    fun cacheEnergyPercent(itemId: Int): Int? =
        (CacheManager.getEnum(906).values[itemId] as? Int)?.div(10)

    fun hasSpecial(itemId: Int): Boolean = attacks.containsKey(itemId)

    fun energyCost(itemId: Int): Int = attacks[itemId]?.energyRequired ?: 0

    fun hasEnoughEnergy(player: Player, itemId: Int): Boolean {
        val special = attacks[itemId] ?: return false
        return AttackTab.getEnergy(player) >= special.energyRequired
    }

    fun register(
        item: String,
        energy: Int,
        executeInstantly: Boolean = false,
        attack: CombatContext.() -> Unit,
    ) {
        register(
            getRSCM(item),
            energy,
            executeInstantly,
            attack,
        )
    }

    fun register(
        item: Int,
        energy: Int,
        executeInstantly: Boolean = false,
        attack: CombatContext.() -> Unit,
    ) {
        attacks[item] = SpecialAttack(energy, executeInstantly, attack)
    }

    /**
     * Registers every item ID in [ids], reading each item's exact energy % from rev 228 Enum 906
     * unless [energy] is explicitly specified. Leaves already-registered IDs intact.
     */
    fun registerAll(
        ids: Iterable<Int>,
        energy: Int? = null,
        executeInstantly: Boolean = false,
        attack: CombatContext.() -> Unit,
    ) {
        for (id in ids) {
            if (attacks.containsKey(id)) continue
            val cost = energy ?: cacheEnergyPercent(id) ?: 50
            attacks[id] = SpecialAttack(cost, executeInstantly, attack)
        }
    }

    fun executeOnEnable(item: Int): Boolean = attacks[item]?.executeOnSpecBar ?: false

    fun execute(
        player: Player,
        target: Pawn?,
        world: World,
    ): Boolean {
        val weaponItem = player.getEquipment(EquipmentType.WEAPON) ?: return false
        val special = attacks[weaponItem.id] ?: return false

        val currentEnergy = AttackTab.getEnergy(player)
        if (currentEnergy < special.energyRequired) {
            return false
        }

        AttackTab.setEnergy(player, currentEnergy - special.energyRequired)

        val combatContext = CombatContext(world, player)
        target?.let { combatContext.target = it }
        special.attack(combatContext)

        return true
    }
}
