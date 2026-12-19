package org.alter.plugins.content.combat.strategy

import org.alter.api.HitType
import org.alter.api.ProjectileType
import org.alter.api.Skills
import org.alter.api.ext.getVarbit
import org.alter.api.ext.hit
import org.alter.api.ext.playSound
import org.alter.game.model.Graphic
import org.alter.game.model.Tile
import org.alter.game.model.combat.XpMode
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.CombatConfigs
import org.alter.plugins.content.combat.createProjectile
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MagicCombatFormula
import org.alter.plugins.content.combat.strategy.magic.CombatSpell
import org.alter.plugins.content.magic.MagicSpells

/**
 * @author Tom <rspsmods@gmail.com>
 */
object MagicCombatStrategy : CombatStrategy {
    private const val TWINFLAME_STAFF_ID = 30634

    private val TWINFLAME_ELIGIBLE_SPELLS = setOf(
        CombatSpell.WIND_STRIKE,
        CombatSpell.WATER_STRIKE,
        CombatSpell.EARTH_STRIKE,
        CombatSpell.FIRE_STRIKE,
        CombatSpell.WIND_BOLT,
        CombatSpell.WATER_BOLT,
        CombatSpell.EARTH_BOLT,
        CombatSpell.FIRE_BOLT,
        CombatSpell.WIND_BLAST,
        CombatSpell.WATER_BLAST,
        CombatSpell.EARTH_BLAST,
        CombatSpell.FIRE_BLAST,
        CombatSpell.WIND_WAVE,
        CombatSpell.WATER_WAVE,
        CombatSpell.EARTH_WAVE,
        CombatSpell.FIRE_WAVE,
    )

    override fun getAttackRange(pawn: Pawn): Int = 10

    override fun canAttack(
        pawn: Pawn,
        target: Pawn,
    ): Boolean {
        if (pawn is Player) {
            val spell = pawn.attr[Combat.CASTING_SPELL]
            if (spell == null && CombatConfigs.isPoweredStaffEquipped(pawn)) {
                return true
            }
            if (spell == null) return false
            val requirements = MagicSpells.getMetadata(spell.id)
            if (requirements != null && !MagicSpells.canCast(pawn, requirements.lvl, requirements.items, requirements.spellbook)) {
                return false
            }
        }
        return true
    }

    override fun attack(
        pawn: Pawn,
        target: Pawn,
    ) {
        val world = pawn.world

        val spell = pawn.attr[Combat.CASTING_SPELL]
        val weaponId = if (pawn is Player) pawn.equipment[org.alter.api.EquipmentType.WEAPON.id]?.id else null
        val isShadow = weaponId != null && weaponId in CombatConfigs.TUMEKENS_SHADOW_IDS
        val isSang = weaponId != null && weaponId in CombatConfigs.SANGUINESTI_STAFF_IDS
        val isAccursed = weaponId != null && weaponId in CombatConfigs.ACCURSED_SCEPTRE_IDS

        val castAnim: Int
        val castGfx: Graphic?
        val projGfx: Int
        val projEndHeight: Int
        val impactGfx: Graphic?
        val castSound: Int
        if (spell != null) {
            castAnim = spell.castAnimation
            castGfx = spell.castGfx
            projGfx = spell.projectile
            projEndHeight = spell.projectilEndHeight
            impactGfx = spell.impactGfx
            castSound = spell.castSound
        } else if (isShadow) {
            castAnim = 9493
            castGfx = Graphic(id = 2125, height = 92)
            projGfx = 2126
            projEndHeight = 31
            impactGfx = Graphic(id = 2127, height = 124)
            castSound = 211
        } else if (isSang) {
            castAnim = 1167
            castGfx = null
            projGfx = 1539
            projEndHeight = 31
            impactGfx = Graphic(id = 1540, height = 124)
            castSound = 211
        } else if (isAccursed) {
            castAnim = 1167
            castGfx = null
            projGfx = 2339
            projEndHeight = 31
            impactGfx = Graphic(id = 2339, height = 124)
            castSound = 211
        } else {
            castAnim = 1167
            castGfx = null
            projGfx = 1252
            projEndHeight = 31
            impactGfx = Graphic(id = 1253, height = 124)
            castSound = 211
        }

        val projectile =
            pawn.createProjectile(
                target,
                gfx = projGfx,
                type = ProjectileType.MAGIC,
                endHeight = projEndHeight,
            )

        pawn.animate(castAnim)
        castGfx?.let { gfx -> pawn.graphic(gfx) }
        impactGfx?.let { gfx -> target.graphic(Graphic(gfx.id, gfx.height, projectile.lifespan)) }
        if (projGfx > 0) {
            world.spawn(projectile)
        }

        if (pawn is Player) {
            if (castSound != -1) {
                pawn.playSound(id = castSound, volume = 1, delay = 0)
            }
            if (spell != null) {
                MagicSpells.getMetadata(spell.id)?.let { requirement -> MagicSpells.removeRunes(pawn, requirement.items) }
            }
        }

        val formula = MagicCombatFormula
        val accuracy = formula.getAccuracy(pawn, target)
        val maxHit = formula.getMaxHit(pawn, target)
        val landHit = accuracy >= world.randomDouble()

        val hitDelay = getHitDelay(pawn.getCentreTile(), target.getCentreTile())
        val damage = pawn.dealHit(target = target, maxHit = maxHit, landHit = landHit, delay = hitDelay).hit.hitmarks.sumOf { it.damage }

        var echoDamage = 0
        if (pawn is Player && weaponId == TWINFLAME_STAFF_ID && spell != null && spell in TWINFLAME_ELIGIBLE_SPELLS && damage > 0) {
            echoDamage = maxOf(1, Math.floor(damage * 0.4).toInt())
            target.hit(damage = echoDamage, type = HitType.HIT, delay = hitDelay + 1, attackersIndex = pawn.index)
        }

        if (pawn is Player && pawn.arenaSide >= 0) {
            org.alter.plugins.content.runeclash.Pace.fight(pawn, Skills.MAGIC, damage, pawn.getVarbit(Combat.DEFENSIVE_MAGIC_CAST_VARBIT)!=0 && pawn.getVarbit(Combat.SELECTED_AUTOCAST_VARBIT)!=0)
        } else if (damage >= 0 && pawn.entityType.isPlayer) {
            addCombatXp(pawn as Player, target, damage, spell)
            if (echoDamage > 0) {
                pawn.addXp(Skills.MAGIC, echoDamage * 2.0)
            }
        }
    }

    fun getHitDelay(
        start: Tile,
        target: Tile,
    ): Int {
        val distance = start.getDistance(target)
        return 2 + Math.floor((1.0 + distance) / 3.0).toInt()
    }

    private fun addCombatXp(
        player: Player,
        target: Pawn,
        damage: Int,
        spell: CombatSpell?,
    ) {
        val modDamage = if (target.entityType.isNpc) Math.min(target.getCurrentHp(), damage) else damage
        val mode = CombatConfigs.getXpMode(player)
        val multiplier = if (target is Npc) Combat.getNpcXpMultiplier(target) else 1.0
        val baseXp = spell?.baseXp ?: 0.0

        if (mode == XpMode.MAGIC) {
            val defensive =
                player.getVarbit(
                    Combat.SELECTED_AUTOCAST_VARBIT,
                ) != 0 && player.getVarbit(Combat.DEFENSIVE_MAGIC_CAST_VARBIT) != 0
            if (!defensive) {
                player.addXp(Skills.MAGIC, (modDamage * 2.0 * multiplier) + baseXp)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            } else {
                player.addXp(Skills.MAGIC, (modDamage * 1.33 * multiplier) + baseXp)
                player.addXp(Skills.DEFENCE, modDamage * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
        } else if (mode == XpMode.SHARED) {
            player.addXp(Skills.MAGIC, (modDamage * 1.33 * multiplier) + baseXp)
            player.addXp(Skills.DEFENCE, modDamage * multiplier)
            player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
        } else {
            player.addXp(Skills.MAGIC, (modDamage * 2.0 * multiplier) + baseXp)
            player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
        }
    }
}
