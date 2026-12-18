package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItems
import dev.openrune.cache.CacheManager.getObjects
import org.alter.api.Skills
import org.alter.api.ext.getInteractingItemSlot
import org.alter.api.ext.message
import org.alter.api.ext.playSound
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.timer.TimerKey
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Provides 1:1 OSRS bone burying and bone-on-altar offering in Survival mode.
 */
class ColonyPrayerBonesPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    companion object {
        private val BURY_DELAY = TimerKey()
        private const val BURY_ANIM = 827
        private const val BURY_SOUND = 2738
        private const val ALTAR_ANIM = 3705
        private const val ALTAR_SOUND = 958

        private val BONE_XP = mapOf(
            526 to 4.5,    // Bones
            2859 to 4.5,   // Wolf bones
            528 to 4.5,    // Burnt bones
            3183 to 5.0,   // Monkey bones
            530 to 5.3,    // Bat bones
            532 to 15.0,   // Big bones
            3125 to 15.0,  // Jogre bones
            4812 to 22.5,  // Zogre bones
            3123 to 25.0,  // Shaikahan bones
            28899 to 21.0, // Wyrmling bones
            534 to 30.0,   // Babydragon bones
            22780 to 50.0, // Wyrm bones
            536 to 72.0,   // Dragon bones
            6812 to 72.0,  // Wyvern bones
            22783 to 80.0, // Drake bones
            4830 to 84.0,  // Fayrg bones
            11943 to 85.0, // Lava dragon bones
            4832 to 96.0,  // Raurg bones
            22786 to 110.0, // Hydra bones
            6729 to 125.0, // Dagannoth bones
            4834 to 140.0, // Ourg bones
            22124 to 150.0, // Superior dragon bones
        )
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            val altarIds = mutableListOf<Int>()
            for (def in getObjects().values) {
                val lower = def.name?.lowercase() ?: continue
                if (!lower.contains("altar")) continue
                val acts = def.actions.filterNotNull().map { it.lowercase() }
                if ("pray-at" in acts || "pray" in acts) {
                    altarIds += def.id
                }
            }

            val boundBones = mutableListOf<Pair<Int, Double>>()
            for (def in getItems().values) {
                val buryOpt = def.interfaceOptions.indexOfFirst { it?.equals("Bury", ignoreCase = true) == true }
                val explicitXp = BONE_XP[def.id]
                if (buryOpt < 0 && explicitXp == null) continue
                val xp = explicitXp ?: 4.5
                if (buryOpt >= 0) {
                    runCatching {
                        repo.bindItem(def.id, buryOpt + 1) {
                            val p = player
                            val slot = p.getInteractingItemSlot()
                            if (p.timers.has(BURY_DELAY)) return@bindItem
                            p.queue { buryBone(this, p, def.id, slot, xp) }
                        }
                    }
                }
                boundBones += def.id to xp
            }

            for (altarId in altarIds.distinct()) {
                for ((boneId, xp) in boundBones) {
                    runCatching {
                        repo.bindItemOnObject(altarId, boneId, -1) {
                            val p = player
                            p.queue { offerAtAltar(this, p, boneId, xp) }
                        }
                    }
                }
            }
        }
    }

    private suspend fun buryBone(task: QueueTask, player: Player, boneId: Int, slot: Int, xp: Double) {
        if (slot !in 0 until player.inventory.capacity) return
        if (player.inventory[slot]?.id != boneId) return
        if (!player.inventory.remove(item = boneId, amount = 1, beginSlot = slot).hasSucceeded()) return

        player.timers[BURY_DELAY] = 2
        player.lock()
        player.animate(BURY_ANIM)
        player.playSound(BURY_SOUND)
        player.message("You dig a hole in the ground...")
        task.wait(1)
        player.addXp(Skills.PRAYER, xp)
        player.message("You bury the bones.")
        player.unlock()
    }

    private suspend fun offerAtAltar(task: QueueTask, player: Player, boneId: Int, baseXp: Double) {
        while (player.inventory.contains(boneId)) {
            if (!player.inventory.remove(item = boneId, amount = 1).hasSucceeded()) break
            player.animate(ALTAR_ANIM)
            player.playSound(ALTAR_SOUND)
            player.addXp(Skills.PRAYER, baseXp * 3.5)
            player.message("The gods are very pleased with your offering.")
            task.wait(3)
        }
    }
}
