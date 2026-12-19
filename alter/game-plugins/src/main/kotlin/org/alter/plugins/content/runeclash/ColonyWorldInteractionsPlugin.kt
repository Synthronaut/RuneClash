package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getNpcs
import dev.openrune.cache.CacheManager.getObject
import dev.openrune.cache.CacheManager.getObjects
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.api.ext.setVarbit
import org.alter.api.ext.setVarp
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Provides iconic OSRS Lumbridge/world interaction loops in Survival mode:
 * - Dairy cow milking (Bucket -> Bucket of milk)
 * - Sheep shearing (Shears -> Wool)
 * - Spinning wheel is handled in ColonyProcessingSkillsPlugin (Wool -> Ball of wool, Flax -> Bow string)
 * - Windmill grain -> flour chain (Hopper -> Hopper controls -> Flour bin)
 */
class ColonyWorldInteractionsPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    companion object {
        private val MILL_HOPPER_GRAIN = AttributeKey<Int>(persistenceKey = "colony_mill_hopper_grain")
        private val MILL_BIN_FLOUR = AttributeKey<Int>(persistenceKey = "colony_mill_bin_flour")

        private const val BUCKET = 1925
        private const val BUCKET_MILK = 1927
        private const val SHEARS = 1735
        private const val WOOL = 1737
        private const val GRAIN = 1947
        private const val POT = 1931
        private const val POT_FLOUR = 1933

        @Volatile
        var flourBinVarpId: Int = -1
        @Volatile
        var flourBinVarbitId: Int = -1
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                bindDairyCows()
                bindSheepShearing()
                bindWindmill()
            }
        }
    }

    private fun bindDairyCows() {
        for (def in getObjects().values) {
            if (!def.name.equals("dairy cow", ignoreCase = true)) continue
            val milkOpt = def.actions.indexOfFirst { it?.equals("milk", ignoreCase = true) == true } + 1
            if (milkOpt > 0 && !repo.hasObjectOption(def.id, milkOpt)) {
                runCatching {
                    onObjOption(obj = def.id, option = "milk") {
                        milkCow(player)
                    }
                }
            }
            runCatching {
                repo.bindItemOnObject(def.id, BUCKET, -1) {
                    milkCow(player)
                }
            }
        }
    }

    private fun milkCow(player: Player) {
        if (!player.inventory.contains(BUCKET)) {
            player.message("You need a bucket to milk a cow.")
            return
        }
        val slot = player.inventory.indexOfFirst { it?.id == BUCKET }
        if (slot < 0) return
        player.queue {
            player.lock()
            player.animate(2305)
            wait(2)
            if (player.inventory[slot]?.id == BUCKET &&
                player.inventory.remove(item = BUCKET, amount = 1, beginSlot = slot).hasSucceeded()
            ) {
                player.inventory.add(item = BUCKET_MILK, amount = 1, beginSlot = slot)
                player.message("You milk the cow.")
            }
            player.unlock()
        }
    }

    private fun bindSheepShearing() {
        for (def in getNpcs().values) {
            val lower = def.name.lowercase()
            if (lower != "sheep") continue
            val shearOpt = def.actions.indexOfFirst { it?.equals("shear", ignoreCase = true) == true } + 1
            if (shearOpt > 0 && !repo.hasNpcOption(def.id, shearOpt)) {
                runCatching {
                    repo.bindNpc(def.id, shearOpt, -1) {
                        shearSheep(player)
                    }
                }
            }
            runCatching {
                repo.bindItemOnNpc(def.id, SHEARS) {
                    shearSheep(player)
                }
            }
        }
    }

    private fun shearSheep(player: Player) {
        if (!player.inventory.contains(SHEARS)) {
            player.message("You need shears to shear a sheep.")
            return
        }
        if (player.inventory.isFull) {
            player.message("You don't have enough inventory space.")
            return
        }
        player.queue {
            player.lock()
            player.animate(893)
            wait(2)
            if (!player.inventory.isFull) {
                player.inventory.add(WOOL, 1)
                player.message("You get some wool.")
            }
            player.unlock()
        }
    }

    private fun bindWindmill() {
        val flourBinIds = mutableSetOf<Int>()
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: ""
            val hasFlourBinTransform = def.transforms?.any { tid ->
                tid > 0 && runCatching { getObject(tid).name.equals("flour bin", ignoreCase = true) }.getOrDefault(false)
            } == true
            if (hasFlourBinTransform) {
                if (def.varbitId > 0) flourBinVarbitId = def.varbitId
                else if (def.varpId > 0) flourBinVarpId = def.varpId
                flourBinIds += def.id
                // Also bind the child "flour bin" IDs directly for completeness.
                def.transforms?.filter { it > 0 }?.forEach { flourBinIds += it }
            }
            when (lower) {
                "hopper" -> {
                    val fillOpt = def.actions.indexOfFirst { it?.equals("fill", ignoreCase = true) == true } + 1
                    if (fillOpt > 0 && !repo.hasObjectOption(def.id, fillOpt)) {
                        runCatching {
                            onObjOption(obj = def.id, option = "fill") {
                                fillHopper(player)
                            }
                        }
                    }
                    runCatching {
                        repo.bindItemOnObject(def.id, GRAIN, -1) {
                            fillHopper(player)
                        }
                    }
                }
                "hopper controls" -> {
                    val opOpt = def.actions.indexOfFirst { it?.equals("operate", ignoreCase = true) == true } + 1
                    if (opOpt > 0 && !repo.hasObjectOption(def.id, opOpt)) {
                        runCatching {
                            onObjOption(obj = def.id, option = "operate") {
                                operateControls(player)
                            }
                        }
                    }
                }
                "flour bin" -> {
                    flourBinIds += def.id
                }
            }
        }
        for (id in flourBinIds) {
            val def = runCatching { getObject(id) }.getOrNull()
            val emptyOpt = def?.actions?.indexOfFirst { it?.equals("empty", ignoreCase = true) == true }?.plus(1) ?: 0
            if (emptyOpt > 0 && !repo.hasObjectOption(id, emptyOpt)) {
                runCatching {
                    onObjOption(obj = id, option = "empty") {
                        emptyFlourBin(player)
                    }
                }
            } else if (def != null && def.transforms?.isNotEmpty() == true && !repo.hasObjectOption(id, 1)) {
                // Base multiloc object (e.g. 1781) receives op=1 when player clicks "Empty" on transformed child.
                runCatching {
                    repo.bindObject(id, 1, -1) {
                        emptyFlourBin(player)
                    }
                }
            }
            runCatching {
                repo.bindItemOnObject(id, POT, -1) {
                    emptyFlourBin(player)
                }
            }
        }
    }

    private fun fillHopper(player: Player) {
        if (!player.inventory.contains(GRAIN)) {
            player.message("You have no grain to put in the hopper.")
            return
        }
        val current = player.attr[MILL_HOPPER_GRAIN] ?: 0
        if (current >= 30) {
            player.message("The hopper is already full.")
            return
        }
        if (player.inventory.remove(GRAIN, 1).hasSucceeded()) {
            player.attr[MILL_HOPPER_GRAIN] = current + 1
            player.animate(832)
            player.message("You put the grain in the hopper.")
        }
    }

    private fun operateControls(player: Player) {
        val grain = player.attr[MILL_HOPPER_GRAIN] ?: 0
        player.animate(832)
        if (grain <= 0) {
            player.message("You operate the empty hopper. Nothing interesting happens.")
            return
        }
        val bin = player.attr[MILL_BIN_FLOUR] ?: 0
        val space = (30 - bin).coerceAtLeast(0)
        val moved = grain.coerceAtMost(space)
        if (moved <= 0) {
            player.message("The flour bin is already full.")
            return
        }
        player.attr[MILL_HOPPER_GRAIN] = grain - moved
        val newBin = bin + moved
        player.attr[MILL_BIN_FLOUR] = newBin
        syncFlourBinVisual(player, newBin)
        player.message("You operate the hopper. The grain slides down the chute.")
    }

    private fun syncFlourBinVisual(player: Player, amount: Int) {
        val state = if (amount > 0) 1 else 0
        when {
            flourBinVarbitId > 0 -> player.setVarbit(flourBinVarbitId, state)
            flourBinVarpId > 0 -> player.setVarp(flourBinVarpId, state)
        }
    }

    private fun emptyFlourBin(player: Player) {
        val flour = player.attr[MILL_BIN_FLOUR] ?: 0
        if (flour <= 0) {
            player.message("The flour bin is empty.")
            return
        }
        if (!player.inventory.contains(POT)) {
            player.message("You need an empty pot to hold the flour.")
            return
        }
        val slot = player.inventory.indexOfFirst { it?.id == POT }
        if (slot < 0) return
        if (player.inventory.remove(item = POT, amount = 1, beginSlot = slot).hasSucceeded()) {
            player.inventory.add(item = POT_FLOUR, amount = 1, beginSlot = slot)
            val newBin = flour - 1
            player.attr[MILL_BIN_FLOUR] = newBin
            syncFlourBinVisual(player, newBin)
            player.message("You fill a pot with flour from the bin.")
        }
    }
}
