package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.*
import org.alter.game.model.attr.INTERACTING_NPC_ATTR
import org.alter.game.model.entity.*
import org.alter.game.model.item.ItemAttribute
import org.alter.game.plugin.PluginRepository
import java.lang.ref.WeakReference

/** Each hunting ground has one independently respawning impling. */
object Hunting {
    private data class Species(val id:Int,val level:Int,val loot:List<Int>)
    private val types=listOf(
        Species(1635,1,listOf(1777,249,221)),
        Species(1636,15,listOf(2351,1521,1605)),
        Species(1641,35,listOf(257,231,1515)),
        Species(1642,50,listOf(1603,1601,449)),
        Species(1644,65,listOf(451,1513,2434))
    )
    private class Habitat(val kind:Species,val tile:Tile,var prey:Npc?=null,var due:Int=0)
    private val sites=mutableListOf<Habitat>()
    private lateinit var world:World

    fun bind(r:PluginRepository){
        for(k in types)r.bindNpc(k.id,1,-1){capture(player,player.getInteractingNpc())}
    }
    fun setup(w:World,open:Set<Tile>){
        world=w
        for(sign in listOf(1,-1)){
            fun at(k:Int,x:Int,y:Int,underground:Boolean=false){
                val origin=Tile((if(underground)3040 else 2400)+sign*x,(if(underground)9760 else 3104)+sign*y,0)
                val t=open.asSequence().filter{it.isWithinRadius(origin,11)&&!Wilderness.reserved(it)&&w.getObject(it,10)==null}
                    .minByOrNull{it.getDistance(origin)}?:error("No impling habitat by $origin")
                Habitat(types[k],t).also{sites.add(it);spawn(it)}
            }
            at(0,76,-69);at(0,66,-92);at(1,47,-66);at(1,66,-47)
            at(2,42,-74);at(2,74,-42);at(2,46,-49,true)
            at(3,0,63,true);at(3,63,0,true)
            at(4,82,77);at(4,72,79,true)
        }
    }
    private fun spawn(h:Habitat){
        val n=Npc(h.kind.id,h.tile,world)
        n.walkRadius=3;n.setActive(true);check(world.spawn(n));n.respawns=false
        h.prey=n
    }
    fun tick(){
        for(h in sites)if(h.prey==null && world.currentCycle>=h.due)spawn(h)
    }
    fun reset(){for(h in sites)if(h.prey==null)spawn(h)}
    private fun capture(p:Player,n:Npc){
        val h=sites.firstOrNull{it.prey===n}?:return
        if(!n.isSpawned()||p.isDead()||!p.tile.isWithinRadius(n.tile,1))return
        if(p.getSkills().getBaseLevel(Skills.HUNTER)<h.kind.level){p.message("You need ${h.kind.level} Hunter to catch this impling.");return}
        if(!p.inventory.contains(303)&&!p.inventory.contains(10010)&&!p.equipment.contains(10010)){p.message("Bring your small net to catch implings.");return}
        if(!p.inventory.hasSpace){p.message("Free a space for your catch.");return}
        val id=h.kind.loot.random()
        val got=p.inventory.add(id)
        if(got.completed!=1)return
        got.items.forEach{it.item.putAttr(ItemAttribute.ARENA_CARGO,1)}
        h.prey=null;h.due=world.currentCycle+40+h.kind.level
        n.interruptQueues();world.remove(n)
        Pace.train(p,Skills.HUNTER,12,1.0+h.kind.level/100.0)
        Arena.gather(p)
        p.message("You catch the ${n.def.name.lowercase()} and find ${getItem(id).name.lowercase()}.")
    }
    fun audit(){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        check(sites.map{it.tile}.distinct().size==sites.size)
        for(k in types){
            val h=sites.first{it.kind==k}
            val n=h.prey!!
            val p=Player(world).apply{tile=n.tile;getSkills().setBaseLevel(Skills.HITPOINTS,10)}
            p.attr[INTERACTING_NPC_ATTR]=WeakReference(n)
            fun click()=check(world.plugins.executeNpc(p,n.id,1))
            click();check(h.prey===n)
            p.inventory.add(303)
            if(k.level>1){click();check(h.prey===n)}
            p.getSkills().setBaseLevel(Skills.HUNTER,k.level)
            val xp=p.getSkills().getCurrentXp(Skills.HUNTER)
            click();click()
            check(h.prey==null && p.inventory.count{it?.id in k.loot}==1)
            check(p.getSkills().getCurrentXp(Skills.HUNTER)>xp)
            tick();check(h.prey==null)
            h.due=world.currentCycle;tick();check(h.prey!!.isSpawned()&&h.prey!==n)
            Pace.leave(p)
        }
        println("Hunter audit passed: ${sites.size} habitats, ${types.size} impling species, net, levels, loot, XP, stale clicks and respawns.")
    }
}
