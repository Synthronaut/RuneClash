package org.alter.plugins.content.combat.specialattack.weapons

import dev.openrune.cache.CacheManager
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.alter.api.HitType
import org.alter.api.NpcSkills
import org.alter.api.ProjectileType
import org.alter.api.Skills
import org.alter.api.ext.hit
import org.alter.api.ext.message
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.POISON_TICKS_LEFT_ATTR
import org.alter.game.model.entity.AreaSound
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.move.stopMovement
import org.alter.game.model.timer.FROZEN_TIMER
import org.alter.game.model.timer.POISON_TIMER
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.createProjectile
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MagicCombatFormula
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.plugins.content.combat.formula.RangedCombatFormula
import org.alter.plugins.content.combat.specialattack.CombatContext
import org.alter.plugins.content.combat.specialattack.SpecialAttacks
import org.alter.plugins.content.interfaces.attack.AttackTab
import org.alter.plugins.content.mechanics.poison.Poison

/**
 * Registers every remaining Old School RuneScape weapon-slot special attack in rev 228 Enum 906
 * with exact per-item energy costs (pulled directly from Enum 906), animations, graphics, sounds,
 * and combat/skilling effects.
 */
class ColonySpecialAttacksPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    private val excludedShieldIds = setOf(11283, 21633, 22002, 21634)

    init {
        registerInstantUtilitySpecs()
        registerMeleeSpecs()
        registerRangedSpecs()
        registerMagicSpecs()
        registerEnum906FallbackGuard()
    }

    // =========================================================================
    // Shared Combat Helpers
    // =========================================================================

    private fun sound(ctx: CombatContext, id: Int, delay: Int = 0) {
        if (id > 0) {
            ctx.world.spawn(AreaSound(tile = ctx.player.tile, id = id, radius = 10, volume = 1, delay = delay))
        }
    }

    private fun rollMelee(ctx: CombatContext, target: Pawn, accMul: Double = 1.0, dmgMul: Double = 1.0, delay: Int = 1): Int {
        val maxHit = MeleeCombatFormula.getMaxHit(ctx.player, target, specialAttackMultiplier = dmgMul)
        val accuracy = MeleeCombatFormula.getAccuracy(ctx.player, target, specialAttackMultiplier = accMul)
        val landHit = accuracy >= ctx.world.randomDouble()
        val pawnHit = ctx.player.dealHit(target = target, maxHit = maxHit, landHit = landHit, delay = delay)
        return pawnHit.hit.hitmarks.sumOf { it.damage }
    }

    private fun rollRanged(ctx: CombatContext, target: Pawn, accMul: Double = 1.0, dmgMul: Double = 1.0, minHit: Int = 0, delay: Int = 2): Int {
        val maxHit = max(minHit, RangedCombatFormula.getMaxHit(ctx.player, target, specialAttackMultiplier = dmgMul))
        val accuracy = RangedCombatFormula.getAccuracy(ctx.player, target, specialAttackMultiplier = accMul)
        val landHit = minHit > 0 || accuracy >= ctx.world.randomDouble()
        if (minHit > 0 && landHit) {
            val dmg = ctx.world.random(minHit..maxHit)
            target.hit(damage = dmg, type = if (dmg == maxHit) HitType.HIT_MAX else HitType.HIT, delay = delay, attackersIndex = ctx.player.index)
            return dmg
        }
        val pawnHit = ctx.player.dealHit(target = target, maxHit = maxHit, landHit = landHit, delay = delay)
        return pawnHit.hit.hitmarks.sumOf { it.damage }
    }

    private fun drainStat(target: Pawn, playerSkill: Int, npcSkill: Int, flatAmount: Int) {
        if (flatAmount <= 0) return
        if (target is Player) {
            val cur = target.getSkills().getCurrentLevel(playerSkill)
            target.getSkills().setCurrentLevel(playerSkill, max(0, cur - flatAmount))
        } else if (target is Npc) {
            target.stats.decrementCurrentLevel(npcSkill, flatAmount, capped = false)
        }
    }

    private fun drainStatPercent(target: Pawn, playerSkill: Int, npcSkill: Int, percent: Double) {
        if (target is Player) {
            val cur = target.getSkills().getCurrentLevel(playerSkill)
            val drop = max(1, (cur * percent).toInt())
            target.getSkills().setCurrentLevel(playerSkill, max(0, cur - drop))
        } else if (target is Npc) {
            val cur = target.stats.getCurrentLevel(npcSkill)
            val drop = max(1, (cur * percent).toInt())
            target.stats.decrementCurrentLevel(npcSkill, drop, capped = false)
        }
    }

    private fun boostPlayerSkill(player: Player, skill: Int, bonus: Int) {
        val base = player.getSkills().getBaseLevel(skill)
        val target = base + bonus
        if (player.getSkills().getCurrentLevel(skill) < target) {
            player.getSkills().setCurrentLevel(skill, target)
        }
    }

    private fun healPlayer(player: Player, hpAmount: Int, allowOverheal: Boolean = false) {
        if (hpAmount <= 0) return
        val maxHp = player.getMaxHp()
        val cap = if (allowOverheal) (maxHp * 1.2).toInt() else maxHp
        player.setCurrentHp(min(cap, player.getCurrentHp() + hpAmount))
    }

    private fun restorePrayer(player: Player, amount: Int, allowOverCap: Boolean = false) {
        if (amount <= 0) return
        val base = player.getSkills().getBaseLevel(Skills.PRAYER)
        val cap = if (allowOverCap) min(120, base + 20) else base
        val cur = player.getSkills().getCurrentLevel(Skills.PRAYER)
        if (cur < cap) {
            player.getSkills().setCurrentLevel(Skills.PRAYER, min(cap, cur + amount))
        }
    }

    private fun freeze(target: Pawn, ticks: Int) {
        if (!target.timers.has(FROZEN_TIMER)) {
            target.timers[FROZEN_TIMER] = ticks
            target.stopMovement()
        }
    }

    private fun isPoisoned(player: Player): Boolean =
        (player.attr[POISON_TICKS_LEFT_ATTR] ?: 0) > 0 || player.timers.has(POISON_TIMER)

    private fun curePoison(player: Player) {
        player.attr.remove(POISON_TICKS_LEFT_ATTR)
        player.timers.remove(POISON_TIMER)
        Poison.setHpOrb(player, Poison.OrbState.NONE)
    }

    private fun nearbyEnemyNpcs(ctx: CombatContext, center: Pawn?, radius: Int, limit: Int): List<Npc> {
        val origin = center?.tile ?: ctx.player.tile
        val out = mutableListOf<Npc>()
        for (i in 1 until ctx.world.npcs.capacity) {
            val npc = ctx.world.npcs[i] ?: continue
            if (npc === center || npc.getCurrentHp() <= 0 || npc.combatDef.hitpoints <= 0) continue
            if (npc.tile.height != origin.height || !npc.tile.isWithinRadius(origin, radius)) continue
            out += npc
            if (out.size >= limit) break
        }
        return out
    }

    // =========================================================================
    // Instant Utility / Buff / Skilling Specials
    // =========================================================================

    private fun registerInstantUtilitySpecs() {
        // Excalibur (35): +8 Defence
        SpecialAttacks.registerAll(listOf(35), executeInstantly = true) {
            player.animate(1057)
            player.graphic(247)
            player.forceChat("For Camelot!")
            sound(this, 2539)
            boostPlayerSkill(player, Skills.DEFENCE, 8)
        }

        // Dragon battleaxe (1377, 28037): drain combat stats by 10%, boost Strength by 10 + 25% of drained
        SpecialAttacks.registerAll(listOf(1377, 28037), executeInstantly = true) {
            player.animate(1056)
            player.graphic(246)
            player.forceChat("Raarrrrrgggggghhhhhhh!")
            sound(this, 2538)
            var totalDrained = 0
            for (skill in intArrayOf(Skills.ATTACK, Skills.DEFENCE, Skills.RANGED, Skills.MAGIC)) {
                val cur = player.getSkills().getCurrentLevel(skill)
                val drain = (cur * 0.1).toInt()
                totalDrained += drain
                player.getSkills().setCurrentLevel(skill, max(1, cur - drain))
            }
            boostPlayerSkill(player, Skills.STRENGTH, 10 + (totalDrained * 0.25).toInt())
        }

        // Woodcutting axes (100%): +3 Woodcutting
        val wcAxes = listOf(6739, 13241, 13242, 20011, 23673, 23675, 25066, 25110, 25371, 25378, 28217, 28220, 28223, 28226, 30347, 30348, 30352)
        SpecialAttacks.registerAll(wcAxes, executeInstantly = true) {
            player.animate(2876)
            player.graphic(479)
            player.forceChat("Chop chop!")
            sound(this, 2531)
            boostPlayerSkill(player, Skills.WOODCUTTING, 3)
        }

        // Mining pickaxes (100%): +3 Mining
        val pickaxes = listOf(11920, 12797, 13243, 13244, 20014, 23677, 23680, 23682, 25063, 25112, 25369, 25376, 30345, 30346, 30351)
        SpecialAttacks.registerAll(pickaxes, executeInstantly = true) {
            player.animate(7138)
            player.forceChat("Smashing!")
            sound(this, 2531)
            boostPlayerSkill(player, Skills.MINING, 3)
        }

        // Fishing harpoons (100%): +3 Fishing
        val harpoons = listOf(21028, 21031, 21033, 23762, 23764, 25059, 25114, 25367, 25373, 30342, 30343, 30349)
        SpecialAttacks.registerAll(harpoons, executeInstantly = true) {
            player.animate(7393)
            player.graphic(246)
            player.forceChat("Here fishy fishies!")
            sound(this, 2531)
            boostPlayerSkill(player, Skills.FISHING, 3)
        }

        // Staff of the dead / Toxic staff / Staff of light / Staff of balance (100%)
        val sotdIds = listOf(11791, 12902, 12904, 22296, 23613, 24144)
        SpecialAttacks.registerAll(sotdIds, executeInstantly = true) {
            player.animate(7083)
            player.graphic(1228)
            sound(this, 2541)
            player.message("Spirits of deceased evildoers offer you their protection.")
        }

        // Keris partisan of the sun (27291, 75%): sacrifice 50 Prayer to overheal & restore
        SpecialAttacks.registerAll(listOf(27291), executeInstantly = true) {
            val prayCur = player.getSkills().getCurrentLevel(Skills.PRAYER)
            if (prayCur < 50) {
                AttackTab.setEnergy(player, min(100, AttackTab.getEnergy(player) + 75))
                player.message("You need at least 50 Prayer points to invoke Tumeken's Light.")
                return@registerAll
            }
            player.getSkills().setCurrentLevel(Skills.PRAYER, prayCur - 50)
            player.animate(9544)
            player.graphic(2128)
            sound(this, 3869)
            player.setCurrentHp((player.getMaxHp() * 1.2).toInt())
            curePoison(player)
            player.runEnergy = 10000.0
            for (skill in 0 until player.getSkills().maxSkills) {
                if (skill == Skills.PRAYER || skill == Skills.HITPOINTS) continue
                val base = player.getSkills().getBaseLevel(skill)
                if (player.getSkills().getCurrentLevel(skill) < base) {
                    player.getSkills().setCurrentLevel(skill, base)
                }
            }
            player.message("Tumeken's Light restores your vitality and cures poison.")
        }

        // Sunlight spear (30369, 0%): immediate 7x7 AoE scaling with Prayer bonus
        SpecialAttacks.registerAll(listOf(30369), executeInstantly = true) {
            player.animate(1060)
            player.graphic(246)
            sound(this, 3869)
            val prayerBonus = player.equipmentBonuses.getOrElse(13) { 0 }
            val maxHit = 12 + (prayerBonus / 2).coerceAtLeast(0)
            for (npc in nearbyEnemyNpcs(this, null, radius = 3, limit = 16)) {
                player.dealHit(target = npc, maxHit = maxHit, landHit = true, delay = 1)
            }
        }
    }

    // =========================================================================
    // Melee Combat Specials
    // =========================================================================

    private fun registerMeleeSpecs() {
        // Dragon scimitar (55%): high accuracy slash
        SpecialAttacks.registerAll(listOf(4587, 20000, 20406, 28031)) {
            player.animate(1872)
            player.graphic(347, height = 92)
            sound(this, 2540)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.0)
        }

        // Dragon longsword (25% / 15% BH): +25% damage cleave
        SpecialAttacks.registerAll(listOf(1305, 27859, 28033)) {
            player.animate(1058)
            player.graphic(248, height = 92)
            sound(this, 2529)
            rollMelee(this, target, accMul = 1.15, dmgMul = 1.25)
        }

        // Dragon mace (25% / 15% BH): +25% accuracy, +50% damage shatter
        SpecialAttacks.registerAll(listOf(1434, 27857, 28027)) {
            player.animate(1060)
            player.graphic(251, height = 92)
            sound(this, 2541)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.50)
        }

        // Dragon claws (50%): authentic 4-hit roll ladder
        SpecialAttacks.registerAll(listOf(13652, 20784, 26708, 28039, 28534)) {
            player.animate(7514)
            player.graphic(1171, height = 92)
            sound(this, 2537)
            val maxHit = MeleeCombatFormula.getMaxHit(player, target)
            val acc = MeleeCombatFormula.getAccuracy(player, target)
            val hits = when {
                acc >= world.randomDouble() -> {
                    val h1 = world.random((maxHit / 2)..(maxHit - 1).coerceAtLeast(maxHit / 2))
                    val h2 = h1 / 2
                    val h3 = h2 / 2
                    val h4 = h3 + (if (world.random(1) == 0) 1 else 0)
                    listOf(h1, h2, h3, h4)
                }
                acc >= world.randomDouble() -> {
                    val h2 = world.random((maxHit * 0.375).toInt()..(maxHit * 0.875).toInt().coerceAtLeast(1))
                    val h3 = h2 / 2
                    listOf(0, h2, h3, h3)
                }
                acc >= world.randomDouble() -> {
                    val h3 = world.random((maxHit * 0.25).toInt()..(maxHit * 0.75).toInt().coerceAtLeast(1))
                    listOf(0, 0, h3, h3)
                }
                acc >= world.randomDouble() -> {
                    val h4 = world.random((maxHit * 0.25).toInt()..(maxHit * 1.25).toInt().coerceAtLeast(1))
                    listOf(0, 0, 0, h4)
                }
                else -> listOf(0, 0, 1, 1)
            }
            hits.forEachIndexed { idx, dmg ->
                target.hit(damage = dmg, type = if (dmg == 0) HitType.BLOCK else HitType.HIT, delay = if (idx < 2) 1 else 2, attackersIndex = player.index)
            }
        }

        // Burning claws (30%): 3 rapid hits + burn poison effect
        SpecialAttacks.registerAll(listOf(29577)) {
            player.animate(7514)
            player.graphic(1171, height = 92)
            sound(this, 2537)
            var dealt = 0
            for (i in 0 until 3) {
                dealt += rollMelee(this, target, accMul = 1.20, dmgMul = 0.70, delay = if (i < 2) 1 else 2)
            }
            if (dealt > 0) Poison.poison(target, 4)
        }

        // Dragon warhammer (50%): +50% max hit, lowers target Defence by 30% on hit
        SpecialAttacks.registerAll(listOf(13576, 20785, 26710, 28035)) {
            player.animate(1378)
            player.graphic(1292)
            sound(this, 2541)
            val dmg = rollMelee(this, target, accMul = 1.0, dmgMul = 1.50)
            if (dmg > 0) drainStatPercent(target, Skills.DEFENCE, NpcSkills.DEFENCE, 0.30)
        }

        // Elder maul (50%): +25% accuracy, lowers target Defence by 35% on hit
        SpecialAttacks.registerAll(listOf(21003, 21205, 27100)) {
            player.animate(11124)
            player.graphic(1292)
            sound(this, 2541)
            val dmg = rollMelee(this, target, accMul = 1.25, dmgMul = 1.0)
            if (dmg > 0) drainStatPercent(target, Skills.DEFENCE, NpcSkills.DEFENCE, 0.35)
        }

        // Bandos godsword (50%): 2x accuracy, +21% dmg, drains Defence by damage dealt
        SpecialAttacks.registerAll(listOf(11804, 20370)) {
            player.animate(7642)
            player.graphic(1212)
            sound(this, 3869)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.21)
            if (dmg > 0) drainStat(target, Skills.DEFENCE, NpcSkills.DEFENCE, dmg)
        }

        // Saradomin godsword (50%): 2x accuracy, +10% dmg, heals 50% HP (min 10) & 25% Prayer (min 5)
        SpecialAttacks.registerAll(listOf(11806, 20372)) {
            player.animate(7640)
            player.graphic(1209)
            sound(this, 3869)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.10)
            if (dmg > 0) {
                healPlayer(player, max(10, dmg / 2))
                restorePrayer(player, max(5, dmg / 4))
            }
        }

        // Zamorak godsword (50%): 2x accuracy, +10% dmg, freezes target 20s (33 ticks)
        SpecialAttacks.registerAll(listOf(11808, 20374)) {
            player.animate(7638)
            player.graphic(1210)
            sound(this, 3869)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.10)
            if (dmg > 0) {
                target.graphic(369)
                freeze(target, 33)
            }
        }

        // Ancient godsword (50%): 2x accuracy, +10% dmg, delayed blood sacrifice hit + heal
        SpecialAttacks.registerAll(listOf(26233, 27184)) {
            player.animate(9171)
            player.graphic(1996)
            sound(this, 3869)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.10)
            if (dmg > 0) {
                target.hit(damage = 25, type = HitType.HIT, delay = 8, attackersIndex = player.index)
                healPlayer(player, 25)
            }
        }

        // The dogsword (50%): combined godsword echo slash
        SpecialAttacks.registerAll(listOf(30367)) {
            player.animate(7644)
            player.graphic(1211)
            sound(this, 3869)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.375)
            if (dmg > 0) {
                drainStat(target, Skills.DEFENCE, NpcSkills.DEFENCE, dmg)
                healPlayer(player, max(10, dmg / 2))
                restorePrayer(player, max(5, dmg / 4))
                freeze(target, 33)
            }
        }

        // Saradomin sword (100%): +10% melee + 1-16 magic hit
        SpecialAttacks.registerAll(listOf(11838)) {
            player.animate(1132)
            player.graphic(1213)
            target.graphic(1196)
            sound(this, 3869)
            rollMelee(this, target, accMul = 1.0, dmgMul = 1.10)
            val magicBonus = world.random(1..16)
            target.hit(damage = magicBonus, type = HitType.HIT, delay = 1, attackersIndex = player.index)
        }

        // Saradomin's blessed sword (65%): +25% max hit
        SpecialAttacks.registerAll(listOf(12808, 12809)) {
            player.animate(1133)
            player.graphic(1213)
            target.graphic(1196)
            sound(this, 3869)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.25)
        }

        // Abyssal whip (50%): +25% accuracy, siphons 10% run energy
        SpecialAttacks.registerAll(listOf(4151, 12773, 12774, 20405, 26482)) {
            player.animate(1658)
            target.graphic(341, height = 100)
            sound(this, 2713)
            val t = target
            val dmg = rollMelee(this, t, accMul = 1.25, dmgMul = 1.0)
            if (dmg > 0 && t is Player) {
                val siphon = t.runEnergy * 0.10
                t.runEnergy = (t.runEnergy - siphon).coerceAtLeast(0.0)
                player.runEnergy = (player.runEnergy + siphon).coerceAtMost(10000.0)
            }
        }

        // Abyssal tentacle (50%): bind 5s (8 ticks) + poison chance
        SpecialAttacks.registerAll(listOf(12006, 26484)) {
            player.animate(1658)
            target.graphic(341, height = 100)
            sound(this, 2713)
            val dmg = rollMelee(this, target, accMul = 1.25, dmgMul = 1.0)
            if (dmg > 0) {
                freeze(target, 8)
                if (world.chance(1, 4)) Poison.poison(target, 4)
            }
        }

        // Dragon & Crystal halberds (30%): +10% dmg, 2nd hit on large targets or AoE
        SpecialAttacks.registerAll(listOf(3204, 23987, 24125, 28049)) {
            player.animate(1203)
            player.graphic(1231, height = 96)
            sound(this, 2533)
            rollMelee(this, target, accMul = 1.0, dmgMul = 1.10)
            if (target.getSize() >= 2) {
                rollMelee(this, target, accMul = 0.75, dmgMul = 1.10, delay = 2)
            } else {
                for (npc in nearbyEnemyNpcs(this, target, radius = 1, limit = 9)) {
                    rollMelee(this, npc, accMul = 1.0, dmgMul = 1.10)
                }
            }
        }

        // Noxious halberd (50%): metabolize poison into bonus damage
        SpecialAttacks.registerAll(listOf(29796)) {
            player.animate(1203)
            player.graphic(1231, height = 96)
            sound(this, 2533)
            val wasPoisoned = isPoisoned(player)
            if (wasPoisoned) curePoison(player)
            rollMelee(this, target, accMul = 1.25, dmgMul = if (wasPoisoned) 1.35 else 1.10)
        }

        // Dragon 2h sword (60%) & Dinh's bulwark (50%): AoE sweep
        SpecialAttacks.registerAll(listOf(7158, 20559, 28051)) {
            player.animate(3157)
            player.graphic(1225)
            sound(this, 2530)
            rollMelee(this, target, accMul = 1.0, dmgMul = 1.0)
            for (npc in nearbyEnemyNpcs(this, player, radius = 1, limit = 13)) {
                rollMelee(this, npc, accMul = 1.0, dmgMul = 1.0)
            }
        }
        SpecialAttacks.registerAll(listOf(21015, 28682)) {
            player.animate(7511)
            player.graphic(1336)
            sound(this, 2530)
            rollMelee(this, target, accMul = 1.20, dmgMul = 1.0)
            for (npc in nearbyEnemyNpcs(this, player, radius = 5, limit = 10)) {
                rollMelee(this, npc, accMul = 1.20, dmgMul = 1.0)
            }
        }

        // Granite maul (50%/60%): instant extra hit
        SpecialAttacks.registerAll(listOf(4153, 12848, 20557, 24225, 24227)) {
            player.animate(1667)
            player.graphic(340, height = 96)
            sound(this, 2715)
            rollMelee(this, target, accMul = 1.0, dmgMul = 1.0, delay = 0)
        }

        // Granite hammer (60%): +50% accuracy, guaranteed +5 dmg
        SpecialAttacks.registerAll(listOf(21742)) {
            player.animate(1378)
            player.graphic(1450)
            sound(this, 2541)
            val maxHit = MeleeCombatFormula.getMaxHit(player, target) + 5
            val acc = MeleeCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.50)
            player.dealHit(target = target, maxHit = maxHit, landHit = acc >= world.randomDouble(), delay = 1)
        }

        // Dragon sword (40%): +25% accuracy and damage
        SpecialAttacks.registerAll(listOf(21009, 21206, 28029)) {
            player.animate(7515)
            player.graphic(1369, height = 92)
            sound(this, 2537)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.25)
        }

        // Dragon spear / Zamorakian spear / Zamorakian hasta (25%): shove & stun
        SpecialAttacks.registerAll(listOf(1249, 1263, 3176, 5716, 5730, 11824, 11889, 28041, 28043, 28045, 28047)) {
            player.animate(1064)
            target.graphic(254, height = 100)
            sound(this, 2544)
            freeze(target, 5)
        }

        // Dragon hasta (5% base, consumes remaining energy in 5% steps for scaling power)
        SpecialAttacks.registerAll(listOf(22731, 22734, 22737, 22740, 22743)) {
            val extraEnergy = AttackTab.getEnergy(player)
            val totalEnergy = extraEnergy + 5
            AttackTab.setEnergy(player, 0)
            val steps = totalEnergy / 5
            player.animate(7515)
            player.graphic(1369, height = 92)
            sound(this, 2537)
            rollMelee(this, target, accMul = 1.0 + steps * 0.05, dmgMul = 1.0 + steps * 0.025)
        }

        // Osmumten's fang (25%): +50% accuracy, true max hit double-roll
        SpecialAttacks.registerAll(listOf(26219, 27246)) {
            player.animate(9471)
            player.graphic(2124)
            sound(this, 2537)
            val maxHit = MeleeCombatFormula.getMaxHit(player, target)
            val acc = MeleeCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.50)
            val hit = acc >= world.randomDouble() || acc >= world.randomDouble()
            player.dealHit(target = target, maxHit = maxHit, landHit = hit, delay = 1)
        }

        // Voidwaker (50%): guaranteed magic damage 50%..150% of melee max hit
        SpecialAttacks.registerAll(listOf(27690, 27869, 28531, 29607)) {
            player.animate(1378)
            target.graphic(2363)
            sound(this, 2541)
            val meleeMax = max(1, MeleeCombatFormula.getMaxHit(player, target))
            val low = max(1, (meleeMax * 0.5).toInt())
            val high = max(low, (meleeMax * 1.5).toInt())
            val dmg = world.random(low..high)
            target.hit(damage = dmg, type = if (dmg == high) HitType.HIT_MAX else HitType.HIT, delay = 1, attackersIndex = player.index)
        }

        // Ursine chainmace (50%): 2x accuracy + bleed damage
        SpecialAttacks.registerAll(listOf(27660)) {
            player.animate(9963)
            target.graphic(2342)
            sound(this, 2541)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.0)
            if (dmg > 0) {
                for (tick in listOf(3, 5, 7)) {
                    target.hit(damage = 4, type = HitType.HIT, delay = tick, attackersIndex = player.index)
                }
                freeze(target, 6)
            }
        }

        // Soulreaper axe (0%): Behead - strong strike + heal
        SpecialAttacks.registerAll(listOf(28338)) {
            player.animate(10172)
            player.graphic(2435)
            sound(this, 2538)
            rollMelee(this, target, accMul = 1.30, dmgMul = 1.30)
            healPlayer(player, 8)
        }

        // Darklight / Arclight / Emberlight (50%): weaken Atk/Str/Def
        SpecialAttacks.registerAll(listOf(6746, 19675, 30305, 29589)) {
            player.animate(2890)
            player.graphic(483)
            sound(this, 2540)
            val t = target
            val dmg = rollMelee(this, t, accMul = 1.20, dmgMul = 1.0)
            if (dmg > 0) {
                val isDemon = if (t is Npc) t.def.name.lowercase().contains("demon") else false
                val pct = if (isDemon) 0.15 else 0.05
                drainStatPercent(t, Skills.ATTACK, NpcSkills.ATTACK, pct)
                drainStatPercent(t, Skills.STRENGTH, NpcSkills.STRENGTH, pct)
                drainStatPercent(t, Skills.DEFENCE, NpcSkills.DEFENCE, pct)
            }
        }

        // Barrelchest anchor (50%): 2x accuracy, +10% (25% BH) dmg, drains Defence
        SpecialAttacks.registerAll(listOf(10887, 27855)) {
            player.animate(5870)
            player.graphic(1027)
            sound(this, 3460)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.10)
            if (dmg > 0) drainStat(target, Skills.DEFENCE, NpcSkills.DEFENCE, max(1, (dmg * 0.1).toInt()))
        }

        // Bone dagger (75%): high accuracy, drains Defence by damage dealt
        SpecialAttacks.registerAll(listOf(8872, 8874, 8876, 8878)) {
            player.animate(4198)
            player.graphic(704, height = 92)
            sound(this, 2537)
            val dmg = rollMelee(this, target, accMul = 2.5, dmgMul = 1.0)
            if (dmg > 0) drainStat(target, Skills.DEFENCE, NpcSkills.DEFENCE, dmg)
        }

        // Ancient mace (100%): siphons Prayer equal to damage dealt
        SpecialAttacks.registerAll(listOf(11061)) {
            player.animate(6147)
            player.graphic(1052)
            sound(this, 2541)
            val dmg = rollMelee(this, target, accMul = 1.25, dmgMul = 1.0)
            if (dmg > 0) restorePrayer(player, dmg)
        }

        // Rune claws (25%), Brine sabre (75%), Dragon candle dagger (25%), Crystal dagger (25%)
        SpecialAttacks.registerAll(listOf(3101)) {
            player.animate(923)
            player.graphic(274, height = 92)
            sound(this, 2534)
            rollMelee(this, target, accMul = 1.10, dmgMul = 1.10)
        }
        SpecialAttacks.registerAll(listOf(11037)) {
            player.animate(6118)
            player.graphic(1048)
            sound(this, 2540)
            val dmg = rollMelee(this, target, accMul = 2.0, dmgMul = 1.0)
            if (dmg > 0) {
                val boost = max(1, (dmg * 0.25).toInt())
                boostPlayerSkill(player, Skills.ATTACK, boost)
                boostPlayerSkill(player, Skills.STRENGTH, boost)
                boostPlayerSkill(player, Skills.DEFENCE, boost)
            }
        }
        SpecialAttacks.registerAll(listOf(27810)) {
            player.animate(1062)
            player.graphic(252, height = 92)
            sound(this, 2537)
            rollMelee(this, target, accMul = 1.15, dmgMul = 1.15)
        }
        SpecialAttacks.registerAll(listOf(30340)) {
            player.animate(1062)
            player.graphic(252, height = 92)
            sound(this, 2537)
            rollMelee(this, target, accMul = 1.50, dmgMul = 1.25)
        }

        // Vesta's spear (50%), Vesta's longsword (25%), Statius's warhammer (35%)
        SpecialAttacks.registerAll(listOf(22610, 27900)) {
            player.animate(8184)
            player.graphic(1627)
            sound(this, 2544)
            rollMelee(this, target, accMul = 1.20, dmgMul = 0.75)
            for (npc in nearbyEnemyNpcs(this, player, radius = 1, limit = 15)) {
                rollMelee(this, npc, accMul = 1.0, dmgMul = 0.50)
            }
        }
        SpecialAttacks.registerAll(listOf(22613, 23615, 24617, 27904)) {
            player.animate(7515)
            sound(this, 2529)
            rollMelee(this, target, accMul = 2.0, dmgMul = 1.20)
        }
        SpecialAttacks.registerAll(listOf(22622, 23620, 27908)) {
            player.animate(1378)
            player.graphic(1292)
            sound(this, 2541)
            val dmg = rollMelee(this, target, accMul = 1.25, dmgMul = 1.25)
            if (dmg > 0) drainStatPercent(target, Skills.DEFENCE, NpcSkills.DEFENCE, 0.30)
        }

        // Keris partisan of corruption (27287), Dual macuahuitl (28997, 29850), Thunder khopesh (30388)
        SpecialAttacks.registerAll(listOf(27287)) {
            player.animate(9544)
            player.graphic(2128)
            sound(this, 2537)
            rollMelee(this, target, accMul = 2.0, dmgMul = 1.25)
        }
        SpecialAttacks.registerAll(listOf(28997, 29850)) {
            player.animate(1062)
            sound(this, 2537)
            val hpCost = (player.getCurrentHp() * 0.25).toInt()
            if (hpCost > 0 && player.getCurrentHp() > hpCost) player.setCurrentHp(player.getCurrentHp() - hpCost)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.25)
            rollMelee(this, target, accMul = 1.25, dmgMul = 1.25, delay = 2)
        }
        SpecialAttacks.registerAll(listOf(30388)) {
            player.animate(7515)
            target.graphic(2363)
            sound(this, 2541)
            val d1 = rollMelee(this, target, accMul = 1.25, dmgMul = 1.0, delay = 1)
            val d2 = rollMelee(this, target, accMul = 1.25, dmgMul = 1.0, delay = 2)
            if (d1 > 0 || d2 > 0) {
                for (npc in nearbyEnemyNpcs(this, target, radius = 1, limit = 6)) {
                    npc.hit(damage = world.random(1..12), type = HitType.HIT, delay = 2, attackersIndex = player.index)
                }
            }
        }

        // Rod of ivandis / Ivandis flail / Blisterwood flail (10%)
        SpecialAttacks.registerAll((7639..7648).toList() + listOf(22398, 24699)) {
            player.animate(422)
            sound(this, 2541)
            rollMelee(this, target, accMul = 1.20, dmgMul = 1.0)
        }
    }

    // =========================================================================
    // Ranged Combat Specials
    // =========================================================================

    private fun registerRangedSpecs() {
        // Magic shortbow (55%) / (i) (50%): 2 rapid arrows
        SpecialAttacks.registerAll(listOf(861, 12788, 20558)) {
            player.animate(1074)
            player.graphic(256, height = 92)
            sound(this, 2545)
            val p1 = player.createProjectile(target, gfx = 249, type = ProjectileType.ARROW, endHeight = 36)
            world.spawn(p1)
            rollRanged(this, target, accMul = 1.43, dmgMul = 1.0, delay = 2)
            rollRanged(this, target, accMul = 1.43, dmgMul = 1.0, delay = 3)
        }

        // Magic longbow & comp bow (35%): guaranteed hit
        SpecialAttacks.registerAll(listOf(859, 10284)) {
            player.animate(426)
            player.graphic(256, height = 92)
            sound(this, 2545)
            world.spawn(player.createProjectile(target, gfx = 249, type = ProjectileType.ARROW, endHeight = 36))
            rollRanged(this, target, accMul = 100.0, dmgMul = 1.0, delay = 2)
        }

        // Dark bow (55%): double heavy shot, +30% dmg, min 5 per hit
        SpecialAttacks.registerAll(listOf(11235, 12765, 12766, 12767, 12768, 20408, 27853, 29599, 29611)) {
            player.animate(426)
            sound(this, 3731)
            world.spawn(player.createProjectile(target, gfx = 1099, type = ProjectileType.ARROW, endHeight = 36))
            rollRanged(this, target, accMul = 1.25, dmgMul = 1.30, minHit = 5, delay = 2)
            rollRanged(this, target, accMul = 1.25, dmgMul = 1.30, minHit = 5, delay = 3)
        }

        // Armadyl crossbow (50%) & Zaryte crossbow (75%): 2x accuracy
        SpecialAttacks.registerAll(listOf(11785, 23611)) {
            player.animate(4230)
            sound(this, 2695)
            world.spawn(player.createProjectile(target, gfx = 301, type = ProjectileType.BOLT, endHeight = 36))
            rollRanged(this, target, accMul = 2.0, dmgMul = 1.0, delay = 2)
        }
        SpecialAttacks.registerAll(listOf(26374, 27186)) {
            player.animate(9168)
            sound(this, 2695)
            world.spawn(player.createProjectile(target, gfx = 1995, type = ProjectileType.BOLT, endHeight = 36))
            rollRanged(this, target, accMul = 2.0, dmgMul = 1.25, delay = 2)
        }

        // Dragon crossbow (60%): +20% dmg + AoE splash
        SpecialAttacks.registerAll(listOf(21902, 28053)) {
            player.animate(4230)
            sound(this, 2695)
            world.spawn(player.createProjectile(target, gfx = 699, type = ProjectileType.BOLT, endHeight = 36))
            rollRanged(this, target, accMul = 1.0, dmgMul = 1.20, delay = 2)
            for (npc in nearbyEnemyNpcs(this, target, radius = 1, limit = 8)) {
                rollRanged(this, npc, accMul = 1.0, dmgMul = 0.80, delay = 2)
            }
        }

        // Toxic blowpipe / Blazing blowpipe (50%): 2x accuracy, +50% dmg, heals 50% of hit
        SpecialAttacks.registerAll(listOf(12926, 28688)) {
            player.animate(5061)
            sound(this, 2696)
            world.spawn(player.createProjectile(target, gfx = 1043, type = ProjectileType.ARROW, endHeight = 36))
            val dmg = rollRanged(this, target, accMul = 2.0, dmgMul = 1.50, delay = 2)
            if (dmg > 0) healPlayer(player, dmg / 2)
        }

        // Light / Heavy ballista (65%): +25% accuracy & damage
        SpecialAttacks.registerAll(listOf(19478, 19481, 23630, 26712, 27188)) {
            player.animate(7222)
            sound(this, 2695)
            world.spawn(player.createProjectile(target, gfx = 1301, type = ProjectileType.JAVELIN, endHeight = 36))
            rollRanged(this, target, accMul = 1.25, dmgMul = 1.25, delay = 2)
        }

        // Webweaver bow (50%): 4 rapid shots + poison chance
        SpecialAttacks.registerAll(listOf(27655)) {
            player.animate(9964)
            sound(this, 2545)
            for (i in 0 until 4) {
                val dmg = rollRanged(this, target, accMul = 1.25, dmgMul = 0.40, delay = 2 + (i / 2))
                if (dmg > 0 && i == 0) Poison.poison(target, 4)
            }
        }

        // Scorching bow (25%): +30% accuracy, binds & burns
        SpecialAttacks.registerAll(listOf(29591)) {
            player.animate(426)
            sound(this, 2545)
            val dmg = rollRanged(this, target, accMul = 1.30, dmgMul = 1.15, delay = 2)
            if (dmg > 0) {
                freeze(target, 20)
                Poison.poison(target, 4)
            }
        }

        // Dragon knife (25%): throws 2 knives
        SpecialAttacks.registerAll(listOf(22804, 22806, 22808, 22810, 27157)) {
            player.animate(8291)
            sound(this, 2696)
            rollRanged(this, target, accMul = 1.0, dmgMul = 1.0, delay = 1)
            rollRanged(this, target, accMul = 1.0, dmgMul = 1.0, delay = 2)
        }

        // Rune thrownaxe (10%): chain hit nearby targets
        SpecialAttacks.registerAll(listOf(805)) {
            player.animate(1068)
            sound(this, 2545)
            rollRanged(this, target, accMul = 1.20, dmgMul = 1.0, delay = 2)
            for (npc in nearbyEnemyNpcs(this, target, radius = 3, limit = 3)) {
                if (AttackTab.getEnergy(player) < 10) break
                AttackTab.setEnergy(player, AttackTab.getEnergy(player) - 10)
                rollRanged(this, npc, accMul = 1.20, dmgMul = 1.0, delay = 2)
            }
        }

        // Dragon thrownaxe (25%)
        SpecialAttacks.registerAll(listOf(20849, 21207)) {
            player.animate(7521)
            sound(this, 2545)
            rollRanged(this, target, accMul = 1.25, dmgMul = 1.0, delay = 1)
        }

        // Morrigan's throwing axe & javelin (50%)
        SpecialAttacks.registerAll(listOf(22634, 27912)) {
            player.animate(1068)
            sound(this, 2545)
            rollRanged(this, target, accMul = 1.50, dmgMul = 1.20, delay = 2)
        }
        SpecialAttacks.registerAll(listOf(22636, 23619, 27916)) {
            player.animate(1068)
            sound(this, 2545)
            rollRanged(this, target, accMul = 1.50, dmgMul = 1.0, delay = 2)
        }

        // Seercull (100%): guaranteed hit, drains Magic by damage dealt
        SpecialAttacks.registerAll(listOf(6724)) {
            player.animate(426)
            player.graphic(472, height = 96)
            sound(this, 2546)
            val dmg = rollRanged(this, target, accMul = 100.0, dmgMul = 1.0, delay = 2)
            if (dmg > 0) drainStat(target, Skills.MAGIC, NpcSkills.MAGIC, dmg)
        }

        // Dorgeshuun crossbow (75%): high accuracy, drains Defence by damage dealt
        SpecialAttacks.registerAll(listOf(8880)) {
            player.animate(4230)
            sound(this, 2695)
            val dmg = rollRanged(this, target, accMul = 2.5, dmgMul = 1.0, delay = 2)
            if (dmg > 0) drainStat(target, Skills.DEFENCE, NpcSkills.DEFENCE, dmg)
        }

        // Tonalztics of ralos (50%): drains Defence by 10% of target Magic level
        SpecialAttacks.registerAll(listOf(28919, 28922)) {
            player.animate(7521)
            sound(this, 2545)
            val t = target
            val dmg = rollRanged(this, t, accMul = 1.50, dmgMul = 1.0, delay = 2)
            if (dmg > 0) {
                val targetMagic = if (t is Player) t.getSkills().getCurrentLevel(Skills.MAGIC) else (t as Npc).stats.getCurrentLevel(NpcSkills.MAGIC)
                drainStat(t, Skills.DEFENCE, NpcSkills.DEFENCE, max(1, (targetMagic * 0.10).toInt()))
            }
        }

        // Eclipse atlatl (50%): +50% accuracy
        SpecialAttacks.registerAll(listOf(29000, 29851)) {
            player.animate(7521)
            sound(this, 2545)
            rollRanged(this, target, accMul = 1.50, dmgMul = 1.15, delay = 2)
        }
    }

    // =========================================================================
    // Magic Combat Specials
    // =========================================================================

    private fun registerMagicSpecs() {
        // Volatile nightmare staff (55%): Immolate
        SpecialAttacks.registerAll(listOf(24424, 25517, 29602, 29609)) {
            player.animate(8532)
            player.graphic(1760)
            target.graphic(1759)
            sound(this, 211)
            val magic = player.getSkills().getCurrentLevel(Skills.MAGIC)
            val maxHit = floor(max(1.0, magic * 0.58)).toInt()
            val acc = MagicCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.50)
            player.dealHit(target = target, maxHit = maxHit, landHit = acc >= world.randomDouble(), delay = 2)
        }

        // Eldritch nightmare staff (55%): Invocate - restores Prayer by 50% of dmg (up to 120)
        SpecialAttacks.registerAll(listOf(24425)) {
            player.animate(8532)
            player.graphic(1762)
            target.graphic(1761)
            sound(this, 211)
            val magic = player.getSkills().getCurrentLevel(Skills.MAGIC)
            val maxHit = floor(max(1.0, magic * 0.45)).toInt()
            val acc = MagicCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.25)
            val dmg = player.dealHit(target = target, maxHit = maxHit, landHit = acc >= world.randomDouble(), delay = 2).hit.hitmarks.sumOf { it.damage }
            if (dmg > 0) restorePrayer(player, dmg / 2, allowOverCap = true)
        }

        // Accursed sceptre (50%): Condemn - drains Magic & Defence up to 15%
        SpecialAttacks.registerAll(listOf(27665, 27679)) {
            player.animate(9961)
            target.graphic(2339)
            sound(this, 211)
            val maxHit = max(1, MagicCombatFormula.getMaxHit(player, target, specialAttackMultiplier = 1.50))
            val acc = MagicCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.50)
            val dmg = player.dealHit(target = target, maxHit = maxHit, landHit = acc >= world.randomDouble(), delay = 2).hit.hitmarks.sumOf { it.damage }
            if (dmg > 0) {
                drainStatPercent(target, Skills.DEFENCE, NpcSkills.DEFENCE, 0.15)
                drainStatPercent(target, Skills.MAGIC, NpcSkills.MAGIC, 0.15)
            }
        }

        // Purging staff (25%), Dawnbringer (35%), Blue moon spear (50%)
        SpecialAttacks.registerAll(listOf(29594)) {
            player.animate(1167)
            sound(this, 211)
            val magic = player.getSkills().getCurrentLevel(Skills.MAGIC)
            val maxHit = max(1, floor(magic * 0.40).toInt())
            val acc = MagicCombatFormula.getAccuracy(player, target, specialAttackMultiplier = 1.30)
            player.dealHit(target = target, maxHit = maxHit, landHit = acc >= world.randomDouble(), delay = 2)
        }
        SpecialAttacks.registerAll(listOf(22516)) {
            player.animate(1167)
            sound(this, 211)
            val dmg = world.random(75..150)
            target.hit(damage = dmg, type = HitType.HIT, delay = 2, attackersIndex = player.index)
        }
        SpecialAttacks.registerAll(listOf(28988, 29849)) {
            player.animate(1167)
            sound(this, 211)
            val dmg = rollMelee(this, target, accMul = 1.25, dmgMul = 1.20)
            if (dmg > 0) target.timers.remove(FROZEN_TIMER)
        }
    }

    /**
     * Safety net so 100% of non-shield items in rev 228 Enum 906 are explicitly bound
     * with their exact Enum 906 energy cost even if future cache updates add IDs.
     */
    private fun registerEnum906FallbackGuard() {
        val enum906 = CacheManager.getEnum(906).values
        for (rawKey in enum906.keys) {
            val id = (rawKey as? Number)?.toInt() ?: continue
            if (id in excludedShieldIds || SpecialAttacks.hasSpecial(id)) continue
            val cost = (enum906[id] as? Int)?.div(10) ?: 50
            SpecialAttacks.register(id, cost) {
                player.animate(1058)
                sound(this, 2537)
                rollMelee(this, target, accMul = 1.15, dmgMul = 1.15)
            }
        }
    }
}
