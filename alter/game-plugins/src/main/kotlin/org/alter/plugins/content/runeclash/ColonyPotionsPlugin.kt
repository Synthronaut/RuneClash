package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.ANTIFIRE_POTION_CHARGES_ATTR
import org.alter.game.model.attr.OTHER_ITEM_ID_ATTR
import org.alter.game.model.attr.OTHER_ITEM_SLOT_ATTR
import org.alter.game.model.attr.POISON_TICKS_LEFT_ATTR
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.timer.POTION_DELAY
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.mechanics.poison.Poison
import kotlin.math.floor

/**
 * Provides full OSRS 4->3->2->1->Vial potion consumption and partial-dose decanting in Survival.
 */
class ColonyPotionsPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    private class PotionFamily(
        val name: String,
        val dosesDesc: IntArray, // [4-dose, 3-dose, 2-dose, 1-dose]
        val effect: (Player) -> Unit,
    )

    companion object {
        private const val VIAL = 229
        private const val DRINK_ANIM = 829
        private const val DRINK_SOUND = 2401
    }

    private val families: List<PotionFamily> = listOf(
        PotionFamily("Attack potion", intArrayOf(2428, 121, 123, 125)) { p ->
            boostPercent(p, Skills.ATTACK, 0.10, 3)
        },
        PotionFamily("Strength potion", intArrayOf(113, 115, 117, 119)) { p ->
            boostPercent(p, Skills.STRENGTH, 0.10, 3)
        },
        PotionFamily("Defence potion", intArrayOf(2432, 133, 135, 137)) { p ->
            boostPercent(p, Skills.DEFENCE, 0.10, 3)
        },
        PotionFamily("Super attack", intArrayOf(2436, 145, 147, 149)) { p ->
            boostPercent(p, Skills.ATTACK, 0.15, 5)
        },
        PotionFamily("Super strength", intArrayOf(2440, 157, 159, 161)) { p ->
            boostPercent(p, Skills.STRENGTH, 0.15, 5)
        },
        PotionFamily("Super defence", intArrayOf(2442, 163, 165, 167)) { p ->
            boostPercent(p, Skills.DEFENCE, 0.15, 5)
        },
        PotionFamily("Super combat potion", intArrayOf(12695, 12697, 12699, 12701)) { p ->
            boostPercent(p, Skills.ATTACK, 0.15, 5)
            boostPercent(p, Skills.STRENGTH, 0.15, 5)
            boostPercent(p, Skills.DEFENCE, 0.15, 5)
        },
        PotionFamily("Ranging potion", intArrayOf(2444, 169, 171, 173)) { p ->
            boostPercent(p, Skills.RANGED, 0.10, 4)
        },
        PotionFamily("Magic potion", intArrayOf(3040, 3042, 3044, 3046)) { p ->
            boostPercent(p, Skills.MAGIC, 0.0, 4)
        },
        PotionFamily("Bastion potion", intArrayOf(22461, 22464, 22467, 22470)) { p ->
            boostPercent(p, Skills.RANGED, 0.10, 4)
            boostPercent(p, Skills.DEFENCE, 0.15, 5)
        },
        PotionFamily("Battlemage potion", intArrayOf(22449, 22452, 22455, 22458)) { p ->
            boostPercent(p, Skills.MAGIC, 0.0, 4)
            boostPercent(p, Skills.DEFENCE, 0.15, 5)
        },
        PotionFamily("Prayer potion", intArrayOf(2434, 139, 141, 143)) { p ->
            val sk = p.getSkills()
            val base = sk.getBaseLevel(Skills.PRAYER)
            val restore = floor(base * 0.25).toInt() + 7
            sk.setCurrentLevel(Skills.PRAYER, (sk.getCurrentLevel(Skills.PRAYER) + restore).coerceAtMost(base))
        },
        PotionFamily("Super restore", intArrayOf(3024, 3026, 3028, 3030)) { p ->
            val sk = p.getSkills()
            val prayBase = sk.getBaseLevel(Skills.PRAYER)
            val prayGain = floor(prayBase * 0.25).toInt() + 8
            sk.setCurrentLevel(Skills.PRAYER, (sk.getCurrentLevel(Skills.PRAYER) + prayGain).coerceAtMost(prayBase))
            for (skill in 0 until sk.maxSkills) {
                if (skill == Skills.HITPOINTS || skill == Skills.PRAYER) continue
                val base = sk.getBaseLevel(skill)
                val cur = sk.getCurrentLevel(skill)
                if (cur < base) {
                    val gain = floor(base * 0.25).toInt() + 8
                    sk.setCurrentLevel(skill, (cur + gain).coerceAtMost(base))
                }
            }
        },
        PotionFamily("Saradomin brew", intArrayOf(6685, 6687, 6689, 6691)) { p ->
            val sk = p.getSkills()
            val hpBase = sk.getBaseLevel(Skills.HITPOINTS)
            val heal = floor(hpBase * 0.15).toInt() + 2
            val maxHp = hpBase + floor(hpBase * 0.15).toInt() + 2
            sk.setCurrentLevel(Skills.HITPOINTS, (sk.getCurrentLevel(Skills.HITPOINTS) + heal).coerceAtMost(maxHp))
            boostPercent(p, Skills.DEFENCE, 0.20, 2)
            for (s in intArrayOf(Skills.ATTACK, Skills.STRENGTH, Skills.MAGIC, Skills.RANGED)) {
                val cur = sk.getCurrentLevel(s)
                val drain = floor(cur * 0.10).toInt() + 2
                sk.setCurrentLevel(s, (cur - drain).coerceAtLeast(1))
            }
        },
        PotionFamily("Sanfew serum", intArrayOf(10925, 10927, 10929, 10931)) { p ->
            curePoison(p, immunityTicks = 24)
            val sk = p.getSkills()
            val prayBase = sk.getBaseLevel(Skills.PRAYER)
            val prayGain = floor(prayBase * 0.25).toInt() + 9
            sk.setCurrentLevel(Skills.PRAYER, (sk.getCurrentLevel(Skills.PRAYER) + prayGain).coerceAtMost(prayBase))
        },
        PotionFamily("Antipoison", intArrayOf(2446, 175, 177, 179)) { p ->
            curePoison(p, immunityTicks = 6)
        },
        PotionFamily("Superantipoison", intArrayOf(2448, 181, 183, 185)) { p ->
            curePoison(p, immunityTicks = 24)
        },
        PotionFamily("Anti-venom", intArrayOf(12905, 12907, 12909, 12911)) { p ->
            curePoison(p, immunityTicks = 24)
        },
        PotionFamily("Energy potion", intArrayOf(3008, 3010, 3012, 3014)) { p ->
            p.runEnergy = (p.runEnergy + 10.0).coerceAtMost(100.0)
            p.sendRunEnergy(p.runEnergy.toInt())
        },
        PotionFamily("Super energy", intArrayOf(3016, 3018, 3020, 3022)) { p ->
            p.runEnergy = (p.runEnergy + 20.0).coerceAtMost(100.0)
            p.sendRunEnergy(p.runEnergy.toInt())
        },
        PotionFamily("Stamina potion", intArrayOf(12625, 12627, 12629, 12631)) { p ->
            p.runEnergy = (p.runEnergy + 20.0).coerceAtMost(100.0)
            p.sendRunEnergy(p.runEnergy.toInt())
        },
        PotionFamily("Antifire potion", intArrayOf(2452, 2454, 2456, 2458)) { p ->
            p.attr[ANTIFIRE_POTION_CHARGES_ATTR] = 600
        },
    )

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            for (fam in families) {
                for (doseIdx in fam.dosesDesc.indices) {
                    val itemId = fam.dosesDesc[doseIdx]
                    val nextItem = if (doseIdx + 1 < fam.dosesDesc.size) fam.dosesDesc[doseIdx + 1] else VIAL
                    val dosesLeft = 4 - (doseIdx + 1)

                    repo.bindItem(itemId, 1) {
                        val actor = player
                        if (actor.timers.has(POTION_DELAY)) return@bindItem
                        val slot = actor.getInteractingItemSlot()
                        if (actor.inventory.remove(item = itemId, amount = 1, beginSlot = slot).hasSucceeded()) {
                            actor.inventory.add(item = nextItem, amount = 1, beginSlot = slot)
                            actor.animate(DRINK_ANIM)
                            actor.playSound(DRINK_SOUND)
                            actor.timers[POTION_DELAY] = 3
                            fam.effect(actor)
                            actor.message("You drink some of your ${fam.name.lowercase()}.")
                            actor.message(
                                if (dosesLeft > 0) "You have $dosesLeft dose${if (dosesLeft == 1) "" else "s"} of potion left."
                                else "You have finished your potion.",
                            )
                        }
                    }
                }

                // Partial dose decanting (e.g. (2) + (3) -> (4) + (1))
                for (aIdx in 1..3) {
                    for (bIdx in 1..3) {
                        val itemA = fam.dosesDesc[aIdx]
                        val itemB = fam.dosesDesc[bIdx]
                        if (aIdx <= bIdx) {
                            repo.bindItemOnItem(itemA, itemB) {
                                decant(player, fam)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun decant(p: Player, fam: PotionFamily) {
        val slotA = p.getInteractingItemSlot()
        val slotB = p.attr[OTHER_ITEM_SLOT_ATTR] ?: return
        if (slotA == slotB) return
        val itemA = p.inventory[slotA] ?: return
        val itemB = p.inventory[slotB] ?: return
        val idxA = fam.dosesDesc.indexOf(itemA.id)
        val idxB = fam.dosesDesc.indexOf(itemB.id)
        if (idxA < 0 || idxB < 0) return

        val totalDoses = (4 - idxA) + (4 - idxB)
        val newA = totalDoses.coerceAtMost(4)
        val newB = (totalDoses - newA).coerceAtLeast(0)

        p.inventory[slotA] = Item(fam.dosesDesc[4 - newA], 1)
        p.inventory[slotB] = Item(if (newB > 0) fam.dosesDesc[4 - newB] else VIAL, 1)
        val display = runCatching { getItem(fam.dosesDesc[0]).name }.getOrDefault(fam.name)
        p.message("You combine the $display doses.")
    }

    private fun boostPercent(p: Player, skill: Int, pct: Double, flat: Int) {
        val sk = p.getSkills()
        val base = sk.getBaseLevel(skill)
        val cap = base + floor(base * pct).toInt() + flat
        val cur = sk.getCurrentLevel(skill)
        if (cur < cap) {
            sk.setCurrentLevel(skill, (cur + floor(base * pct).toInt() + flat).coerceAtMost(cap))
        }
    }

    private fun curePoison(p: Player, immunityTicks: Int) {
        val cur = p.attr[POISON_TICKS_LEFT_ATTR] ?: 0
        if (cur >= 0 || -cur < immunityTicks) {
            p.attr[POISON_TICKS_LEFT_ATTR] = -immunityTicks
        }
        Poison.setHpOrb(p, Poison.OrbState.NONE)
    }
}
