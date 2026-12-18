package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.entity.*
import org.alter.game.model.skill.SkillSet
import org.alter.game.model.combat.XpMode
import org.alter.plugins.content.combat.CombatConfigs

/** Awards use the original XP table. Credit completed work only, never idle time. */
object Pace {
    const val XP_PER_TICK = 14500
    private val credit = mutableMapOf<Player,IntArray>()
    fun leave(p:Player){ credit.remove(p) }

    fun train(p:Player,skill:Int,ticks:Int,weight:Double=1.0) {
        val now=p.world.currentCycle
        val paid=credit.getOrPut(p){IntArray(p.getSkills().maxSkills){-10000}}
        val elapsed=(now-paid[skill]).coerceIn(0,ticks)
        if(elapsed==0)return
        paid[skill]=now
        grant(p,skill,elapsed*XP_PER_TICK*weight)
    }

    fun grant(p:Player,skill:Int,xp:Double) {
        val skills=p.getSkills()
        val room=SkillSet.getXpForLevel(99)-skills.getCurrentXp(skill)
        if(room<=0 || xp<=0)return
        val base=skills.getBaseLevel(skill)
        val current=skills.getCurrentLevel(skill)
        p.addXp(skill,minOf(room,xp))
        val gain=skills.getBaseLevel(skill)-base
        if(gain<=0)return
        // Keep damage and prayer spent intact while maximums advance by many levels.
        if(current!=base && (skill!=Skills.HITPOINTS || current>0))skills.setCurrentLevel(skill,current+gain)
        if(p is Client && skill<=Skills.MAGIC)p.calculateAndSetCombatLevel()
        if(base+gain==99)p.message("<col=cf9519>Level 99! You have mastered ${getSkillName(skill)}.</col>")
    }

    private fun getSkillName(id:Int)=Skills::class.java.fields.firstOrNull {
        it.type==Int::class.javaPrimitiveType && it.getInt(null)==id
    }?.name?.lowercase()?.replaceFirstChar{it.uppercase()} ?: "skill"

    fun fight(p:Player,style:Int,damage:Int,defensive:Boolean=false) {
        val ticks=if(style==Skills.MAGIC)5 else CombatConfigs.getAttackDelay(p).coerceIn(2,8)
        val mode=CombatConfigs.getXpMode(p)
        val trained=when(style){
            Skills.RANGED -> if(mode==XpMode.SHARED)listOf(Skills.RANGED,Skills.DEFENCE) else listOf(Skills.RANGED)
            Skills.MAGIC -> if(defensive)listOf(Skills.MAGIC,Skills.DEFENCE) else listOf(Skills.MAGIC)
            else -> when(mode){
                XpMode.SHARED->listOf(Skills.ATTACK,Skills.STRENGTH,Skills.DEFENCE)
                XpMode.STRENGTH->listOf(Skills.STRENGTH)
                XpMode.DEFENCE->listOf(Skills.DEFENCE)
                else->listOf(Skills.ATTACK)
            }
        }
        val quality=if(damage>0)1.05 else 0.7
        for(skill in trained)train(p,skill,ticks,quality/trained.size)
        train(p,Skills.HITPOINTS,ticks,quality*0.90)
    }

    fun audit(world:org.alter.game.model.World) {
        check(SkillSet.getXpForLevel(92)==6517253.0 && SkillSet.getXpForLevel(99)==13034431.0)
        val p=Player(world)
        val start=world.currentCycle
        try {
            for(t in 4..904 step 4){
                world.currentCycle=start+t
                train(p,Skills.FISHING,4)
                train(p,Skills.FISHING,4)
                if(t==896)check(p.getSkills().getBaseLevel(Skills.FISHING)==98)
            }
            check(p.getSkills().getCurrentXp(Skills.FISHING)==13034431.0)
            p.getSkills().setBaseLevel(Skills.HITPOINTS,10)
            p.getSkills().setCurrentLevel(Skills.HITPOINTS,6)
            train(p,Skills.HITPOINTS,4)
            check(p.getSkills().getBaseLevel(Skills.HITPOINTS)-p.getCurrentHp()==4)
            println("XP audit passed: 92 at 6,517,253 and 99 at 13,034,431 after 900 active ticks. Duplicate credit blocked.")
        } finally {world.currentCycle=start;leave(p)}
    }
}
