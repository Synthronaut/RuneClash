package org.alter.plugins.content.runeclash

import org.alter.game.model.collision.rayCast
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.game.model.move.*
import org.alter.game.model.queue.TaskPriority
import org.alter.plugins.content.combat.CombatConfigs

/** The world clock can run for days in the launcher. The match clock only runs with players. */
object Siege {
    const val MAX=1200
    val cores=listOf(Tile(2488,3012,0),Tile(2310,3194,0))
    private val hp=intArrayOf(MAX,MAX)
    private data class March(val n:Npc,val path:List<Tile>,var index:Int,val power:Int,var next:Int=0,var stalled:Int=0,var held:Int=0,var dot:Int=0)
    private val units=mutableListOf<March>()
    private val routes=mutableListOf<List<Tile>>()
    lateinit var shortcut:List<Tile>;private set
    private val extra=IntArray(2)
    private val tally=IntArray(2)
    private val swings=mutableMapOf<Player,Int>()
    private var age=0
    private var home=-1
    private var raid=false
    private var total=0
    private var sent=0
    private var cleared=0
    private var live=false
    var peak=0;private set
    val defence get()=home>=0
    fun active()=winner<0
    fun route(lane:Int,side:Int):List<Tile> = if(side==0)routes[lane] else routes[lane].asReversed()
    fun configure(mode:Int,side:Int){
        home=if(mode>=2)side else -1
        if(java.lang.Boolean.getBoolean("runeclash.audit")&&mode==4)wave=118
        live=true
    }
    fun canRing(side:Int)=defence && home==side && winner<0 && !raid && nextWave-age>5
    fun muster(side:Int){
        if(!canRing(side))return
        nextWave=age+5
        all("The muster bell rings! Invasion ${wave+1} in three seconds.")
    }
    fun defend(n:Npc,level:Int,kind:Int,targets:List<Npc>){
        val m=units.firstOrNull{it.n===n}?:return
        when(kind){
            0->{n.hit(5*level);m.dot=maxOf(m.dot,3*level)}
            1->{n.hit(3*level);m.held=maxOf(m.held,age+3+level*2)}
            2->targets.filter{it.tile.isWithinRadius(n.tile,2)}.take(3+level).forEach{it.hit(3*level)}
            3->{n.hit(3*level);m.dot=maxOf(m.dot,6*level)}
            4->{n.hit(7*level);m.held=maxOf(m.held,age+level+1)}
        }
    }
    private fun raids(world:World){
        if(!raid && age>=nextWave){
            wave++
            Invasion.queue.addAll(Invasion.composition(wave))
            total=Invasion.queue.size;sent=0;raid=true
            all("Invasion $wave! $total attackers. "+if(wave==119)"Jad and Kree'arra lead a thousand goblins." else if(wave%5==0)"Boss wave!" else "Hold both gates.")
        }
        if(!raid)return
        if(Invasion.queue.isEmpty()&&units.isEmpty()){
            raid=false;cleared=wave;nextWave=age+if(wave%5==0)90 else 45
            val restored=minOf(MAX-hp[home],Estate.waveRepair(home))
            if(restored>0 && hp[home]>0){
                hp[home]+=restored
                all("The muster bell restores $restored core HP.")
            }
            Arena.deliver(home,1511,4);Arena.deliver(home,440,4);Arena.deliver(home,333,4)
            all("Wave $wave cleared! Clan bank resupplied with logs, iron ore and trout.")
            return
        }
        if((age%2==0||wave>=15)&&Invasion.queue.isNotEmpty()&&units.size<Invasion.LIMIT){
            val side=1-home
            val path=route((sent+wave)%2,side)
            val pos=path.lastIndex-50-(sent%5)*2
            val id=Invasion.queue.removeFirst()
            val n=Npc(id,path[pos],world)
            n.escortSide=side;n.walkRadius=0;n.setActive(true)
            check(world.spawn(n))
            val power=Invasion.types.getValue(id).power
            units.add(March(n,path,pos,power))
            sent++;peak=maxOf(peak,units.size)
        }
    }
    private var nextWave=150
    private var wave=0
    private var winner=-1
    private data class Hunt(val title:String,val count:Int,val ids:Set<Int>)
    private val hunts=listOf(Hunt("Outskirts",3,setOf(3034,656,3134,5816,1845,1261,2790)),Hunt("Wild packs",3,setOf(2098,433,3050,107,2837,2838,1792)),
        Hunt("Beacon guards",2,setOf(3049)),Hunt("Quarry giants",2,setOf(2075,2085)),
        Hunt("Pass guards",2,Wilderness.sentries),Hunt("Dragons",2,Bestiary.dragons),Hunt("Any boss",1,Bestiary.bosses))
    private val hunt get()=hunts[(age/500)%hunts.size]
    private var claimed=-1
    private fun all(text:String)=Arena.roster.keys.forEach{it.message(text)}
    fun marchers()=units.map{it.n}.filter{it.isSpawned()&&!it.isDead()}
    fun setup(world:World,open:Set<Tile>){
        // Find both real lanes once using the server collision grid, including wall edges.
        fun anchor(x:Int,y:Int)=Tile(2400+x,3104+y,0).let{p->open.minBy{it.getDistance(p)}}
        val offsets=listOf(1 to 0,0 to 1,-1 to 0,0 to -1,1 to 1,-1 to 1,1 to -1,-1 to -1)
        fun path(a:Tile,b:Tile):List<Tile>{
            val prev=hashMapOf(a to a)
            val q=ArrayDeque<Tile>();q.add(a)
            while(q.isNotEmpty() && b !in prev){
                val pos=q.removeFirst()
                for((dx,dz) in offsets){
                    val t=pos.transform(dx,dz)
                    if(t !in open||t in prev||!world.stepValidator.canTravel(level=0,x=pos.x,z=pos.z,offsetX=dx,offsetZ=dz,size=1))continue
                    prev[t]=pos;q.add(t)
                }
            }
            check(b in prev)
            return generateSequence(b){if(it==a)null else prev.getValue(it)}.toList().asReversed()
        }
        val start=anchor(89,-90);val end=anchor(-90,89)
        for(lane in listOf(listOf(93 to -75,52 to -49,52 to 52,-52 to 52,-75 to 93),
            listOf(75 to -94,51 to -53,-53 to -53,-53 to 51,-94 to 75))){
            val points=listOf(start)+lane.map{anchor(it.first,it.second)}+end
            val route=listOf(start)+points.zipWithNext().flatMap{(from,to)->path(from,to).drop(1)}
            check(route.first().isWithinRadius(cores[0],3)&&route.last().isWithinRadius(cores[1],3))
            check(route.zipWithNext().all{(a,b)->world.stepValidator.canTravel(level=0,x=b.x,z=b.z,offsetX=a.x-b.x,offsetZ=a.z-b.z,size=1)})
            routes.add(route)
        }
        shortcut=path(start,end)
        Wilderness.watch(routes+listOf(shortcut))
        println("Siege routes: "+routes.map{it.size})
        if(java.lang.Boolean.getBoolean("runeclash.audit") && Integer.getInteger("runeclash.sim",0)==0)
            Wilderness.crossings(routes+listOf(shortcut))
    }
    private fun launch(world:World){
        val lane=wave%2
        val pressure=wave/2%2
        wave++
        for(side in 0..1){
            val bonus=extra[side]>0
            if(bonus)extra[side]--
            val power=2+(if(pressure==side)1 else 0)+(if(Intel.held(side)>0)1 else 0)
            for(i in 0..(if(bonus)1 else 0)){
                val path=if(side==0)routes[lane] else routes[lane].asReversed()
                val n=Npc(Bestiary.guards[side],path[3-3*i],world)
                n.escortSide=side;n.walkRadius=0;n.setActive(true)
                check(world.spawn(n))
                units.add(March(n,path,3-3*i,power))
            }
        }
        all("Wave $wave marches to the ${if(lane==0)"north-east" else "south-west"} ford. Escort your vanguard.")
        nextWave=age+if(age>=6000)60 else 100
    }
    fun kill(p:Player,n:Npc){
        val side=Arena.roster[p]?:return
        if(winner>=0)return
        if(defence){
            if(n.id in Invasion.bosses)all("${p.username} defeated ${n.def.name}!")
            return
        }
        if(n.id in Bestiary.bosses){
            extra[side]=minOf(4,extra[side]+2)
            all("${p.username} defeated ${n.def.name}! Two reinforced waves for ${Arena.teams[side]}.")
        }
        if(claimed<0&&n.id in hunt.ids && ++tally[side]>=hunt.count){
            claimed=side
            extra[side]=minOf(4,extra[side]+1)
            Pace.grant(p,Skills.SLAYER,521377.0)
            all("${Arena.teams[side]} won the hunt! Next wave reinforced. ${p.username} gains 521,377 Slayer XP.")
        }
    }
    private fun hitCore(side:Int,damage:Int){
        if(winner>=0)return
        val was=hp[side]
        hp[side]=(was-damage).coerceAtLeast(0)
        if(hp[side]==0){
            winner=1-side
            all("${Arena.teams[winner]} wins! The ${Arena.teams[side]} core fell in ${age/100}m ${age%100*6/10}s.")
        }else if((was-1)/100!=(hp[side]-1)/100 || was==MAX)all("${Arena.teams[side]} core under attack! ${hp[side]}/$MAX HP.")
    }
    fun interact(p:Player,side:Int,attack:Boolean){
        if(winner>=0)return
        val team=Arena.roster[p]?:return
        if(defence){p.message("Defend ${Arena.teams[home]} against the invasion. Core: ${hp[home]} HP.");return}
        if(!attack||side==team){
            p.message("${Arena.teams[side]} core  ${hp[side]}/$MAX HP. Attack the enemy core with an allied vanguard for full damage.")
            return
        }
        if(p.equipment[3]==null){p.message("Equip a weapon to assault the core.");return}
        val origin=p.tile
        if(!origin.isWithinRadius(cores[side],3))return
        p.queue(TaskPriority.WEAK){
            while(winner<0&&p.tile==origin&&!p.hasMoveDestination()&&!p.isDead()&&p.equipment[3]!=null&&p in Arena.roster){
                val now=p.world.currentCycle
                if(now>=(swings[p]?:0)){
                    swings[p]=now+CombatConfigs.getAttackDelay(p).coerceIn(3,7)
                    val nearby=marchers().any{it.escortSide==team&&it.tile.isWithinRadius(cores[side],10)}
                    val strength=listOf(Skills.STRENGTH,Skills.RANGED,Skills.MAGIC).maxOf{p.getSkills().getCurrentLevel(it)}
                    val force=5+strength/6
                    Engagement.tag(p,true);p.animate(CombatConfigs.getAttackAnimation(p))
                    hitCore(side,if(nearby)force else force/4)
                    if(winner<0&&!nearby)p.hit(4)
                }
                wait(1)
            }
        }
    }
    private fun advance(m:March){
        val n=m.n
        val enemy=1-n.escortSide
        if(m.dot>0&&age%3==0){m.dot--;n.hit(2)}
        if(age<m.held)return
        val raider=Invasion.types[n.id]
        val target=if(defence)null else units.firstOrNull{it.n.escortSide==enemy&&!it.n.isDead()&&it.n.isSpawned()&&it.n.tile.isWithinRadius(n.tile,1)}
        val player=Arena.roster.keys.firstOrNull{it.arenaSide==enemy&&!it.isDead()&&it.tile.isWithinRadius(n.tile,raider?.reach?:1)&&n.world.lineValidator.rayCast(n.tile,it.tile,projectile=true)}
        val fort=if(raider==null)null else Fort.raidTarget(enemy,n.tile,raider.reach)
        val atGate=n.tile.isWithinRadius(cores[enemy],3)
        if(target!=null||player!=null||fort!=null||atGate){
            if(age<m.next)return
            m.next=age+4;n.animate(raider?.anim?:451)
            when{
                target!=null -> target.n.hit(m.power)
                player!=null -> Invasion.strike(n,player,m.power,age)
                fort!=null -> Fort.damage(n.world,fort,m.power)
                else -> {
                    hitCore(enemy,if(defence)2*m.power else if(age>=6000)24 else 10)
                    n.hit(if(defence)maxOf(2,n.getMaxHp()/12) else 4)
                }
            }
            return
        }
        if(n.hasMoveDestination())return
        if(m.index+1<m.path.size&&n.tile==m.path[m.index+1]){m.index++;m.stalled=0}
        if(m.index>=m.path.lastIndex)return
        if(++m.stalled>12){n.hit(n.getCurrentHp());return}
        n.walkRoute(java.util.ArrayDeque(listOf(m.path[m.index+1])),MovementQueue.StepType.NORMAL)
    }
    fun tick(world:World){
        if(Arena.roster.isEmpty())return
        if(winner>=0){
            for(p in Arena.roster.keys)if(!p.isDead()&&p.lock.canMove()){
                p.stopMovement();p.interruptQueues();p.resetInteractions();p.clearHits();p.lock=LockState.FULL_WITH_LOGOUT
            }
            return
        }
        age++
        if(defence && !raid && (nextWave-age)==15)all("Invasion ${wave+1} in nine seconds. "+if((wave+1)%5==0)"Boss wave! Defend both gates." else "Return to the gates.")
        if(!defence&&age%500==0){
            claimed=-1;tally.fill(0)
            all("New hunt! Defeat ${hunt.count} ${hunt.title.lowercase()} for a reinforced wave.")
        }
        units.removeIf{!it.n.isSpawned()}
        if(defence)raids(world) else if(age==nextWave)launch(world)
        for(m in units)if(winner<0&&!m.n.isDead())advance(m)
    }
    fun hud(side:Int):String=if(defence) listOf(age,hp[0],hp[1],winner,maxOf(0,nextWave-age),-1,
        if(raid)"Incoming" else "Prepare",Invasion.queue.size+units.size,total,wave,cleared,Intel.held(side)).joinToString("|")
        else listOf(age,hp[0],hp[1],winner,nextWave-age,wave%2,
        hunt.title,tally[side],hunt.count,claimed,extra[side],Intel.held(side)).joinToString("|")
    fun leave(p:Player){
        swings.remove(p)
        if(Arena.roster.isNotEmpty())return
        for(m in units)if(m.n.isSpawned())p.world.remove(m.n)
        units.clear();age=0;wave=0;nextWave=150;extra.fill(0);tally.fill(0);claimed=-1
        if(live){
            Arena.rebuild(p.world);Fort.rebuild(p.world);Estate.setup(p.world);Intel.resetSites();Wilderness.reset();Hunting.reset()
            while(true){val item=p.world.getGroundItem{ArenaBounds.allows(it.tile)}?:break;p.world.remove(item)}
        }
        peak=0;live=false;home=-1;raid=false;total=0;sent=0;cleared=0;Invasion.queue.clear()
        hp.fill(MAX);winner=-1
    }
    fun audit(world:World){
        check(routes.size==2&&routes.all{it.size in 190..470})
        val attacker=Player(world).apply{arenaSide=0;tile=Arena.entries[0]}
        Arena.roster[attacker]=0
        val goblin=Npc(3034,attacker.tile,world)
        repeat(3){kill(attacker,goblin)}
        check(extra[0]==1&&claimed==0)
        repeat(150){tick(world)}
        check(units.size==3&&nextWave==250)
        val lead=units.first()
        lead.n.stopMovement()
        for(route in routes)for(path in listOf(route,route.asReversed())){
            check(path.zipWithNext().all{(a,b)->world.canTraverse(a,Direction.between(a,b),lead.n)})
        }
        lead.n.tile=lead.path.last()
        advance(lead);check(hp[1]==MAX-10)
        hitCore(1,MAX);hitCore(0,MAX)
        check(winner==0&&hp[0]==MAX&&hp[1]==0)
        winner=-1;Arena.roster.remove(attacker);leave(attacker)
        check(hp.all{it==MAX}&&units.isEmpty()&&age==0)
        home=0
        check(canRing(0)&&!canRing(1));muster(0)
        check(nextWave==5&&!canRing(0));nextWave=150;raid=true;check(!canRing(0))
        home=-1;raid=false
        check(Invasion.composition(119).size==1006)
        check(Invasion.composition(119).count{it==3127}==5)
        for(i in 1..100){
            val n=Npc(655,cores[0].transform(0,3),world)
            check(world.spawn(n));world.remove(n)
        }
        println("Repeated wave audit passed: 100 consecutive NPC spawn and release cycles.")
        println("Siege audit passed: both directions, hunt, reinforced first wave, core hit, single winner and reset.")
    }
}
