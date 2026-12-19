package org.alter.plugins.content.interfaces.gameframe.tabs.combat_options

import org.alter.api.*
import org.alter.api.cfg.*
import org.alter.api.dsl.*
import org.alter.api.ext.*
import org.alter.game.*
import org.alter.game.model.*
import org.alter.game.model.attr.*
import org.alter.game.model.attr.NEW_ACCOUNT_ATTR
import org.alter.game.model.container.*
import org.alter.game.model.container.key.*
import org.alter.game.model.entity.*
import org.alter.game.model.item.*
import org.alter.game.model.queue.*
import org.alter.game.model.shop.*
import org.alter.game.model.timer.*
import org.alter.game.plugin.*
import org.alter.plugins.content.combat.specialattack.SpecialAttacks
import org.alter.plugins.content.interfaces.attack.AttackTab
import org.alter.plugins.content.interfaces.attack.AttackTab.ATTACK_STYLE_VARP
import org.alter.plugins.content.interfaces.attack.AttackTab.ATTACK_TAB_INTERFACE_ID
import org.alter.plugins.content.interfaces.attack.AttackTab.DISABLE_AUTO_RETALIATE_VARP
import org.alter.plugins.content.interfaces.attack.AttackTab.SPECIAL_ATTACK_VARP
import org.alter.plugins.content.interfaces.attack.AttackTab.setEnergy

class AttackTabPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    private val graniteMaulIds = intArrayOf(4153, 12848, 20557, 24225, 24227)

    private fun handleSpecialToggle(player: Player) {
        val weaponId = player.equipment[EquipmentType.WEAPON.id]?.id
        if (weaponId == null || !SpecialAttacks.hasSpecial(weaponId)) {
            AttackTab.disableSpecial(player)
            return
        }

        // Granite maul: instant extra hit if actively fighting a living adjacent target.
        if (weaponId in graniteMaulIds) {
            val activeTarget = player.attr[COMBAT_TARGET_FOCUS_ATTR]?.get() ?: player.getTarget()
            if (activeTarget != null &&
                activeTarget.getCurrentHp() > 0 &&
                activeTarget.tile.height == player.tile.height &&
                activeTarget.tile.isWithinRadius(player.tile, activeTarget.getSize() + 1)
            ) {
                if (!SpecialAttacks.execute(player, activeTarget, world)) {
                    player.message("You don't have enough power left.")
                }
                AttackTab.disableSpecial(player)
                return
            }
        }

        if (SpecialAttacks.executeOnEnable(weaponId)) {
            AttackTab.disableSpecial(player)
            if (!SpecialAttacks.execute(player, null, world)) {
                player.message("You don't have enough power left.")
            }
            return
        }

        // Next-hit special: warn immediately if energy is insufficient rather than sticking varp 301 ON.
        if (!AttackTab.isSpecialEnabled(player) && !SpecialAttacks.hasEnoughEnergy(player, weaponId)) {
            player.message("You don't have enough power left.")
            return
        }
        player.toggleVarp(SPECIAL_ATTACK_VARP)
    }

    init {
        /**
         * First log-in logic (when accounts have just been made).
         */
        onLogin {
            if (player.attr.getOrDefault(NEW_ACCOUNT_ATTR, false)) {
                setEnergy(player, 100)
            }
            AttackTab.resetRestorationTimer(player)
        }

        onTimer(AttackTab.SPEC_RESTORE) {
            if (player.controlledSurvivor != null) return@onTimer
            AttackTab.restoreEnergy(player)
            AttackTab.resetRestorationTimer(player)
        }

        /**
         * Attack style buttons
         */
        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 5) {
            player.setVarp(ATTACK_STYLE_VARP, 0)
        }

        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 9) {
            player.setVarp(ATTACK_STYLE_VARP, 1)
        }

        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 13) {
            player.setVarp(ATTACK_STYLE_VARP, 2)
        }

        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 17) {
            player.setVarp(ATTACK_STYLE_VARP, 3)
        }

        /**
         * Toggle auto-retaliate button.
         */
        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 31) {
            player.toggleVarp(DISABLE_AUTO_RETALIATE_VARP)
        }

        /** Minimap Special Attack orb (160:35). */
        onButton(interfaceId = 160, component = 35) {
            handleSpecialToggle(player)
        }

        /** Combat tab Special Attack bar (593:38; component 36 is Set Effect in rev 228). */
        onButton(interfaceId = ATTACK_TAB_INTERFACE_ID, component = 38) {
            handleSpecialToggle(player)
        }

        /** Disable special attack when switching or unequipping weapons. */
        onEquipToSlot(EquipmentType.WEAPON.id) {
            player.setVarp(SPECIAL_ATTACK_VARP, 0)
        }

        onUnequipFromSlot(EquipmentType.WEAPON.id) {
            player.setVarp(SPECIAL_ATTACK_VARP, 0)
        }

        /**
         * Disable special attack on log-out.
         */
        onLogout {
            player.setVarp(SPECIAL_ATTACK_VARP, 0)
        }
    }
}
