package org.alter.plugins.content.runeclash

import org.alter.game.model.collision.rayCast
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.Tile
import org.alter.game.model.entity.*
import org.alter.game.model.queue.TaskPriority
import org.alter.plugins.content.mechanics.prayer.Prayer
import org.alter.plugins.content.mechanics.prayer.Prayers

/** Game-thread state for the six defensive positions in each courtyard. */
object Fort {
    private val anchors=listOf(87 to -84,97 to -84,82 to -89,82 to -99,88 to -73,71 to -89,96 to -58,57 to -97,64 to -57,37 to -41)
    fun pads(side:Int)=anchors.map{(x,y)->if(side==0)Tile(2400+x,3104+y,0) else Tile(2398-x,3102-y,0)}
    private enum class Kind(val title:String,val radius:Int,val delay:Int,val gfx:Int,val protect:Prayer?){
        BALLISTA("Ballista - ranged, bleed",10,6,10,Prayer.PROTECT_FROM_MISSILES),
        FROST("Frost crystal - magic, freeze",8,12,368,Prayer.PROTECT_FROM_MAGIC),
        FLAME("Brazier - magic, burn",7,7,130,Prayer.PROTECT_FROM_MAGIC),
        VENOM("Venom cannon - ranged, toxin",9,8,27,Prayer.PROTECT_FROM_MISSILES),
        TRAP("Spikes - melee, root",4,6,0,Prayer.PROTECT_FROM_MELEE),
        HEAL("Totem - healing aura",8,10,0,null)
    }
    private data class Tower(val side:Int,val kind:Kind,var hp:Int=30,var next:Int=0,var level:Int=1){
        val maxHp get()=30*level
        val radius get()=kind.radius+level-1
        val delay get()=maxOf(3,kind.delay-level+1)
    }
    private data class Effect(val kind:Kind,var remaining:Int,var next:Int)
    private val towers=mutableMapOf<Tile,Tower>()
    private data class Order(val tower:Tower,val finish:Int)
    private val pending=mutableMapOf<Tile,Order>()
    private val cooldown=mutableMapOf<Player,Int>()
    private val effects=mutableMapOf<Player,MutableMap<Kind,Effect>>()
    private val lastMask=mutableMapOf<Player,String>()
    fun activeTowers(side:Int)=towers.filterValues{it.side==side}.keys
    fun count(side:Int)=towers.values.count{it.side==side}
    fun leave(p:Player){
        lastMask.remove(p);cooldown.remove(p);clearEffects(p)
        if(p is Client)p.playerInfo.clearAllHighPriority()
    }
    fun rebuild(world:org.alter.game.model.World){
        towers.clear();pending.clear();effects.clear()
        for(side in 0..1)for(t in pads(side))world.spawn(DynamicObject(15440,10,2*side,t))
    }
    fun clearEffects(p:Player){effects.remove(p)}
    fun sees(side:Int,t:Tile)=Intel.visible(side,t)
    fun mask(p:Player,side:Int):String=buildString{
        append(p.tile.x);append(',');append(p.tile.z);append(',')
        for(z in -15..15){
            var bits=0
            for(x in -15..15)if(sees(side,p.tile.transform(x,z)))bits=bits or (1 shl (x+15))
            append(bits.toString(16).padStart(8,'0'))
        }
    }
    fun vision(p:Player,side:Int){
        if(p !is Client)return
        val value=mask(p,side)
        if(lastMask.put(p,value)!=value || p.world.currentCycle%15==0)p.setComponentText(162,572,value)
        p.avatar.forceResizeRange(1)
        p.playerInfo.clearAllHighPriority()
        for((other,s) in Arena.roster){
            if(other===p || !other.isOnline || !other.tile.isWithinRadius(p.tile,15))continue
            if(s==side||sees(side,other.tile))p.playerInfo.setHighPriority(other.avatar)
        }
    }
    fun select(p:Player,t:Tile){
        if(t !in pads(Arena.roster[p]?:return)){p.message("This defence plot belongs to your opponents.");return}
        val order=pending[t]
        if(order!=null){p.message("Building ${order.tower.kind.title}. ${order.finish-p.world.currentCycle} ticks left.");return}
        p.queue(TaskPriority.STRONG){
            val choice=options(p,"Ballista (ranged bleed)","Frost crystal (freeze)","Flame brazier (burn)","More defences",title="Hammer, 2 logs and 2 iron ore")
            val index=when(choice){
                in 1..3->choice-1
                4->{
                    val second=options(p,"Venom cannon","Spiked trap","Healing totem",title="Hammer, 2 logs and 2 iron ore")
                    if(second !in 1..3)return@queue
                    second+2
                }
                else->return@queue
            }
            build(p,t,Kind.entries[index])
        }
    }
    fun ballista(p:Player,t:Tile)=build(p,t,Kind.BALLISTA)
    fun vacant(t:Tile)=t !in towers && t !in pending
    private fun build(p:Player,t:Tile,k:Kind){
        val side=Arena.roster[p]?:return
        when{
            t !in pads(side)->p.message("This defence plot belongs to the other team.")
            !p.tile.isWithinRadius(t,4)->p.message("Move next to the defence plot.")
            t in towers || t in pending->p.message("Construction is already underway here.")
            !Construction.tower[0].spend(p)->return
            else->{
                pending[t]=Order(Tower(side,k),p.world.currentCycle+15)
                if(p is Client)p.animate(898)
                p.message("Building ${k.title}. Ready in 9 seconds.")
                Pace.train(p,Skills.CONSTRUCTION,15)
            }
        }
    }
    private fun complete(world:org.alter.game.model.World,now:Int){
        pending.entries.removeIf{(t,order)->
            if(order.finish>now)false else{
                val a=order.tower
                if(towers[t]===a){a.level++;a.hp+=30}
                world.spawn(DynamicObject(15441+a.kind.ordinal,10,2*a.side,t))
                towers[t]=a
                Arena.roster.filterValues{it==a.side}.keys.forEach{it.message("${a.kind.title} is online at ${t.x}, ${t.z}.")}
                true
            }
        }
    }
    fun use(p:Player,t:Tile,op:String){
        val a=towers[t]?:return
        val side=Arena.roster[p]?:return
        val now=p.world.currentCycle
        if(op=="Inspect"){
            p.message("Lv ${a.level} ${a.kind.title}. ${a.hp}/${a.maxHp} HP. ${a.radius} tiles, ${a.delay} ticks.")
            if(side==a.side){
                val next=Construction.tower.getOrNull(a.level)
                p.message(if(t in pending)"Upgrading..." else if(next==null)"Fully upgraded." else "Upgrade: ${next.level} Construction, hammer, ${next.materials}.")
            }
            return
        }
        if((cooldown[p]?:0)>now||!p.tile.isWithinRadius(t,3))return
        when{
            op=="Upgrade"&&side==a.side->{
                if(t in pending){p.message("Upgrade already in progress.");return}
                val cost=Construction.tower.getOrNull(a.level)?:run{p.message("Already fully upgraded.");return}
                if(!cost.spend(p))return
                pending[t]=Order(a,now+cost.ticks)
                Pace.train(p,Skills.CONSTRUCTION,cost.ticks)
                if(p is Client)p.animate(898)
                p.message("Upgrading to level ${a.level+1}. The defence stays online.")
            }
            op=="Repair"&&side==a.side->{
                if(!p.inventory.contains(2347)||!p.inventory.contains(1511)||a.hp==a.maxHp){p.message("Repairs require damage, a hammer and logs.");return}
                p.inventory.remove(1511);a.hp=minOf(a.maxHp,a.hp+8*a.level);p.animate(898)
            }
            op=="Attack"&&side!=a.side->{
                Engagement.tag(p,true)
                a.hp-=3+p.getSkills().getCurrentLevel(Skills.STRENGTH)/10
                p.animate(422)
                if(a.hp<=0){
                    towers.remove(t);pending.remove(t)
                    p.world.spawn(DynamicObject(15440,10,2*a.side,t))
                    Arena.roster.keys.forEach{it.message("${p.username} destroyed a ${Arena.teams[a.side]} defence.")}
                }
            }
            else->{p.message("Attack enemy defences or repair your own.");return}
        }
        cooldown[p]=now+4
        if(a.hp>0)p.message("Defence health: ${a.hp}/${a.maxHp}.")
    }
    fun raidTarget(side:Int,at:Tile,reach:Int):Tile?=towers.entries.firstOrNull{(t,a)->
        a.side==side && t.isWithinRadius(at,reach+1)
    }?.key
    fun damage(world:org.alter.game.model.World,t:Tile,power:Int){
        val a=towers[t]?:return
        a.hp-=power
        if(a.hp>0)return
        towers.remove(t);pending.remove(t)
        world.spawn(DynamicObject(15440,10,2*a.side,t))
        Arena.roster.filterValues{it==a.side}.keys.forEach{it.message("Raiders destroyed your ${a.kind.title}. The plot can be rebuilt.")}
    }
    fun audit(owner:Player,rival:Player){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        val world=owner.world
        val site=pads(0).first()
        val home=owner.tile
        val away=rival.tile
        val initialCycle=world.currentCycle
        val bits=mask(owner,0).substringAfterLast(',').chunked(8).map{it.toInt(16)}
        check(bits.size==31 && bits[15] and (1 shl 15)!=0 && bits[0] and (1 shl 15)!=0 && bits[30]==0)
        println("Vision audit passed: 31 rows, visible south gallery and unrevealed north field.")
        owner.tile=site.transform(0,3)
        rival.tile=site.transform(0,4)
        for(player in listOf(owner,rival))player.getSkills().setBaseLevel(Skills.HITPOINTS,10)
        owner.getSkills().setCurrentLevel(Skills.HITPOINTS,5)
        for(k in Kind.entries){
            towers[site]=Tower(0,k)
            tick(world)
            check(effects[owner].isNullOrEmpty())
            when(k){
                Kind.FROST,Kind.TRAP->{
                    check(rival.timers.has(org.alter.game.model.timer.FROZEN_TIMER))
                    check(!world.canTraverse(rival.tile,org.alter.game.model.Direction.EAST,rival))
                    rival.timers.remove(org.alter.game.model.timer.FROZEN_TIMER)
                }
                Kind.HEAL->check(owner.getCurrentHp()==6)
                else->check(effects[rival]?.containsKey(k)==true)
            }
            clearEffects(rival);rival.clearHits()
        }
        towers.remove(site)
        val outside=pads(0).last()
        owner.tile=outside.transform(0,2)
        owner.inventory.add(2347);owner.inventory.add(1511,2);owner.inventory.add(440,2)
        ballista(owner,outside);check(outside in pending && !owner.inventory.contains(440))
        complete(world,initialCycle+14);check(outside !in towers)
        complete(world,initialCycle+15);check(world.getObject(outside,10)?.id==15441)
        rival.tile=outside.transform(2,2);tick(world)
        check(effects[rival]?.containsKey(Kind.BALLISTA)==true)
        owner.getSkills().setBaseLevel(Skills.CONSTRUCTION,60)
        owner.inventory.add(1521,2);owner.inventory.add(447,2)
        use(owner,outside,"Upgrade");complete(world,initialCycle+20)
        check(towers[outside]?.level==2&&towers[outside]?.hp==60)
        cooldown.remove(owner)
        owner.inventory.add(1515,2);owner.inventory.add(449,2);owner.inventory.add(451)
        use(owner,outside,"Upgrade");complete(world,initialCycle+30)
        check(towers[outside]?.level==3&&towers[outside]?.hp==90)
        cooldown.remove(owner)
        println("Tower upgrades passed: material consumption, level 2 and level 3.")
        towers.remove(outside);clearEffects(rival);rival.clearHits()
        owner.inventory.remove(2347)
        println("Forward ballista audit passed: cost, 15 ticks, object 15441 and enemy bleed.")
        owner.tile=home;rival.tile=away
        check(world.currentCycle==initialCycle)
        println("Fort audit passed: enemy selection, bleed, burn, venom, root, freeze and allied aura.")
    }

    fun tick(world:org.alter.game.model.World){
        val now=world.currentCycle
        complete(world,now)
        for((victim,dots) in effects){
            if(victim.isDead())continue
            dots.values.removeIf{e->
                if(now>=e.next){
                    Engagement.tag(victim,true)
                    victim.hit(if(e.kind==Kind.VENOM && e.remaining<=2)2 else 1)
                    e.remaining--;e.next=now+5
                }
                e.remaining==0
            }
        }
        for((site,a) in towers){
            if(a.next>now)continue
            val k=a.kind
            val near=Arena.roster.keys.filter{!it.isDead()&&it.tile.isWithinRadius(site,a.radius)}
            if(k==Kind.HEAL){
                near.filter{Arena.roster[it]==a.side && it.getCurrentHp()<it.getMaxHp()}.forEach{it.heal(a.level)}
                a.next=now+a.delay
                continue
            }
            val target=near.filter{Arena.roster[it]!=a.side}.minByOrNull{it.tile.getDistance(site)}
            if(target==null){
                val targets=Siege.marchers().filter{it.escortSide!=a.side&&it.tile.isWithinRadius(site,a.radius)}
                val guard=targets.minByOrNull{it.tile.getDistance(Siege.cores[a.side])}?:continue
                a.next=now+a.delay
                if(k.gfx!=0)world.spawn(Projectile.Builder().setTiles(site,guard).setGfx(k.gfx).setHeights(58,27).setTimes(0,18).build())
                Siege.defend(guard,a.level,k.ordinal,targets)

                continue
            }
            a.next=now+a.delay
            if(k.gfx!=0 && target is Client)world.spawn(Projectile.Builder().setTiles(site,target).setGfx(k.gfx).setHeights(58,27).setTimes(0,24).build())
            val protected=k.protect?.let{Prayers.isActive(target,it)}==true
            Engagement.tag(target,true)
            target.hit(if(protected)1 else if(k==Kind.TRAP)2+a.level else 1+a.level,delay=1)
            if(protected)continue
            when(k){
                Kind.TRAP,Kind.FROST->target.freeze(if(k==Kind.TRAP)2 else 3)
                else->{
                    val dots=effects.getOrPut(target){mutableMapOf()}
                    if(k !in dots){
                        dots[k]=Effect(k,if(k==Kind.VENOM)4 else 2,now+5)
                        target.message(when(k){Kind.FLAME->"You are burning.";Kind.VENOM->"You have been envenomed.";else->"You are bleeding."})
                    }
                }
            }
        }
    }
}
