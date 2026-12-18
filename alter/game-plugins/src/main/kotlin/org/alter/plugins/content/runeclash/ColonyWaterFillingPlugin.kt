package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import dev.openrune.cache.CacheManager.getObjects
import org.alter.api.ext.getInteractingGameObj
import org.alter.api.ext.getInteractingItemSlot
import org.alter.api.ext.message
import org.alter.api.ext.playSound
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Restores 1:1 OSRS water-container filling (sink, fountain, well, pump, tap, barrel, trough),
 * container emptying, and flour + water -> bread dough mixing in Survival mode.
 */
class ColonyWaterFillingPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    companion object {
        private const val FILL_ANIM = 832
        private const val FILL_SOUND = 2609

        private const val BUCKET = 1925
        private const val BUCKET_WATER = 1929
        private const val BUCKET_MILK = 1927
        private const val JUG = 1935
        private const val JUG_WATER = 1937
        private const val BOWL = 1923
        private const val BOWL_WATER = 1921
        private const val VIAL = 229
        private const val VIAL_WATER = 227
        private const val CUP = 1980
        private const val CUP_WATER = 4458
        private const val POT = 1931
        private const val POT_FLOUR = 1933
        private const val BREAD_DOUGH = 2307

        private val FILL_MAP = mapOf(
            BUCKET to BUCKET_WATER,
            JUG to JUG_WATER,
            BOWL to BOWL_WATER,
            VIAL to VIAL_WATER,
            CUP to CUP_WATER,
            5331 to 5340, // Watering can -> (8)
            5333 to 5340,
            5334 to 5340,
            5335 to 5340,
            5336 to 5340,
            5337 to 5340,
            5338 to 5340,
            5339 to 5340,
            1831 to 1823, // Waterskin(0) -> (4)
            1829 to 1823,
            1827 to 1823,
            1825 to 1823,
        )

        private val EMPTY_MAP = mapOf(
            BUCKET_WATER to BUCKET,
            JUG_WATER to JUG,
            BOWL_WATER to BOWL,
            VIAL_WATER to VIAL,
            CUP_WATER to CUP,
            POT_FLOUR to POT,
            BUCKET_MILK to BUCKET,
        )

        private val SOURCE_KEYS = listOf(
            "sink",
            "fountain",
            "well",
            "waterpump",
            "water pump",
            "tap",
            "water barrel",
            "water trough",
        )
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            val sourceIds = mutableListOf<Int>()
            for (def in getObjects().values) {
                val lower = def.name?.lowercase() ?: continue
                if (SOURCE_KEYS.any { lower.contains(it) }) {
                    sourceIds += def.id
                }
            }

            for (objId in sourceIds.distinct()) {
                for ((emptyId, filledId) in FILL_MAP) {
                    runCatching {
                        repo.bindItemOnObject(objId, emptyId, -1) {
                            val p = player
                            val obj = p.getInteractingGameObj()
                            val srcName = obj.getDef().name?.lowercase() ?: "water source"
                            p.queue { fillAll(this, p, emptyId, filledId, srcName) }
                        }
                    }
                }
                runCatching {
                    repo.bindItemOnObject(objId, POT, -1) {
                        player.message("A pot can't hold water. Use a jug, bowl, bucket, or vial instead.")
                    }
                }
            }

            for ((filledId, emptyId) in EMPTY_MAP) {
                val def = runCatching { getItem(filledId) }.getOrNull() ?: continue
                val emptyOpt = def.interfaceOptions.indexOfFirst { it?.equals("Empty", ignoreCase = true) == true }
                if (emptyOpt >= 0) {
                    runCatching {
                        repo.bindItem(filledId, emptyOpt + 1) {
                            val p = player
                            val slot = p.getInteractingItemSlot()
                            if (slot in 0 until p.inventory.capacity &&
                                p.inventory[slot]?.id == filledId &&
                                p.inventory.remove(item = filledId, amount = 1, beginSlot = slot).hasSucceeded()
                            ) {
                                p.inventory.add(item = emptyId, amount = 1, beginSlot = slot)
                                p.animate(FILL_ANIM)
                                val name = def.name.lowercase()
                                p.message("You empty the $name.")
                            }
                        }
                    }
                }
            }

            for ((waterId, emptyWaterId) in listOf(BUCKET_WATER to BUCKET, JUG_WATER to JUG, BOWL_WATER to BOWL)) {
                runCatching {
                    repo.bindItemOnItem(POT_FLOUR, waterId) {
                        val p = player
                        if (p.inventory.remove(POT_FLOUR, 1).hasSucceeded() &&
                            p.inventory.remove(waterId, 1).hasSucceeded()
                        ) {
                            p.inventory.add(POT, 1)
                            p.inventory.add(emptyWaterId, 1)
                            p.inventory.add(BREAD_DOUGH, 1)
                            p.message("You mix the water and flour to make some bread dough.")
                        }
                    }
                }
            }
        }
    }

    private suspend fun fillAll(
        task: QueueTask,
        player: Player,
        emptyId: Int,
        filledId: Int,
        sourceName: String,
    ) {
        val itemName = runCatching { getItem(emptyId).name.lowercase() }.getOrDefault("container")
        while (player.inventory.contains(emptyId)) {
            val slot = player.inventory.indexOfFirst { it?.id == emptyId }
            if (slot < 0) break
            if (!player.inventory.remove(item = emptyId, amount = 1, beginSlot = slot).hasSucceeded()) break
            player.inventory.add(item = filledId, amount = 1, beginSlot = slot)
            player.animate(FILL_ANIM)
            player.playSound(FILL_SOUND)
            player.message("You fill the $itemName from the $sourceName.")
            task.wait(2)
        }
    }
}
