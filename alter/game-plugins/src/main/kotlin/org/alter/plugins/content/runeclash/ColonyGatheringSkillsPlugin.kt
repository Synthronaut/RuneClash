package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import dev.openrune.cache.CacheManager.getNpcs
import dev.openrune.cache.CacheManager.getObjects
import java.util.IdentityHashMap
import org.alter.api.EquipmentType
import org.alter.api.Skills
import org.alter.api.ext.getInteractingGameObj
import org.alter.api.ext.getInteractingNpc
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.DynamicObject
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Provides full OSRS Mining, Woodcutting, Fishing (with 10-catch yearly depletion),
 * and Forageables/Pickables integrated with ColonyWorldPersistence (1-year depletion,
 * or permanent clearing inside claimed settlement land).
 */
class ColonyGatheringSkillsPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    companion object {
        private const val FISH_PER_SPOT = 10
        private const val DEFAULT_STUMP_ID = 1342
    }

    private data class RockSpec(
        val key: String,
        val oreId: Int,
        val level: Int,
        val xp: Double,
        val respawnTicks: Int,
        val emptyId: Int = 11390,
        val label: String,
        val charges: Int = if (level >= 55) 2 else 3,
    )

    private data class PickaxeSpec(
        val itemId: Int,
        val level: Int,
        val anim: Int,
        val ticks: Int,
    )

    private data class TreeSpec(
        val key: String,
        val logId: Int,
        val level: Int,
        val xp: Double,
        val stumpId: Int = DEFAULT_STUMP_ID,
        val label: String,
        val charges: Int,
    )

    private data class AxeSpec(
        val itemId: Int,
        val level: Int,
        val anim: Int,
        val ticks: Int,
    )

    private data class ForageSpec(
        val key: String,
        val itemId: Int,
        val xp: Double,
        val label: String,
        val charges: Int = 2,
    )

    private val objCharges = IdentityHashMap<GameObject, Int>()
    private val fishCharges = IdentityHashMap<Npc, Int>()

    private data class FishCatch(val itemId: Int, val level: Int, val xp: Double)

    private data class FishOptionSpec(
        val option: String,
        val toolId: Int,
        val toolName: String,
        val baitId: Int?,
        val anim: Int,
        val catches: List<FishCatch>,
    )

    private val rocks = listOf(
        RockSpec("clay rocks", 434, 1, 5.0, 2, 11390, "clay"),
        RockSpec("copper rocks", 436, 1, 17.5, 4, 11390, "copper"),
        RockSpec("tin rocks", 438, 1, 17.5, 4, 11391, "tin"),
        RockSpec("iron rocks", 440, 15, 35.0, 9, 11390, "iron"),
        RockSpec("silver rocks", 442, 20, 40.0, 14, 11391, "silver"),
        RockSpec("coal rocks", 453, 30, 50.0, 16, 11390, "coal"),
        RockSpec("gold rocks", 444, 40, 65.0, 22, 11391, "gold"),
        RockSpec("mithril rocks", 447, 55, 80.0, 30, 11390, "mithril"),
        RockSpec("adamantite rocks", 449, 70, 95.0, 40, 11391, "adamantite"),
        RockSpec("runite rocks", 451, 85, 125.0, 60, 11390, "runite"),
    )

    // Ordered best-to-worst so best available pickaxe is picked automatically.
    private val pickaxes = listOf(
        PickaxeSpec(23680, 61, 8347, 2), // Crystal
        PickaxeSpec(20014, 61, 7139, 2), // 3rd age
        PickaxeSpec(13243, 61, 4482, 2), // Infernal
        PickaxeSpec(11920, 61, 7139, 2), // Dragon
        PickaxeSpec(1275, 41, 624, 3),   // Rune
        PickaxeSpec(1271, 31, 628, 3),   // Adamant
        PickaxeSpec(1273, 21, 629, 4),   // Mithril
        PickaxeSpec(1269, 6, 627, 4),    // Steel
        PickaxeSpec(1267, 1, 626, 5),    // Iron
        PickaxeSpec(1265, 1, 625, 6),    // Bronze
    )

    private val fishOptions = listOf(
        FishOptionSpec(
            option = "net",
            toolId = 303,
            toolName = "small fishing net",
            baitId = null,
            anim = 621,
            catches = listOf(FishCatch(321, 15, 40.0), FishCatch(317, 1, 10.0)),
        ),
        FishOptionSpec(
            option = "small net",
            toolId = 303,
            toolName = "small fishing net",
            baitId = null,
            anim = 621,
            catches = listOf(FishCatch(321, 15, 40.0), FishCatch(317, 1, 10.0)),
        ),
        FishOptionSpec(
            option = "bait",
            toolId = 307,
            toolName = "fishing rod",
            baitId = 313,
            anim = 622,
            catches = listOf(FishCatch(349, 25, 60.0), FishCatch(345, 10, 30.0), FishCatch(327, 5, 20.0)),
        ),
        FishOptionSpec(
            option = "lure",
            toolId = 309,
            toolName = "fly fishing rod",
            baitId = 314,
            anim = 622,
            catches = listOf(FishCatch(331, 30, 70.0), FishCatch(335, 20, 50.0)),
        ),
        FishOptionSpec(
            option = "cage",
            toolId = 301,
            toolName = "lobster pot",
            baitId = null,
            anim = 619,
            catches = listOf(FishCatch(377, 40, 90.0)),
        ),
        FishOptionSpec(
            option = "harpoon",
            toolId = 311,
            toolName = "harpoon",
            baitId = null,
            anim = 618,
            catches = listOf(FishCatch(383, 76, 110.0), FishCatch(371, 50, 100.0), FishCatch(359, 35, 80.0)),
        ),
    )

    // Specific wood types must precede generic tree matchers.
    private val trees = listOf(
        TreeSpec("redwood", 19669, 90, 380.0, DEFAULT_STUMP_ID, "redwood", 4),
        TreeSpec("magic tree", 1513, 75, 250.0, DEFAULT_STUMP_ID, "magic", 3),
        TreeSpec("yew", 1515, 60, 175.0, DEFAULT_STUMP_ID, "yew", 3),
        TreeSpec("mahogany", 6332, 50, 125.0, DEFAULT_STUMP_ID, "mahogany", 3),
        TreeSpec("maple", 1517, 45, 100.0, DEFAULT_STUMP_ID, "maple", 3),
        TreeSpec("teak", 6333, 35, 85.0, DEFAULT_STUMP_ID, "teak", 3),
        TreeSpec("willow", 1519, 30, 67.5, DEFAULT_STUMP_ID, "willow", 3),
        TreeSpec("oak", 1521, 15, 37.5, DEFAULT_STUMP_ID, "oak", 3),
        TreeSpec("evergreen", 1511, 1, 25.0, DEFAULT_STUMP_ID, "evergreen", 2),
        TreeSpec("dead tree", 1511, 1, 25.0, DEFAULT_STUMP_ID, "dead", 2),
        TreeSpec("tree", 1511, 1, 25.0, DEFAULT_STUMP_ID, "regular", 2),
    )

    private val axes = listOf(
        AxeSpec(23673, 61, 8324, 2), // Crystal
        AxeSpec(20011, 61, 7264, 2), // 3rd age
        AxeSpec(13241, 61, 2117, 2), // Infernal
        AxeSpec(6739, 61, 2846, 2),  // Dragon
        AxeSpec(1359, 41, 867, 3),   // Rune
        AxeSpec(1357, 31, 869, 3),   // Adamant
        AxeSpec(1355, 21, 871, 4),   // Mithril
        AxeSpec(1361, 11, 873, 4),   // Black
        AxeSpec(1353, 6, 875, 4),    // Steel
        AxeSpec(1349, 1, 877, 5),    // Iron
        AxeSpec(1351, 1, 879, 6),    // Bronze
    )

    private val forageables = listOf(
        ForageSpec("flax", 1779, 5.0, "flax", 2),
        ForageSpec("cabbage", 1965, 6.0, "cabbage", 2),
        ForageSpec("onion", 1957, 6.0, "onion", 2),
        ForageSpec("potato", 1942, 6.0, "potato", 2),
        ForageSpec("wheat", 1947, 6.0, "wheat", 2),
        ForageSpec("nettles", 4241, 8.0, "nettles", 2),
        ForageSpec("redberry", 1951, 10.0, "redberries", 2),
        ForageSpec("cadava", 753, 10.0, "cadava berries", 2),
        ForageSpec("dwellberry", 2126, 12.0, "dwellberries", 2),
        ForageSpec("jangerberry", 247, 14.0, "jangerberries", 2),
        ForageSpec("pineapple", 2114, 15.0, "pineapple", 2),
        ForageSpec("banana", 1963, 12.0, "banana", 2),
    )

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            bindRocks()
            bindTrees()
            bindFishingSpots()
            bindForageables()
            bindAltars()
        }
    }

    private fun bindRocks() {
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            val rock = rocks.firstOrNull { lower.contains(it.key) } ?: continue
            val acts = def.actions.filterNotNull().map { it.lowercase() }
            if ("mine" in acts) {
                runCatching {
                    onObjOption(obj = def.id, option = "mine") {
                        val obj = player.getInteractingGameObj()
                        player.queue { mine(this, player, obj, rock) }
                    }
                }
            }
            if ("prospect" in acts) {
                runCatching {
                    onObjOption(obj = def.id, option = "prospect") {
                        player.message("This rock contains ${rock.label} (Mining lvl ${rock.level}). Regenerates yearly unless cleared inside your settlement.")
                    }
                }
            }
        }
    }

    private fun bindTrees() {
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            if (lower.contains("stump")) continue
            val acts = def.actions.filterNotNull().map { it.lowercase() }
            if ("chop down" !in acts) continue
            val tree = trees.firstOrNull { lower.contains(it.key) } ?: continue
            runCatching {
                onObjOption(obj = def.id, option = "chop down") {
                    val obj = player.getInteractingGameObj()
                    player.queue { chopTree(this, player, obj, tree) }
                }
            }
        }
    }

    private fun bindForageables() {
        val pickActions = setOf("pick", "pick-from", "pick-fruit", "pick-pineapple", "pick-banana")
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            val forage = forageables.firstOrNull { lower.contains(it.key) } ?: continue
            for (act in def.actions.filterNotNull()) {
                val lowerAct = act.lowercase()
                if (lowerAct !in pickActions) continue
                runCatching {
                    onObjOption(obj = def.id, option = lowerAct) {
                        val obj = player.getInteractingGameObj()
                        player.queue { harvestForageable(this, player, obj, forage) }
                    }
                }
            }
        }
    }

    private fun bindAltars() {
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            if (!lower.contains("altar")) continue
            val acts = def.actions.filterNotNull().map { it.lowercase() }
            val opt = when {
                "pray-at" in acts -> "pray-at"
                "pray" in acts -> "pray"
                else -> null
            } ?: continue
            runCatching {
                onObjOption(obj = def.id, option = opt) {
                    val maxPray = player.getSkills().getBaseLevel(Skills.PRAYER)
                    val curPray = player.getSkills().getCurrentLevel(Skills.PRAYER)
                    if (curPray < maxPray) {
                        player.animate(645)
                        player.getSkills().setCurrentLevel(Skills.PRAYER, maxPray)
                        player.message("You recharge your Prayer points.")
                    } else {
                        player.message("You already have full Prayer points.")
                    }
                }
            }
        }
    }

    private fun bindFishingSpots() {
        for (def in getNpcs().values) {
            val name = def.name ?: continue
            if (!name.contains("fishing spot", ignoreCase = true)) continue
            for (idx in def.actions.indices) {
                val act = def.actions[idx]?.lowercase() ?: continue
                val spec = fishOptions.firstOrNull { it.option == act } ?: continue
                runCatching {
                    repo.bindNpc(def.id, idx + 1, -1) {
                        val spot = player.getInteractingNpc()
                        player.queue { fish(this, player, spot, spec) }
                    }
                }
            }
        }
    }

    private fun pickFor(player: Player): PickaxeSpec? {
        val lvl = player.getSkills().getCurrentLevel(Skills.MINING)
        val weaponId = player.equipment[EquipmentType.WEAPON.id]?.id
        return pickaxes.firstOrNull {
            lvl >= it.level && (weaponId == it.itemId || player.inventory.contains(it.itemId))
        }
    }

    private suspend fun mine(task: QueueTask, player: Player, obj: GameObject, rock: RockSpec) {
        if (!obj.isSpawned(world)) {
            player.message("There is no ore left in this rock.")
            return
        }
        val miningLvl = player.getSkills().getCurrentLevel(Skills.MINING)
        if (miningLvl < rock.level) {
            player.message("You need a Mining level of ${rock.level} to mine this rock.")
            return
        }
        val pick = pickFor(player)
        if (pick == null) {
            player.message("You need a pickaxe to mine this rock (check your Mining level).")
            return
        }
        if (player.inventory.isFull) {
            player.message("Your inventory is too full to hold any more ore.")
            return
        }

        player.message("You swing your pick at the rock.")
        while (obj.isSpawned(world) && !player.inventory.isFull) {
            player.animate(pick.anim)
            task.wait(pick.ticks)
            if (!obj.isSpawned(world)) break
            val chance = (0.45 + (miningLvl - rock.level).coerceAtLeast(0) * 0.015).coerceAtMost(0.95)
            if (world.randomDouble() <= chance) {
                player.inventory.add(rock.oreId, 1)
                player.addXp(Skills.MINING, rock.xp)
                val oreName = runCatching { getItem(rock.oreId).name.lowercase() }.getOrDefault(rock.label)
                player.message("You manage to mine some $oreName.")
                val remaining = (objCharges[obj] ?: rock.charges) - 1
                if (remaining <= 0) {
                    objCharges.remove(obj)
                    depleteObject(obj, rock.emptyId, true, rock.respawnTicks)
                    player.message("This ${rock.label} vein is depleted for the year.")
                    break
                } else {
                    objCharges[obj] = remaining
                }
            }
        }
        player.animate(-1)
    }

    private fun axeFor(player: Player): AxeSpec? {
        val lvl = player.getSkills().getCurrentLevel(Skills.WOODCUTTING)
        val weaponId = player.equipment[EquipmentType.WEAPON.id]?.id
        return axes.firstOrNull {
            lvl >= it.level && (weaponId == it.itemId || player.inventory.contains(it.itemId))
        }
    }

    private suspend fun chopTree(task: QueueTask, player: Player, obj: GameObject, tree: TreeSpec) {
        if (!obj.isSpawned(world)) {
            player.message("That tree has already been felled.")
            return
        }
        val wcLvl = player.getSkills().getCurrentLevel(Skills.WOODCUTTING)
        if (wcLvl < tree.level) {
            player.message("You need a Woodcutting level of ${tree.level} to chop this tree.")
            return
        }
        val axe = axeFor(player)
        if (axe == null) {
            player.message("You need an axe that you have the Woodcutting level to use.")
            return
        }
        if (player.inventory.isFull) {
            player.message("Your inventory is too full to hold any more logs.")
            return
        }
        player.message("You swing your axe at the ${tree.label} tree.")
        while (obj.isSpawned(world) && !player.inventory.isFull) {
            player.animate(axe.anim)
            task.wait(axe.ticks)
            if (!obj.isSpawned(world)) break
            val chance = (0.45 + (wcLvl - tree.level).coerceAtLeast(0) * 0.015).coerceAtMost(0.95)
            if (world.randomDouble() <= chance) {
                player.inventory.add(tree.logId, 1)
                player.addXp(Skills.WOODCUTTING, tree.xp)
                val logName = runCatching { getItem(tree.logId).name.lowercase() }.getOrDefault("logs")
                player.message("You get some $logName.")
                val remaining = (objCharges[obj] ?: tree.charges) - 1
                if (remaining <= 0) {
                    objCharges.remove(obj)
                    depleteObject(obj, tree.stumpId, true, 30)
                    player.message("You fell the ${tree.label} tree.")
                    break
                } else {
                    objCharges[obj] = remaining
                }
            }
        }
        player.animate(-1)
    }

    private suspend fun harvestForageable(task: QueueTask, player: Player, obj: GameObject, forage: ForageSpec) {
        if (!obj.isSpawned(world)) {
            player.message("There is nothing left to pick here.")
            return
        }
        if (player.inventory.isFull) {
            player.message("Your inventory is too full to carry any more ${forage.label}.")
            return
        }
        player.animate(827)
        task.wait(2)
        if (!obj.isSpawned(world) || player.inventory.isFull) {
            player.animate(-1)
            return
        }
        player.inventory.add(forage.itemId, 1)
        player.addXp(Skills.FARMING, forage.xp)
        player.message("You pick some ${forage.label}.")
        val remaining = (objCharges[obj] ?: forage.charges) - 1
        if (remaining <= 0) {
            objCharges.remove(obj)
            depleteObject(obj, 0, true, 30)
        } else {
            objCharges[obj] = remaining
        }
        player.animate(-1)
    }

    private fun depleteObject(obj: GameObject, emptyId: Int, permIfClaim: Boolean, fallbackTicks: Int) {
        val hook = world.colonyDepleteObject
        if (hook != null) {
            hook(obj, emptyId, permIfClaim)
            return
        }
        respawnRock(obj, emptyId, fallbackTicks)
    }

    private fun respawnRock(obj: GameObject, emptyId: Int, respawnTicks: Int) {
        val tile = obj.tile
        val type = obj.type
        val rot = obj.rot
        val origId = obj.id
        world.remove(obj)
        val depleted = if (emptyId > 0) DynamicObject(id = emptyId, type = type, rot = rot, tile = tile) else null
        if (depleted != null) world.spawn(depleted)
        world.queue {
            wait(respawnTicks)
            if (depleted != null && world.isSpawned(depleted)) world.remove(depleted)
            world.spawn(DynamicObject(id = origId, type = type, rot = rot, tile = tile))
        }
    }

    private suspend fun fish(task: QueueTask, player: Player, spot: Npc, spec: FishOptionSpec) {
        val fishLvl = player.getSkills().getCurrentLevel(Skills.FISHING)
        val unlocked = spec.catches.filter { fishLvl >= it.level }
        if (unlocked.isEmpty()) {
            val minReq = spec.catches.minOf { it.level }
            player.message("You need a Fishing level of $minReq to fish here.")
            return
        }
        if (!player.inventory.contains(spec.toolId)) {
            player.message("You need a ${spec.toolName} to fish here.")
            return
        }
        if (spec.baitId != null && !player.inventory.contains(spec.baitId)) {
            val baitName = runCatching { getItem(spec.baitId).name.lowercase() }.getOrDefault("bait")
            player.message("You don't have any $baitName left.")
            return
        }
        if (player.inventory.isFull) {
            player.message("You can't carry any more fish.")
            return
        }

        player.message("You attempt to catch some fish...")
        while (!player.inventory.isFull && spot.isSpawned()) {
            if (spec.baitId != null && !player.inventory.contains(spec.baitId)) {
                player.message("You have run out of bait.")
                break
            }
            player.animate(spec.anim)
            task.wait(4)
            if (player.inventory.isFull || !spot.isSpawned()) break
            val chance = (0.45 + (fishLvl - unlocked.last().level).coerceAtLeast(0) * 0.012).coerceAtMost(0.92)
            if (world.randomDouble() <= chance) {
                if (spec.baitId != null && !player.inventory.remove(spec.baitId, 1).hasSucceeded()) break
                val picked = if (unlocked.size > 1 && world.chance(1, 3)) unlocked.first() else unlocked.last()
                player.inventory.add(picked.itemId, 1)
                player.addXp(Skills.FISHING, picked.xp)
                val name = runCatching { getItem(picked.itemId).name.lowercase() }.getOrDefault("fish")
                player.message("You catch a $name.")
                val remaining = (fishCharges[spot] ?: FISH_PER_SPOT) - 1
                if (remaining <= 0) {
                    fishCharges.remove(spot)
                    world.colonyDepleteNpc?.invoke(spot)
                    player.message("This fishing spot has been depleted for the year.")
                    break
                } else {
                    fishCharges[spot] = remaining
                }
            }
        }
        player.animate(-1)
    }
}
