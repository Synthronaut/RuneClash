package org.alter.plugins.content.runeclash

import org.alter.game.model.Tile
import org.alter.game.model.item.Item

/** One persistent, non-repeatable encounter. An offer is never a party member. */
internal class ColonyRecruitment(private val roster:ColonyRoster){
    enum class Phase { UNDISCOVERED, DISCOVERED, READY, OFFERED, RECRUITED }
    val docks=Tile(3087,3230,0)
    var phase=Phase.UNDISCOVERED
        private set
    private var recruitId=0L
    private var offerTo=0L
    private val fisher get()=if(roster.members.any{it.profile.name.equals("Maren",true) && it.profile.source!="draynor"} ||
        roster.fallen.any{it.name.equals("Maren",true) && it.source!="draynor"})"Nessa" else "Maren"
    private fun eligible(m:ColonyRoster.Member)=m.p.getCurrentHp()>0 &&
        m.p.tile.height==docks.height && m.p.tile.isWithinRadius(docks,8) && m.p.inventory.contains(1511)

    fun observe(log:ColonyLog){
        if(phase==Phase.RECRUITED)return
        if(phase==Phase.UNDISCOVERED){
            if(roster.members.none{it.p.getCurrentHp()>0 && it.p.tile.height==docks.height && it.p.tile.isWithinRadius(docks,12)})return
            phase=Phase.DISCOVERED
            log.narrative("A drying rack lies broken at Draynor docks. $fisher asks for one log. Open Survivors on the map.")
        }
        if(phase==Phase.OFFERED && roster.find(offerTo)?.let(::eligible)==true)return
        phase=if(roster.members.any(::eligible))Phase.READY else Phase.DISCOVERED
        offerTo=0L
    }
    fun review(m:ColonyRoster.Member):String{
        if(phase==Phase.RECRUITED)return "Already recruited"
        if(phase==Phase.UNDISCOVERED || !eligible(m))return "Bring 1 log to the docks"
        phase=Phase.OFFERED
        offerTo=m.profile.id
        return "Review fisher offer"
    }
    fun accept(m:ColonyRoster.Member,ticks:Long,log:ColonyLog):String{
        if(phase!=Phase.OFFERED || offerTo!=m.profile.id || !eligible(m))return "Review at Draynor first"
        val id=roster.nextId
        val profile=SurvivorProfile(id,fisher,"Angler",10,listOf(10,7),"draynor",ticks)
        val xp=mapOf(3 to 12,10 to 22,7 to 15).mapValues{org.alter.game.model.skill.SkillSet.getXpForLevel(it.value)}
        // Both operations run together on the Alter tick. Never debit on rejected registration.
        val member=roster.spawn(SurvivorStart(profile,m.p.tile,pack=listOf(Item(303),Item(333)),xp=xp))
        check(m.p.inventory.remove(1511,1,true).completed==1)
        phase=Phase.RECRUITED
        recruitId=id
        offerTo=0
        log.narrative("${member.p.username} joins the colony. The drying rack is working again.")
        return "Fisher recruited"
    }
    fun encode()="${phase.name},$recruitId,$offerTo"
    fun snapshot()=encode()+","+(if(phase==Phase.UNDISCOVERED)"Unknown" else fisher)
    fun restore(value:String){
        val parts=value.split(",")
        phase=Phase.valueOf(parts[0])
        recruitId=parts[1].toLong()
        offerTo=parts[2].toLong()
        val earned=(roster.members.map{it.profile}+roster.fallen).filter{it.source=="draynor"}
        if(phase==Phase.RECRUITED)require(earned.single().id==recruitId) else require(earned.isEmpty() && recruitId==0L)
        if(phase==Phase.OFFERED)require(roster.find(offerTo)!=null)
    }
}
