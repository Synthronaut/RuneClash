package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import dev.openrune.cache.CacheManager.getNpc
import dev.openrune.cache.CacheManager.getObject
import org.alter.api.Skills
import org.alter.api.ext.message
import org.alter.game.fs.ObjectExamineHolder
import org.alter.game.model.ExamineEntityType
import org.alter.game.model.World
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.model.entity.Player
import org.alter.game.model.weightedTableBuilder.Loot
import org.alter.game.model.weightedTableBuilder.LootTable
import org.alter.game.model.weightedTableBuilder.TableType
import org.alter.plugins.content.items.food.Food
import org.alter.rscm.RSCM.getRSCM
import java.util.Locale
import kotlin.math.floor

/**
 * Replaces vanilla one-line examines with rich, color-coded stat, weakness,
 * drop-table, and live day/night/weather buff cards directly inside the chat box.
 */
internal class ColonyExamine(
    private val world: World,
    private val clock: ColonyClock,
    private val monsterBuffs: ColonyMonsterBuffs,
) {
    private val foodById: Map<Int, Food> by lazy {
        val map = hashMapOf<Int, Food>()
        for (food in Food.values) {
            val id = runCatching { getRSCM(food.item) }.getOrNull() ?: continue
            if (id >= 0) map[id] = food
        }
        map
    }

    fun handle(p: Player, id: Int, type: ExamineEntityType): Boolean {
        when (type) {
            ExamineEntityType.ITEM -> sendItemCard(p, id)
            ExamineEntityType.NPC -> sendNpcCard(p, id)
            ExamineEntityType.OBJECT -> sendObjectCard(p, id)
        }
        return true
    }

    private fun sendItemCard(p: Player, id: Int) {
        val def = runCatching { getItem(id) }.getOrNull()
        if (def == null) {
            p.message("<col=ff9d4d>[Examine]</col> Unknown item (#$id).")
            return
        }
        val slot = slotName(def.equipSlot)
        val food = foodById[id]
        val spd = if (def.attackSpeed > 0) " | ${def.attackSpeed}t/${"%.1f".format(Locale.US, def.attackSpeed * 0.6)}s" else ""
        val kindTag = when {
            food != null -> "Consumable"
            slot != null -> "$slot$spd"
            else -> "Item"
        }
        p.message("<col=ffd382>== ${def.name}</col> <col=b8b09c>($kindTag)</col> <col=ffd382>==</col>")

        if (food != null) {
            val extras = buildList {
                if (food.comboFood) add("Combo food")
                if (food.overheal) add("Overheals")
                add("${food.tickDelay}t eat delay")
            }.joinToString(" | ")
            p.message("<col=7ce88c>Food:</col> Heals <col=7ce88c>+${food.heal} HP</col> <col=b8b09c>($extras)</col>")
        }

        val scroll = PrayerScrollsPlugin.byItemId(id)
        if (scroll != null) {
            p.message("<col=ffe680>Unlock:</col> Consume on a survivor to permanently unlock <col=7ce88c>${scroll.label}</col> <col=b8b09c>(${scroll.requirementHint})</col>")
        }

        val bonuses = runCatching { def.bonuses }.getOrNull()
        if (bonuses != null && bonuses.size >= 14) {
            if ((0..4).any { bonuses[it] != 0 }) {
                p.message(
                    "<col=ff9d4d>Atk:</col> Stab ${signed(bonuses[0])} | Slash ${signed(bonuses[1])} | " +
                        "Crush ${signed(bonuses[2])} | Mag ${signed(bonuses[3])} | Rng ${signed(bonuses[4])}"
                )
            }
            if ((5..9).any { bonuses[it] != 0 }) {
                p.message(
                    "<col=9cd8ff>Def:</col> Stab ${signed(bonuses[5])} | Slash ${signed(bonuses[6])} | " +
                        "Crush ${signed(bonuses[7])} | Mag ${signed(bonuses[8])} | Rng ${signed(bonuses[9])}"
                )
            }
            val power = buildList {
                if (bonuses[10] != 0) add("Str ${signed(bonuses[10])}")
                if (bonuses[11] != 0) add("RngStr ${signed(bonuses[11])}")
                if (bonuses[12] != 0) add("MagDmg ${signed(bonuses[12])}%")
                if (bonuses[13] != 0) add("Pray ${signed(bonuses[13])}")
            }
            if (power.isNotEmpty()) {
                p.message("<col=ffe680>Power:</col> ${power.joinToString(" | ")}")
            }
        }

        val reqs = def.skillReqs?.byte2ByteEntrySet()?.mapNotNull { entry ->
            val skillId = entry.byteKey.toInt() and 0xff
            val lvl = entry.byteValue.toInt() and 0xff
            if (lvl <= 1) return@mapNotNull null
            val skillName = runCatching { Skills.getSkillName(world, skillId) }.getOrNull() ?: "Skill#$skillId"
            "$skillName $lvl"
        }.orEmpty()
        if (reqs.isNotEmpty()) {
            p.message("<col=ff7a5c>Reqs:</col> ${reqs.joinToString(", ")}")
        }

        val lore = cleanLore(def.examine)
        val trade = if (def.isTradeable) "Tradeable" else "Untradeable"
        val meta = "Value: ${"%,d".format(Locale.US, def.cost)} gp | Wt: ${"%.1f".format(Locale.US, def.weight)} kg | $trade"
        p.message(if (lore != null) "<col=b8b09c>$meta | $lore</col>" else "<col=b8b09c>$meta</col>")
    }

    private fun sendNpcCard(p: Player, id: Int) {
        val def = runCatching { getNpc(id) }.getOrNull()
        if (def == null) {
            p.message("<col=ff9d4d>[Examine]</col> Unknown creature (#$id).")
            return
        }
        val combat = world.plugins.npcCombatDefs[id]
        val sizeSuffix = if (def.size > 1) " | ${def.size}x${def.size}" else ""
        val lvlTag = if (def.combatLevel > 0) "<col=ff9d4d>(Lvl ${def.combatLevel}$sizeSuffix)</col>" else "<col=b8b09c>(NPC)</col>"
        p.message("<col=ffd382>== ${def.name}</col> $lvlTag <col=ffd382>==</col>")

        val profile = monsterBuffs.evaluate(def.name, def.combatLevel, combat)
        if (combat != null) {
            val c = combat
            p.message(
                "<col=ff7a5c>HP:</col> ${c.hitpoints} | <col=ff9d4d>Atk</col> ${c.attack} | " +
                    "<col=ff9d4d>Str</col> ${c.strength} | <col=9cd8ff>Def</col> ${c.defence} | " +
                    "<col=c89eff>Mag</col> ${c.magic} | <col=7ce88c>Rng</col> ${c.ranged}"
            )

            val defs = (0..4).map { idx -> bonusShort(idx) to (c.bonuses.getOrNull(5 + idx) ?: 0) }
            val minDef = defs.minOf { it.second }
            val maxDef = defs.maxOf { it.second }
            if (minDef == maxDef) {
                p.message("<col=7ce88c>Weak vs:</col> <col=b8b09c>Balanced (${signed(minDef)} all defences)</col>")
            } else {
                val weak = defs.filter { it.second == minDef }.joinToString(", ") { "${it.first} (${signed(it.second)})" }
                val strong = defs.filter { it.second == maxDef }.joinToString(", ") { "${it.first} (${signed(it.second)})" }
                p.message("<col=7ce88c>Weak vs:</col> $weak | <col=ff9d4d>Strong vs:</col> $strong")
            }

            if (profile.activeLabels.isNotEmpty()) {
                p.message("<col=9cd8ff>Active Buffs:</col> ${profile.activeLabels.joinToString(" | ")}")
            } else {
                p.message("<col=b8b09c>Active Buffs:</col> None active right now")
            }
            p.message("<col=d8e0e5>Cycle Rule:</col> ${profile.ruleSummary}")

            val baseMax = floor(0.5 + (maxOf(c.strength, c.ranged, 1) + 9.0) * ((c.bonuses.getOrNull(10) ?: 0) + 64.0) / 640.0).toInt()
            val effMax = maxOf(1, floor(baseMax * profile.dmgMultiplier).toInt())
            val traits = buildList {
                add("Spd ${c.attackSpeed}t (${"%.1f".format(Locale.US, c.attackSpeed * 0.6)}s)")
                add("Est.Max $effMax")
                add("Respawn ${"%.0f".format(Locale.US, c.respawnDelay * 0.6)}s")
                if (c.aggressiveRadius > 0 || profile.nocturnalAggro) add("<col=ff7a5c>Aggressive</col>")
                if (c.poisonChance > 0.0) add("<col=7ce88c>Poisonous</col>")
                if (c.venomChance > 0.0) add("<col=7ce88c>Venomous</col>")
                if (c.slayerReq > 1) add("<col=ffe680>Slayer ${c.slayerReq}</col>")
            }
            p.message("<col=d8e0e5>Traits:</col> ${traits.joinToString(" | ")}")

            val immunities = buildList {
                if (c.immunePoison) add("Poison")
                if (c.immuneVenom) add("Venom")
                if (c.immuneCannons) add("Cannons")
            }
            if (immunities.isNotEmpty()) {
                p.message("<col=ff9d4d>Immunities:</col> ${immunities.joinToString(", ")}")
            }

            sendDropsSummary(p, c.LootTables)
        } else if (def.combatLevel > 0) {
            val c = NpcCombatDef.DEFAULT
            p.message("<col=ff7a5c>HP:</col> ${c.hitpoints} <col=b8b09c>(default stats - no custom combat profile yet)</col>")
            if (profile.activeLabels.isNotEmpty()) {
                p.message("<col=9cd8ff>Active Buffs:</col> ${profile.activeLabels.joinToString(" | ")}")
            }
            p.message("<col=d8e0e5>Cycle Rule:</col> ${profile.ruleSummary}")
            p.message("<col=b8b09c>Drops:</col> No drop table assigned yet.")
        } else {
            val actions = def.actions.filterNotNull().filter { it.isNotBlank() && !it.equals("Examine", true) && !it.equals("hidden", true) }
            if (actions.isNotEmpty()) {
                p.message("<col=7ce88c>Actions:</col> ${actions.joinToString(", ")}")
            }
        }

        val lore = cleanLore(def.examine)
        if (lore != null) {
            p.message("<col=b8b09c>$lore</col>")
        }
    }

    private fun sendDropsSummary(p: Player, tables: Set<LootTable>?) {
        if (tables.isNullOrEmpty()) {
            p.message("<col=b8b09c>Drops:</col> No drop table assigned yet.")
            return
        }
        val alwaysDrops = tables.filter { it.tableType == TableType.ALWAYS }
            .flatMap { it.drops }
            .mapNotNull { formatLoot(it, null, isTertiary = false) }
        if (alwaysDrops.isNotEmpty()) {
            p.message("<col=7ce88c>Always Drops:</col> ${alwaysDrops.take(5).joinToString(", ")}")
        }

        val mainEntries = mutableListOf<Pair<Int, String>>()
        for (tbl in tables.filter { it.tableType == TableType.MAIN || it.tableType == TableType.PRE_ROLL }) {
            val tw = tbl.tableWeight ?: tbl.drops.sumOf { it.weight ?: 0 }
            for (loot in tbl.drops) {
                val txt = formatLoot(loot, tw, isTertiary = false) ?: continue
                mainEntries += (loot.weight ?: 0) to txt
            }
        }
        if (mainEntries.isNotEmpty()) {
            val sorted = mainEntries.sortedByDescending { it.first }
            val shown = sorted.take(8).joinToString(", ") { it.second }
            val extra = if (sorted.size > 8) " (+${sorted.size - 8} more)" else ""
            p.message("<col=ffd382>Notable Drops:</col> $shown$extra")
        }

        val rareDrops = tables.filter { it.tableType == TableType.TERTIARY }
            .flatMap { it.drops }
            .mapNotNull { formatLoot(it, null, isTertiary = true) }
        if (rareDrops.isNotEmpty()) {
            p.message("<col=c89eff>Rare Drops:</col> ${rareDrops.take(4).joinToString(", ")}")
        }
    }

    private fun formatLoot(loot: Loot, tableWeight: Int?, isTertiary: Boolean): String? {
        val id = when (val raw = loot.item) {
            is Int -> raw
            is String -> runCatching { getRSCM(raw) }.getOrNull()
            else -> null
        } ?: return null
        val name = runCatching { getItem(id).name }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: "Item#$id"
        val qty = when {
            loot.max > loot.min -> " x${loot.min}-${loot.max}"
            loot.min > 1 -> " x${loot.min}"
            else -> ""
        }
        val w = loot.weight ?: 0
        val odds = when {
            isTertiary && w > 0 -> " (1/$w)"
            tableWeight != null && tableWeight > 0 && w > 0 -> " (${"%.1f".format(Locale.US, w * 100.0 / tableWeight)}%)"
            else -> ""
        }
        return "$name$qty$odds"
    }

    private fun sendObjectCard(p: Player, id: Int) {
        val def = runCatching { getObject(id) }.getOrNull()
        val name = def?.name?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: "Object #$id"
        val actions = def?.actions?.filterNotNull()?.filter { it.isNotBlank() && !it.equals("Examine", true) && !it.equals("hidden", true) }.orEmpty()
        val tag = classifyObject(name, actions)
        p.message("<col=ffd382>== $name</col> <col=b8b09c>($tag)</col> <col=ffd382>==</col>")
        if (actions.isNotEmpty()) {
            p.message("<col=7ce88c>Actions:</col> ${actions.joinToString(", ")}")
        }
        val lore = cleanLore(ObjectExamineHolder.EXAMINES.get(id))
        if (lore != null) {
            p.message("<col=b8b09c>$lore</col>")
        }
    }

    private fun classifyObject(name: String, actions: List<String>): String {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            actions.any { it.equals("Chop down", true) } -> "Tree"
            actions.any { it.equals("Mine", true) } -> "Mine"
            lower.contains("bank") || lower.contains("deposit box") -> "Bank"
            lower.contains("altar") -> "Shrine"
            lower in setOf("furnace", "anvil", "range", "cooking range", "spinning wheel", "loom") -> "Workstation"
            else -> "Object"
        }
    }

    private fun slotName(slot: Int): String? =
        when (slot) {
            0 -> "Head"
            1 -> "Cape"
            2 -> "Neck"
            3 -> "Weapon"
            4 -> "Body"
            5 -> "Shield"
            7 -> "Legs"
            9 -> "Hands"
            10 -> "Feet"
            12 -> "Ring"
            13 -> "Ammo"
            else -> null
        }

    private fun bonusShort(idx: Int): String =
        when (idx) {
            0 -> "Stab"
            1 -> "Slash"
            2 -> "Crush"
            3 -> "Mag"
            4 -> "Rng"
            else -> "?"
        }

    private fun signed(n: Int): String = if (n > 0) "+$n" else "$n"

    private fun cleanLore(raw: String?): String? {
        if (raw == null) return null
        val t = raw.trim()
        return if (t.isEmpty() || t.equals("null", ignoreCase = true)) null else t
    }
}
