package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.getInteractingItem
import org.alter.api.ext.getInteractingItemSlot
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.api.ext.playSound
import org.alter.game.Server
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.magic.MagicSpells
import org.alter.plugins.content.magic.TeleportType
import org.alter.plugins.content.magic.canTeleport
import org.alter.plugins.content.magic.teleport
import org.alter.plugins.content.magic.teleports.TeleportSpell
import kotlin.math.floor

/**
 * Wires OSRS Teleport spells, Home Teleport, and Low/High Level Alchemy for Survival Mode.
 */
class ColonyMagicPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            if (!MagicSpells.isLoaded()) {
                MagicSpells.loadSpellRequirements(world)
            }

            r.bindItem(8013,1){world.colonyReturn?.invoke(player,8013)}
            val byName = TeleportSpell.values.associateBy { it.spellName.lowercase() }
            for (meta in MagicSpells.getAllMetadata()) {
                val tp = byName[meta.name.lowercase()]
                when {
                    meta.interfaceId==218 && meta.component in setOf(7,103,104,148,31) -> {
                        onButton(218,meta.component){world.colonyReturn?.invoke(player,meta.component)}
                    }
                    tp != null -> {
                        onButton(meta.interfaceId, meta.component) {
                            val actor = player
                            if (!actor.canTeleport(tp.type)) return@onButton
                            if (!MagicSpells.canCast(actor, meta.lvl, meta.items, meta.spellbook)) return@onButton
                            MagicSpells.removeRunes(actor, meta.items)
                            actor.addXp(Skills.MAGIC, tp.xp)
                            actor.teleport(tp.endArea.centre, tp.type)
                        }
                    }
                    meta.name.equals("Low Level Alchemy", ignoreCase = true) ||
                        meta.name.equals("High Level Alchemy", ignoreCase = true) -> {
                        val high = meta.name.startsWith("High", ignoreCase = true)
                        onSpellOnItem(meta.interfaceId, meta.component, 149, 0) {
                            castAlchemy(player, meta.lvl, meta.items, meta.spellbook, high)
                        }
                    }
                }
            }
        }
    }

    private fun castAlchemy(
        player: Player,
        reqLvl: Int,
        runes: List<Item>,
        book: Int,
        high: Boolean,
    ) {
        val target = player.getInteractingItem()
        val slot = player.getInteractingItemSlot()
        if (target.id == 995) {
            player.message("You cannot turn coins into gold!")
            return
        }
        if (!MagicSpells.canCast(player, reqLvl, runes, book)) return
        val cost = runCatching { getItem(target.id).cost }.getOrDefault(1)
        val gold = floor(cost * if (high) 0.6 else 0.4).toInt().coerceAtLeast(1)
        if (!player.inventory.remove(item = target.id, amount = 1, beginSlot = slot).hasSucceeded()) return
        MagicSpells.removeRunes(player, runes)
        player.inventory.add(item = 995, amount = gold)
        player.animate(if (high) 713 else 712)
        player.graphic(id = if (high) 113 else 112, height = 92)
        player.playSound(if (high) 97 else 98)
        player.addXp(Skills.MAGIC, if (high) 65.0 else 31.0)
    }
}
