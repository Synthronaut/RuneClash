package org.alter.plugins.content.runeclash

import org.alter.api.ext.*
import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.model.collision.rayCast
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.mechanics.prayer.*
import org.alter.plugins.content.combat.getCombatTarget
import org.alter.game.model.move.hasMoveDestination
import dev.openrune.cache.CacheManager.getNpc
import kotlin.random.Random

/** Local rules for expedition camps and independently advancing boss courts. */
object Wilderness {
    data class Stage(val id:Int,val hp:Int,val power:Int,val prize:Int,val extra:Int)
    private data class Court(val title:String,val origin:Tile,val stages:List<Stage>,var index:Int=0,
        var due:Int=0,var active:Npc?=null){
        val stage get()=stages[index]
    }
    private fun field(x:Int,y:Int)=Tile(2400+x,3104+y,0)
    private fun cave(x:Int,y:Int)=Tile(3040+x,9760+y,0)
    private val courts=listOf(
        Court("Snowmelt",field(-94,-94),listOf(
            Stage(891,110,48,1127,6735),Stage(763,180,73,10499,857),Stage(2205,335,105,11806,11785))),
        Court("Ashpeak",field(93,93),listOf(
            Stage(6615,110,48,4151,6733),Stage(5862,180,73,11840,12002),Stage(3129,335,105,11808,11824),Stage(319,450,127,12817,12825))),
        Court("River island",field(0,0),listOf(
            Stage(2215,200,85,11832,11836),Stage(6609,270,98,4720,4718),Stage(9021,380,115,11802,11828))),
        Court("Dragon vault",cave(0,0),listOf(
            Stage(239,240,95,6570,11283),Stage(8061,350,113,11235,19547),Stage(13668,470,134,19553,19550))),
        Court("Grotto",cave(-90,-91),listOf(
            Stage(8195,70,31,1397,1605),Stage(4922,140,61,1395,6731),Stage(8583,250,89,6585,19544))),
        Court("Cinder crypt",cave(90,91),listOf(
            Stage(7416,70,31,1317,1605),Stage(6611,140,61,1377,6737),Stage(8713,250,89,4755,19553))),
        Court("Drowned halls",cave(-54,54),listOf(
            Stage(2267,110,48,6737,1305),Stage(2266,165,66,6731,12002),Stage(2265,225,86,6733,11235))),
        Court("Monkey court",cave(54,-54),listOf(
            Stage(7144,110,48,4587,1601),Stage(7101,165,66,19544,19547),Stage(11778,225,86,19553,19550))))
    const val MOLE=5779
    private val stages=courts.flatMap{it.stages}.associateBy{it.id}
    val bosses=stages.keys+MOLE
    // The same band on either faction has equivalent base materials.
    private val bands=listOf(
        listOf(5816,1845,1261,2790,3034,3134,656,1038,481),
        listOf(107,2837,2838,1792,2098,433,3050,2834,406,71),
        listOf(5295,7420,1556,1557,645,6604,3258,1163,104,2005,2090,2075,2085,5272,5281,2842),
        listOf(2206,2207,2208,247,260,265,2025,240,6593,5275,7095))
    val band=bands.flatMapIndexed{i,ids->ids.map{it to i}}.toMap()
    val road=setOf(5295,7420,1556,1557)
    val sentries=road+setOf(645,3258,2206,2207,2208,104,2005,240,2025,6593,5272,7095,2842,2075,2085,260,265,247,6604,2090,1163,5275,5281)
    fun install(r:PluginRepository){
        fun stats(id:Int,hp:Int,power:Int,range:Int,respawn:Int){
            val old=r.npcCombatDefs[id]?:NpcCombatDef.DEFAULT
            val attack=when(id){2205->6964;3129->6945;319->1683;6593->25;104->64;2005,240,2025->64;else->old.attackAnimation}
            r.npcCombatDefs.put(id,old.copy(hitpoints=hp,attack=power,strength=power,defence=power*2/3,
                magic=power/2,ranged=power/2,attackAnimation=attack,aggressiveRadius=range,attackSpeed=4,
                bonuses=Bestiary.bonuses(id),respawnDelay=respawn,aggroTargetDelay=0,aggressiveTimer=Int.MAX_VALUE,
                slayerXp=hp.toDouble()))
        }
        for((id,k) in band)stats(id,listOf(9,28,62,110)[k],listOf(5,19,40,69)[k],if(id in road)10 else listOf(4,6,8,10)[k],30+20*k)
        for(b in stages.values)stats(b.id,b.hp,b.power,11,0)
        stats(MOLE,140,52,7,0)
    }
    fun rewards(id:Int):List<Pair<Int,Int>>?{
        if(id==MOLE)return listOf(7416 to 1,7418 to 2,1601 to 2,451 to 2,1515 to 3,2434 to 2)
        stages[id]?.let{b->return listOf(b.prize to 1,b.extra to 1,2434 to 1,564 to 5,1601 to 1,19669 to 1,536 to 1)+
            if(b.hp>=180)listOf(451 to 2,1515 to 2) else listOf(447 to 2)}
        val k=band[id]?:return null
        return buildList{
            when(k){
                0->{add(333 to 1);add(526 to 1);add(1777 to 1);add(314 to 15);add(1607 to 1)}
                1->{add(2351 to 1);add(1521 to 1);add(1605 to 1);add(564 to 2);add(532 to 1)}
                2->{add(447 to 2);add(1515 to 1);add(1603 to 1);add(561 to 3);add(554 to 15);add(532 to 1)}
                else->{add(449 to 2);add(1513 to 1);add(1601 to 1);add(1603 to 1);add(564 to 5);add(536 to 1)}
            }
            when(id){
                5816->add(10818 to 1)
                5272,2208->add(890 to 35)
                6593->add(451 to 1)
                104,645->add(560 to 10)
                3258,433->add(558 to 25)
                7095,2206->add(565 to 10)
            }
        }
    }
    private lateinit var world:World
    private lateinit var creatures:MutableList<Npc>
    private lateinit var open:Set<Tile>
    private val cooldown=mutableMapOf<Npc,Int>()
    private var mole:Npc?=null
    private var moleAt=0
    private var expires=0
    private var running=false
    private val burrows=listOf(cave(65,0),cave(-65,0),cave(0,65),cave(0,-65))
    private fun announce(msg:String)=Arena.roster.keys.forEach{it.message(msg)}
    fun reserved(t:Tile)=courts.any{t.isWithinRadius(it.origin,5)}||burrows.any{t.isWithinRadius(it,3)}
    private fun spawn(id:Int,origin:Tile):Npc{
        val n=getNpc(id).size
        val anchor=origin.transform(-n/2,-n/2)
        val start=(0..8).asSequence().flatMap{r->(-r..r).asSequence().flatMap{dx->(-r..r).asSequence().filter{dz->maxOf(kotlin.math.abs(dx),kotlin.math.abs(dz))==r}.map{dz->anchor.transform(dx,dz)}}}
            .firstOrNull{t->(0 until n).all{x->(0 until n).all{y->val u=t.transform(x,y);u in open && world.getObject(u,10)==null}}}
            ?:error("No valid boss floor at $origin for $id")
        val npc=Npc(id,start,world)
        npc.walkRadius=0;npc.setActive(true);check(world.spawn(npc));npc.respawns=false
        creatures.add(npc)
        return npc
    }
    private fun start(c:Court){c.active=spawn(c.stage.id,c.origin);c.due=0}
    fun setup(w:World,m:MutableList<Npc>,tiles:Set<Tile>){
        world=w;creatures=m;open=tiles
        courts.forEach(::start)
    }
    private fun retire(n:Npc){
        cooldown.remove(n);creatures.remove(n)
        if(n.isSpawned()){n.interruptQueues();n.clearHits();world.remove(n)}
    }
    fun reset(){
        if(!running)return
        running=false
        mole?.let(::retire);mole=null
        cooldown.clear()
        for(c in courts){c.active?.let(::retire);c.index=0;start(c)}
    }
    fun defeated(n:Npc){
        val c=courts.firstOrNull{it.active===n}
        cooldown.remove(n);creatures.remove(n)
        if(c!=null){
            c.active=null;c.index=minOf(c.index+1,c.stages.lastIndex)
            c.due=world.currentCycle+75
            announce("${c.title} cleared! ${getNpc(c.stage.id).name} arrives in 45 seconds.")
        }else if(n===mole){
            mole=null;moleAt=world.currentCycle+Random.nextInt(350,651)
            announce("Giant Mole defeated! Collect the claw, skins, gems and runite.")
        }
    }
    fun markers()=buildList{
        for(c in courts){
            val t=if(c.active==null)" in ${((c.due-world.currentCycle).coerceAtLeast(0)*6+9)/10}s" else ""
            add(c.origin to "${c.title} ${c.index+1}/${c.stages.size} - ${getNpc(c.stage.id).name}$t")
        }
        mole?.let{add(it.spawnTile to "Giant Mole - ${((expires-world.currentCycle)*6+9)/10}s")}
    }
    private fun nextMole(now:Int){
        val pos=burrows.random()
        mole=spawn(MOLE,pos);expires=now+150
        val where=when{pos.x>3040->"east";pos.x<3040->"west";pos.z>9760->"north";else->"south"}
        announce("The Giant Mole surfaces at the $where gem mine for 90 seconds!")
    }
    fun tick(){
        if(Arena.roster.isEmpty())return
        val now=world.currentCycle
        if(!running){running=true;moleAt=now+Random.nextInt(140,301)}
        for(c in courts)if(c.active==null && now>=c.due){start(c);announce("${getNpc(c.stage.id).name} has entered ${c.title}.")}
        val n=mole
        if(n==null){if(now>=moleAt)nextMole(now)}
        else if(now>=expires && !n.isDead() && n.lock.canAttack()){
            retire(n);mole=null;moleAt=now+Random.nextInt(350,651)
            announce("The Giant Mole burrows away.")
        }
    }
    fun attackStyle(id:Int)=when(id){
        5295,7420,2208,5272,2265,763,8061,13668,8713,8583,2842,6604,2207,9021,2090,1163,7101,11778->"ranged"
        in sentries,in stages.keys->"magic"
        else->""
    }
    fun maxShot(id:Int):Int=when{
        id==239->0
        id in stages->6+stages.getValue(id).power/6
        id in sentries->if(band[id]==3)13 else 8
        else->0
    }
    // Back-line guards cover the approaches. They cannot shoot through cliffs,
    // into spawn, or across layers. Players can protect, break sight or fight back.
    fun canShoot(n:Npc,p:Player):Boolean{
        val r=n.combatDef.aggressiveRadius
        val dist=n.tile.getDistance(p.tile)
        return maxShot(n.id)>0 && dist>n.getSize()+1 && n.tile.isWithinRadius(p.tile,r) &&
            n.spawnTile.isWithinRadius(p.tile,r+4) && (0..1).none{ArenaBounds.courtyard(p.tile,it)} &&
            world.lineValidator.rayCast(n.tile,p.tile,projectile=true)
    }
    fun cover(n:Npc,p:Player){
        val now=world.currentCycle
        if((cooldown[n]?:0)>now||!canShoot(n,p))return
        val magic=attackStyle(n.id)=="magic"
        val prayer=if(magic)Prayer.PROTECT_FROM_MAGIC else Prayer.PROTECT_FROM_MISSILES
        cooldown[n]=now+if(n.id in stages)6 else 8
        val power=maxShot(n.id)
        Engagement.tag(p,false)
        val damage=if(Prayers.isActive(p,prayer))0 else world.random((power/2)..power)
        world.spawn(Projectile.Builder().setTiles(n.tile,p).setGfx(if(magic)130 else 15).setHeights(48,25).setTimes(0,42).build())
        val escort=if(Siege.defence || damage==0)null else Siege.marchers().firstOrNull{
            it.escortSide==p.arenaSide && it.tile.isWithinRadius(p.tile,6)
        }
        // Lookouts concentrate volleys on isolated runners. A vanguard
        // screens its column. Groups split incidental fire across the party.
        val grouped=Arena.roster.any{(ally,side)->side==p.arenaSide && ally!==p && !ally.isDead() &&
            ally.tile.isWithinRadius(p.tile,7) && world.lineValidator.rayCast(p.tile,ally.tile,projectile=true)}
        val actual=when{
            n.id in stages->damage
            escort!=null->damage/4
            grouped && n.id in road->damage/4
            grouped->damage/2
            else->damage
        }
        p.hit(actual,delay=2)
    }
    fun watch(paths:List<List<Tile>>){
        // Place camps off the actual walkable routes, with sight to the pass.
        val posts=mutableListOf<Tile>()
        for(path in paths)for(i in 52 until path.size-50 step 15){
            val t=path[i]
            if(posts.any{it.isWithinRadius(t,9)} || reserved(t))continue
            val origins=(3..6).flatMap{r->listOf(t.transform(r,0),t.transform(0,r),t.transform(-r,0),t.transform(0,-r))}
            val pos=origins.firstOrNull{u->u in open && world.getObject(u,10)==null &&
                creatures.none{it.tile.isWithinRadius(u,1)} && world.lineValidator.rayCast(u,t,projectile=true)}?:continue
            val village=pos.x-2400>pos.z-3104
            val id=if(village){if(i%2==0)5295 else 1557}else if(i%2==0)7420 else 1556
            val n=spawn(id,pos)
            n.respawns=true
            posts.add(pos)
        }
        println("Roadside lookouts: ${posts.size}.")
    }
    fun crossings(paths:List<List<Tile>>){
        // Two tiles per tick, no food, prayer, or melee damage. Use the live
        // sight, range and shot timers and the minimum unprotected damage.
        val p=Player(world)
        val guards=creatures.filter{maxShot(it.id)>0}
        for((lane,path) in paths.withIndex())for(side in 0..1){
            val ready=mutableMapOf<Npc,Int>();var min=0;var shots=0
            for((i,t) in (if(side==0)path else path.asReversed()).withIndex()){
                if(i%2!=0)continue
                p.tile=t
                for(n in guards)if((ready[n]?:0)<=i/2 && canShoot(n,p)){
                    ready[n]=i/2+if(n.id in stages)6 else 8
                    min+=maxShot(n.id)/2;shots++
                }
            }
            println("Crossing audit: route $lane side $side, $shots possible shots, $min damage at minimum rolls.")
        }
    }
    fun audit(){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        check(stages.size==courts.sumOf{it.stages.size})
        // Trigger the same callback and replacement as production in a disposable world.
        for(c in courts){
            check(c.stages.zipWithNext().all{(a,b)->a.hp<b.hp && a.power<b.power})
            for(i in c.stages.indices){
                val npc=c.active!!
                check(npc.id==c.stages[i].id && npc.def.isAttackable() && npc.tile in open && !npc.respawns)
                check(rewards(npc.id)!!.isNotEmpty())
                defeated(npc);world.remove(npc)
                check(c.due==world.currentCycle+75 && c.active==null)
                start(c)
            }
            check(c.stage==c.stages.last())
        }
        nextMole(world.currentCycle)
        val m=mole!!
        check(m.tile in open && rewards(MOLE)!!.any{it.first==7416})
        defeated(m);world.remove(m)
        running=true;reset()
        check(courts.all{it.active?.id==it.stages.first().id})
        println("Expedition audit passed: ${courts.size} boss courts, ${stages.size} stages, final repeats, Mole event and reset.")
    }
}
