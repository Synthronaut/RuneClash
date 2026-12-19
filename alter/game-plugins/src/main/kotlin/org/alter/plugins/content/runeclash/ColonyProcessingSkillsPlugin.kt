package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import dev.openrune.cache.CacheManager.getObjects
import org.alter.api.Skills
import org.alter.api.ext.getInteractingGameObj
import org.alter.api.ext.getInteractingItem
import org.alter.api.ext.getInteractingItemSlot
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.World
import org.alter.game.model.attr.OTHER_ITEM_ID_ATTR
import org.alter.game.model.attr.OTHER_ITEM_SLOT_ATTR
import org.alter.game.model.entity.DynamicObject
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Provides core Survival processing skills: Firemaking, Cooking, Smelting/Smithing,
 * Fletching, Gem/Leather Crafting, and Herblore cleaning & brewing.
 */
class ColonyProcessingSkillsPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    private data class LogSpec(val logId: Int, val level: Int, val fmXp: Double, val shafts: Int, val shortU: Int, val shortLvl: Int, val longU: Int, val longLvl: Int)
    private data class CookSpec(val rawId: Int, val cookedId: Int, val burntId: Int, val level: Int, val stopBurnLvl: Int, val xp: Double)
    private data class SmeltSpec(val barId: Int, val primaryOre: Int, val coalCount: Int, val altCopperTin: Boolean, val level: Int, val xp: Double)
    private data class SmithBarSpec(val barId: Int, val name: String, val daggerId: Int, val daggerLvl: Int, val scimId: Int, val scimLvl: Int, val bodyId: Int, val bodyLvl: Int, val xpPerBar: Double)
    private data class HerbSpec(val grimyId: Int, val cleanId: Int, val unfId: Int, val cleanLvl: Int, val cleanXp: Double, val secondaryId: Int, val outPot3Id: Int, val brewLvl: Int, val brewXp: Double)
    private data class BowStringSpec(val unstrungId: Int, val strungId: Int, val level: Int, val xp: Double)

    private val logs = listOf(
        LogSpec(1511, 1, 40.0, 15, 50, 5, 48, 10),
        LogSpec(1521, 15, 60.0, 30, 54, 20, 56, 25),
        LogSpec(1519, 30, 90.0, 45, 60, 35, 58, 40),
        LogSpec(1517, 45, 135.0, 60, 64, 50, 62, 55),
        LogSpec(1515, 60, 202.5, 75, 68, 65, 66, 70),
        LogSpec(1513, 75, 303.8, 90, 72, 80, 70, 85),
    )

    private val foods = listOf(
        CookSpec(317, 315, 7954, 1, 34, 30.0),   // Shrimps
        CookSpec(2138, 2140, 2144, 1, 34, 30.0), // Chicken
        CookSpec(2132, 2142, 2146, 1, 34, 30.0), // Beef
        CookSpec(321, 319, 323, 1, 34, 30.0),    // Anchovies
        CookSpec(335, 333, 343, 15, 50, 70.0),   // Trout
        CookSpec(331, 329, 343, 25, 58, 90.0),   // Salmon
        CookSpec(359, 361, 367, 30, 64, 100.0),  // Tuna
        CookSpec(3142, 3144, 3148, 30, 99, 190.0), // Karambwan
        CookSpec(377, 379, 381, 40, 74, 120.0),  // Lobster
        CookSpec(371, 373, 375, 45, 86, 140.0),  // Swordfish
        CookSpec(7944, 7946, 7948, 62, 90, 150.0), // Monkfish
        CookSpec(383, 385, 387, 80, 99, 210.0),  // Shark
        CookSpec(2307, 2309, 2311, 1, 34, 40.0), // Bread dough -> Bread
    )

    private val smelts = listOf(
        SmeltSpec(2363, 451, 8, false, 85, 50.0), // Runite
        SmeltSpec(2361, 449, 6, false, 70, 37.5), // Adamant
        SmeltSpec(2359, 447, 4, false, 50, 30.0), // Mithril
        SmeltSpec(2357, 444, 0, false, 40, 22.5), // Gold
        SmeltSpec(2353, 440, 2, false, 30, 17.5), // Steel
        SmeltSpec(2355, 442, 0, false, 20, 13.7), // Silver
        SmeltSpec(2351, 440, 0, false, 15, 12.5), // Iron
        SmeltSpec(2349, 436, 0, true, 1, 6.2),    // Bronze
    )

    private val smithBars = listOf(
        SmithBarSpec(2363, "rune", 1213, 85, 1333, 90, 1127, 99, 75.0),
        SmithBarSpec(2361, "adamant", 1211, 70, 1331, 75, 1123, 88, 62.5),
        SmithBarSpec(2359, "mithril", 1209, 50, 1329, 55, 1121, 68, 50.0),
        SmithBarSpec(2353, "steel", 1207, 30, 1325, 35, 1119, 48, 37.5),
        SmithBarSpec(2351, "iron", 1203, 15, 1323, 20, 1115, 33, 25.0),
        SmithBarSpec(2349, "bronze", 1205, 1, 1321, 5, 1117, 18, 12.5),
    )

    private val bowStrings = listOf(
        BowStringSpec(50, 841, 5, 5.0),
        BowStringSpec(48, 839, 10, 10.0),
        BowStringSpec(54, 843, 20, 16.5),
        BowStringSpec(56, 845, 25, 25.0),
        BowStringSpec(60, 849, 35, 33.3),
        BowStringSpec(58, 847, 40, 41.5),
        BowStringSpec(64, 853, 50, 50.0),
        BowStringSpec(62, 851, 55, 58.3),
        BowStringSpec(68, 857, 65, 67.5),
        BowStringSpec(66, 855, 70, 75.0),
        BowStringSpec(72, 861, 80, 83.3),
        BowStringSpec(70, 859, 85, 91.5),
    )

    private val herbs = listOf(
        HerbSpec(199, 249, 91, 1, 2.5, 221, 121, 3, 25.0),     // Guam -> Attack (3)
        HerbSpec(209, 259, 101, 40, 8.8, 221, 145, 45, 100.0),  // Irit -> Super attack (3)
        HerbSpec(207, 257, 99, 25, 7.5, 231, 139, 38, 87.5),    // Ranarr -> Prayer (3)
        HerbSpec(213, 263, 105, 54, 11.3, 225, 157, 55, 125.0), // Kwuarm -> Super str (3)
        HerbSpec(3051, 3000, 3004, 59, 11.8, 223, 3026, 63, 142.5), // Snapdragon -> Super restore (3)
        HerbSpec(215, 265, 107, 65, 12.5, 239, 163, 66, 150.0), // Cadantine -> Super def (3)
        HerbSpec(217, 267, 109, 70, 13.1, 245, 169, 72, 162.5), // Dwarf weed -> Ranging (3)
    )

    private val gems = listOf(
        Triple(1623, 1607, 20 to 50.0), // Sapphire
        Triple(1621, 1605, 27 to 67.5), // Emerald
        Triple(1619, 1603, 34 to 85.0), // Ruby
        Triple(1617, 1601, 43 to 107.5), // Diamond
    )

    companion object {
        private const val TINDERBOX = 590
        private const val FIRE_OBJ = 26185
        private const val HAMMER = 2347
        private const val KNIFE = 946
        private const val CHISEL = 1755
        private const val VIAL_WATER = 227
        private const val BOW_STRING = 1777
        private const val FLAX = 1779
        private const val WOOL = 1737
        private const val BALL_OF_WOOL = 1759
        private const val FEATHER = 314
        private const val SHAFT = 52
        private const val HEADLESS = 53
        private const val BRONZE_BAR_BUG_FIX_CHECK = true
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            bindFiremaking()
            bindWorldStations()
            bindFletchingCrafting()
            bindHerblore()
        }
    }

    private fun bindFiremaking() {
        for (log in logs) {
            repo.bindItemOnItem(TINDERBOX, log.logId) {
                val p = player
                val slot = p.attr[OTHER_ITEM_SLOT_ATTR] ?: p.getInteractingItemSlot()
                val lvl = p.getSkills().getCurrentLevel(Skills.FIREMAKING)
                if (lvl < log.level) {
                    p.message("You need a Firemaking level of ${log.level} to burn these logs.")
                    return@bindItemOnItem
                }
                p.queue { lightFire(this, p, log, slot) }
            }
        }
    }

    private fun bindWorldStations() {
        val furnaceIds = mutableListOf<Int>()
        val anvilIds = mutableListOf<Int>()
        val rangeIds = mutableListOf<Int>()
        val fireIds = mutableListOf(FIRE_OBJ)
        val wheelIds = mutableListOf<Int>()

        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            val acts = def.actions.filterNotNull().map { it.lowercase() }
            when {
                lower.contains("furnace") && "smelt" in acts -> furnaceIds += def.id
                lower.contains("anvil") && "smith" in acts -> anvilIds += def.id
                (lower.contains("range") || lower.contains("stove")) && "cook" in acts -> rangeIds += def.id
                (lower.contains("fire") || lower.contains("campfire")) && "cook" in acts -> fireIds += def.id
                lower.contains("spinning wheel") && "spin" in acts -> wheelIds += def.id
            }
        }

        // Furnaces
        for (id in furnaceIds.distinct()) {
            runCatching {
                onObjOption(obj = id, option = "smelt") {
                    player.queue { smeltBest(this, player) }
                }
            }
            for (ore in listOf(436, 438, 440, 442, 444, 447, 449, 451, 453)) {
                runCatching {
                    repo.bindItemOnObject(id, ore, -1) {
                        player.queue { smeltBest(this, player, preferOre = ore) }
                    }
                }
            }
        }

        // Anvils
        for (id in anvilIds.distinct()) {
            runCatching {
                onObjOption(obj = id, option = "smith") {
                    player.queue { smithFromPack(this, player) }
                }
            }
            for (bar in smithBars) {
                runCatching {
                    repo.bindItemOnObject(id, bar.barId, -1) {
                        player.queue { smithFromPack(this, player, preferBarId = bar.barId) }
                    }
                }
            }
        }

        // Ranges & Fires -> Cooking
        val allCookObjs = (rangeIds + fireIds).distinct()
        val fireSet = fireIds.toSet()
        for (id in allCookObjs) {
            val isRange = id !in fireSet
            runCatching {
                onObjOption(obj = id, option = "cook") {
                    val obj = player.getInteractingGameObj()
                    player.queue { cookCarried(this, player, obj, isRange) }
                }
            }
            for (f in foods) {
                runCatching {
                    repo.bindItemOnObject(id, f.rawId, -1) {
                        val obj = player.getInteractingGameObj()
                        player.queue { cookCarried(this, player, obj, isRange, preferRaw = f.rawId) }
                    }
                }
            }
        }

        // Spinning wheels (Wool -> Ball of wool, Flax -> Bow string)
        for (id in wheelIds.distinct()) {
            runCatching {
                onObjOption(obj = id, option = "spin") {
                    val p = player
                    when {
                        p.inventory.contains(WOOL) -> p.queue { spinWool(this, p) }
                        p.inventory.contains(FLAX) -> p.queue { spinFlax(this, p) }
                        else -> p.message("You need wool or flax to spin.")
                    }
                }
            }
            runCatching {
                repo.bindItemOnObject(id, WOOL, -1) {
                    player.queue { spinWool(this, player) }
                }
            }
            runCatching {
                repo.bindItemOnObject(id, FLAX, -1) {
                    player.queue { spinFlax(this, player) }
                }
            }
        }
    }

    private fun bindFletchingCrafting() {
        for (log in logs) {
            repo.bindItemOnItem(KNIFE, log.logId) {
                val p = player
                val lvl = p.getSkills().getCurrentLevel(Skills.FLETCHING)
                if (lvl >= log.shortLvl && p.inventory.remove(log.logId, 1).hasSucceeded()) {
                    p.inventory.add(log.shortU, 1)
                    p.animate(1248)
                    p.addXp(Skills.FLETCHING, log.shortLvl * 1.5 + 5.0)
                    val outName = runCatching { getItem(log.shortU).name }.getOrDefault("bow (u)")
                    p.message("You carefully cut a $outName.")
                } else if (p.inventory.remove(log.logId, 1).hasSucceeded()) {
                    p.inventory.add(SHAFT, log.shafts)
                    p.animate(1248)
                    p.addXp(Skills.FLETCHING, log.shafts * 0.35)
                    p.message("You cut the logs into ${log.shafts} arrow shafts.")
                }
            }
        }
        repo.bindItemOnItem(FEATHER, SHAFT) {
            val p = player
            val count = minOf(15, p.inventory.getItemCount(FEATHER), p.inventory.getItemCount(SHAFT))
            if (count > 0 && p.inventory.remove(FEATHER, count).hasSucceeded() && p.inventory.remove(SHAFT, count).hasSucceeded()) {
                p.inventory.add(HEADLESS, count)
                p.addXp(Skills.FLETCHING, count * 1.0)
                p.message("You attach feathers to $count arrow shafts.")
            }
        }
        for (bow in bowStrings) {
            repo.bindItemOnItem(bow.unstrungId, BOW_STRING) {
                val p = player
                if (p.getSkills().getCurrentLevel(Skills.FLETCHING) < bow.level) {
                    p.message("You need a Fletching level of ${bow.level} to string this bow.")
                    return@bindItemOnItem
                }
                if (p.inventory.remove(bow.unstrungId, 1).hasSucceeded() && p.inventory.remove(BOW_STRING, 1).hasSucceeded()) {
                    p.inventory.add(bow.strungId, 1)
                    p.animate(6678)
                    p.addXp(Skills.FLETCHING, bow.xp)
                    val name = runCatching { getItem(bow.strungId).name }.getOrDefault("bow")
                    p.message("You add a string to the $name.")
                }
            }
        }
        for ((uncut, cut, meta) in gems) {
            val (reqLvl, xp) = meta
            repo.bindItemOnItem(CHISEL, uncut) {
                val p = player
                if (p.getSkills().getCurrentLevel(Skills.CRAFTING) < reqLvl) {
                    p.message("You need a Crafting level of $reqLvl to cut this gem.")
                    return@bindItemOnItem
                }
                if (p.inventory.remove(uncut, 1).hasSucceeded()) {
                    p.inventory.add(cut, 1)
                    p.animate(888)
                    p.addXp(Skills.CRAFTING, xp)
                    val name = runCatching { getItem(cut).name.lowercase() }.getOrDefault("gem")
                    p.message("You cut the $name.")
                }
            }
        }
    }

    private fun bindHerblore() {
        for (h in herbs) {
            repo.bindItem(h.grimyId, 1) {
                val p = player
                val slot = p.getInteractingItemSlot()
                if (p.getSkills().getCurrentLevel(Skills.HERBLORE) < h.cleanLvl) {
                    p.message("You need a Herblore level of ${h.cleanLvl} to identify this herb.")
                    return@bindItem
                }
                if (p.inventory.remove(item = h.grimyId, amount = 1, beginSlot = slot).hasSucceeded()) {
                    p.inventory.add(item = h.cleanId, amount = 1, beginSlot = slot)
                    p.addXp(Skills.HERBLORE, h.cleanXp)
                    val name = runCatching { getItem(h.cleanId).name.lowercase() }.getOrDefault("herb")
                    p.message("You clean the dirt from the $name.")
                }
            }
            repo.bindItemOnItem(VIAL_WATER, h.cleanId) {
                val p = player
                if (p.getSkills().getCurrentLevel(Skills.HERBLORE) < h.brewLvl) {
                    p.message("You need a Herblore level of ${h.brewLvl} to make this potion.")
                    return@bindItemOnItem
                }
                if (p.inventory.remove(VIAL_WATER, 1).hasSucceeded() && p.inventory.remove(h.cleanId, 1).hasSucceeded()) {
                    p.inventory.add(h.unfId, 1)
                    p.animate(363)
                    p.message("You put the herb into the vial of water.")
                }
            }
            repo.bindItemOnItem(h.unfId, h.secondaryId) {
                val p = player
                if (p.getSkills().getCurrentLevel(Skills.HERBLORE) < h.brewLvl) {
                    p.message("You need a Herblore level of ${h.brewLvl} to mix this potion.")
                    return@bindItemOnItem
                }
                if (p.inventory.remove(h.unfId, 1).hasSucceeded() && p.inventory.remove(h.secondaryId, 1).hasSucceeded()) {
                    p.inventory.add(h.outPot3Id, 1)
                    p.animate(363)
                    p.addXp(Skills.HERBLORE, h.brewXp)
                    val name = runCatching { getItem(h.outPot3Id).name.lowercase() }.getOrDefault("potion")
                    p.message("You mix the ingredients to make a $name.")
                }
            }
        }
    }

    private suspend fun lightFire(task: QueueTask, p: Player, log: LogSpec, slot: Int) {
        if (!p.inventory.remove(item = log.logId, amount = 1).hasSucceeded()) return
        val fireTile = p.tile
        p.animate(733)
        task.wait(3)
        val fire = DynamicObject(id = FIRE_OBJ, type = 10, rot = 0, tile = fireTile)
        world.spawn(fire)
        p.addXp(Skills.FIREMAKING, log.fmXp)
        p.message("The fire catches and the logs begin to burn.")
        val west = fireTile.transform(-1, 0)
        if (world.canTraverse(fireTile, Direction.WEST, p, 1)) {
            p.moveTo(west)
        }
        world.queue {
            wait(90)
            if (world.isSpawned(fire)) world.remove(fire)
            world.spawn(GroundItem(592, 1, fireTile)) // Ashes
        }
        p.animate(-1)
    }

    private suspend fun cookCarried(task: QueueTask, p: Player, station: GameObject, isRange: Boolean, preferRaw: Int? = null) {
        val cookLvl = p.getSkills().getCurrentLevel(Skills.COOKING)
        val spec = if (preferRaw != null) {
            foods.firstOrNull { it.rawId == preferRaw }
        } else {
            foods.firstOrNull { p.inventory.contains(it.rawId) && cookLvl >= it.level }
                ?: foods.firstOrNull { p.inventory.contains(it.rawId) }
        }
        if (spec == null) {
            p.message("You have nothing raw to cook.")
            return
        }
        if (cookLvl < spec.level) {
            p.message("You need a Cooking level of ${spec.level} to cook this.")
            return
        }
        while (p.inventory.contains(spec.rawId) && station.isSpawned(world)) {
            p.animate(if (isRange) 896 else 897)
            task.wait(3)
            if (!p.inventory.remove(spec.rawId, 1).hasSucceeded()) break
            val rangeBonus = if (isRange) 4 else 0
            val burnChance = ((spec.stopBurnLvl - (cookLvl + rangeBonus)).toDouble() / 55.0).coerceIn(0.0, 0.55)
            val rawName = runCatching { getItem(spec.cookedId).name.lowercase() }.getOrDefault("food")
            if (world.randomDouble() < burnChance) {
                p.inventory.add(spec.burntId, 1)
                p.message("You accidentally burn the $rawName.")
            } else {
                p.inventory.add(spec.cookedId, 1)
                p.addXp(Skills.COOKING, spec.xp)
                p.message("You successfully cook the $rawName.")
            }
        }
        p.animate(-1)
    }

    private suspend fun smeltBest(task: QueueTask, p: Player, preferOre: Int? = null) {
        val lvl = p.getSkills().getCurrentLevel(Skills.SMITHING)
        val candidates = if (preferOre != null) {
            smelts.filter { it.primaryOre == preferOre || (it.altCopperTin && preferOre == 438) || (it.coalCount > 0 && preferOre == 453) }
        } else smelts
        val spec = candidates.firstOrNull { s ->
            lvl >= s.level && if (s.altCopperTin) {
                p.inventory.contains(436) && p.inventory.contains(438)
            } else {
                p.inventory.contains(s.primaryOre) && (s.coalCount == 0 || p.inventory.getItemCount(453) >= s.coalCount)
            }
        }
        if (spec == null) {
            p.message("You don't have the required ores or Smithing level to smelt a bar.")
            return
        }
        while (true) {
            val hasMats = if (spec.altCopperTin) {
                p.inventory.contains(436) && p.inventory.contains(438)
            } else {
                p.inventory.contains(spec.primaryOre) && (spec.coalCount == 0 || p.inventory.getItemCount(453) >= spec.coalCount)
            }
            if (!hasMats) break
            p.animate(899)
            task.wait(3)
            if (spec.altCopperTin) {
                if (!p.inventory.remove(436, 1).hasSucceeded() || !p.inventory.remove(438, 1).hasSucceeded()) break
            } else {
                if (!p.inventory.remove(spec.primaryOre, 1).hasSucceeded()) break
                if (spec.coalCount > 0 && !p.inventory.remove(453, spec.coalCount).hasSucceeded()) break
            }
            p.inventory.add(spec.barId, 1)
            p.addXp(Skills.SMITHING, spec.xp)
            val name = runCatching { getItem(spec.barId).name.lowercase() }.getOrDefault("bar")
            p.message("You retrieve a $name from the furnace.")
        }
        p.animate(-1)
    }

    private suspend fun smithFromPack(task: QueueTask, p: Player, preferBarId: Int? = null) {
        if (!p.inventory.contains(HAMMER)) {
            p.message("You need a hammer to smith on an anvil.")
            return
        }
        val lvl = p.getSkills().getCurrentLevel(Skills.SMITHING)
        val spec = (if (preferBarId != null) smithBars.filter { it.barId == preferBarId } else smithBars)
            .firstOrNull { p.inventory.contains(it.barId) }
        if (spec == null) {
            p.message("You need metal bars in your backpack to smith.")
            return
        }
        val bars = p.inventory.getItemCount(spec.barId)
        val (itemOut, cost, reqLvl) = when {
            bars >= 5 && lvl >= spec.bodyLvl -> Triple(spec.bodyId, 5, spec.bodyLvl)
            bars >= 2 && lvl >= spec.scimLvl -> Triple(spec.scimId, 2, spec.scimLvl)
            lvl >= spec.daggerLvl -> Triple(spec.daggerId, 1, spec.daggerLvl)
            else -> {
                p.message("You need a Smithing level of ${spec.daggerLvl} to work ${spec.name} bars.")
                return
            }
        }
        if (lvl < reqLvl) return
        p.animate(898)
        task.wait(3)
        if (p.inventory.remove(spec.barId, cost).hasSucceeded()) {
            p.inventory.add(itemOut, 1)
            p.addXp(Skills.SMITHING, spec.xpPerBar * cost)
            val name = runCatching { getItem(itemOut).name.lowercase() }.getOrDefault("item")
            p.message("You hammer $cost ${spec.name} bar(s) into a $name.")
        }
        p.animate(-1)
    }

    private suspend fun spinWool(task: QueueTask, p: Player) {
        if (!p.inventory.contains(WOOL)) {
            p.message("You need wool to spin into a ball of wool.")
            return
        }
        while (p.inventory.contains(WOOL)) {
            val slot = p.inventory.indexOfFirst { it?.id == WOOL }
            if (slot < 0) break
            p.animate(894)
            task.wait(2)
            if (p.inventory[slot]?.id != WOOL) break
            if (!p.inventory.remove(item = WOOL, amount = 1, beginSlot = slot).hasSucceeded()) break
            p.inventory.add(item = BALL_OF_WOOL, amount = 1, beginSlot = slot)
            p.addXp(Skills.CRAFTING, 2.5)
            p.message("You spin the sheeps wool into a nice ball of wool.")
        }
        p.animate(-1)
    }

    private suspend fun spinFlax(task: QueueTask, p: Player) {
        val craftLvl = p.getSkills().getCurrentLevel(Skills.CRAFTING)
        if (craftLvl < 10) {
            p.message("You need a Crafting level of 10 to spin flax.")
            return
        }
        if (!p.inventory.contains(FLAX)) {
            p.message("You need flax to spin into bowstrings.")
            return
        }
        while (p.inventory.contains(FLAX)) {
            p.animate(894)
            task.wait(2)
            if (!p.inventory.remove(FLAX, 1).hasSucceeded()) break
            p.inventory.add(BOW_STRING, 1)
            p.addXp(Skills.CRAFTING, 15.0)
            p.message("You spin the flax into a bow string.")
        }
        p.animate(-1)
    }
}
