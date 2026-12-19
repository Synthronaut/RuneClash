package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.ext.message
import org.alter.api.ext.npc
import org.alter.game.Server
import org.alter.game.model.ArenaBounds
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import org.alter.game.model.weightedTableBuilder.LootTable
import org.alter.game.model.weightedTableBuilder.roll
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Spawns rolled NpcCombatDef.LootTables drops as real GroundItems when NPCs die in Survival.
 */
class ColonyLootPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    companion object {
        private val milestoneDrops = setOf(
            ColonyBestiaryLoader.SCROLL_PRESERVE,
            ColonyBestiaryLoader.SCROLL_PIETY,
            ColonyBestiaryLoader.SCROLL_RIGOUR,
            ColonyBestiaryLoader.SCROLL_AUGURY,
        )

        /** Rolls [tables] for [killer] and spawns every resulting item on [tile] publicly. */
        fun spawnDrops(
            world: World,
            tables: Set<LootTable>,
            tile: Tile,
            killer: Player,
            observer: Player?,
            sourceName: String,
        ): Int {
            val drops = roll(killer, tables)
            for (gi in drops) {
                val spawned = GroundItem(gi.item, gi.amount, tile, owner = null)
                spawned.timeUntilPublic = 0
                spawned.timeUntilDespawn = 30_000
                spawned.persistenceTier = 1
                spawned.expireCampaignTick = (world.colonyCampaignTicks?.invoke() ?: 0L) + ColonyWorldPersistence.SEASON_TICKS
                world.spawn(spawned)
                if (gi.item in milestoneDrops) {
                    val itemName = runCatching { getItem(gi.item).name }.getOrDefault("Prayer scroll")
                    observer?.message("<col=ffe680>[Milestone]</col> A <col=ffd382>$itemName</col> dropped from $sourceName!")
                }
            }
            return drops.size
        }
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onAnyNpcDeath {
                if (ArenaBounds.active) return@onAnyNpcDeath
                val observer = world.players.firstOrNull { it is Client }
                val killer = (npc.damageMap.getMostDamage() as? Player) ?: observer
                if (killer != null) {
                    ColonySlayer.onNpcKilled(killer, npc, observer)
                }
                val tables = npc.combatDef.LootTables
                if (!tables.isNullOrEmpty() && killer != null) {
                    spawnDrops(world, tables, npc.tile, killer, observer, npc.def.name)
                }
                npc.damageMap.clear()
            }
        }
    }
}
