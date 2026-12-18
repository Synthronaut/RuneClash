package org.alter.plugins.content.runeclash

import net.rsprot.protocol.common.client.OldSchoolClientType
import org.alter.api.cfg.Varp
import org.alter.api.ext.*
import org.alter.game.info.PlayerInfo
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.move.*
import org.alter.plugins.content.interfaces.attack.AttackTab
import org.alter.plugins.content.mechanics.prayer.Prayers
import org.alter.plugins.content.mechanics.run.RunEnergy

/** Insertion order controls display. IDs survive reordering, reload and loss. */
internal class ColonyRoster(private val world:org.alter.game.model.World,private val nav:ColonyNavigation){
    inner class Member(val p:Player,val profile:SurvivorProfile){
        var goal:Tile?=null
        var other:Tile?=null
        var activity="Idle"
        var manual=false
        var lowHpWarned=false
        // Only legacy trios reserve the selected survivor until Auto is explicitly chosen.
        var selectedAuto=profile.source!="legacy"
        var steps=0
        var legs=0
        var last=p.tile
        fun halt(label:String){
            p.stopMovement();goal=null;other=null;activity=label
        }
        fun start(){
            val dest=goal?:return
            p.stopMovement()
            val path=nav.path(p.tile,dest)
            if(path==null){halt("Blocked");return}
            nav.walk(p,path)
            activity=if(other==null)"Moving" else "Patrol"
        }
        fun update(){
            if(last!=p.tile){last=p.tile;steps++}
            val dest=goal?:return
            if(p.hasMoveDestination())return
            if(p.tile!=dest){halt("Blocked");return}
            val back=other
            if(back==null){halt("Arrived");return}
            legs++
            goal=back;other=dest;start()
        }
    }
    internal data class FallenRecord(
        val profile: SurvivorProfile,
        val x: Int,
        val z: Int,
        val plane: Int,
        val cause: String,
        val diedDay: Int,
        val diedTime: String,
        val diedSeason: String,
        val diedYear: Int,
        val memorialXp: Int,
        var visited: Boolean = false,
        var bonesRecovered: Boolean = false,
        var memorialBuilt: Boolean = false,
    )

    private val byId=linkedMapOf<Long,Member>()
    val members get()=byId.values
    val fallen=mutableListOf<SurvivorProfile>()
    val fallenRecords=linkedMapOf<Long,FallenRecord>()
    var focus=0L
        private set
    val current get()=byId.getValue(focus)
    val nextId get()=maxOf(byId.keys.maxOrNull()?:0L,fallen.maxOfOrNull{it.id}?:0L)+1
    fun find(id:Long)=byId[id]
    fun select(id:Long){ require(id in byId);focus=id }
    fun remove(id:Long){
        val member=byId.remove(id)?:return
        member.halt("Fallen")
        fallen.add(member.profile)
        world.unregister(member.p)
        if(focus==id)focus=byId.keys.firstOrNull()?:0L
    }
    fun close(){
        byId.values.forEach{it.p.stopMovement();world.unregister(it.p)}
        byId.clear()
        fallenRecords.clear()
        focus=0L
    }
    fun spawn(start:SurvivorStart):Member{
        val profile=start.profile
        require(profile.id !in byId && fallen.none{it.id==profile.id})
        require(members.none{it.p.username.equals(profile.name,true)})
        val p=Player(world)
        p.username=profile.name
        p.uid=PlayerUID("colony-"+profile.id)
        p.tile=start.tile
        val x=p.tile.x
        val y=p.tile.z
        check(world.register(p)){"No free Alter player slots"}
        val net=world.network
        val type=OldSchoolClientType.DESKTOP
        p.playerInfo=net.playerInfoProtocol.alloc(p.index,type)
        p.npcInfo=net.npcInfoProtocol.alloc(p.index,type)
        p.worldEntityInfo=net.worldEntityInfoProtocol.alloc(p.index,type)
        p.playerInfo.updateCoord(0,x,y)
        p.npcInfo.updateCoord(-1,0,x,y)
        p.worldEntityInfo.updateCoord(-1,0,x,y)
        p.initiated=true
        p.xpRate=4.0
        val stats=p.getSkills()
        for((skill,xp) in start.xp)stats.setBaseXp(skill,xp)
        start.pack.forEachIndexed { index,item -> p.inventory[index]=item }
        for(id in start.equipment){
            val item=Item(id)
            p.equipment[item.getDef().equipSlot]=item
        }
        p.calculateBonuses()
        p.calculateAndSetCombatLevel()
        p.runEnergy=10000.0
        p.setVarp(Varp.RUN_MODE_VARP,1)
        AttackTab.setEnergy(p,100)
        p.timers[Prayers.PRAYER_DRAIN]=1
        p.timers[RunEnergy.RUN_DRAIN]=1
        p.timers[AttackTab.SPEC_RESTORE]=50
        PlayerInfo(p).syncAppearance()
        return Member(p,profile).also{
            byId[profile.id]=it
            if(focus==0L)focus=profile.id
        }
    }
}
