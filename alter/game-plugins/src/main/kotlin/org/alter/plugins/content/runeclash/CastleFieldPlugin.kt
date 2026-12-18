package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.item.ItemAttribute
import org.alter.game.Server
import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.game.model.move.moveTo
import org.alter.game.plugin.*
import org.alter.plugins.content.interfaces.bank.openBank
import org.rsmod.routefinder.flag.CollisionFlag
import kotlin.math.abs
import org.alter.game.model.collision.rayCast
import org.alter.plugins.content.combat.getCombatTarget
import org.alter.game.model.queue.TaskPriority
import dev.openrune.cache.CacheManager.getItem

/** Runtime changes to the supplied revision 228 map. Never writes the source cache. */
class CastleFieldPlugin(r:PluginRepository,world:World,server:Server): KotlinPlugin(r,world,server) {
    private val runTest=java.lang.Boolean.getBoolean("runeclash.audit") && Integer.getInteger("runeclash.sim",0)==6
    private val stations = mutableMapOf<Tile,Int>()
    private val nextAction = mutableMapOf<Player,Int>()
    private fun place(id:Int,x:Int,z:Int,rot:Int=0,level:Int=0) {
        val tile=Tile(x,z,level)
        world.spawn(DynamicObject(id,10,rot,tile))
        stations[tile]=id
    }
    private val pools=mutableListOf<Tile>()
    private val links=linkedMapOf<Tile,Tile>()
    private val camps=mutableListOf<Tile>()
    private val creatures=mutableListOf<Npc>()
    // Alter restores HP immediately, then hides the NPC until the spawn hook.
    private val respawning=mutableSetOf<Npc>()
    private val bosses=Bestiary.bosses
    private val dragons=Bestiary.dragons
    private fun setup(){
        for(rx in 35..39)for(ry in 46..50)world.chunks.getOrCreate(Tile(rx*64,ry*64,0))
        for(rx in 45..49)for(ry in 150..154)world.chunks.getOrCreate(Tile(rx*64,ry*64,0))
        fun spawn(id:Int,t:Tile,walk:Int=0){
            val n=Npc(id,t,world)
            n.walkRadius=walk;n.setActive(true)
            check(world.spawn(n))
            if(id!=1518&&id!=1526){creatures.add(n);camps.add(t)}
        }
        Estate.setup(world)
        for(side in 0..1){
            fun tile(x:Int,y:Int,below:Boolean=false)=Tile((if(below)3040 else 2400)+(if(side==0)x else -x-1),(if(below)9760 else 3104)+(if(side==0)y else -y-1),0)
            val core=Siege.cores[side]
            place(15450+side,core.x,core.z,side*2)
            val bank=tile(93,-97)
            place(4483,bank.x,bank.z)
            for(i in Arena.lots.indices){
                val lot=Arena.plot(side,i)
                place(15439,lot.x,lot.z,2*side)
            }
            for(t in Fort.pads(side))place(15440,t.x,t.z,2*side)
            fun link(x:Int,y:Int){
                val a=tile(x,y);val b=tile(x,y,true)
                place(4912,a.x,a.z);place(17387,b.x,b.z)
                links[a]=b;links[b]=a
            }
            link(87,93)
            link(72,-72)
            link(5,0)
            for((x,y) in listOf(101 to -73,98 to -72,72 to -101,71 to -104)){
                val t=tile(x,y)
                spawn(if(x==101||x==72)1518 else 1526,t)
                pools.add(t)
            }
            val reachable=flood(Arena.entries[side])+flood(Tile(3040,9760,0))
            val rng=kotlin.random.Random(73)
            fun monster(id:Int,x:Int,z:Int,below:Boolean=false,count:Int=1){
                val anchor=tile(x,z,below)
                val size=Npc(id,anchor,world).getSize()
                val offsets=if(id in bosses)listOf(0,1,-1,2,-2,3,-3,4,-4) else (-2..2).shuffled(rng)+listOf(3,-3,4,-4,5,-5,6,-6,7,-7,8,-8,9,-9,10,-10)
                repeat(count){
                    val spot=offsets.flatMap{dx->offsets.map{dz->anchor.transform(dx-size/2,dz-size/2)}}.firstOrNull{origin->
                        (0 until size).all{i->(0 until size).all{j->
                            val t=origin.transform(i,j)
                            t in reachable&&free(t)&&!Wilderness.reserved(t)&&t !in stations&&creatures.none{n->t.x in n.tile.x until n.tile.x+n.getSize()&&t.z in n.tile.z until n.tile.z+n.getSize()}
                        }}
                    }?:error("No open position near $anchor for $id, size $size reach ${reachable.size} anchor ${anchor in reachable}")
                    spawn(id,spot,if(id in bosses)0 else if(size>2)1 else 3)
                }
            }
            fun packs(ids:List<Int>,points:List<Pair<Int,Int>>,n:Int=2,below:Boolean=false){
                for((i,xy) in points.withIndex())monster(ids[i%ids.size],xy.first,xy.second,below,n)
            }
            val village=side==0
            packs(if(village)listOf(5816,1845,1261,2790) else listOf(3034,656,3134,3034),
                listOf(91 to -64,64 to -91,77 to -71,71 to -77,93 to -63,63 to -93,69 to -62,80 to -49,49 to -80))
            packs(if(village)listOf(107,2837,2838,1792) else listOf(2098,433,3050,433),
                listOf(47 to -68,68 to -47,56 to -32,32 to -56,39 to -37,84 to -14,14 to -84,92 to -38,38 to -92))
            packs(if(village)listOf(645,3258,6604,1163) else listOf(104,2005,2090,104),
                listOf(61 to -8,8 to -61,17 to -32,32 to -17,44 to -75,75 to -44,93 to -21,21 to -93,52 to -15,15 to -52),1)
            monster(2075,62,-30);monster(2085,30,-62)
            // The NE volcano and SW alpine court are neutral, regardless of the team approaching.
            packs(if(side==0)listOf(260,265,2025,240,6593) else listOf(2206,2207,2208,2207,247),
                listOf(65 to 20,20 to 65,89 to 37,37 to 89,86 to 69,69 to 86,52 to 50,16 to 19,66 to 62,94 to 76,76 to 94,94 to 8,8 to 94),1)
            monster(if(village)7095 else 265,86,-86,true)
            packs(if(village)listOf(1038,5272,5281,5275,7095) else listOf(481,406,2834,2842,645),
                listOf(73 to -73,65 to -66,39 to -39,59 to -45,47 to -60,28 to -28,60 to -28,29 to -60),2,true)
            packs(if(side==0)listOf(71,433,104,2005) else listOf(2834,406,107,645),
                listOf(32 to 32,60 to 28,55 to 52,74 to 74,28 to 60,35 to 33),2,true)
            packs(listOf(406,2834,645,104),listOf(65 to 5,5 to 65,59 to -9,9 to -59),2,true)
        }
        Wilderness.setup(world,creatures,flood(Arena.entries[0])+flood(Tile(3040,9760,0)))
        Hunting.setup(world,flood(Arena.entries[0])+flood(Tile(3040,9760,0)))
        Intel.setup(world,creatures,respawning,bosses,flood(Arena.entries[0]))
        Siege.setup(world,flood(Arena.entries[0]))
        Bestiary.install(world,creatures+Intel.guards())
        audit()
        if(java.lang.Boolean.getBoolean("runeclash.audit") && Integer.getInteger("runeclash.sim",0)==0){
            Wilderness.audit()
            Hunting.audit()
            Siege.audit(world)
            Arena.audit(world,creatures.first{it.id==239})
            check(creatures.all{it.def.isAttackable()&&it.combatDef.aggressiveRadius>0})
            val sample=creatures.first()
            val scout=Player(world).apply{tile=sample.tile;getSkills().setBaseLevel(Skills.HITPOINTS,10)}
            check(targetFor(sample,listOf(scout))===scout)
            Arena.join(scout,0,"Scout")
            hunt()
            check(sample.getCombatTarget()===scout)
            scout.tile=Arena.entries[0]
            hunt()
            check(sample.getCombatTarget()==null)
            Arena.leave(scout)
            check(targetFor(sample,listOf(scout))==null)
            println("PvE audit passed: attackable population, aggro selection and spawn exclusion.")
            Dismantle.audit(world)
            Pace.audit(world)
            auditRecipes()
            Intel.audit()
            Estate.audit(world)
            val test=Player(world)
            test.getSkills().setBaseLevel(Skills.FISHING,25)
            test.inventory.add(303)
            check(catchFish(test,303,null,317) && test.inventory.contains(317))
            test.inventory.add(309)
            check(!catchFish(test,309,314,335))
            test.inventory.add(314)
            check(catchFish(test,309,314,335) && test.inventory.contains(335) && !test.inventory.contains(314))
            println("Fishing audit passed: net, fly rod, bait consumption and catches.")
        } else world.queue {
            while(true){
                Wilderness.tick()
                Hunting.tick()
                Intel.tick()
                Estate.tick(world)
                Siege.tick(world)
                if(!runTest)Practice.tick(creatures,respawning)
                Fort.tick(world)
                hunt()
                wait(1)
            }
        }
    }
    private fun targetFor(n:Npc,players:Collection<Player>):Player?{
        val radius=n.combatDef.aggressiveRadius
        return players.filter{p->!p.isDead() && n.tile.isWithinRadius(p.tile,radius) &&
            (0..1).none{ArenaBounds.courtyard(p.tile,it)} && n.spawnTile.isWithinRadius(p.tile,radius+4) &&
            world.lineValidator.rayCast(n.tile,p.tile,projectile=true)}.minByOrNull{it.tile.getDistance(n.tile)}
    }
    private fun hunt(){
        if(Arena.roster.isEmpty())return
        for(n in creatures+Intel.guards()){
            if(n in respawning || n.isDead() || !n.isSpawned() || !n.lock.canAttack())continue
            val focus=n.getCombatTarget()
            if(focus!=null){
                if(focus !in Arena.roster.keys || focus.isDead() || !focus.tile.isWithinRadius(n.spawnTile,n.combatDef.aggressiveRadius+5) ||
                    (0..1).any{ArenaBounds.courtyard(focus.tile,it)}){
                    n.interruptQueues();n.resetInteractions();n.resetFacePawn();n.moveTo(n.spawnTile)
                }else if(focus is Player)Wilderness.cover(n,focus)
                continue
            }
            targetFor(n,Arena.roster.keys)?.let{Wilderness.cover(n,it);if(n.id !in Wilderness.road||it.tile.isWithinRadius(n.tile,1))n.attack(it)}
        }
    }
    private fun free(t:Tile)=world.collision[t.x,t.z,t.height] and CollisionFlag.BLOCK_WALK == 0
    private fun canStep(t:Tile,dx:Int,dz:Int)=world.stepValidator.canTravel(level=t.height,x=t.x,z=t.z,offsetX=dx,offsetZ=dz,size=1)
    private fun neighbours(t:Tile)=listOf(t.transform(-1,0),t.transform(1,0),t.transform(0,-1),t.transform(0,1))
    private fun flood(start:Tile):Set<Tile>{
        val visited=mutableSetOf(start)
        val todo=ArrayDeque<Tile>()
        todo.add(start)
        while(todo.isNotEmpty()){
            val pos=todo.removeFirst()
            for(n in neighbours(pos)) if(ArenaBounds.allows(n) && n !in visited && canStep(pos,n.x-pos.x,n.z-pos.z)){
                visited.add(n);todo.add(n)
            }
        }
        return visited
    }
    private fun audit(){
        val field=flood(Arena.entries[0])
        val cave=flood(Tile(3040,9760,0))
        val open=field+cave
        val missed=(stations.keys+pools+Estate.tiles()).filter{neighbours(it).none(open::contains)}
        val stranded=camps.filter{it !in open}
        println("Arena path test: ${field.size} connected surface tiles, ${cave.size} underground, ${pools.size} fishing spots, ${camps.size} PvE spawns.")
        println("Unreached: "+missed.map{"${it.x},${it.z}"}+" stranded monsters: "+stranded.map{"${it.x},${it.z}"})
        if(java.lang.Boolean.getBoolean("runeclash.audit")){
            val ores=mutableListOf<Tile>()
            for(below in listOf(false,true))for(x in 2280..2519)for(z in 2984..3223){
                val t=if(below)Tile(x+640,z+6656,0) else Tile(x,z,0)
                if(world.getObject(t,10)?.id in listOf(11364,11370,11372,11374,11376,11380,11381))ores.add(t)
            }
            val isolated=ores.filter{neighbours(it).none(open::contains)}
            val exposed=ores.filter{spot->world.getObject(spot,10)?.id==11376 && creatures.none{(Wilderness.band[it.id]==3||it.id in bosses)&&it.spawnTile.isWithinRadius(spot,11)}}
            println("Mining: ${ores.size} veins, isolated=$isolated, unguarded runite=$exposed")
            check(ores.size>=80 && isolated.isEmpty() && exposed.isEmpty())
            check(cave.size>5500 && links.size==12 && links.keys.all{it in stations && links[links[it]]==it})
            for((u,v) in links)if(u.z<9000)check(v.x-u.x==640 && v.z-u.z==6656)
            check(field.size>=23500 && Arena.entries.all{it in field})
            check(missed.isEmpty() && stranded.isEmpty())
            check(Estate.approaches().all{it in field}){"Blocked castle approach: "+Estate.approaches().filter{it !in field}}
            val courts=(0..1).map{side->field.count{ArenaBounds.courtyard(it,side)}}
            check(courts.all{it>950})
            println("Reachable courtyard floor per side: $courts. All journal routes reachable.")
            check(pools.none{it in field})
            check(!ArenaBounds.allows(Tile(2400,3104,1)))
        }
    }
    private fun travel(p:Player,source:Tile){
        val end=links[source]?:return
        val dest=neighbours(end).firstOrNull{free(it)}?:return
        p.moveTo(dest)
    }
    private fun catchFish(p:Player,tool:Int,supply:Int?,fish:Int):Boolean{
        if(!p.inventory.hasSpace || !p.inventory.contains(tool))return false
        if(supply!=null && p.inventory.remove(supply).completed==0)return false
        cargo(p,fish)
        Pace.train(p,Skills.FISHING,4)
        Arena.gather(p)
        p.message(if(fish==335)"You catch a trout." else "You catch some shrimps.")
        return true
    }
    private fun fish(p:Player,rod:Boolean,bait:Boolean){
        val spot=p.getInteractingNpc()
        val tool=if(bait)307 else if(rod)309 else 303
        val supply=if(bait)313 else if(rod)314 else null
        val catch=if(rod&&!bait)335 else 317
        if(!p.inventory.contains(tool)||supply!=null&&!p.inventory.contains(supply)){
            p.message(if(bait)"Bring a fishing rod and bait." else if(rod)"Bring a fly fishing rod and feathers." else "Bring a small fishing net.")
            return
        }
        val origin=p.tile
        if(!origin.isWithinRadius(spot.tile,1)||spot.tile !in pools)return
        p.queue(org.alter.game.model.queue.TaskPriority.STRONG){
            while(p.tile==origin && p.inventory.hasSpace && p.inventory.contains(tool) && !p.isDead()){
                if(supply!=null && !p.inventory.contains(supply))break
                p.animate(if(tool==303)621 else 622)
                wait(4)
                if(p.tile!=origin||!p.inventory.hasSpace||!p.inventory.contains(tool)||p.isDead())break
                if(!catchFish(p,tool,supply,catch))break
            }
            if(!p.inventory.hasSpace)p.message("Your inventory is full.")
        }
    }
    private fun begin(p:Player):Boolean{
        if ((nextAction[p]?:0)>world.currentCycle)return false
        nextAction[p]=world.currentCycle+2
        return true
    }
    private fun cargo(p:Player,id:Int){
        p.inventory.add(id).items.forEach{it.item.putAttr(org.alter.game.model.item.ItemAttribute.ARENA_CARGO,1)}
    }
    private fun gather(p:Player,id:Int){
        val tree=id in listOf(1276,1278,2091,1282,30852)
        val tools=if(tree)listOf(1351,1353) else listOf(1265,1269)
        if(tools.none {p.inventory.contains(it)||p.equipment.contains(it)}){p.message("You need "+if(tree)"an axe." else "a pickaxe.");return}
        if(!p.inventory.hasSpace){p.message("Your inventory is full.");return}
        if(!begin(p))return
        val item=when(id){1276,1278,2091,1282,30852->1511;11380,11381->listOf(1607,1605,1603,1601).random();11370->444;11372->447;11374->449;11376->451;else->440}
        if(item==451){
            val guard=creatures.firstOrNull{it !in respawning && (Wilderness.band[it.id]==3||it.id in bosses)&&it.spawnTile.isWithinRadius(p.tile,12)&&!it.isDead()&&it.lock.canAttack()}
            if(guard!=null){p.message("Defeat the ${guard.def.name} to mine this vein.");return}
        }
        p.animate(if(tree)879 else 625)
        cargo(p,item)
        Arena.gather(p)
        Pace.train(p,if(tree)Skills.WOODCUTTING else Skills.MINING,3,if(item==451)1.2 else 1.0)
        p.message(if(tree)"You cut some logs." else "You mine ${getItem(item).name.lowercase()}.")
        if(item==444 && p.inventory.hasSpace)cargo(p,1607)
    }
    // Transforming a fresh gather in the field must not unlock a free recall.
    private fun produce(p:Player,id:Int,count:Int,vararg inputs:Pair<Int,Int>){
        val fresh=inputs.map{(input,amount)->
            val removed=p.inventory.remove(input,amount)
            check(removed.completed==amount)
            removed.items.any{it.item.getAttr(ItemAttribute.ARENA_CARGO)!=null}
        }.any{it}
        val added=p.inventory.add(id,count)
        check(added.completed==count)
        if(fresh)added.items.forEach{it.item.putAttr(ItemAttribute.ARENA_CARGO,1)}
    }
    private fun craft(p:Player,input:Int,output:Int,amount:Int,skill:Int,animation:Int,message:String){
        if(!p.inventory.contains(input)||!begin(p))return
        if(!getItem(output).stackable && p.inventory.freeSlotCount+1<amount){p.message("Free a slot first.");return}
        produce(p,output,amount,input to 1)
        p.animate(animation)
        Pace.train(p,skill,3)
        p.message(message)
    }

    private fun mix(p:Player,first:Int,second:Int,result:Int,skill:Int,count:Int=1){
        val bag=p.inventory
        if(!bag.contains(first)||!bag.contains(second))return
        val n=minOf(count,bag.getItemCount(first),bag.getItemCount(second))
        if(!bag.hasSpace && !bag.contains(result) && listOf(first,second).all{getItem(it).stackable && bag.getItemCount(it)>n}){
            p.message("Free a slot first.");return
        }
        produce(p,result,n,first to n,second to n)
        Pace.train(p,skill,3)
        p.message("You make ${getItem(result).name.lowercase()}"+if(n>1)" x$n." else ".")
    }
    private fun cut(p:Player,choice:Int){
        if(!p.inventory.contains(1511)||!p.inventory.contains(946)||choice !in 1..4)return
        val out=listOf(52,50,48,960)[choice-1]
        produce(p,out,if(choice==1)15 else 1,1511 to 1)
        if(p is Client)p.animate(1248)
        Pace.train(p,if(choice==4)Skills.CONSTRUCTION else Skills.FLETCHING,4)
        p.message("You make ${getItem(out).name.lowercase()}.")
    }
    private fun cook(p:Player,obj:GameObject,raw:Int){
        if(!obj.isSpawned(world)||!p.tile.isWithinRadius(obj.tile,3)||!p.inventory.contains(raw)){p.message("Move closer to a lit fire or range.");return}
        val out=when(raw){317->315;335->333;331->329;else->return}
        val n=if(obj.id==114)Arena.level(obj,2).coerceIn(1,3) else 1
        if(p.inventory.freeSlotCount+1<n){p.message("Free a slot first.");return}
        produce(p,out,n,raw to 1)
        if(p is Client)p.animate(if(obj.id==114)896 else 897)
        Pace.train(p,Skills.COOKING,3)
        p.message("You cook the ${getItem(out).name.lowercase()}.")
    }
    private fun smithKit(p:Player,choice:Int){
        if(choice !in 1..6)return
        val (id,cost)=listOf(1293 to 1,1175 to 1,1101 to 2,863 to 1,40 to 1,9140 to 1)[choice-1]
        if(!p.inventory.contains(2347)||p.inventory.getItemCount(2351)<cost){
            p.message("Bring a hammer and $cost iron bar(s).");return
        }
        produce(p,id,when(id){863,9140->30;40->45;else->1},2351 to cost)
        if(p is Client)p.animate(898)
        Pace.train(p,Skills.SMITHING,5)
        p.message("You forge ${getItem(id).name.lowercase()}.")
    }
    private fun recipes(r:PluginRepository){
        r.bindItemOnObject(2097,2351){
            val p=player
            val forge=p.getInteractingGameObj()
            p.queue(TaskPriority.STRONG){
                var choice=options(p,"Iron longsword","Iron square shield","Iron chainbody (2 bars)","30 iron knives","Ammunition...",title="Forge with a hammer and one iron bar")
                if(choice==5)choice=when(options(p,"45 iron arrowtips","30 iron bolts",title="Forge ammunition")){1->5;2->6;else->0}
                if(forge.isSpawned(world)&&p.tile.isWithinRadius(forge.tile,3))smithKit(p,choice)
            }
        }
        for(raw in listOf(317,335,331))for(obj in listOf(5249,114))r.bindItemOnObject(obj,raw){cook(player,player.getInteractingGameObj(),raw)}
        r.bindItemOnItem(946,1511){
            val p=player
            p.queue(TaskPriority.STRONG){
                cut(p,options(p,"15 arrow shafts","Shortbow (u)","Longbow (u)","Plank",title="What would you like to cut?"))
            }
        }
        fun pair(a:Int,b:Int,out:Int,skill:Int=Skills.FLETCHING,count:Int=1){
            r.bindItemOnItem(a,b){mix(player,a,b,if(skill==Skills.HERBLORE)Estate.potion(player,out) else out,skill,count)}
        }
        pair(249,227,91,Skills.HERBLORE)
        pair(91,221,121,Skills.HERBLORE)
        pair(257,227,99,Skills.HERBLORE)
        pair(99,231,139,Skills.HERBLORE)
        pair(52,314,53,count=15)
        for(i in 0..5)pair(53,39+i,882+2*i,count=15)
        pair(50,1777,841);pair(48,1777,839)
        pair(1635,1607,1637,Skills.CRAFTING)
        pair(1637,564,2550,Skills.MAGIC)
        for((i,id)in listOf(1727,1729,1725,1731).withIndex()){
            val amulet=1694+2*i
            pair(1692,1607-2*i,amulet,Skills.CRAFTING)
            pair(amulet,564,id,Skills.MAGIC)
        }
    }
    private fun auditRecipes(){
        val p=Player(world)
        p.tile=Tile(2492,3012,0)
        p.inventory.add(946);p.inventory.add(1511,2);p.inventory.add(590);cargo(p,317)
        check(world.plugins.executeItemOnItem(p,1511,590))
        val fire=world.getObject(p.tile,10)!!
        check(fire.id==5249)
        p.attr[org.alter.game.model.attr.INTERACTING_OBJ_ATTR]=java.lang.ref.WeakReference(fire)
        check(world.plugins.executeItemOnObject(p,5249,317)&&p.inventory.contains(315))
        check(p.inventory.first{it?.id==315}!!.getAttr(ItemAttribute.ARENA_CARGO)!=null)
        p.inventory.add(2351);p.inventory.add(2347);smithKit(p,1)
        p.inventory.add(2351);smithKit(p,6);check(p.inventory.getItemCount(9140)==30)
        check(p.inventory.contains(1293)&&!p.inventory.contains(2351))
        cut(p,1)
        p.inventory.add(314,15);p.inventory.add(40,15)
        check(world.plugins.executeItemOnItem(p,314,52)&&world.plugins.executeItemOnItem(p,53,40))
        check(p.inventory.getItemCount(884)==15)
        p.inventory.add(1635);p.inventory.add(1607);p.inventory.add(564)
        check(world.plugins.executeItemOnItem(p,1607,1635)&&world.plugins.executeItemOnItem(p,564,1637))
        check(p.inventory.contains(2550)&&!p.inventory.contains(564))
        println("Recipe audit passed: campfire shrimp, log to arrows, sapphire setting and recoil enchantment.")
    }

    init {
        if(java.lang.Boolean.getBoolean("runeclash")){
            onWorldInit {
                fun stats(id:Int,hp:Int,power:Int,attack:Int,block:Int,death:Int,respawn:Int){
                    r.npcCombatDefs.put(id,org.alter.game.model.combat.NpcCombatDef.DEFAULT.copy(
                        bonuses=Bestiary.bonuses(id),magic=power/2,ranged=1,hitpoints=hp,attack=power,strength=power,defence=power/2,attackAnimation=attack,
                        aggressiveRadius=if(id in bosses)10 else if(id in dragons)9 else if(id==3034)5 else 7,aggroTargetDelay=0,aggressiveTimer=Int.MAX_VALUE,
                        blockAnimation=block,deathAnimation=listOf(death),respawnDelay=respawn,slayerXp=hp.toDouble()))
                }
                stats(2075,68,39,4667,4666,4668,80)
                stats(2085,64,35,4652,4651,4653,80)
                stats(1163,45,26,1142,1143,1144,70)
                for(id in Bestiary.guards)stats(id,36,24,451,424,836,0)
                Invasion.install(r)
                stats(3034,7,3,6184,6183,6182,28)
                stats(2098,23,14,4652,4651,4653,42)
                stats(2090,32,21,4658,4657,4659,50)
                stats(7416,70,31,4652,4651,4653,130)
                stats(8195,70,31,4658,4657,4659,130)
                stats(2025,100,42,64,65,67,160)
                stats(3049,18,12,164,165,167,0)
                stats(260,65,45,25,26,92,75)
                stats(265,85,55,25,26,92,85)
                stats(247,110,70,25,26,92,100)
                stats(7221,125,53,10684,10687,10685,150)
                stats(6615,125,53,6254,6255,6256,150)
                stats(2215,200,85,7060,7061,7062,190)
                val king=r.npcCombatDefs[239]?:org.alter.game.model.combat.NpcCombatDef.DEFAULT
                r.npcCombatDefs.put(239,king.copy(bonuses=Bestiary.bonuses(239),magic=90,hitpoints=240,attack=100,strength=95,defence=75,aggressiveRadius=11,aggroTargetDelay=0))
                Wilderness.install(r)
                setup()
            }
            Hunting.bind(r)
            for(id in listOf(1518,1526)){
                r.bindNpc(id,1,-1){fish(player,id==1526,false)}
                r.bindNpc(id,3,-1){fish(player,false,true)}
            }
            onGlobalNpcSpawn { respawning.remove(npc) }
            onAnyNpcDeath {
                if(ArenaBounds.allows(npc.tile)){
                    if(npc.id in bosses)Wilderness.defeated(npc) else if(npc.id==3049)Intel.cleared(npc) else if(npc.id !in Bestiary.guards&&npc.id !in Invasion.types)respawning.add(npc)
                    val killer=npc.damageMap.getMostDamage() as? Player
                    Bestiary.drop(npc,killer)
                    npc.damageMap.clear()
                }
            }
            onLogout { nextAction.remove(player) }
            fun bind(id:Int,option:String,action:(Player,GameObject)->Unit){
                onObjOption(obj=id,option=option){
                    val obj=player.getInteractingGameObj()
                    if(ArenaBounds.allows(obj.tile) && obj.isSpawned(world))action(player,obj)
                }
            }
            for((id,actions) in Estate.actions()){
                for(op in actions)bind(id,op){p,o->Estate.use(p,o.tile,id,op=="Inspect",op=="Upgrade")}
                val upgrade="Upgrade" in actions
                if(upgrade || "Build" in actions)r.bindItemOnObject(id,2347){
                    Estate.use(player,player.getInteractingGameObj().tile,id,false,upgrade)
                }
                if("Tend" in actions || "Fill-vials" in actions)r.bindItemOnObject(id,if("Tend" in actions)227 else 229){
                    Estate.use(player,player.getInteractingGameObj().tile,id,false)
                }
            }
            for(id in Estate.doses+listOf(227,91,99)){
                val empty=getItem(id).interfaceOptions.indexOfFirst{it.equals("Empty",true)}
                check(empty>=0)
                r.bindItem(id,empty+1){
                    val p=player
                    val slot=p.getInteractingItemSlot()
                    if(p in Arena.roster && !p.isDead() && p.inventory[slot]?.id==id &&
                        p.inventory.remove(item=id,beginSlot=slot).completed==1){
                        p.inventory.add(item=229,beginSlot=slot)
                        p.message("You empty the vial.")
                    }
                }
            }
            for(id in Estate.doses){
                val drink=getItem(id).interfaceOptions.indexOfFirst{it.equals("Drink",true)}
                check(drink>=0)
                r.bindItem(id,drink+1){Estate.sip(player,id,player.getInteractingItemSlot())}
            }
            for(id in 15448..15449){
                bind(id,if(id==15448)"Light" else "Extinguish"){p,o->Intel.use(p,o.tile,false)}
                bind(id,"Inspect"){p,o->Intel.use(p,o.tile,true)}
                r.bindItemOnObject(id,590){Intel.use(player,player.getInteractingGameObj().tile,false)}
            }
            for(f in Intel.fuels)r.bindItemOnObject(15448,f.item){Intel.use(player,player.getInteractingGameObj().tile,false,f.item)}
            for(side in 0..1)for(action in listOf("Inspect","Attack"))
                bind(15450+side,action){p,_->Siege.interact(p,side,action=="Attack")}
            bind(4483,"Use"){p,_->p.openBank()}
            bind(4483,"Collect"){p,_->p.openBank()}
            for(id in listOf(1276,1278,2091,1282,30852))bind(id,"Chop down"){p,o->gather(p,o.id)}
            for(id in listOf(11364,11370,11372,11374,11376,11380,11381))bind(id,"Mine"){p,o->gather(p,o.id)}
            bind(2073,"Pick"){p,_->if(p.inventory.hasSpace&&begin(p)){cargo(p,1963);Pace.train(p,Skills.FARMING,2);p.message("You pick a banana.")}}
            bind(409,"Pray-at"){p,o->p.getSkills().setCurrentLevel(Skills.PRAYER,p.getSkills().getBaseLevel(Skills.PRAYER)+(Arena.level(o,5)-1)*2);p.animate(645);p.message("You recharge your Prayer points.")}
            bind(2038,"Hit"){p,o->if(begin(p)){p.animate(422);Pace.train(p,Skills.ATTACK,3,0.4+0.2*Arena.level(o,3));p.message("You practise against the dummy.")}}
            bind(2097,"Smith"){p,o->
                val arrows=15*(1+Arena.level(o,1))
                when {
                    !p.inventory.contains(2347)->p.message("You need a hammer.")
                    p.inventory.contains(449)->craft(p,449,890,arrows,Skills.SMITHING,898,"You smith adamant arrows.")
                    p.inventory.contains(447)->craft(p,447,888,arrows,Skills.SMITHING,898,"You smith mithril arrows.")
                    p.inventory.contains(444)->craft(p,444,1635,1,Skills.CRAFTING,898,"You cast a gold ring.")
                    p.inventory.contains(451)->craft(p,451,892,arrows,Skills.SMITHING,898,"You smith $arrows rune arrows.")
                    p.inventory.contains(440)->craft(p,440,2351,1,Skills.SMITHING,898,"You forge an iron bar.")
                    p.inventory.contains(2351)->craft(p,2351,884,arrows,Skills.SMITHING,898,"You smith $arrows iron arrows.")
                    else->p.message("Bring ore to smith. Use an iron bar on this forge for replacement equipment.")
                }
            }
            bind(114,"Cook"){p,o->
                val portions=Arena.level(o,2)
                val trout=p.inventory.contains(335)
                if(!trout&&!p.inventory.contains(317))p.message("Bring raw shrimps or trout to cook.")
                else if(p.inventory.freeSlotCount+1<portions)p.message("Make room for the cooked food.")
                else if(trout)craft(p,335,333,portions,Skills.COOKING,896,"You cook the trout.")
                else craft(p,317,315,portions,Skills.COOKING,896,"You cook $portions servings of shrimps.")
            }
            bind(15439,"Build"){p,obj->Arena.select(p,obj.tile)}
            bind(15440,"Build"){p,obj->Fort.select(p,obj.tile)}
            bind(15440,"Build ballista"){p,obj->Fort.ballista(p,obj.tile)}
            r.bindItemOnObject(15440,2347){Fort.select(player,player.getInteractingGameObj().tile)}
            for(id in Arena.recipes.keys)r.bindItemOnObject(6791,id){Arena.protect(player,player.getInteractingGameObj().tile,id)}
            for(id in listOf(526,532,536)){
                val opt=getItem(id).interfaceOptions.indexOfFirst{it?.lowercase()=="bury"}
                check(opt>=0)
                r.bindItem(id,opt+1){
                    if(begin(player)&&player.inventory.remove(item=id,beginSlot=player.attr[org.alter.game.model.attr.INTERACTING_ITEM_SLOT]?:-1).completed==1){
                        Pace.train(player,Skills.PRAYER,3,when(id){536->2.0;532->1.5;else->1.0})
                        player.animate(827)
                        player.message("You bury the ${getItem(id).name.lowercase()}.")
                    }
                }
            }
            recipes(r)
            for(id in 15441..15446)for(op in listOf("Inspect","Attack","Repair","Upgrade"))bind(id,op){p,obj->Fort.use(p,obj.tile,op)}
            bind(6791,"Work-at"){p,o->
                val arrows=20*(1+Arena.level(o,0))
                if(p.inventory.contains(1511))craft(p,1511,882,arrows,Skills.FLETCHING,1248,"You fletch $arrows bronze arrows.")
                else p.message("Bring logs to make arrows.")
            }
            bind(4912,"Climb-down"){p,o->travel(p,o.tile)}
            bind(17387,"Climb-up"){p,o->travel(p,o.tile)}
            r.bindItemOnItem(590,1511){
                val p=player
                if(p.tile.height==0 && ArenaBounds.surface(p.tile.x,p.tile.z) && world.getObject(p.tile,10)==null && p.inventory.contains(1511)&&p.inventory.contains(590)){
                    val flame=DynamicObject(5249,10,0,p.tile)
                    p.inventory.remove(1511);Pace.train(p,Skills.FIREMAKING,4);world.spawn(flame)
                    p.message("The fire catches and the logs begin to burn.")
                    world.queue{wait(80);if(flame.isSpawned(world)){world.remove(flame)}}
                } else p.message("Try lighting the fire on an open tile outside.")
            }
        }
    }
}
