package org.alter.plugins.content.runeclash

import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.plugins.content.runeclash.ColonyStructureCatalog as Catalog
import org.alter.api.Skills
import org.alter.game.model.move.*
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER

/** Single campaign owner. Preview never creates objects or reserves inventory.
 * At most one direct building instruction is active until blueprint queues arrive. */
internal class ColonySettlement(world:World,private val roster:ColonyRoster,
    private val registry:ColonyRegistry,private val nav:ColonyNavigation,private val wood:ColonyWoodcutting){
    val site=ColonyPlacement(world,roster)
    val edits=ColonyWorldEdits(site)
    private var standard:GameObject?=null
    private val origin get()=standard?.tile
    var pad:Tile?=null
        private set
    var revision=0L
        private set
    var epoch=0L
        private set
    private var name="Haven"
    private val validName=Regex("[A-Za-z0-9][A-Za-z0-9 _-]{0,19}")
    private val surveys=linkedSetOf<Tile>()
    private val store get()=wood.store
    private data class Order(val id:Long,val op:String,val t:Tile,val r:Int,val name:String,
        val stand:Tile,val hp:Int,var ticks:Int,var tries:Int=0)
    private var order:Order?=null
    private fun within(a:Tile,t:Tile,n:Int,extra:Int=0)=t.height==0 &&
        t.x-a.x in -n-extra until n+extra && t.z-a.z in -n-extra until n+extra
    fun contains(t:Tile,extra:Int=0)=origin?.let{within(it,t,6,extra) || surveys.any{a->within(a,t,4,extra)}}==true
    private fun connected(t:Tile):Boolean{
        if(contains(t))return false
        return (listOfNotNull(origin)+surveys).any{a->
            val reach=if(a==origin)10 else 8
            val dx=kotlin.math.abs(a.x-t.x)
            val dz=kotlin.math.abs(a.z-t.z)
            dx<=reach && dz<=reach && dx+dz<2*reach
        }
    }
    private fun realStandard()=standard?.let{o->site.objects(o.tile).any{it===o}}==true
    fun landing():Tile?{
        val home=origin?:return null
        val first=pad?:return null
        if(!realStandard()||!site.clear(first))return null
        // Only step directly from the designated pad. Never hop a wall.
        return (listOf(first)+site.exits(first)).firstOrNull{a->
            a!=home && contains(a) && !site.occupied(a) && site.exits(a).any{it!=home}
        }
    }
    private fun pads(t:Tile)=(0..3).map{Catalog.across(t,it)}.filter{a->
        a!=store && site.step(t,a) && site.exits(a).any{it!=t}
    }
    private fun error(op:String,t:Tile,r:Int,p:Player):String? {
        if(p.getCurrentHp()<=0 || p.timers.has(ACTIVE_COMBAT_TIMER))return "Cannot build in combat"
        if(p.tile.height!=0 || !p.tile.isWithinRadius(t,12) || !registry.known(t))return "Visit the site with this survivor"
        if(!site.ready(t))return "Unsupported terrain"
        if(op in listOf("survey","wall","repair") && !p.inventory.contains(Catalog.LOG))return "Carry one regular log"
        if(op=="claim"){
            if(t==store || !site.openSlot(t) || edits.touches(t) || site.occupied(t))return "Standard needs an empty tile"
            if(pads(t).none{!site.occupied(it) || it==p.tile})return "No clear return and exit"
            return null
        }
        if(!realStandard())return "Plant a settlement standard first"
        if(op=="survey")return if(!connected(t)||!site.clear(t))"Choose adjacent unclaimed land" else null
        if(op=="rename")return if(t==origin)null else "Select the standard"
        val other=Catalog.across(t,r)
        if(!contains(t)||!registry.known(other))return "Outside surveyed land"
        if(t==origin||other==origin)return "Leave the standard clear"
        if(op=="remove" && edits.salvage(t,r) && p.inventory.freeSlotCount==0)return "Free one backpack slot"
        if(op=="wall" || op=="repair"){
            for(a in listOf(t,other)){
                if(site.exits(a).none{it!=t&&it!=other})return "Keep an exit clear"
            }
        }
        return edits.error(op,t,r)
    }
    var quote="-"
    fun plan(m:ColonyRoster.Member,parts:List<String>,t:Tile):String {
        if(order!=null)return "A build order is already active"
        if(parts.size!=5 || parts[3].toLongOrNull()!=revision)return "Site changed. Preview again."
        val op=parts[1]
        val r=parts[2].toIntOrNull()?.takeIf{it in 0..3}?:return "Invalid rotation"
        val label=parts[4].replace('_',' ').trim()
        if(!validName.matches(label))return "Enter a name (1-20 letters or digits)"
        val p=m.p
        error(op,t,r,p)?.let{return it}
        val choices=when(op){
            "claim"->pads(t)
            "rename"->site.exits(t)
            "survey"->listOf(t)
            else->listOf(t,Catalog.across(t,r))
        }
        val stand=choices.filter{a->site.clear(a) && (a==p.tile||!site.occupied(a))}
            .sortedBy{it.getChebyshevDistance(p.tile)}.firstOrNull{nav.path(p.tile,it)!=null}
            ?:return "No reachable work tile"
        if(op=="survey" && nav.path(stand,pad!!)==null)return "No supply route to standard"
        val base=when(op){"claim","survey","wall"->6;"rename"->1;else->4}
        val ticks=maxOf(1,kotlin.math.ceil(base/(1.0+p.getSkills().getCurrentLevel(Skills.CONSTRUCTION)/60.0)).toInt())
        if(parts[0]=="look"){
            val landing=if(op=="claim")pads(t).firstOrNull{it!=stand && (!site.occupied(it)||it==p.tile)}?:stand else null
            return "OK,$ticks,"+(landing?.let(Catalog::encode)?:"-")
        }
        wood.interrupt(p)
        m.halt("Building")
        order=Order(m.profile.id,op,t,r,label,stand,p.getCurrentHp(),ticks)
        return "Order queued for ${p.username}"
    }
    fun busy(id:Long)=order?.id==id
    fun interrupt(m:ColonyRoster.Member){
        if(busy(m.profile.id)){order=null;m.halt("Idle")}
    }
    fun tick():String?{
        val j=order?:return null
        val m=roster.find(j.id)?:run{order=null;return "Builder lost"}
        val p=m.p
        fun stop(reason:String):String{interrupt(m);return reason}
        if(p.getCurrentHp()<j.hp || p.timers.has(ACTIVE_COMBAT_TIMER))return stop("Construction interrupted")
        if(!p.tile.isWithinRadius(j.t,16))return stop("Builder left the site")
        if(p.tile!=j.stand){
            if(!p.hasMoveDestination()){
                val route=nav.path(p.tile,j.stand)
                if(route==null || ++j.tries>3)return stop("Work tile blocked")
                nav.walk(p,route)
            }
            m.activity="To site"
            return null
        }
        m.activity="Building ${j.ticks}"
        if(--j.ticks>0)return null
        val t=j.t
        error(j.op,t,j.r,p)?.let{return stop(it)}
        val salvage=j.op=="remove" && edits.salvage(t,j.r)
        val result=when(j.op){
            "claim"->{
                val dest=pads(t).firstOrNull{it!=j.stand && !site.occupied(it)}?:j.stand
                if(j.stand !in pads(t))return stop("Approach blocked")
                val old=standard
                if(old!=null&&!realStandard())return stop("Standard changed")
                val placed=site.add(Catalog.STANDARD,t,0,10)
                try{old?.let(site::remove)}catch(e:Exception){site.remove(placed);throw e}
                standard=placed;pad=dest;epoch++;name=j.name;surveys.clear()
                "Claimed $name"
            }
            "rename"->{name=j.name;"Named $name"}
            "survey"->{surveys.add(t);"Survey completed"}
            else->edits.commit(j.op,t,j.r)
        }
        revision++
        if(j.op in listOf("survey","wall","repair")){
            check(p.inventory.remove(Catalog.LOG,1).completed==1)
            p.addXp(Skills.CONSTRUCTION,if(j.op=="wall")12.0 else 8.0)
        }
        if(salvage)check(p.inventory.add(52,15).completed==15) // Recovered shafts, never a free XP loop.
        return stop(result)
    }
    private fun outline()=surveys.joinToString(";"){Catalog.encode(it)}
    fun snapshot()=listOf("site3",revision,epoch,name,origin?.let(Catalog::encode)?:"-",pad?.let(Catalog::encode)?:"-",
        if(site.world.planningSettlement)1 else 0,outline(),quote).joinToString(":")
    private fun progress()=order?.let{j->
        listOf(j.id,j.op,Catalog.encode(j.t),j.r,j.name,Catalog.encode(j.stand),j.hp,j.ticks).joinToString(":")
    }?:"-"
    fun save()=listOf("claim.work="+progress(),"claim.id="+if(origin==null)0 else 1,"claim.revision=$revision","claim.epoch=$epoch",
        "claim.name=$name","claim.origin="+(origin?.let(Catalog::encode)?:"-"),"claim.pad="+(pad?.let(Catalog::encode)?:"-"),
        "claim.surveys="+outline())+edits.save()
    fun restore(data:Map<String,String>){
        revision=data.getValue("claim.revision").toLong()
        epoch=data.getValue("claim.epoch").toLong()
        name=data.getValue("claim.name")
        require(revision in 0 until Long.MAX_VALUE && epoch in 0..revision && validName.matches(name))
        val a=data.getValue("claim.origin")
        val b=data.getValue("claim.pad")
        val land=data.getValue("claim.surveys")
        if(a=="-"){
            require(data.getValue("claim.id")=="0" && b=="-" && epoch==0L && land.isEmpty() && data.getValue("edits.walls").isEmpty())
        }else{
            val t=Catalog.tile(a)
            val dest=Catalog.tile(b)
            require(epoch>0 && data.getValue("claim.id")=="1" && registry.known(t) && t!=store && site.openSlot(t) && dest in pads(t))
            standard=site.add(Catalog.STANDARD,t,0,10);pad=dest
            for(s in land.split(';').filter{it.isNotEmpty()}){
                val u=Catalog.tile(s)
                require(registry.known(u) && site.ready(u) && connected(u) && surveys.add(u))
            }
        }
        edits.restore(data)
        origin?.let{require(!edits.touches(it) && site.exits(pad!!).isNotEmpty())}
        val raw=data["claim.work"]?:"-"
        if(raw!="-"){
            val f=raw.split(':')
            require(f.size==8)
            val m=requireNotNull(roster.find(f[0].toLong()))
            val j=Order(m.profile.id,f[1],Catalog.tile(f[2]),f[3].toInt(),f[4],Catalog.tile(f[5]),f[6].toInt(),f[7].toInt())
            require(j.op in setOf("claim","rename","survey","wall","remove","repair","strike") &&
                j.r in 0..3 && validName.matches(j.name) && j.ticks in 1..6 && j.hp in 1..255 &&
                registry.known(j.t) && site.ready(j.t) && site.ready(j.stand) && j.t.isWithinRadius(j.stand,1) &&
                m.p.tile.height==0)
            require(when(j.op){
                "claim","rename"->j.t.isNextTo(j.stand)
                "survey"->j.t==j.stand
                else->j.stand==j.t || j.stand==Catalog.across(j.t,j.r)
            })
            order=j
        }
    }
    fun close(){edits.close();standard?.let(site::remove)}
}
