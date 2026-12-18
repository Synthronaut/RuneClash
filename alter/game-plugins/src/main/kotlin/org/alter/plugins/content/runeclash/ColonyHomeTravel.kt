package org.alter.plugins.content.runeclash

import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.plugins.content.runeclash.ColonyStructureCatalog as Catalog
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.move.*
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.plugins.content.magic.*

internal class ColonyHomeTravel(private val home:ColonySettlement,private val roster:ColonyRoster,private val wood:ColonyWoodcutting){
    private data class Cast(val entry:Int,val epoch:Long,val from:Tile,val hp:Int,val end:Long)
    private val casts=mutableMapOf<Long,Cast>()
    private val deadlines=mutableMapOf<Long,Long>()
    // Developer day skips advance resource respawn time, not spell channels.
    fun skipCalendar(delta:Long){
        deadlines.replaceAll{_,until->until+delta}
        casts.replaceAll{_,cast->cast.copy(end=cast.end+delta)}
    }
    private fun meta(entry:Int)=MagicSpells.getAllMetadata().first{it.interfaceId==218 && it.component==entry}
    fun busy(id:Long)=id in casts
    fun interrupt(m:ColonyRoster.Member){
        if(casts.remove(m.profile.id)!=null){m.halt("Idle");m.p.message("Return interrupted.")}
    }
    private fun eligible(m:ColonyRoster.Member,entry:Int,now:Long):Boolean{
        val p=m.p
        val reason=when{
            home.pad==null->"Plant a settlement standard first."
            p.getCurrentHp()<=0 || p.timers.has(ACTIVE_COMBAT_TIMER)->"You cannot return during combat."
            !p.canTeleport(TeleportType.MODERN)->"You cannot return from here."
            home.landing()==null->"The return path is blocked."
            entry==8013->if(!p.inventory.contains(8013))"You need a tablet." else null
            entry!=31 && now<(deadlines[m.profile.id]?:0)->"Home is recharging (${((deadlines.getValue(m.profile.id)-now)*6+9)/10}s)."
            else->{
                val spell=meta(entry)
                if(!MagicSpells.canCast(p,spell.lvl,spell.items,spell.spellbook))return false
                null
            }
        }
        if(reason!=null)p.message(reason)
        return reason==null
    }
    fun start(p:Player,entry:Int,now:Long){
        val m=roster.members.firstOrNull{it.p===p}?:return
        if(home.site.world.planningSettlement || busy(m.profile.id) || !eligible(m,entry,now))return
        wood.interrupt(p);home.interrupt(m);m.halt("Returning")
        val delay=when(entry){8013->2;31->4;else->10}
        casts[m.profile.id]=Cast(entry,home.epoch,p.tile,p.getCurrentHp(),now+delay)
        p.message("Returning to the standard. Stay still.")
    }
    fun tick(now:Long):Boolean{
        var changed=false
        deadlines.keys.removeIf{roster.find(it)==null || deadlines.getValue(it)<=now}
        for((id,c) in casts.toMap()){
            val m=roster.find(id)
            if(m==null){casts.remove(id);continue}
            val p=m.p
            if(p.tile!=c.from || p.getCurrentHp()<c.hp || p.timers.has(ACTIVE_COMBAT_TIMER) || c.epoch!=home.epoch){
                interrupt(m);continue
            }
            if(now<c.end)continue
            casts.remove(id);m.halt("Idle")
            if(!eligible(m,c.entry,now))continue
            val dest=home.landing()?:continue
            when(c.entry){
                8013->if(p.inventory.remove(8013,1).completed!=1)continue
                31->{MagicSpells.removeRunes(p,meta(31).items);p.addXp(Skills.MAGIC,30.0)}
                else->deadlines[id]=now+500
            }
            p.moveTo(dest)
            p.message("You return to the settlement.")
            changed=true
        }
        return changed
    }
    fun save()="return.deadlines="+deadlines.filterKeys{roster.find(it)!=null}.entries.joinToString(";"){"${it.key}:${it.value}"}
    fun restore(raw:String,now:Long){
        for(token in raw.split(';').filter{it.isNotEmpty()}){
            val (id,until)=token.split(':').also{require(it.size==2)}.map{it.toLong()}
            require(home.pad!=null && roster.find(id)!=null && until-now in 1..500 && deadlines.put(id,until)==null)
        }
    }
}
