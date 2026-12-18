package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.ArenaBounds
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.collision.rayCast
import org.alter.game.model.entity.*
import org.alter.game.model.move.hasMoveDestination
import org.alter.game.model.queue.TaskPriority
import java.util.Base64
import java.util.BitSet
import java.util.zip.Deflater

/** One visibility mask per team. Never send remote enemy data outside it. */
object Intel {
    data class Fuel(val item:Int,val level:Int,val ticks:Int)
    val fuels=listOf(Fuel(1511,1,200),Fuel(1521,15,300),Fuel(1515,60,500),Fuel(1513,75,650),Fuel(19669,90,800))
    private class Site(val tile:Tile,val spawn:Tile,var guard:Npc?=null,var side:Int=-1,var until:Int=0,
        var relight:Int=0,var fuel:Fuel=fuels[0],var version:Int=0,var fresh:Boolean=false)
    private val sites=linkedMapOf<Tile,Site>()
    private val claims=mutableMapOf<Player,Int>()
    private val last=mutableMapOf<Player,String>()
    private lateinit var world:World
    private lateinit var monsters:List<Npc>
    private lateinit var absent:Set<Npc>
    private lateinit var bosses:Set<Int>
    private data class Source(val t:Tile,val radius:Int,val home:Boolean=false)
    private class Sight(var cycle:Int=-1,var sources:List<Source>? = null,val cells:BitSet=BitSet(115200),var wire:String="")
    private val masks=Array(2){Sight()}
    private fun invalidate(){masks.forEach{it.cycle=-1}}
    private fun index(t:Tile)=when{
        t.height!=0->-1
        t.z in 2984..3223 && t.x in 2280..2519->(t.z-2984)*240+t.x-2280
        t.z in 9640..9879 && t.x in 2920..3159->57600+(t.z-9640)*240+t.x-2920
        else->-1
    }
    private val homeCells=Array(2){side->
        BitSet(115200).apply {
            for(u in 80..117)for(v in 80..117){
                val t=if(side==0)Tile(2400+u,3103-v,0) else Tile(2399-u,3104+v,0)
                if(ArenaBounds.courtyard(t,side))set(index(t))
            }
        }
    }
    private fun sight(side:Int):Sight{
        val view=masks[side]
        if(view.cycle==world.currentCycle && !java.lang.Boolean.getBoolean("runeclash.audit"))return view
        view.cycle=world.currentCycle
        val src=buildList{

            for((p,s) in Arena.roster)if(s==side&&!p.isDead())add(Source(p.tile,12))
            for(n in Siege.marchers())if(n.escortSide==side)add(Source(n.tile,7))
            for(t in Fort.activeTowers(side))add(Source(t,12))
            for(site in sites.values)if(site.side==side && site.until>world.currentCycle)add(Source(site.tile,10))
        }
        if(view.sources==src)return view
        view.sources=src
        view.cells.clear();view.cells.or(homeCells[side])
        for((pos,r,home) in src)for(dz in -r..r)for(dx in -r..r){
            val t=pos.transform(dx,dz)
            val i=index(t)
            if(i>=0&&(home||world.lineValidator.rayCast(pos,t,projectile=true)))view.cells.set(i)
        }
        val compressor=Deflater(1)
        try{
            compressor.setInput(view.cells.toByteArray());compressor.finish()
            val raw=ByteArray(15000)
            val size=compressor.deflate(raw)
            check(compressor.finished())
            view.wire=Base64.getEncoder().encodeToString(raw.copyOf(size))
        }finally{compressor.end()}
        return view
    }
    fun visible(side:Int,t:Tile):Boolean{
        val i=index(t)
        return side in 0..1 && i>=0 && sight(side).cells[i]
    }
    fun leave(p:Player){claims.remove(p);last.remove(p);invalidate()}
    fun toggle(p:Player){claims[p]=(claims[p]?:0)+1}
    fun send(p:Player,side:Int){
        if(p !is Client)return
        val now=world.currentCycle
        val view=sight(side)
        val data=buildString{
            append("${claims[p]?:0},$side,${Engagement.hud(p)}|${view.wire}")
            fun mark(kind:String,t:Tile,info:String=""){append("|$kind,${t.x},${t.z},$info")}
            for((other,s) in Arena.roster){
                if(other.isDead() || s!=side&&!visible(side,other.tile))continue
                val kind=if(other===p)"Y" else if(s==side)"A" else "E"
                val hp=other.getCurrentHp()*100/other.getMaxHp().coerceAtLeast(1)
                mark(kind,other.tile,"${other.username},$hp,${if(s==side)Engagement.type(other) else ""}")
            }
            for(site in sites.values){
                val own=site.side==side
                val state=when{
                    !own&&!visible(side,site.tile)->"?"
                    site.guard!=null->"Guarded"
                    site.side<0->"Unlit"
                    else->(if(own)"Ally " else "Enemy ")+((site.until-now).coerceAtLeast(0)*6+9)/10+"s"
                }
                mark("B",site.tile,state)
            }
            for(team in 0..1)for(t in Fort.activeTowers(team))if(team==side||visible(side,t))mark(if(team==side)"T" else "X",t)
            for(n in Siege.marchers())if(n.escortSide==side||visible(side,n.tile))mark(if(n.escortSide==side)"V" else "W",n.tile,n.def.name)
            Wilderness.markers().forEach{(t,hint)->mark("D",t,hint)}
            for(n in monsters)if(n !in absent&&!n.isDead()&&visible(side,n.tile))mark(if(n.id in bosses)"K" else "N",n.tile,n.def.name)
        }
        p.setComponentText(162,575,Siege.hud(side))
        if(last.put(p,data)!=data||now%15==0)p.setComponentText(162,573,data)
    }
    fun setup(w:World,mobs:List<Npc>,sleep:Set<Npc>,bossIds:Set<Int>,open:Set<Tile>){
        world=w;monsters=mobs;absent=sleep;bosses=bossIds
        for((x,z) in listOf(93 to -51,51 to -93,51 to -52,13 to -13,52 to 50,93 to 77))for(side in 0..1){
            val pos=if(side==0)Tile(2400+x,3104+z,0)else Tile(2399-x,3103-z,0)
            val site=(0..5).asSequence().flatMap{r->(-r..r).flatMap{i->(-r..r).map{j->pos.transform(i,j)}}}.first{t->
                t in open && t.transform(1,0) in open && t.transform(-1,0) in open &&
                    world.getObject(t,10)==null && mobs.none{it.tile.isWithinRadius(t,2)}
            }
            val s=Site(site,site.transform(1,0))
            sites[site]=s
            spawn(s)
            world.spawn(DynamicObject(15448,10,0,site))
        }
    }
    private fun spawn(s:Site){
        val guard=Npc(3049,s.spawn,world)
        guard.walkRadius=1;guard.setActive(true);check(world.spawn(guard))
        guard.respawns=false
        s.guard=guard;s.version++
    }
    // A route belongs to this particular flame, not just its coordinates.
    data class Beacon(val tile:Tile,val version:Int,val label:String)
    fun routes(side:Int):List<Beacon> = sites.values.filter{it.side==side && it.until>world.currentCycle}.map{ s->
        val idx=sites.keys.indexOf(s.tile)
        val location=listOf("East road","South road","SE crossroads","SE island","NE ford","NE court",
            "West road","North road","NW crossroads","NW island","SW ford","SW court")
        val name=location[idx/2+6*(idx%2)]
        Beacon(s.tile,s.version,"$name   (${((s.until-world.currentCycle)*6+9)/10}s)")
    }
    fun landing(side:Int,b:Beacon):Tile?{
        val s=sites[b.tile]?:return null
        if(side !in 0..1 || s.side!=side || b.version!=s.version || s.until<=world.currentCycle || s.guard!=null)return null
        for((dx,dz) in listOf(1 to 0,-1 to 0,0 to 1,0 to -1,1 to 1,-1 to -1,-1 to 1,1 to -1)){
            val t=s.tile.transform(dx,dz)
            if(world.stepValidator.canTravel(level=0,x=s.tile.x,z=s.tile.z,offsetX=dx,offsetZ=dz,size=1)
                && world.getObject(t,10)==null && Arena.roster.keys.none{it.tile==t}
                && monsters.none{it !in absent && it.tile==t} && Siege.marchers().none{it.tile==t})return t
        }
        return null
    }
    fun held(side:Int)=sites.values.count{it.side==side&&it.until>world.currentCycle}
    fun resetSites(){
        sites.values.forEach{if(it.side>=0)dark(it,true);if(it.guard==null)spawn(it)}
        invalidate()
    }
    fun guards()=sites.values.mapNotNull{it.guard}
    fun cleared(n:Npc){
        val s=sites.values.firstOrNull{it.guard===n}?:return
        s.guard=null;s.until=world.currentCycle+100;s.version++;s.fresh=true
    }
    private fun dark(s:Site,expired:Boolean){
        val prev=s.side
        s.side=-1;s.until=world.currentCycle+30;s.relight=world.currentCycle+if(expired)5 else 0
        s.version++;invalidate()
        world.spawn(DynamicObject(15448,10,0,s.tile))
        Arena.roster.filterValues{it==prev}.keys.forEach{it.message("Your beacon at ${s.tile.x}, ${s.tile.z} has gone dark.")}
    }
    fun tick(){
        for(s in sites.values)if(s.guard==null&&s.until<=world.currentCycle){
            if(s.side>=0)dark(s,true) else spawn(s)
        }
    }
    private fun validate(p:Player,s:Site,f:Fuel):String?=when{
        p.isDead()||p.arenaSide<0||!p.tile.isWithinRadius(s.tile,1)->"Stand next to the beacon."
        s.guard!=null->"Defeat the hobgoblin guarding this beacon."
        s.side==p.arenaSide->"Your beacon is already burning."
        world.currentCycle<s.relight->"Wait for the embers to cool."
        p.getSkills().getBaseLevel(Skills.FIREMAKING)<f.level->"You need level ${f.level} Firemaking."
        s.side<0 && (!p.inventory.contains(590)||!p.inventory.contains(f.item))->"Bring a tinderbox and logs."
        else->null
    }
    fun use(p:Player,t:Tile,inspect:Boolean,item:Int?=null){
        tick()
        val s=sites[t]?:return
        val f=if(s.side>=0)s.fuel else fuels.lastOrNull{if(item!=null)it.item==item else p.inventory.contains(it.item)&&p.getSkills().getBaseLevel(Skills.FIREMAKING)>=it.level}?:fuels[0]
        if(inspect){
            p.message(when{
                s.guard!=null->"Guarded. Kill the nearby hobgoblin to unlock the beacon."
                s.side<0->"Light with logs and a tinderbox. Reveals 10 tiles for both you and your team."
                else->"${Arena.teams[s.side]} beacon. ${dev.openrune.cache.CacheManager.getItem(s.fuel.item).name}, ${(s.until-world.currentCycle)*6/10}s left. Level ${f.level} to snuff."
            });return
        }
        validate(p,s,f)?.let{p.message(it);return}
        val tile=p.tile;val version=s.version;val rev=Engagement.revision(p)
        p.queue(TaskPriority.STANDARD){
            p.animate(733)
            wait(3)
            tick()
            if(tile!=p.tile||p.hasMoveDestination()||rev!=Engagement.revision(p)||s.version!=version||validate(p,s,f)!=null){
                p.message("Beacon action interrupted.");return@queue
            }
            if(s.side>=0){dark(s,false);p.message("You extinguish the enemy beacon.");return@queue}
            if(p.inventory.remove(f.item).completed!=1)return@queue
            s.side=p.arenaSide;s.fuel=f;s.until=world.currentCycle+f.ticks;s.version++;invalidate()
            world.spawn(DynamicObject(15449,10,0,t))
            if(s.fresh){s.fresh=false;Pace.train(p,Skills.FIREMAKING,6)}
            Arena.roster.filterValues{it==s.side}.keys.forEach{it.message("Beacon lit at ${t.x}, ${t.z}. Team sight for ${f.ticks*6/10}s.")}
        }
    }
    fun audit(){
        val s=sites.values.first{!visible(0,it.tile)&&!visible(1,it.tile)}
        val other=s.guard
        s.guard=null;s.side=0;s.until=world.currentCycle+200;invalidate()
        check(visible(0,s.tile)&&!visible(1,s.tile))
        check(sight(0).wire!=sight(1).wire)
        val b=routes(0).first{it.tile==s.tile}
        check(landing(0,b)!=null && landing(1,b)==null)
        val traveller=Player(world).apply{tile=Arena.entries[0];arenaSide=0;getSkills().setBaseLevel(Skills.HITPOINTS,10)}
        Engagement.auditBeacon(traveller,b){
            s.version++
            check(landing(0,b)==null)
            routes(0).first{it.tile==s.tile}
        }
        s.side=-1;s.guard=other;s.until=0;invalidate()
        check(!visible(0,s.tile))
        println("Remote sight audit passed: ${sites.size} accessible hearths, remote team sight and blackout.")
    }
}
