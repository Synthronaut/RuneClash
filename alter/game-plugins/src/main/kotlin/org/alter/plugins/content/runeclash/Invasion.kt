package org.alter.plugins.content.runeclash

import org.alter.api.ext.*
import org.alter.game.model.World
import org.alter.game.model.entity.*
import org.alter.game.plugin.PluginRepository
import org.alter.game.model.combat.NpcCombatDef
import org.alter.plugins.content.mechanics.prayer.*

/** One queue per raid. A late wave can contain a thousand enemies without
 * allocating their avatars, walking routes and hits on the same tick. */
object Invasion {
    const val LIMIT=48
    data class Raider(val hp:Int,val power:Int,val anim:Int,val death:Int,val reach:Int=1,val style:String="melee")
    val types=mapOf(
        655 to Raider(8,1,6184,6182),132 to Raider(22,3,164,167),
        26 to Raider(34,4,5566,5569),70 to Raider(42,5,5485,5491),
        510 to Raider(26,6,711,836,6,"magic"),2841 to Raider(70,8,390,836),
        3127 to Raider(320,24,2652,2654,7,"magic / range"),3162 to Raider(450,20,6976,6975,8,"ranged"))
    val bosses=setOf(3127,3162)
    val queue=ArrayDeque<Int>()
    fun install(r:PluginRepository){
        for((id,a) in types){
            val power=if(id in bosses)80 else 3*a.power
            r.npcCombatDefs.put(id,NpcCombatDef.DEFAULT.copy(hitpoints=a.hp,attack=power,strength=power,
                defence=power/2,magic=if(a.style.contains("magic"))power else 1,ranged=if(a.style.contains("rang"))power else 1,
                bonuses=Bestiary.bonuses(id),attackAnimation=a.anim,deathAnimation=listOf(a.death),respawnDelay=0,
                attackSpeed=4,aggressiveRadius=a.reach))
        }
    }
    fun composition(wave:Int):List<Int> = buildList{
        // Milestones are scripted. Line units alternate to vary attack styles.
        if(wave==119){
            repeat(5){add(3127)};add(3162);repeat(1000){add(655)}
            return@buildList
        }
        val roster=when(wave){
            1->listOf(655)
            2,3->listOf(655,132,655)
            4,5->listOf(132,655,26,510)
            else->listOf(655,132,26,70,510,2841)
        }
        if(wave%5==0)repeat((1+wave/20).coerceAtMost(6)){add(if((wave/5+it)%2==1)3127 else 3162)}
        repeat(3+wave+wave/4){i->add(roster[(i+wave)%roster.size])}
    }
    fun strike(n:Npc,p:Player,power:Int,age:Int){
        val a=types[n.id]
        val style=if(n.id==3127)if((age/4)%2==0)"ranged" else "magic" else a?.style
        val protect=when(style){
            "ranged"->Prayer.PROTECT_FROM_MISSILES
            "magic"->Prayer.PROTECT_FROM_MAGIC
            else->Prayer.PROTECT_FROM_MELEE
        }
        val delay=if(style=="magic"||style=="ranged")2 else 0
        if(delay>0)n.world.spawn(Projectile.Builder().setTiles(n.tile,p).setGfx(if(style=="magic")130 else 368).setHeights(48,25).setTimes(0,42).build())
        Engagement.tag(p,false)
        p.hit(if(Prayers.isActive(p,protect))0 else n.world.random(1..power),delay=delay)
    }
    fun rewards(id:Int):List<Pair<Int,Int>> = when(id){
        655->listOf(1511 to 1,440 to 1,333 to 1,526 to 1)
        132,26->listOf(1521 to 1,447 to 1,333 to 1,532 to 1)
        510->listOf(561 to 5,554 to 25,2434 to 1,2351 to 1)
        70,2841->listOf(1515 to 1,449 to 1,532 to 1,2351 to 1)
        else->listOf(451 to 3,1515 to 3,2434 to 2,(if(id==3127)6570 else 11802) to 1)
    }
}
