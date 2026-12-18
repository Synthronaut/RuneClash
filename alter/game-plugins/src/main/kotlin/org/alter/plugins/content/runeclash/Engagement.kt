package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.Tile
import org.alter.game.model.ArenaBounds
import org.alter.game.model.entity.*
import org.alter.game.model.item.ItemAttribute
import org.alter.game.model.move.*
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.game.model.timer.FROZEN_TIMER
import org.alter.game.model.timer.STUN_TIMER
import org.alter.plugins.content.mechanics.prayer.Prayer
import org.alter.plugins.content.mechanics.prayer.Prayers

/** Deadlines are independent. An NPC hit cannot downgrade a PvP lock. */
object Engagement {
    const val PVE=10
    const val PVP=20
    const val CHANNEL=8
    const val COOLDOWN=100
    private data class State(var wild:Int=0,var duel:Int=0,var channel:Int=0,var origin:Tile?=null,
        var destination:Intel.Beacon?=null,var ready:Int=0,var rest:Int=0,var slow:Int=0,var restore:Int=0,var revision:Int=0)
    private val states=mutableMapOf<Player,State>()
    private fun state(p:Player)=states.getOrPut(p){State()}
    fun leave(p:Player){states.remove(p)}
    fun death(p:Player){
        val s=states[p]?:return
        states[p]=State(ready=s.ready,revision=s.revision+1)
        p.timers.remove(ACTIVE_COMBAT_TIMER)
    }
    fun revision(p:Player)=state(p).revision
    fun active(p:Player,now:Int=p.world.currentCycle):Boolean {
        val s=states[p]?:return false
        return maxOf(s.wild,s.duel)>now
    }
    fun type(p:Player,now:Int=p.world.currentCycle):String{
        val s=states[p]?:return "Safe"
        return when{
            s.wild>now&&s.duel>now->"Mixed"
            s.duel>now->"PvP"
            s.wild>now->"PvE"
            else->"Clear"
        }
    }
    fun hud(p:Player):String {
        val s=state(p);val now=p.world.currentCycle
        fun left(n:Int)=maxOf(0,n-now)
        return listOf(left(s.wild),left(s.duel),left(s.channel),left(s.ready),if(Prayers.isActive(p,Prayer.RAPID_HEAL))1 else 0).joinToString(",")
    }
    fun tag(p:Player,rival:Boolean,now:Int=p.world.currentCycle){
        if(p.arenaSide<0 || p.isDead())return
        val s=state(p)
        if(rival)s.duel=now+PVP else s.wild=now+PVE
        s.revision++;s.rest=0;s.restore=0
        p.timers[ACTIVE_COMBAT_TIMER]=maxOf(s.duel,s.wild)-now
        interrupt(p,s)
    }
    fun attack(a:Pawn,b:Pawn){
        if(a is Player)tag(a,b is Player)
        if(b is Player)tag(b,a is Player)
    }
    private fun interrupt(p:Player,s:State){
        if(s.origin==null)return
        s.origin=null;s.channel=0;s.destination=null
        if(p is Client)p.animate(-1)
        p.message("Teleport interrupted. No cooldown spent.")
    }
    private fun blocked(p:Player,s:State,now:Int):String?=when{
        p.arenaSide<0 || p.isDead() || !p.lock.canTeleport() -> "You cannot teleport now."
        active(p,now)->"In ${type(p,now)} combat. Teleport unlocks in ${((maxOf(s.wild,s.duel)-now)*6+9)/10}s."
        p.timers.has(FROZEN_TIMER)||p.timers.has(STUN_TIMER)->"You cannot recall while immobilised."
        s.ready>now->"Teleport is ready in ${((s.ready-now)*6+9)/10}s."
        p.inventory.any{it?.getAttr(ItemAttribute.ARENA_CARGO)!=null} || p.equipment.any{it?.getAttr(ItemAttribute.ARENA_CARGO)!=null}->
            "Bring fresh resources and boss loot home on foot, or leave them behind."
        else->null
    }
    fun recall(p:Player){
        val s=state(p);val now=p.world.currentCycle
        if(s.origin!=null){interrupt(p,s);return}
        blocked(p,s,now)?.let{p.message(it);return}
        if(p.tile.isWithinRadius(Arena.entries[p.arenaSide],4)){p.message("You are already at the guild chest.");return}
        if(p is Client){
            p.interruptQueues();p.resetInteractions();p.stopMovement();p.animate(714)
        }
        s.origin=p.tile;s.channel=now+CHANNEL
        p.message("Recalling to ${Arena.teams[p.arenaSide]}. Stand still for 4.8 seconds.")
    }
    fun outbound(p:Player,b:Intel.Beacon,level:Int=1){
        val s=state(p);val now=p.world.currentCycle
        if(s.origin!=null){p.message("You are already teleporting.");return}
        blocked(p,s,now)?.let{p.message(it);return}
        if(!ArenaBounds.courtyard(p.tile,p.arenaSide)||Intel.landing(p.arenaSide,b)==null){
            p.message("That beacon is no longer available.");return
        }
        if(p is Client){p.stopMovement();p.resetInteractions();p.animate(714)}
        val ticks=CHANNEL-(level.coerceIn(1,3)-1)*2
        s.origin=p.tile;s.channel=now+ticks;s.destination=b
        p.message("Hold still for ${ticks*6/10.0} seconds. The beacon must stay lit.")
    }
    private fun recover(p:Player,s:State,safe:Boolean,rapid:Boolean){
        // Credit is earned while the prayer is active. Toggling on the last tick gains no full pulse.
        if(safe){
            s.slow=0
            s.rest+=if(rapid)3 else 1
            if(s.rest>=5){
                s.rest-=5
                val amount=minOf(p.getMaxHp()-p.getCurrentHp(),maxOf(1,p.getMaxHp()/20))
                if(amount>0)p.heal(amount)
            }
            if(Prayers.isActive(p,Prayer.RAPID_RESTORE) && ++s.restore>=5){
                s.restore=0
                val stats=p.getSkills()
                for(skill in listOf(Skills.ATTACK,Skills.STRENGTH,Skills.DEFENCE,Skills.RANGED,Skills.MAGIC)){
                    val level=stats.getCurrentLevel(skill)
                    if(level<stats.getBaseLevel(skill))stats.setCurrentLevel(skill,level+1)
                }
            }
        }else{
            s.rest=0;s.restore=0
            s.slow+=if(rapid)2 else 1
            if(s.slow>=100){s.slow-=100;if(p.getCurrentHp()<p.getMaxHp())p.heal(1)}
        }
    }
    fun tick(p:Player){
        if(p.isDead()||p.arenaSide<0)return
        val now=p.world.currentCycle
        val s=state(p)
        if(ArenaBounds.courtyard(p.tile,p.arenaSide)){
            for(item in p.inventory.filterNotNull()+p.equipment.filterNotNull())item.attr.remove(ItemAttribute.ARENA_CARGO)
        }
        if(s.origin!=null){
            if(s.origin!=p.tile||p.hasMoveDestination()||blocked(p,s,now)!=null)interrupt(p,s)
            else if(now>=s.channel){
                val b=s.destination
                val target=if(b==null)Arena.entries[p.arenaSide] else Intel.landing(p.arenaSide,b)
                if(target==null){
                    p.message("The beacon went dark or its landing is blocked.")
                    interrupt(p,s)
                }else{
                    s.origin=null;s.channel=0;s.destination=null;s.ready=now+COOLDOWN
                    if(p is Client){p.moveTo(target);p.animate(715)}else p.tile=target
                    p.message(if(b==null)"You return to your fort." else "You arrive beside the beacon.")
                }
            }
        }
        recover(p,s,!active(p,now),Prayers.isActive(p,Prayer.RAPID_HEAL))
    }
    fun auditBeacon(p:Player,b:Intel.Beacon,relight:()->Intel.Beacon){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        val now=p.world.currentCycle
        val start=p.tile
        val s=state(p)
        outbound(p,b);check(s.channel==now+CHANNEL)
        p.tile=start.transform(1,0);tick(p);check(s.channel==0 && s.ready==0)
        p.tile=start
        outbound(p,b);check(s.origin==start)
        val fresh=relight()
        s.channel=now;tick(p)
        check(s.ready==0 && s.origin==null && p.tile==start)
        outbound(p,fresh,3);check(s.origin==start && s.channel==now+4)
        s.channel=now;tick(p)
        check(p.tile.isWithinRadius(b.tile,1) && p.tile!=b.tile && s.ready==now+COOLDOWN)
        recall(p);check(s.origin==null)
        leave(p)
        println("Jewellery box passed: movement, extinguish and relight, safe arrival and shared recall cooldown.")
    }
    fun audit(p:Player,other:Player,monster:Npc){
        val now=p.world.currentCycle
        val pos=p.tile
        p.tile=Tile(2400,3104,0)
        p.getSkills().setBaseLevel(Skills.HITPOINTS,20)
        other.getSkills().setBaseLevel(Skills.HITPOINTS,10)
        p.getSkills().setCurrentLevel(Skills.HITPOINTS,5)
        recall(p);check(state(p).origin!=null)
        attack(p,other)
        check(state(p).origin==null && type(p)=="PvP" && type(other)=="PvP")
        attack(monster,p)
        check(type(p)=="Mixed" && type(p,now+10)=="PvP" && !active(p,now+20))
        recall(p);check(state(p).origin==null)
        repeat(5){recover(p,state(p),false,true)}
        check(p.getCurrentHp()==5)
        tag(p,false,now+15);check(type(p,now+20)=="PvE" && !active(p,now+25))
        repeat(5){recover(p,state(p),true,false)}
        check(p.getCurrentHp()==6)
        repeat(5){recover(p,state(p),true,true)}
        check(p.getCurrentHp()==9)
        death(p);death(other)
        p.tile=pos
        println("Engagement audit passed: reciprocal tags, mixed expiry both ways, recall interrupt, recovery and Rapid Heal.")
    }
}
