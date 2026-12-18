package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.game.model.queue.TaskPriority
import org.alter.game.model.move.walkTo
import org.alter.plugins.content.runeclash.Construction.Cost

/** The gallery and garden are team projects. Durations are world ticks. */
object Estate {
    private enum class Facility(val title:String,val u:Int,val v:Int,val space:Int,val cost:Cost?,val hint:String){
        BOX("Jewellery box",93,111,15470,Cost(25,15,listOf(960 to 2,1607 to 1,444 to 1)),
            "Travel to a friendly beacon. Shares Fort Recall's 60s cooldown."),
        POOL("Rejuvenation pool",111,93,15472,Cost(35,20,listOf(960 to 2,2351 to 2,444 to 1)),
            "Restores HP, Prayer, drained stats and energy outside combat. Once per 90s."),
        GARDEN("Herb garden",111,100,15474,Cost(1,10,listOf(1511 to 2)),
            "Grow guam or ranarr. Tend with a vial of water for a double harvest."),
        LARDER("Larder",100,111,15478,Cost(1,10,listOf(1511 to 2,440 to 1)),
            "Collect rations from the gallery."),
        BELL("Muster bell",107,107,15480,null,"In Base Defence, call the next invasion early during preparation."),
        SPRING("Spring",92,101,15481,null,"Draw water for herbs and potions. Refill up to three vials.")
    }
    private val states=listOf(15471,15473,15475,15476,15477,15479,15480,15481)
    private fun visual(id:Int,tier:Int)=if(tier<2)id else 56080+8*(tier-2)+states.indexOf(id).also{check(it>=0)}
    fun actions()=buildMap<Int,List<String>>{
        val names=listOf("Build","Teleport","Build","Drink","Build","Plant","Tend","Harvest","Build","Take-supplies","Ring","Fill-vials")
        for((i,primary) in names.withIndex()){
            val base=15470+i
            for(level in if(primary=="Build")0..0 else 1..3){
                put(visual(base,level),listOf(primary,"Inspect")+if(level in 1..2)listOf("Upgrade") else emptyList())
            }
        }
    }
    private fun price(f:Plot):Cost?{
        if(f.level==0)return f.kind.cost
        if(f.level==3)return null
        val parts=when(f.kind){
            Facility.BOX->if(f.level==1)listOf(1521 to 2,447 to 2,1605 to 1) else listOf(1515 to 3,451 to 2,1601 to 1)
            Facility.POOL->if(f.level==1)listOf(447 to 3,2351 to 2) else listOf(449 to 3,451 to 2,1603 to 1)
            Facility.GARDEN->if(f.level==1)listOf(1521 to 2,447 to 1) else listOf(1515 to 3,449 to 2,451 to 1)
            Facility.LARDER->if(f.level==1)listOf(1521 to 3,2351 to 1) else listOf(1515 to 3,449 to 2,451 to 1)
            Facility.BELL->if(f.level==1)listOf(447 to 2,2351 to 2) else listOf(1515 to 2,449 to 3,451 to 2)
            Facility.SPRING->if(f.level==1)listOf(1521 to 2,447 to 2) else listOf(1515 to 2,451 to 2,1601 to 1)
        }
        return if(f.level==1)Cost(40,20,parts) else Cost(70,30,parts)
    }
    private fun perk(kind:Facility,level:Int):String{
        val i=level.coerceIn(1,3)-1
        return when(kind){
            Facility.BOX->"Beacon cast ${listOf("4.8","3.6","2.4")[i]}s. Shares the 60s Recall cooldown."
            Facility.POOL->"Restore HP, Prayer, stats and energy every ${90-30*i}s outside combat."
            Facility.GARDEN->"Guam ${27-6*i}s, ranarr ${45-9*i}s. Water for ${if(i==2)4 else 2} harvest pairs."
            Facility.LARDER->listOf("Two trout","Three salmon","Four lobsters")[i]+" per player every 60s."
            Facility.BELL->if(i==0)"Call a wave early in Base Defence." else "Repair up to ${repair(level)} core HP per cleared invasion."
            Facility.SPRING->"Fill up to ${3+i*2} vials. "+when(i){0->"Use for crops or potions.";1->"Brew four-dose Attack potions at home.";else->"Brew four-dose Attack and Prayer at home."}
        }
    }
    private fun repair(level:Int)=when(level){3->45;2->20;else->0}
    fun waveRepair(side:Int)=repair(facility(side,Facility.BELL.ordinal).level)
    fun potion(p:Player,base:Int):Int{
        val side=Arena.roster[p]?:return base
        if(!ArenaBounds.courtyard(p.tile,side))return base
        val level=facility(side,Facility.SPRING.ordinal).level
        return when{base==121&&level>=2->2428;base==139&&level==3->2434;else->base}
    }
    private data class Plot(val kind:Facility,val side:Int,val tile:Tile,var id:Int=kind.space,
        var level:Int=if(kind.cost==null)1 else 0,var finish:Int=0,var due:Int=0,var builder:Player?=null,var ranarr:Boolean=false,var watered:Boolean=false){
        val model get()=visual(id,level)
        fun change(world:World,newId:Int){
            id=newId
            world.spawn(DynamicObject(model,10,side*2,tile))
        }
        fun tell(text:String)=Arena.roster.filterValues{it==side}.keys.forEach{it.message(text)}
    }
    private class Uses(var pool:Int=0,var food:Int=0,var sip:Int=0)
    private val used=mutableMapOf<Player,Uses>()
    private val plots=linkedMapOf<Tile,Plot>()
    fun tiles()=plots.keys
    private fun facility(side:Int,row:Int)=plots.values.first{it.side==side && it.kind.ordinal==row}
    private fun approach(f:Plot)=if(f.side==0)f.tile.transform(-1,0) else f.tile.transform(if(f.kind==Facility.BELL)1 else 2,0)
    fun approaches()=plots.values.map(::approach)
    fun guide(p:Player,side:Int,row:Int){
        if(!ArenaBounds.courtyard(p.tile,side)){p.message("Return to your fort to follow the courtyard paths.");return}
        p.walkTo(approach(facility(side,row)))
    }
    private fun status(f:Plot,p:Player):String{
        val now=p.world.currentCycle
        val delay=when(f.kind){
            Facility.POOL->used[p]?.pool
            Facility.LARDER->used[p]?.food
            else->null
        }?:0
        return when{
            f.finish>0->"Lv ${f.level+1} in ${seconds(f.finish-now)}s"
            f.due>0->"${seconds(f.due-now)}s"
            f.id==f.kind.space && f.kind.cost!=null->"Build"
            f.id==15477->"Harvest"
            f.id==15475->"Plant"
            f.id==15471->"${Intel.held(f.side)} lit"
            f.kind==Facility.BELL && !Siege.canRing(f.side)->"Silent"
            delay>now->"${seconds(delay-now)}s"
            else->"Ready"
        }
    }
    fun row(p:Player,side:Int,i:Int):String {
        val f=facility(side,i)
        return "${if(i==1)"Pool" else f.kind.title} ${if(f.level>0)"L"+f.level else ""} <col=ffdd80>${status(f,p)}</col>"
    }
    fun journal(p:Player,side:Int,i:Int,line:(Int,String)->Unit){
        val f=facility(side,i)
        val place=when(f.kind){
            Facility.BOX,Facility.LARDER->if(side==0)"South gallery" else "North gallery"
            Facility.GARDEN,Facility.POOL->if(side==0)"East garden" else "West garden"
            Facility.SPRING->"Behind the bank"
            Facility.BELL->"Below the spires"
        }
        line(6,"${f.kind.title}    /    Level ${f.level} of 3")
        line(8,"$place    /    ${status(f,p)}")
        line(9,perk(f.kind,f.level)+if(f.id==15476)"<br>"+(if(f.ranarr)"Ranarr" else "Guam")+" growing. "+(if(f.watered)"Watered." else "Tend for double yield.") else "")
        val cost=price(f)
        line(10,when{
            f.finish>0->"Work continues for ${seconds(f.finish-p.world.currentCycle)}s.<br>"+perk(f.kind,f.level+1)
            cost==null->"Fully upgraded.<br>"+when(f.kind){
                Facility.BOX->"Keep a beacon lit. Movement or combat interrupts travel."
                Facility.GARDEN->"Guam with eye of newt for Attack. Ranarr with snape grass for Prayer."
                Facility.BELL->"Ring between invasions to call the next wave early."
                else->"Visit the facility in your courtyard."
            }
            else->(if(f.level==0)"Build" else "Right-click Upgrade")+"   /   Construction ${cost.level}   /   Hammer   /   ${seconds(cost.ticks)}s<br>${cost.materials}<br>"+
                if(f.level>0)perk(f.kind,f.level+1) else if(cost.parts.any{it.first==960})"Knife on logs for planks. Gold rocks yield sapphires." else "Build at the marked space."
        })
        line(13,if(ArenaBounds.courtyard(p.tile,side))"Walk there" else "Close")
    }
    fun setup(world:World){
        used.clear();plots.clear()
        for(side in 0..1)for(kind in Facility.entries){
            val n=if(kind==Facility.BELL)1 else 2
            val t=if(side==0)Tile(2400+kind.u,3104-kind.v-n,0) else Tile(2400-kind.u-n,3104+kind.v,0)
            check(ArenaBounds.courtyard(t,side))
            val plot=Plot(kind,side,t)
            plots[t]=plot
            plot.change(world,kind.space)
        }
    }
    fun leave(p:Player){used.remove(p);plots.values.forEach{if(it.builder===p)it.builder=null}}
    private fun seconds(n:Int)=(maxOf(0,n)*6+9)/10
    fun tick(world:World,now:Int=world.currentCycle){
        for(f in plots.values){
            // Construction and crop growth have independent deadlines.
            if(f.finish!=0 && now>=f.finish){
                f.finish=0;f.level++
                f.builder?.let{Arena.built(it)};f.builder=null
                f.change(world,if(f.level==1)f.kind.space+1 else f.id)
                f.tell("${f.kind.title} level ${f.level}. ${perk(f.kind,f.level)}")
            }
            if(f.due!=0 && now>=f.due){
                f.due=0
                f.change(world,15477)
                f.tell("The ${if(f.ranarr)"ranarr" else "guam"} is ready to harvest in the garden.")
            }
        }
    }
    private fun nearby(p:Player,f:Plot):Boolean{
        val x=(p.tile.x-f.tile.x)
        val z=(p.tile.z-f.tile.z)
        val n=if(f.kind==Facility.BELL)1 else 2
        return plots[f.tile]===f && p.tile.height==0 && x in -1..n && z in -1..n &&
            Arena.roster[p]==f.side && !p.isDead() && Siege.active()
    }
    private fun build(p:Player,f:Plot){
        if(!nearby(p,f))return
        val cost=price(f)?:return
        if(f.finish!=0){p.message("Work in progress. ${seconds(f.finish-p.world.currentCycle)}s left.");return}
        if(!cost.spend(p))return
        f.builder=p;f.finish=p.world.currentCycle+cost.ticks
        if(p is Client)p.animate(898)
        Pace.train(p,Skills.CONSTRUCTION,cost.ticks)
        f.tell("${f.kind.title} level ${f.level+1} ready in ${seconds(cost.ticks)}s.")
    }
    private fun travel(p:Player,f:Plot){
        val targets=Intel.routes(f.side)
        if(targets.isEmpty()){p.message("No friendly fires. Defeat a beacon guard, then light the beacon with logs and a tinderbox.");return}
        p.queue(TaskPriority.STRONG){
            val pages=targets.chunked(4)
            var page=0
            while(nearby(p,f)){
                val entries=pages[page]
                val labels=entries.map{it.label}+if(pages.size>1)listOf("More fires...") else emptyList()
                val choice=options(p,*labels.toTypedArray(),title="Lit beacons  -  shares Fort Recall cooldown")-1
                if(choice !in labels.indices || !nearby(p,f))return@queue
                if(choice in entries.indices){
                    Engagement.outbound(p,entries[choice],f.level)
                    return@queue
                }
                page=(page+1)%pages.size
            }
        }
    }
    private fun plant(p:Player,f:Plot,ranarr:Boolean){
        if(!nearby(p,f)||f.id!=15475)return
        if(ranarr && p.getSkills().getBaseLevel(Skills.FARMING)<32){p.message("Ranarr needs 32 Farming. Grow guam first.");return}
        f.ranarr=ranarr;f.watered=false
        val ticks=if(ranarr)75-15*(f.level-1) else 45-10*(f.level-1)
        f.due=p.world.currentCycle+ticks;f.change(p.world,15476)
        if(p is Client)p.animate(827)
        Pace.train(p,Skills.FARMING,3)
        p.message("Ready in ${seconds(ticks)}s. Tend once with water from the spring to double your crop.")
    }
    private fun tend(p:Player,f:Plot){
        if(f.watered){p.message("Already watered. ${seconds(f.due-p.world.currentCycle)}s left.");return}
        if(p.inventory.remove(227).completed!=1){p.message("Fill a vial at the spring behind the bank.");return}
        f.watered=true
        Pace.train(p,Skills.FARMING,3)
        p.message("Double yield. Harvest in ${seconds(f.due-p.world.currentCycle)}s.")
    }
    private fun harvest(p:Player,f:Plot){
        val n=(if(f.watered)2 else 1)*(if(f.level==3)2 else 1)
        if(p.inventory.freeSlotCount<2*n){p.message("Free ${2*n} slots for the herbs and ingredients.");return}
        val (herb,other)=if(f.ranarr)257 to 231 else 249 to 221
        repeat(n){p.inventory.add(herb);p.inventory.add(other)}
        Pace.train(p,Skills.FARMING,6);Arena.gather(p)
        if(p is Client)p.animate(827)
        f.change(p.world,15475)
        p.message(if(f.ranarr)"Use ranarr on a vial of water, then add snape grass for Prayer."
                  else "Use guam on a vial of water, then add eye of newt for Attack.")
    }
    private fun drink(p:Player,u:Uses,now:Int,level:Int){
        if(Engagement.active(p)){p.message("Leave combat before using the pool.");return}
        if(now<u.pool){p.message("Drink again in ${seconds(u.pool-now)}s.");return}
        val stats=p.getSkills()
        for(i in 0 until stats.maxSkills){
            val base=stats.getBaseLevel(i)
            if(stats.getCurrentLevel(i)<base)stats.setCurrentLevel(i,base)
        }
        p.runEnergy=10000.0
        if(p is Client){p.sendRunEnergy(10000);p.animate(829)}
        u.pool=now+200-level*50
        p.message("The pool restores your health, Prayer, energy and drained levels.")
    }
    private fun draw(p:Player,limit:Int){
        val bag=p.inventory
        val n=minOf(limit-bag.getItemCount(227),bag.freeSlotCount+bag.getItemCount(229))
        if(n<=0){p.message("Carry up to $limit full vials. Free a slot or bring an empty vial.");return}
        repeat(n){if(bag.contains(229))bag.remove(229);bag.add(227)}
        p.message("You draw ${n} vial(s) of water for tending herbs or mixing potions.")
    }
    private fun food(p:Player,u:Uses,now:Int,level:Int){
        if(u.food>now){p.message("Your rations refill in ${seconds(u.food-now)}s.");return}
        val count=level+1
        val food=listOf(333,329,379)[level-1]
        if(p.inventory.freeSlotCount<count){p.message("Free $count slots for your rations.");return}
        repeat(count){p.inventory.add(food)}
        u.food=now+100;p.message("You pack $count portions. More in 60 seconds.")
    }

    private val prayer=listOf(2434,139,141,143)
    private val attack=listOf(2428,121,123,125)
    val doses=prayer+attack
    fun sip(p:Player,id:Int,slot:Int){
        if(p !in Arena.roster || p.isDead() || p.inventory[slot]?.id!=id)return
        val u=used.getOrPut(p){Uses()}
        if(u.sip>p.world.currentCycle)return
        val restore=id in prayer
        val chain=if(restore)prayer else attack
        val stats=p.getSkills()
        val skill=if(restore)Skills.PRAYER else Skills.ATTACK
        val current=stats.getCurrentLevel(skill)
        val base=stats.getBaseLevel(skill)
        val next=if(restore)minOf(base,current+7+base/4) else base+3+base/10
        if(next<=current){p.message("This potion would have no effect.");return}
        if(p.inventory.remove(item=id,beginSlot=slot).completed!=1)return
        p.inventory.add(item=chain.getOrElse(chain.indexOf(id)+1){229},beginSlot=slot)
        u.sip=p.world.currentCycle+3
        stats.setCurrentLevel(skill,next)
        if(p is Client)p.animate(829)
        p.message(if(restore)"Your Prayer rises to $next." else "Your Attack rises to $next.")
    }
    fun use(p:Player,t:Tile,id:Int,inspect:Boolean,upgrade:Boolean=false){
        val f=plots[t]?:return
        if(!nearby(p,f)){p.message("Use the facilities in your own courtyard.");return}
        if(f.model!=id){p.message("The site has changed. Try again.");return}
        val now=p.world.currentCycle
        val cost=price(f)
        if(inspect){
            p.message("${f.kind.title} level ${f.level}. ${perk(f.kind,f.level)}")
            if(f.id==15476)p.message("Harvest in ${seconds(f.due-now)}s. "+if(f.watered)"Watered." else "Tend with water for double yield.")
            if(f.finish>0)p.message("Level ${f.level+1} in ${seconds(f.finish-now)}s.")
            else if(cost!=null){
                p.message("Level ${f.level+1} needs ${cost.level} Construction, hammer and ${cost.materials}.")
                if(f.level>0)p.message("Next: ${perk(f.kind,f.level+1)}")
                if(cost.parts.any{it.first==960})p.message("Use a knife on logs for planks. Gold rocks also yield sapphires.")
            }
            return
        }
        if(f.level==0 || upgrade){build(p,f);return}
        val u=used.getOrPut(p){Uses()}
        when(f.id){
            15471->travel(p,f)
            15473->drink(p,u,now,f.level)
            15475->p.queue(TaskPriority.STRONG){
                val choice=options(p,"Guam - Attack (${33-f.level*6}s)","Ranarr - Prayer (32 Farming, ${54-f.level*9}s)",title="Plant a crop for your team")
                if(choice in 1..2)plant(p,f,choice==2)
            }
            15476->tend(p,f)
            15477->harvest(p,f)
            15479->food(p,u,now,f.level)
            15480->{
                if(!Siege.canRing(f.side)){p.message("Ring between invasions in Base Defence to call the next wave early.");return}
                p.queue(TaskPriority.STRONG){
                    if(options(p,"Ring the bell","Keep preparing",title="Call the next invasion in three seconds?")==1 && nearby(p,f))
                        Siege.muster(f.side)
                }
            }
            15481->draw(p,1+f.level*2)
        }
    }

    fun auditUpgrades(p:Player){
        val world=p.world
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        val side=p.arenaSide;val bag=p.inventory
        val stats=p.getSkills()
        setup(world)
        fun press(f:Plot,op:Int){
            p.tile=approach(f)
            val obj=world.getObject(f.tile,10)!!
            check(obj.id==f.model)
            p.attr[org.alter.game.model.attr.INTERACTING_OBJ_ATTR]=java.lang.ref.WeakReference(obj)
            check(world.plugins.executeObject(p,obj.id,op)){"Missing option $op on ${obj.id}"}
        }
        for(f in plots.values.filter{it.side==side}){
            for(l in f.level+1..3){
                val cost=price(f)!!
                val op=if(l==1)1 else 3
                val before=f.model
                press(f,2)
                bag.removeAll();bag.add(2347)
                stats.setBaseLevel(Skills.CONSTRUCTION,99)
                press(f,op);check(f.finish==0)
                cost.parts.forEach{(id,n)->repeat(n){bag.add(id)}}
                if(l>1){
                    stats.setBaseLevel(Skills.CONSTRUCTION,cost.level-1)
                    press(f,op);check(f.finish==0 && cost.parts.all{(id,n)->bag.getItemCount(id)==n})
                }
                stats.setBaseLevel(Skills.CONSTRUCTION,cost.level)
                if(f.kind==Facility.GARDEN && l==2)plant(p,f,false)
                press(f,op);check(f.finish!=0 && cost.parts.all{(id,_)->!bag.contains(id)}){"Build failed: ${f.kind} $l"}
                val end=f.finish
                cost.parts.forEach{(id,n)->repeat(n){bag.add(id)}}
                press(f,op);check(f.finish==end && cost.parts.all{(id,n)->bag.getItemCount(id)==n})
                tick(world,end-1);check(f.level==l-1)
                tick(world,end)
                check(f.level==l && f.model!=before && world.getObject(f.tile,10)?.id==f.model)
                check(facility(1-side,f.kind.ordinal).level==if(f.kind.cost==null)1 else 0)
                if(f.kind==Facility.GARDEN && l==2)check(f.id==15476 && f.due>0)
            }
            check(price(f)==null && actions().getValue(f.model).size==2)
        }
        bag.removeAll()
        val patch=facility(side,Facility.GARDEN.ordinal)
        press(facility(side,Facility.SPRING.ordinal),1);check(bag.getItemCount(227)==7)
        press(patch,1);tick(world,patch.due);press(patch,1)
        check(bag.getItemCount(249)==4 && bag.getItemCount(221)==4)
        check(world.plugins.executeItemOnItem(p,249,227)&&world.plugins.executeItemOnItem(p,221,91))
        check(bag.contains(2428))
        press(facility(side,Facility.LARDER.ordinal),1);check(bag.getItemCount(379)==4)
        press(facility(side,Facility.POOL.ordinal),1);check(used.getValue(p).pool==world.currentCycle+50)
        check(waveRepair(side)==45 && waveRepair(1-side)==0)
        setup(world)
        println("Facility upgrades passed: side $side, six level 3 projects, no duplicate costs, growth during work, new models, top tier effects and reset.")
    }
    fun audit(world:World){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        val p=Player(world).apply {
            username="Gardener";arenaSide=0
            getSkills().setBaseLevel(Skills.HITPOINTS,20)
            getSkills().setBaseLevel(Skills.CONSTRUCTION,45)
            getSkills().setBaseLevel(Skills.PRAYER,35)
        }
        Arena.roster[p]=0
        fun plot(kind:Facility,side:Int=0)=plots.values.single{it.kind==kind && it.side==side}
        fun click(f:Plot){p.tile=f.tile.transform(-1,0);use(p,f.tile,f.model,false)}
        for(f in plots.values){
            check(Intel.visible(f.side,f.tile))
            check(world.getObject(f.tile,10)?.id==f.id)
        }
        p.inventory.add(2347)
        val garden=plot(Facility.GARDEN)
        click(garden);check(garden.finish==0)
        for(f in plots.values.filter{it.side==0 && it.kind.cost!=null}){
            f.kind.cost!!.parts.forEach{(id,q)->repeat(q){p.inventory.add(id)}}
            click(plot(f.kind,1));check(plot(f.kind,1).finish==0)
            click(f);check(f.finish>0)
            tick(world,f.finish)
            check(f.id==f.kind.space+1 && world.getObject(f.tile,10)?.id==f.id)
        }
        click(plot(Facility.SPRING));check(p.inventory.getItemCount(227)==3)
        p.tile=garden.tile.transform(-1,0)
        plant(p,garden,false);check(garden.id==15476)
        click(garden);click(garden);check(p.inventory.getItemCount(227)==2)
        tick(world,garden.due);click(garden);check(p.inventory.getItemCount(249)==2)
        check(world.plugins.executeItemOnItem(p,249,227)&&world.plugins.executeItemOnItem(p,91,221))
        check(p.inventory.contains(121))
        plant(p,garden,true);check(garden.ranarr)
        tick(world,garden.due);click(garden)
        check(world.plugins.executeItemOnItem(p,257,227)&&world.plugins.executeItemOnItem(p,99,231))
        p.getSkills().setCurrentLevel(Skills.PRAYER,0)
        sip(p,139,(0..27).first{p.inventory[it]?.id==139})
        check(p.inventory.contains(141)&&p.getSkills().getCurrentLevel(Skills.PRAYER)==15)
        val pool=plot(Facility.POOL)
        Engagement.tag(p,false);click(pool);check(p.getSkills().getCurrentLevel(Skills.PRAYER)==15)
        Engagement.death(p);click(pool);check(p.getSkills().getCurrentLevel(Skills.PRAYER)==35)
        p.getSkills().setCurrentLevel(Skills.PRAYER,1);click(pool)
        check(p.getSkills().getCurrentLevel(Skills.PRAYER)==1)
        repeat(2){click(plot(Facility.LARDER))};check(p.inventory.getItemCount(333)==2)
        Arena.roster.remove(p);Pace.leave(p);Engagement.leave(p);leave(p);setup(world)
        check(plots.values.all{it.id==it.kind.space && it.due==0})
        println("Estate audit passed: 12 sites, team ownership, costs, crop cycle, two potion recipes, drinking, combat lock, rations, cooldowns and reset.")
    }
}
