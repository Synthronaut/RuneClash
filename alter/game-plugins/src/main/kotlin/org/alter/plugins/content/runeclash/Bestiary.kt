package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.World
import org.alter.game.model.entity.*
import org.alter.game.model.item.ItemAttribute
import org.alter.plugins.content.combat.formula.MeleeCombatFormula

/** A single reward table for the ground entities and the field guide. */
object Bestiary {
    val bosses=Wilderness.bosses
    val dragons=setOf(247,265,260,6593)
    val elite=Wilderness.band.filterValues{it>=2}.keys
    val guards=listOf(1798,516)
    private val names=listOf("Stab","Slash","Crush","Magic","Ranged")
    private var seq=0
    fun bonuses(id:Int):List<Int>{
        val (weak,strong)=when(id){
            in dragons,239->0 to 2
            1163,3034,8195->1 to 0
            2075,2098,7416,2215->3 to 1
            2085,2090,7221,3049->2 to 4
            in guards->2 to 1
            else->4 to 3
        }
        return List(14){i->when(i){
            5+weak -> -24
            5+strong -> 42
            11->when(id){in bosses->40;in elite,in dragons->24;else->0}
            else->0
        }}
    }
    fun slayer(id:Int)=when(id){
        in bosses->580000
        in dragons,in elite->290000
        2090,2098,3049->145000
        in guards->0
        else->72500
    }
    fun rewards(id:Int):List<Pair<Int,Int>> = buildList{
        if(id in Invasion.types){addAll(Invasion.rewards(id));return@buildList}
        if(id in guards){add(333 to 1);return@buildList}
        Wilderness.rewards(id)?.let{addAll(it);return@buildList}
        add(333 to 1)
        if(id==3049){add(1521 to 1);add(561 to 3);add(554 to 15)}
        add(526 to 1)
    }
    fun drop(n:Npc,killer:Player?){
        if(killer!=null){
            Pace.grant(killer,Skills.SLAYER,slayer(n.id).toDouble())
            Siege.kill(killer,n)
        }
        for((i,pair) in rewards(n.id).withIndex()){
            val (id,count)=pair
            val stack=getItem(id).stackable
            repeat(if(stack)1 else count){
                val item=GroundItem(id,if(stack)count else 1,n.tile)
                if(i<2&&n.id in bosses)item.copyAttr(mapOf(ItemAttribute.ARENA_CARGO to 1))
                n.world.spawn(item)
            }
        }
    }
    fun card(n:Npc,p:Player):String {
        val id=n.id
        val def=n.combatDef
        val raid=Invasion.types[id]
        val tier=when(id){in Invasion.bosses->"Raid boss";in Invasion.types->"Invader";in guards->"Vanguard";in bosses->"Boss";in elite->"Mini-boss";in dragons->"Dragon";3049->"Beacon guard";else->"Wild"}
        val bonuses=(5..9).map{n.equipmentBonuses[it]}
        val king=id==239 && n.world.plugins.hasScriptedCombat(id)
        val damage=if(raid!=null)"${raid.power} ${raid.style}" else if(king)"65 breath / 26 melee" else if(id in guards)"4 melee" else "${MeleeCombatFormula.getMaxHit(n,p)} melee"
        val shot=Wilderness.maxShot(id)
        val life=when(id){5779->"Random burrow";in bosses->"Next stage in 45s";in Invasion.types->"Invasion";in guards->"Siege wave";3049->"Beacon cycle";else->"Respawn ${(def.respawnDelay*6+9)/10}s"}
        val items=rewards(id).joinToString("  /  "){(item,count)->getItem(item).name+(if(count>1)" x$count" else "")}
        return listOf(++seq,n.def.name,tier,def.hitpoints,if(shot>0)"$damage / $shot ${Wilderness.attackStyle(id)}" else damage,def.attackSpeed,def.aggressiveRadius,life,
            def.attack,def.strength,def.defence,def.ranged,def.magic,names[bonuses.indexOf(bonuses.min())],
            names[bonuses.indexOf(bonuses.max())],bonuses.joinToString(","),slayer(id),items).joinToString("|")
    }
    fun install(world:World,mobs:List<Npc>){
        val samples=mobs.associateBy{it.id}.toMutableMap()
        for(id in guards+Invasion.types.keys+bosses){
            val n=Npc(id,Arena.entries[0],world);world.setNpcDefaults(n);samples[id]=n
        }
        world.arenaNpcExamine={p,id->
            val n=samples[id]
            if(n==null)false else {p.setComponentText(162,574,card(n,p));true}
        }
        if(java.lang.Boolean.getBoolean("runeclash.audit")){
            val p=Player(world)
            for(n in samples.values){
                check(n.stats.getCurrentLevel(1)==n.combatDef.strength)
                val fields=card(n,p).split("|")
                check(fields.size==18&&fields.last().isNotEmpty()&&fields[13]!=fields[14])
                println("Card ${fields[1]}: ${fields[3]} HP, max ${fields[4]} / ${fields[17]}")
            }
            println("Bestiary audit passed: ${samples.size} monster profiles.")
        }
    }
}
