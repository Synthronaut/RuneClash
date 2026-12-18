package org.alter.plugins.content.runeclash

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.openrune.cache.CacheManager.getItem
import dev.openrune.cache.CacheManager.getItems
import dev.openrune.cache.CacheManager.getNpc
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.model.weightedTableBuilder.Loot
import org.alter.game.model.weightedTableBuilder.LootTable
import org.alter.game.model.weightedTableBuilder.TableType
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Loads OSRS combat stats, weakness bonuses, traits, and drop tables from
 * alter/data/colony/monsters-complete.json into World.plugins.npcCombatDefs on Colony startup,
 * tuning rare drops for single-player Survival and attaching Prayer Unlock Scrolls to bosses.
 */
class ColonyBestiaryLoader(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    private data class MonsterJson(
        val id: Int = -1,
        val name: String = "",
        val combat_level: Int = 0,
        val hitpoints: Int = 10,
        val attack_speed: Int = 4,
        val max_hit: Int = 1,
        val attack_type: List<String>? = null,
        val aggressive: Boolean = false,
        val poisonous: Boolean = false,
        val venomous: Boolean = false,
        val immune_poison: Boolean = false,
        val immune_venom: Boolean = false,
        val slayer_level: Int = 1,
        val slayer_xp: Double = 0.0,
        val attack_level: Int = 1,
        val strength_level: Int = 1,
        val defence_level: Int = 1,
        val magic_level: Int = 1,
        val ranged_level: Int = 1,
        val attack_bonus: Int = 0,
        val strength_bonus: Int = 0,
        val attack_magic: Int = 0,
        val magic_bonus: Int = 0,
        val attack_ranged: Int = 0,
        val ranged_bonus: Int = 0,
        val defence_stab: Int = 0,
        val defence_slash: Int = 0,
        val defence_crush: Int = 0,
        val defence_magic: Int = 0,
        val defence_ranged: Int = 0,
        val attributes: List<String>? = null,
        val category: List<String>? = null,
        val drops: List<DropJson>? = null,
    )

    private data class DropJson(
        val id: Int = -1,
        val name: String = "",
        val quantity: String? = "1",
        val noted: Boolean = false,
        val rarity: Double = 0.0,
        val rolls: Int = 1,
    )

    data class CombatProfile(val attackTypes: Set<String>, val maxHit: Int)

    companion object {
        const val SCROLL_PRESERVE = 21047 // Torn prayer scroll
        const val SCROLL_PIETY = 10886    // Prayer book (Chivalry + Piety)
        const val SCROLL_RIGOUR = 21034   // Dexterous prayer scroll
        const val SCROLL_AUGURY = 21079   // Arcane prayer scroll

        val combatProfiles = HashMap<Int, CombatProfile>()
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                loadDatabase(r)
            }
        }
    }

    private fun resolveDataFile(): Path? {
        val candidates = listOf(
            Path.of("../data/colony/monsters-complete.json"),
            Path.of("data/colony/monsters-complete.json"),
            Path.of("alter/data/colony/monsters-complete.json"),
        )
        return candidates.firstOrNull { Files.isRegularFile(it) }
    }

    private fun loadDatabase(r: PluginRepository) {
        val file = resolveDataFile()
        if (file == null) {
            println("ColonyBestiaryLoader: monsters-complete.json not found.")
            return
        }

        val validItemIds = getItems().keys
        val parsed: Map<String, MonsterJson> = Files.newBufferedReader(file).use { reader ->
            val type = object : TypeToken<Map<String, MonsterJson>>() {}.type
            Gson().fromJson(reader, type)
        } ?: return

        var added = 0
        var enriched = 0
        for (entry in parsed.values) {
            if (entry.id < 0) continue
            val npcDef = runCatching { getNpc(entry.id) }.getOrNull() ?: continue
            if (entry.combat_level <= 0 && npcDef.combatLevel <= 0) continue

            val existing = r.npcCombatDefs[entry.id]
            val bonuses = buildBonuses(entry)
            val styles = entry.attack_type?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
            combatProfiles[entry.id] = CombatProfile(styles, maxOf(1, entry.max_hit))
            val species = entry.attributes?.map { it.lowercase(Locale.ROOT) }?.toSet().orEmpty()
            val lootTables = buildLootTables(entry, validItemIds)

            if (existing == null) {
                r.npcCombatDefs[entry.id] = NpcCombatDef.DEFAULT.copy(
                    attack = maxOf(1, entry.attack_level),
                    defence = maxOf(1, entry.defence_level),
                    strength = maxOf(1, entry.strength_level),
                    hitpoints = maxOf(1, entry.hitpoints),
                    ranged = maxOf(1, entry.ranged_level),
                    magic = maxOf(1, entry.magic_level),
                    attackSpeed = if (entry.attack_speed > 0) entry.attack_speed else 4,
                    aggressiveRadius = if (entry.aggressive) 6 else 0,
                    aggroTargetDelay = if (entry.aggressive) 2 else 0,
                    aggressiveTimer = if (entry.aggressive) 1000 else 0,
                    poisonChance = if (entry.poisonous) 0.25 else 0.0,
                    venomChance = if (entry.venomous) 0.25 else 0.0,
                    slayerReq = maxOf(1, entry.slayer_level),
                    slayerXp = entry.slayer_xp,
                    bonuses = bonuses,
                    species = species,
                    LootTables = lootTables,
                    immunePoison = entry.immune_poison,
                    immuneVenom = entry.immune_venom,
                )
                added++
            } else {
                val mergedBonuses = if (existing.bonuses.size >= 14 && existing.bonuses.any { it != 0 }) existing.bonuses else bonuses
                val mergedLoot = when {
                    existing.LootTables.isNullOrEmpty() -> lootTables
                    lootTables == null -> existing.LootTables
                    else -> {
                        val combined = existing.LootTables!!.toMutableSet()
                        val hasTertiary = combined.any { it.tableType == TableType.TERTIARY }
                        if (!hasTertiary) {
                            combined += lootTables.filter { it.tableType == TableType.TERTIARY }
                        }
                        combined
                    }
                }
                r.npcCombatDefs[entry.id] = existing.copy(
                    attack = if (existing.attack <= 1 && entry.attack_level > 1) entry.attack_level else existing.attack,
                    strength = if (existing.strength <= 1 && entry.strength_level > 1) entry.strength_level else existing.strength,
                    defence = if (existing.defence <= 1 && entry.defence_level > 1) entry.defence_level else existing.defence,
                    magic = if (existing.magic <= 1 && entry.magic_level > 1) entry.magic_level else existing.magic,
                    ranged = if (existing.ranged <= 1 && entry.ranged_level > 1) entry.ranged_level else existing.ranged,
                    hitpoints = if (existing.hitpoints <= 10 && entry.hitpoints > 10) entry.hitpoints else existing.hitpoints,
                    aggressiveRadius = if (existing.aggressiveRadius <= 0 && entry.aggressive) 6 else existing.aggressiveRadius,
                    aggroTargetDelay = if (existing.aggroTargetDelay <= 0 && entry.aggressive) 2 else existing.aggroTargetDelay,
                    poisonChance = if (existing.poisonChance <= 0.0 && entry.poisonous) 0.25 else existing.poisonChance,
                    venomChance = if (existing.venomChance <= 0.0 && entry.venomous) 0.25 else existing.venomChance,
                    slayerReq = maxOf(existing.slayerReq, entry.slayer_level),
                    slayerXp = if (existing.slayerXp <= 0.0) entry.slayer_xp else existing.slayerXp,
                    bonuses = mergedBonuses,
                    species = if (existing.species.isEmpty()) species else existing.species,
                    LootTables = mergedLoot,
                    immunePoison = existing.immunePoison || entry.immune_poison,
                    immuneVenom = existing.immuneVenom || entry.immune_venom,
                )
                enriched++
            }
        }
        println("ColonyBestiaryLoader: loaded $added new + enriched $enriched NPC profiles/drop tables from $file.")
        for (npc in world.npcs.entries) {
            if (npc != null && npc.isSpawned()) {
                world.setNpcDefaults(npc)
            }
        }
    }

    private fun buildBonuses(e: MonsterJson): List<Int> = listOf(
        e.attack_bonus,   // 0: stab atk
        e.attack_bonus,   // 1: slash atk
        e.attack_bonus,   // 2: crush atk
        e.attack_magic,   // 3: magic atk
        e.attack_ranged,  // 4: ranged atk
        e.defence_stab,   // 5: stab def
        e.defence_slash,  // 6: slash def
        e.defence_crush,  // 7: crush def
        e.defence_magic,  // 8: magic def
        e.defence_ranged, // 9: ranged def
        e.strength_bonus, // 10: melee str
        e.ranged_bonus,   // 11: ranged str
        e.magic_bonus,    // 12: magic dmg
        0,                // 13: prayer
    )

    private fun parseQuantity(raw: String?): Pair<Int, Int> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 1 to 1
        val dash = text.indexOf('-')
        if (dash > 0) {
            val a = text.substring(0, dash).trim().toIntOrNull()
            val b = text.substring(dash + 1).trim().toIntOrNull()
            if (a != null && b != null && a > 0 && b >= a) return a to b
        }
        val single = text.substringBefore(',').trim().toIntOrNull()
        return if (single != null && single > 0) single to single else 1 to 1
    }

    private fun resolveItemId(baseId: Int, noted: Boolean, validItems: Set<Int>): Int? {
        if (baseId !in validItems) return null
        if (!noted) return baseId
        val def = runCatching { getItem(baseId) }.getOrNull() ?: return baseId
        return if (def.notedId > 0 && def.notedId in validItems) def.notedId else baseId
    }

    private fun buildLootTables(entry: MonsterJson, validItems: Set<Int>): MutableSet<LootTable>? {
        val tables = mutableSetOf<LootTable>()
        val alwaysDrops = mutableSetOf<Loot>()
        val weightedMain = mutableListOf<Pair<Loot, Int>>()

        val rawDrops = entry.drops.orEmpty()
        for (d in rawDrops) {
            val itemId = resolveItemId(d.id, d.noted, validItems) ?: continue
            val (minQ, maxQ) = parseQuantity(d.quantity)
            if (d.rarity >= 0.999) {
                alwaysDrops += Loot(item = itemId, min = minQ, max = maxQ)
            } else if (d.rarity > 0.0) {
                // Single-player Survival boost on very rare MMO rates (< 1/50 -> ~3x)
                val tuned = if (d.rarity < 0.02) (d.rarity * 3.0).coerceAtMost(0.05) else d.rarity
                val rawWeight = (tuned * 10000.0).roundToInt().coerceAtLeast(5)
                weightedMain += Loot(item = itemId, min = minQ, max = maxQ, weight = rawWeight) to rawWeight
            }
        }

        if (alwaysDrops.isNotEmpty()) {
            tables += LootTable(TableType.ALWAYS, tableWeight = 0, drops = alwaysDrops)
        }

        if (weightedMain.isNotEmpty()) {
            val totalRaw = weightedMain.sumOf { it.second }
            val scale = if (totalRaw > 10000) 10000.0 / totalRaw else 1.0
            val mainSet = mutableSetOf<Loot>()
            for ((loot, rawW) in weightedMain) {
                val w = (rawW * scale).roundToInt().coerceAtLeast(1)
                mainSet += loot.copy(weight = w)
            }
            val sumW = mainSet.sumOf { it.weight ?: 0 }
            if (sumW > 0) {
                tables += LootTable(TableType.MAIN, tableWeight = sumW, drops = mainSet)
            }
        }

        // Attach attainable boss & elite Prayer Unlock Scrolls
        val tertiaryDrops = buildPrayerScrollDrops(entry, validItems)
        if (tertiaryDrops.isNotEmpty()) {
            tables += LootTable(TableType.TERTIARY, tableWeight = null, drops = tertiaryDrops)
        }

        return if (tables.isEmpty()) null else tables
    }

    private fun buildPrayerScrollDrops(entry: MonsterJson, validItems: Set<Int>): MutableSet<Loot> {
        val out = mutableSetOf<Loot>()
        val lower = entry.name.lowercase(Locale.ROOT)
        val cats = entry.category?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        val isBoss = cats.contains("boss") || entry.combat_level >= 150
        val isBarrows = lower in setOf(
            "ahrim the blighted", "dharok the wretched", "guthan the infested",
            "karil the tainted", "torag the corrupted", "verac the defiled",
        )

        if (SCROLL_PRESERVE in validItems &&
            (lower.contains("dark wizard") || lower.contains("hill giant") || lower.contains("moss giant") ||
                lower.contains("green dragon") || lower.contains("lesser demon"))
        ) {
            out += Loot(item = SCROLL_PRESERVE, min = 1, max = 1, weight = if (entry.combat_level >= 70) 8 else 12, announce = true)
        }

        if (SCROLL_PIETY in validItems && (isBarrows || lower.contains("lesser demon") || lower.contains("black dragon") || isBoss)) {
            out += Loot(item = SCROLL_PIETY, min = 1, max = 1, weight = if (isBarrows || isBoss) 8 else 12, announce = true)
        }

        if ((isBarrows || isBoss || lower.contains("king black dragon")) &&
            SCROLL_RIGOUR in validItems && SCROLL_AUGURY in validItems
        ) {
            val denom = if (lower.contains("king black dragon")) 6 else 10
            out += Loot(item = SCROLL_RIGOUR, min = 1, max = 1, weight = denom, announce = true)
            out += Loot(item = SCROLL_AUGURY, min = 1, max = 1, weight = denom, announce = true)
        }
        return out
    }
}
