package org.alter.plugins.content.runeclash

import net.rsprot.protocol.common.client.OldSchoolClientType
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.action.EquipAction
import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.game.model.move.*
import org.alter.game.model.attr.*
import org.alter.game.info.PlayerInfo
import org.alter.plugins.content.combat.getCombatTarget
import org.alter.plugins.content.items.consumables.food.Foods
import org.alter.plugins.content.items.food.Food
import org.alter.plugins.content.mechanics.prayer.*
import java.lang.ref.WeakReference
import kotlin.random.Random

/** A seat is a real server Player with no socket. Decisions are made only on
 * reaction ticks and from observed combatants. No account or login is created. */
object Practice {
    private val names=listOf("Rowan","Ash","Elin","Briar","Finn","Gwen","Alder","Cormac","Faye","Nell")
    private val seats=mutableListOf<Brain>()
    private val rng=Random(7321)
    private val ranged=setOf(801,865,843,9179)
    private val melee=setOf(1203,1297,1327,1339,1424,1351,1353)
    private class Brain(val p:Player,val lane:Int,val caution:Int,var think:Int,var progress:Int=0,
        var until:Int=0,var pushing:Boolean=false,var priorHp:Int=0,var prayUntil:Int=0)
    fun report()=seats.joinToString(" "){b->"${b.p.username}:${b.progress}@${b.p.tile.x},${b.p.tile.z}(${b.p.getCurrentHp()})"}
    fun size()=seats.size
    var builds=0;private set
    var meals=0;private set
    var switches=0;private set
    var prayers=0;private set
    var clashes=0;private set
    var deaths=0;private set
    fun spawn(world:World,side:Int,slot:Int,kit:Int,issue:(Player,Int,Int)->Unit):Player{
        val p=Player(world)
        p.username=names[slot]+if(Arena.roster.keys.any{it.username.equals(names[slot],true)})" Bot" else ""
        p.uid=PlayerUID("practice-$slot")
        p.tile=Arena.entries[side].transform(slot%3-1,slot%2)
        check(world.register(p))
        val type=OldSchoolClientType.DESKTOP
        val net=world.network
        p.playerInfo=net.playerInfoProtocol.alloc(p.index,type)
        p.npcInfo=net.npcInfoProtocol.alloc(p.index,type)
        p.worldEntityInfo=net.worldEntityInfoProtocol.alloc(p.index,type)
        p.playerInfo.updateCoord(0,p.tile.x,p.tile.z)
        p.npcInfo.updateCoord(-1,0,p.tile.x,p.tile.z)
        p.worldEntityInfo.updateCoord(-1,0,p.tile.x,p.tile.z)
        p.initiated=true
        issue(p,side,kit)
        p.calculateBonuses();p.calculateAndSetCombatLevel()
        PlayerInfo(p).syncAppearance()
        p.timers[Prayers.PRAYER_DRAIN]=1
        seats.add(Brain(p,slot%5%2,32+slot%4*8,world.currentCycle+2+slot%5*3))
        return p
    }
    fun fill(world:World,mode:Int,side:Int,issue:(Player,Int,Int)->Unit){
        if(mode!=1&&mode!=3&&mode!=4)return
        val kits=listOf(7,1,3,19,0)
        for(team in 0..1){
            val count=if(team==side)4 else if(mode==1)5 else 0
            repeat(count){i->spawn(world,team,team*5+i,kits[i],issue)}
        }
    }
    fun clear(){
        val copy=seats.toList()
        seats.clear()
        for(b in copy){
            val p=b.p
            p.interruptQueues();p.stopMovement();p.clearHits()
            Arena.leave(p)
            p.world.unregister(p)
        }
    }
    fun died(p:Player){
        val b=seats.firstOrNull{it.p===p}?:return
        b.progress=0;b.pushing=false;b.think=p.world.currentCycle+10;b.priorHp=0
        deaths++
    }
    fun tick(mobs:List<Npc>,hidden:Set<Npc>){
        if(!Siege.active())return
        for(b in seats){
            val p=b.p
            Engagement.tick(p)
            val now=p.world.currentCycle
            if(now<b.think||p.isDead()||!p.lock.canMove())continue
            b.think=now+rng.nextInt(2,5)
            decide(b,mobs,hidden,now)
        }
    }
    private fun switch(p:Player,ids:Set<Int>):Boolean{
        val slot=(0 until p.inventory.capacity).firstOrNull{p.inventory[it]?.id in ids}?:return false
        val item=p.inventory[slot]!!
        EquipAction.equip(p,item,slot)
        if(p.equipment[3]?.id!=item.id)return false
        switches++;return true
    }
    private fun decide(b:Brain,mobs:List<Npc>,hidden:Set<Npc>,now:Int){
        val p=b.p;val side=p.arenaSide;val pos=p.tile
        // The first group takes the direct crossing together. The rest
        // harvest XP and follow the two longer vanguard paths.
        val crossing=!Siege.defence && b.caution<54
        val path=if(crossing)if(side==0)Siege.shortcut else Siege.shortcut.asReversed() else Siege.route(b.lane,side)
        val hp=p.getCurrentHp()*100/p.getMaxHp().coerceAtLeast(1)
        val pressured=hp+12<b.priorHp
        b.priorHp=hp
        val human=Arena.roster.keys.filter{it!==p && !it.isDead()&&it.tile.isWithinRadius(pos,9)&&Arena.enemies(p,it)}
            .minByOrNull{it.tile.getDistance(pos)}
        val finish=human!=null&&human.getCurrentHp()*5<human.getMaxHp()&&hp>25&&rng.nextInt(100)>b.caution
        if(!finish&&(hp<b.caution||pressured&&hp<65)&&Foods.canEat(p,Food.TROUT)&&p.inventory.remove(333).completed==1){
            Foods.eat(p,Food.TROUT);meals++;return
        }
        val invaders=Siege.marchers().filter{it.escortSide!=side&&pos.isWithinRadius(it.tile,11)&&Intel.visible(side,it.tile)}
        val march=invaders.minByOrNull{it.tile.getDistance(Siege.cores[side])}
        val wild=if(Siege.defence||b.caution<54||b.progress>90)null else mobs.filter{it !in hidden&&!it.isDead()&&it.isSpawned()&&it.tile.isWithinRadius(pos,6)&&
            Intel.visible(side,it.tile)&&it.id !in Bestiary.bosses}.minByOrNull{it.tile.getDistance(pos)}
        val threat:Pawn?=human?:march?:wild
        val active=p.getCombatTarget()
        if(threat==null && active!=null){
            p.resetInteractions();p.interruptQueues();p.stopMovement()
        }
        if(threat!=null){
            b.pushing=false
            if(!Siege.defence && hp<22 && !finish && !p.inventory.contains(333) && human!=null && b.progress>12 && now>=b.until){
                b.progress-=10
                p.walkTo(path[b.progress]);b.until=now+16;b.think=now+5
                return
            }
            val prayer=when{
                human!=null&&human.equipment[3]?.id in ranged ->Prayer.PROTECT_FROM_MISSILES
                human!=null&&human.equipment[3]?.id in 1381..1401->Prayer.PROTECT_FROM_MAGIC
                threat is Npc&&Wilderness.attackStyle(threat.id)=="magic"->Prayer.PROTECT_FROM_MAGIC
                threat is Npc&&Wilderness.attackStyle(threat.id)=="ranged"->Prayer.PROTECT_FROM_MISSILES
                threat is Npc&&threat.id==510->Prayer.PROTECT_FROM_MAGIC
                threat is Npc&&threat.id==3162->Prayer.PROTECT_FROM_MISSILES
                else->Prayer.PROTECT_FROM_MELEE
            }
            val selected=if(p.getSkills().getBaseLevel(Skills.PRAYER)>=prayer.level)prayer else Prayer.BURST_OF_STRENGTH
            if(now>=b.prayUntil&&!Prayers.isActive(p,selected)&&p.getSkills().getCurrentLevel(Skills.PRAYER)>0&&rng.nextInt(100)<80){
                Prayers.arenaToggle(p,selected);b.prayUntil=now+7
                if(Prayers.isActive(p,selected))prayers++
            }
            val far=pos.getDistance(threat.tile)>2
            if(now>=b.until){
                val weapon=p.equipment[3]?.id
                val options=when{
                    far&&weapon !in ranged->ranged
                    !far&&weapon in ranged->setOf(1203,1297,1327,1424)
                    weapon==null->melee
                    else->emptySet()
                }
                if(options.isNotEmpty()&&switch(p,options))b.until=now+7
            }
            if(active!==threat){
                p.attack(threat)
                if(threat is Player)clashes++
            }
            return
        }
        if(now>=b.prayUntil&&Prayer.values.any{Prayers.isActive(p,it)})Prayers.deactivateAll(p)
        if(p.inventory.getItemCount(1511)>=2&&p.inventory.getItemCount(440)>=2&&p.inventory.contains(2347)
            &&pos.isWithinRadius(Arena.entries[side],26)){
            val site=Fort.pads(side).drop(4).take(2).firstOrNull{Fort.vacant(it)}
            if(site!=null){
                if(pos.isWithinRadius(site,3)){
                    p.stopMovement();Fort.ballista(p,site)
                    if(!Fort.vacant(site))builds++
                }else if(!p.hasMoveDestination())p.walkTo(site.transform(if(side==0)2 else -1,0))
                return
            }
        }
        if(p.inventory.contains(526)){
            p.world.plugins.executeItem(p,526,1);return
        }
        // Recover visible loot and use a retained tool in an emergency. Never reissue a kit.
        if(p.equipment[3]==null)switch(p,melee+ranged)
        if(!p.hasMoveDestination() && p.inventory.hasSpace && !Siege.defence && b.caution>=54){
            val item=p.world.getGroundItem{it.canBeViewedBy(p)&&it.tile.isWithinRadius(pos,2)&&Intel.visible(side,it.tile)&&
                (it.item==333||it.item==526||it.item in ranged||it.item in melee)}
            if(item!=null){
                p.attr[INTERACTING_GROUNDITEM_ATTR]=WeakReference(item)
                p.attr[INTERACTING_OPT_ATTR]=3
                p.executePlugin(GroundItemRouteAction.walkPlugin);return
            }
        }
        if(p.hasMoveDestination())return
        if(Siege.defence){
            val guardAt=path[if(b.caution<45)20 else 12]
            if(!pos.isWithinRadius(guardAt,2))p.walkTo(guardAt)
            return
        }
        val enemy=1-side
        if(pos.isWithinRadius(Siege.cores[enemy],3)){
            if(!b.pushing){
                Siege.interact(p,enemy,true);b.pushing=true
            }
            return
        }
        b.pushing=false
        b.progress=(b.progress..minOf(path.lastIndex,b.progress+24)).minBy{path[it].getDistance(pos)}
        if(crossing && b.progress in 5..40){
            val group=seats.filter{it.p.arenaSide==side && it.caution<54 && !it.p.isDead()}
            if(group.any{it!==b && b.progress-it.progress in 8..22} && now%24<14)return
        }
        val dest=path[minOf(path.lastIndex,b.progress+10)]
        p.walkTo(dest)
    }
}
