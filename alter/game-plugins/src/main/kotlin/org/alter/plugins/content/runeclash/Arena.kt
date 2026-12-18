package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.plugins.content.mechanics.prayer.Prayers
import org.alter.plugins.content.mechanics.prayer.Prayer
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.Tile
import org.alter.game.model.entity.*
import org.alter.game.model.queue.TaskPriority

/** One game world per match. All state and transactions run on the game thread. */
object Arena {
    val teams = listOf("Saradomin", "Zamorak")
    val entries = listOf(Tile(2493,3010,0), Tile(2306,3197,0))
    val roster = linkedMapOf<Player,Int>()
    private data class Member(val kit:String, var kills:Int=0, var deaths:Int=0, var gathered:Int=0, var builds:Int=0,
        var facilities:Boolean=false, var journal:Int?=null, var inspecting:Player?=null, var gear:Boolean=false,
        val text:MutableMap<Int,String> = mutableMapOf())
    private val members = mutableMapOf<Player,Member>()
    private val points = IntArray(2)
    private val items = intArrayOf(1511,440,2351,451,317,315,333,884,892)
    private val stores = Array(2){IntArray(items.size)}
    private val names = listOf("Workbench","Forge","Kitchen","Training yard","Clan bank","Altar")
    private val bonuses = listOf("Use gear on the bench for protection. Click to fletch arrows.",
        "The anvil makes 30, 45 or 60 arrows per bar or runite ore.",
        "Cook one, two or three servings from each raw trout or shrimp.",
        "Train Attack. Upgrades improve practice XP.",
        "Store 100, 250 or 500 of each supply for your team.",
        "Restore Prayer here. Upgrades give 2 and then 4 bonus points.")
    private data class Station(var level:Int,var finish:Int=0,var plot:Int=-1)
    private val bases = Array(2){Array(names.size){Station(if(it==4)1 else 0)}}
    private fun capacity(side:Int)=intArrayOf(0,100,250,500)[bases[side][4].level]
    private fun home(p:Player,side:Int)=org.alter.game.model.ArenaBounds.courtyard(p.tile,side)
    private fun seconds(ticks:Int)=(ticks.coerceAtLeast(0)*6+9)/10
    private fun sideOf(x:Int)=if(x>=2400)0 else 1
    fun level(obj:GameObject,index:Int)=bases[sideOf(obj.tile.x)][index].level
    fun built(p:Player){members[p]?.let{it.builds++}}
    fun gather(p:Player){ members[p]?.let{it.gathered++} }
    fun enemies(a:Player,b:Player):Boolean {
        val sa=roster[a]?:return false
        val sb=roster[b]?:return false
        return sa!=sb && org.alter.game.model.ArenaBounds.allows(a.tile) && org.alter.game.model.ArenaBounds.allows(b.tile) && Fort.sees(sa,b.tile) &&
            a.tile.height==b.tile.height && !a.tile.isWithinRadius(entries[sa],3) && !b.tile.isWithinRadius(entries[sb],3)
    }
    fun join(p:Player,side:Int,kit:String){
        p.damageMap.clear()
        p.arenaSide=side
        p.teamChat=true
        Prayers.deactivateAll(p)
        p.setVarbit(4608,1)
        roster[p]=side
        members[p]=Member(kit)
        p.sendOption("Attack",1)
        p.removeOption(4)
        refresh(p)
    }
    fun leave(p:Player){
        p.arenaSide=-1
        Pace.leave(p)
        Engagement.leave(p);Intel.leave(p)
        Fort.leave(p);Estate.leave(p)
        roster.remove(p)
        Siege.leave(p)
        members.remove(p)
        if(p is Client)println("RuneClash exit: ${roster.size} active members remaining.")
        members.forEach { (other,m) -> if(m.inspecting===p) close(other) }
    }
    private val tools=setOf(590,946,2347,1265,1269,1351,1353,303,307,309,1733,1755,233)
    private val mark=org.alter.game.model.item.ItemAttribute.ARENA_PARCHMENT
    // Costs use the existing guild chest commodities. Only non-stackable gear is eligible.
    val recipes=mapOf(
        841 to (1 to 0),843 to (2 to 0),839 to (1 to 0),1125 to (1 to 1),
        1327 to (1 to 1),1297 to (1 to 1),1195 to (1 to 1),9179 to (2 to 1),
        1339 to (1 to 1),2550 to (1 to 1),1727 to (1 to 1),1725 to (2 to 1),
        1731 to (2 to 2),1377 to (3 to 2),1317 to (2 to 2),1397 to (2 to 2),
        6570 to (4 to 3),4151 to (4 to 3),11832 to (4 to 3),11826 to (4 to 3),11804 to (4 to 3)) + Wilderness.bosses.flatMap{Wilderness.rewards(it).orEmpty()}.map{it.first}.filter{getItem(it).equipSlot>=0 && !getItem(it).stackable}.associateWith{4 to 3}
    fun protect(p:Player,site:Tile,id:Int){
        val side=roster[p]?:return
        val station=bases[side][0]
        if(station.level==0 || site!=plot(side,station.plot) || !home(p,side)){p.message("Use your team's workshop to bind gear.");return}
        val item=p.inventory.filterNotNull().firstOrNull{it.id==id && it.getAttr(mark)==null}
        if(item==null){p.message("That item is already protected.");return}
        val (logs,bars)=recipes.getValue(id)
        p.queue(TaskPriority.STRONG){
            val choice=options(p,"Bind for one death","Cancel",title="Use $logs logs and $bars iron bars from Clan bank?")
            if(choice==1 && roster[p]==side && home(p,side) && p.inventory.any{it===item})bindGear(p,side,item)
        }
    }
    private fun bindGear(p:Player,side:Int,item:org.alter.game.model.item.Item){
        val (logs,bars)=recipes[item.id]?:return
        val store=stores[side]
        if(item.getAttr(mark)!=null || item.amount!=1)return
        if(store[0]<logs || store[2]<bars){p.message("Your Clan bank needs $logs logs and $bars iron bars.");return}
        store[0]-=logs;store[2]-=bars
        item.putAttr(mark,1)
        p.message("Your ${item.getName()} is protected for one death.")
    }
    fun risk(p:Player){
        val all=p.equipment.filterNotNull()+p.inventory.filterNotNull()
        fun show(label:String,parts:List<org.alter.game.model.item.Item>){
            if(parts.isEmpty())p.message("$label - none")
            parts.groupBy{it.id}.values.chunked(4).forEach{row->
                p.message("$label - "+row.joinToString{stack->stack.first().getName()+" x"+stack.sumOf{it.amount}})
            }
        }
        show("Kept",all.filter{it.id in tools})
        show("Protection spent",all.filter{it.getAttr(mark)!=null})
        show("Dropped",all.filter{it.id !in tools && it.getAttr(mark)==null})
        p.message("Use eligible gear on your built workbench to protect it with Clan bank supplies.")
    }
    private fun drops(p:Player){
        val spot=p.tile
        var n=0
        fun drop(id:Int,count:Int,cargo:Boolean=false){
            val stack=getItem(id).stackable
            repeat(if(stack)1 else count){
                p.world.spawn(GroundItem(id,if(stack)count else 1,spot).apply{lifetime=300;timeUntilDespawn=300
                    if(cargo)copyAttr(mapOf(org.alter.game.model.item.ItemAttribute.ARENA_CARGO to 1))})
                n++
            }
        }
        for(bag in listOf(p.equipment,p.inventory))for(i in 0 until bag.capacity){
            val item=bag[i]?:continue
            if(item.id in tools)continue
            val cost=recipes[item.id]
            if(cost!=null && item.attr.remove(mark)!=null){
                drop(1511,cost.first);drop(2351,cost.second)
                p.message("Your ${item.getName()} used its protection.")
            }else{
                bag[i]=null
                drop(item.id,item.amount,item.getAttr(org.alter.game.model.item.ItemAttribute.ARENA_CARGO)!=null)
            }
        }
        if(n>0)p.message("Your drops are public for 3 minutes at ${spot.x}, ${spot.z}.")
        if(p is Client)p.sendWeaponComponentInformation()
    }
    fun death(p:Player){
        val side=roster[p]?:return
        Engagement.death(p)
        drops(p)
        Fort.clearEffects(p)
        members[p]?.let{it.deaths++}
        val killer=p.damageMap.getMostDamage() as? Player
        p.damageMap.clear()
        if(killer==null)return
        if(roster[killer]!=1-side)return
        points[1-side]++
        members[killer]?.let{it.kills++}
        roster.keys.forEach{it.message("${killer.username} defeated ${p.username}. Saradomin ${points[0]} - ${points[1]} Zamorak.")}
    }
    val lots=listOf(47 to -49,54 to -49,62 to -49,47 to -63,62 to -63)
    private val buildings=intArrayOf(6791,2097,114,2038,4483,409)
    fun plot(side:Int,i:Int):Tile{
        val (x,z)=lots[i]
        return if(side==0)Tile(2438+x,3066+z,0) else Tile(2360-x,3141-z,0)
    }
    private fun vacant(side:Int,i:Int)=bases[side].none{it.plot==i}
    fun select(p:Player,site:Tile){
        val side=roster[p]?:return
        val lot=lots.indices.firstOrNull{plot(side,it)==site}
        if(lot==null){p.message("Only the owners can build here.");return}
        p.queue(TaskPriority.STRONG){
            val available=names.indices.filter{it!=4&&bases[side][it].plot<0}
            val pick=options(p,*available.map{names[it]}.toTypedArray(),title="Build here with two logs and a hammer")-1
            if(pick in available.indices&&roster[p]==side)start(p,available[pick],lot)
        }
    }
    private fun selectLot(p:Player,index:Int){
        val side=roster[p]?:return
        val labels=if(side==0)listOf("Northwest","North","Northeast","Southwest","Southeast") else listOf("Southeast","South","Southwest","Northeast","Northwest")
        close(p)
        p.queue(TaskPriority.STRONG){
            val free=lots.indices.filter{vacant(side,it)}
            if(free.isEmpty())return@queue
            val pick=options(p,*free.map{labels[it]}.toTypedArray(),title=names[index]+"  -  Select a plot")-1
            if(pick in free.indices&&roster[p]==side)start(p,index,free[pick])
        }
    }
    fun start(p:Player,index:Int,lot:Int=-1){
        val side=roster[p]?:return
        val s=bases[side][index]
        val cost=Construction.station.getOrNull(s.level)?:run{p.message("This station is fully upgraded.");return}
        val ticks=cost.ticks
        when {
            !home(p,side)->p.message("Return to your own courtyard to build.")
            s.finish!=0 -> p.message("Construction is already underway.")
            s.level==0 && (lot !in lots.indices || !vacant(side,lot)) -> p.message("Select an empty building plot.")
            s.level>0 && lot>=0 ->p.message("This station has already been built.")
            s.level==3 -> p.message("This station is fully upgraded.")
            !cost.spend(p)->return
            else -> {
                if(s.level==0)s.plot=lot
                s.finish=p.world.currentCycle+ticks
                if(p is Client)p.animate(898)
                Pace.train(p,Skills.CONSTRUCTION,ticks)
                val builder=members[p]
                p.message("Construction started. ${seconds(ticks)} seconds remaining.")
                val world=p.world
                world.queue {
                    wait(ticks)
                    if(bases[side][index]!==s)return@queue
                    s.level++
                    s.finish=0
                    if(s.level==1){
                        val rot=(if(index==2)1 else 0)+2*side
                        world.spawn(DynamicObject(buildings[index],10,rot,plot(side,s.plot)))
                    }
                    if(builder!=null)builder.builds++
                    roster.filterValues{it==side}.keys.forEach{ it.message("${names[index]} reached level ${s.level}.") }
                }
            }
        }
    }

    fun deliver(side:Int,id:Int,n:Int){
        val i=items.indexOf(id)
        if(i>=0)stores[side][i]=minOf(capacity(side),stores[side][i]+n)
    }
    fun rebuild(world:org.alter.game.model.World){
        for(side in 0..1){
            stores[side].fill(0);points[side]=0
            for(i in lots.indices)world.spawn(DynamicObject(15439,10,2*side,plot(side,i)))
            bases[side]=Array(names.size){Station(if(it==4)1 else 0)}
        }
    }
    fun bank(p:Player,i:Int){
        val side=roster[p]?:return
        if(!home(p,side)){p.message("You can view supplies anywhere. Transfer them in your courtyard.");return}
        val id=items[i]
        p.queue(TaskPriority.STRONG){
            val pick=options(p,"Deposit one","Deposit all","Withdraw one","Withdraw up to 10","Cancel",title=getItem(id).name+"  -  Clan bank")
            transfer(p,side,i,pick)
        }
    }
    private fun transfer(p:Player,side:Int,i:Int,pick:Int){
        val id=items[i]
        if(pick !in 1..4 || roster[p]!=side || !home(p,side))return
        val store=stores[side]
        if(pick<=2){
            val n=minOf(if(pick==1)1 else p.inventory.getItemCount(id),capacity(side)-store[i],p.inventory.getItemCount(id))
            if(n>0)store[i]+=p.inventory.remove(id,n).completed else p.message("No room or no supplies to deposit.")
        } else {
            val n=minOf(if(pick==3)1 else 10,store[i],if(id==884||id==892)10 else p.inventory.freeSlotCount)
            if(n>0)store[i]-=p.inventory.add(id,n).completed else p.message("No room or no supplies to withdraw.")
        }
        refresh(p)
    }

    // Only runs in the disposable, offline audit world.
    fun audit(world:org.alter.game.model.World,king:Npc){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        fun testPlayer(name:String,side:Int)=Player(world).apply {
            username=name
            tile=entries[side]
            openInterface(629,43,712,1)
            openInterface(429,InterfaceDestination.SOCIAL)
            openInterface(707,InterfaceDestination.CLAN_CHAT)
            join(this,side,"Pioneer")
        }
        val victim=testPlayer("Explorer",0)
        victim.tile=Tile(3041,9761,0)
        victim.inventory.add(2347);victim.inventory.add(333,2);victim.inventory.add(564,50)
        victim.equipment[13]=org.alter.game.model.item.Item(884,100)
        victim.equipment[4]=org.alter.game.model.item.Item(1125)
        val bow=org.alter.game.model.item.Item(841)
        victim.equipment[3]=bow
        stores[0][0]=1
        bindGear(victim,0,bow)
        check(stores[0][0]==0 && bow.getAttr(mark)!=null)
        victim.damageMap.add(king,10)
        world.plugins.executePlayerPreDeath(victim)
        check(victim.inventory.contains(2347)&&!victim.inventory.contains(333)&&!victim.inventory.contains(564))
        check(victim.equipment[3]===bow && bow.getAttr(mark)==null && victim.equipment[4]==null&&victim.equipment[13]==null)
        for(id in listOf(1125,333,564,884,1511))check(world.getGroundItem{it.item==id&&it.tile==victim.tile&&it.isPublic()&&it.lifetime==300}!=null)
        // Re-enter the death pile and use the real Take dispatcher, including duplicate IDs.
        fun take(id:Int) {
            val obj=world.getGroundItem{it.item==id&&it.tile==victim.tile}!!
            victim.attr[org.alter.game.model.attr.INTERACTING_GROUNDITEM_ATTR]=java.lang.ref.WeakReference(obj)
            victim.attr[org.alter.game.model.attr.INTERACTING_OPT_ATTR]=3
            victim.executePlugin(org.alter.game.model.move.GroundItemRouteAction.walkPlugin)
        }
        take(333);check(victim.inventory.getItemCount(333)==1)
        take(333);take(564);take(884)
        check(victim.inventory.getItemCount(333)==2&&victim.inventory.getItemCount(564)==50&&victim.inventory.getItemCount(884)==100)
        victim.inventory.add(1511,victim.inventory.freeSlotCount)
        take(1125)
        check(!victim.inventory.contains(1125)&&world.getGroundItem{it.item==1125&&it.tile==victim.tile&&it.lifetime==300}!=null)
        victim.inventory.remove(1511,28);take(1125);check(victim.inventory.contains(1125))
        println("Take audit passed: multiple food drops, stacked ammo, runes, full pack and retry.")
        death(victim)
        check(victim.equipment[3]==null)
        leave(victim)
        println("Death audit passed: cave death, equipped items and ammo, public drops, tools, binding and second loss.")
        val a=testPlayer("Tester",0)
        val b=testPlayer("Ally",0)
        val c=testPlayer("Rival",1)
        a.getSkills().setBaseLevel(Skills.HITPOINTS,10)
        a.getSkills().setBaseLevel(Skills.PRAYER,4)
        Prayers.arenaToggle(a,Prayer.BURST_OF_STRENGTH)
        check(MeleeCombatFormula.getPrayerStrengthMultiplier(a)==1.05)
        a.timers[Prayers.PRAYER_DRAIN]=1
        repeat(21){a.timerCycle()}
        check(a.getSkills().getCurrentLevel(Skills.PRAYER)==3)
        repeat(60){a.timerCycle()}
        check(a.getSkills().getCurrentLevel(Skills.PRAYER)==0 && MeleeCombatFormula.getPrayerStrengthMultiplier(a)==1.0)
        println("Prayer audit passed: Burst of Strength 1.05, timer drain, depletion 1.0")
        Fort.audit(a,c)
        Engagement.audit(a,c,king)
        check(!enemies(a,c))
        a.tile=Tile(2400,3104,0);c.tile=Tile(2401,3104,0)
        check(enemies(a,c)&&!enemies(a,b))
        c.tile=Tile(2413,3104,0);check(!enemies(a,c));b.tile=Tile(2412,3104,0);check(enemies(a,c));b.tile=entries[0]
        c.damageMap.add(a,10)
        death(c)
        check(points[0]==1 && members[c]?.deaths==1 && members[a]?.kills==1)
        a.tile=entries[0];c.tile=entries[1]
        a.inventory.add(1511,4)
        a.inventory.add(2347)
        transfer(a,0,0,2)
        transfer(c,1,0,3)
        check(stores[0][0]==4 && !c.inventory.contains(1511))
        transfer(b,0,0,4)
        check(stores[0][0]==0 && b.inventory.getItemCount(1511)==4)
        read(a,1,false)
        check(members[a]?.inspecting===b && a.isInterfaceVisible(275))
        action(a)
        check(members[a]?.gear==true)
        close(a)
        b.inventory.add(2347)
        b.getSkills().setBaseLevel(Skills.CONSTRUCTION,25)
        b.openInterface(629,43,399,1)
        switchPage(b)
        for(i in 0..5){read(b,i,true);check(members[b]?.journal==names.size+i);close(b)}
        switchPage(b)
        read(b,0,true)
        start(b,0,1)
        start(b,1,1)
        check(bases[0][1].finish==0)
        check(bases[0][0].finish>0 && b.inventory.getItemCount(1511)==2 && bases[1][0].finish==0)
        println("Arena audit passed: roster, inspection, K/D, spawn safety, bank isolation, journal and build reservation")
    }

    private fun allies(side:Int)=roster.filterValues{it==side}.keys.toList()
    fun close(p:Player){
        if(p.isInterfaceVisible(275))p.closeInterface(275)
        members[p]?.apply{journal=null;inspecting=null}
    }
    fun switchPage(p:Player){
        val m=members[p]?:return
        close(p)
        m.facilities=!m.facilities
        refresh(p)
    }
    fun read(p:Player,row:Int,station:Boolean){
        val side=roster[p]?:return
        val m=members[p]?:return
        close(p)
        if(station)m.journal=row+(if(m.facilities)names.size else 0) else m.inspecting=allies(side).getOrNull(row)?:return
        m.gear=false
        p.openInterface(275,InterfaceDestination.MAIN_SCREEN)
        invalidate(p,275)
        refresh(p)
    }
    fun action(p:Player){
        val m=members[p]?:return
        if(!p.isInterfaceVisible(275))return
        m.journal?.let{
            val side=roster[p]?:return
            if(it>=names.size){
                close(p)
                if(home(p,side))Estate.guide(p,side,it-names.size)
                return
            }
            val s=bases[side][it]
            if(s.level==3||s.finish!=0)close(p) else if(s.level==0)selectLot(p,it) else start(p,it)
        } ?: run {m.gear=!m.gear}
        refresh(p)
    }
    fun invalidate(p:Player,group:Int){members[p]?.text?.keys?.removeIf{it ushr 16==group}}
    fun refresh(p:Player){
        val m=members[p]?:return
        val side=roster[p]?:return
        val now=p.world.currentCycle
        val team=allies(side)
        fun text(g:Int,id:Int,value:String){
            val key=(g shl 16)+id
            if(m.text.put(key,value)!=value)p.setComponentText(g,id,value)
        }
        text(162,567,if(!p.teamChat)"<col=80ff92>All</col>" else "All")
        text(162,568,if(p.teamChat)"<col=80ff92>Team</col>" else "Team")
        text(162,569,"K/D  ${m.kills} / ${m.deaths}")
        text(162,570,"Defences  ${Fort.count(side)} / ${Fort.pads(side).size}")
        text(162,571,Prayers.indicator(p))
        fun status(s:Station)=if(s.finish!=0)"<col=ffd54d>${seconds(s.finish-now)}s</col>" else if(s.level==3)"<col=8ed681>Max</col>" else if(s.level==0)"Build" else "Ready"
        if(p.isInterfaceVisible(712)){
            listOf(teams[side]+"  /  "+m.kit,"Combat level  ${p.combatLevel}","Kills  ${m.kills}     Deaths  ${m.deaths}",
                "Resources gathered  ${m.gathered}","Projects built  ${m.builds}","Team size  ${team.size}/5",
                "Saradomin  ${points[0]}","Zamorak  ${points[1]}").forEachIndexed{i,v->text(712,20+i,v)}
            text(712,30,"Team scores count player kills")
        }
        if(p.isInterfaceVisible(399)){
            bases[side].forEachIndexed{i,s->text(399,20+i,if(m.facilities)Estate.row(p,side,i) else "${names[i]}   Lv ${s.level}   ${status(s)}")}
            text(399,26,if(m.facilities)"<col=8ed681>Back to workshops</col>" else "<col=8ed681>Castle facilities</col>")
            text(399,30,"Select a station to read its journal")
        }
        if(p.isInterfaceVisible(429)){
            for(i in 0..4){
                val ally=team.getOrNull(i)
                text(429,20+i,if(ally==null)"<col=9b907c>Open slot</col>" else "${ally.username}  <col=91d48a>${members[ally]?.kit}</col>")
            }
            text(429,30,"${teams[side]}   ${team.size}/5   -   Inspect a player")
        }
        if(p.isInterfaceVisible(707)){
            items.forEachIndexed{i,id->text(707,20+i,"${getItem(id).name}    <col=ffffff>${stores[side][i]}</col>")}
            text(707,30,"${capacity(side)} per item   -   Transfer at home")
        }
        if(!p.isInterfaceVisible(275)){m.inspecting=null;m.journal=null;return}
        fun line(id:Int,value:String)=text(275,id,value)
        m.journal?.let{i->
            if(i>=names.size){Estate.journal(p,side,i-names.size,::line);return}
            val s=bases[side][i]
            line(6,names[i]+"  -  ${teams[side]}")
            line(8,"Level ${s.level} of 3     ${status(s)}")
            line(9,bonuses[i])
            line(10,when{
                s.finish!=0->"Your team is building level ${s.level+1}.<br>You can leave the courtyard while work continues."
                s.level==3->"This station is fully upgraded."
                else->Construction.station[s.level].let{cost->
                    "Level ${cost.level} Construction   /   Hammer   /   ${seconds(cost.ticks)} seconds<br>"+
                    cost.materials+"<br>Bring these supplies to your courtyard."
                }
            })
            line(13,if(s.finish!=0||s.level==3)"Close" else if(s.level==0)"Choose plot" else "Upgrade to level ${s.level+1}")
        }
        m.inspecting?.let{ally->
            val a=members[ally]
            if(a==null||roster[ally]!=side){close(p);return}
            val skills=ally.getSkills()
            line(6,"${ally.username}   /   ${a.kit}")
            line(8,"Combat ${ally.combatLevel}    HP ${skills.getCurrentLevel(Skills.HITPOINTS)}/${skills.getBaseLevel(Skills.HITPOINTS)}    Kills ${a.kills}    Deaths ${a.deaths}")
            line(9,listOf("Attack","Defence","Strength","Hitpoints","Ranged","Prayer","Magic","Cooking","Woodcutting","Fletching",
                "Fishing","Firemaking","Crafting","Smithing","Mining","Herblore","Agility","Thieving","Slayer","Farming","Runecraft","Hunter","Construction")
                .mapIndexed{i,k->"$k ${skills.getBaseLevel(i)}"}.chunked(5).joinToString("<br>"){it.joinToString("   ")})
            val list=(if(m.gear)ally.equipment else ally.inventory).filterNotNull().groupBy{it.id}.map{(id,stack)->
                val qty=stack.sumOf{it.amount}
                getItem(id).name+(if(qty>1)" x$qty" else "")
            }
            line(10,(if(m.gear)"<col=ff981f>Equipment</col>" else "<col=ff981f>Inventory</col>")+"<br>"+list.joinToString(", ").ifEmpty{"Empty"})
            line(13,if(m.gear)"View inventory" else "View equipment")
        }
    }
}
