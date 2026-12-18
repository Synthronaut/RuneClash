package org.alter.plugins.content.runeclash

import org.alter.api.EquipmentType.*
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.*
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.move.*
import org.alter.game.model.queue.TaskPriority
import org.alter.game.model.timer.TimerKey
import org.alter.game.plugin.*
import org.alter.plugins.content.interfaces.bank.openBank

/** Session-only draft. Alter's normal character data stays in its original save directory. */
class RuneClashMobaPlugin(r: PluginRepository, world: World, server: Server) : KotlinPlugin(r, world, server) {
    private val teams = Arena.teams
    private val entries = Arena.entries
    private val lobby = Tile(2399, 3088, 0)
    private val roster = Arena.roster
    private val monitor = TimerKey()
    private val drafting = mutableSetOf<Player>()
    private data class Kit(val name:String, val skills:List<Int>, val worn:List<Item>, val bag:List<Item>)
    private val kits by lazy {
        fun items(s:String)=s.split(",").map{ val parts=it.split("x");Item(parts[0].toInt(),parts.getOrNull(1)?.toInt()?:1) }
        java.io.File("../../rsprox/kits.txt").readLines().filter(String::isNotBlank).map{line->
            val f=line.split("|")
            Kit(f[1],f[3].split(",").map{Skills::class.java.getField(it.uppercase()).getInt(null)},items(f[4]),items(f[5]))
        }
    }

    private fun issue(p:Player,side:Int,kit:Kit){
        val blue=side==0
        val outfit=kit.worn+listOf(Item(if(blue)1021 else 1007),Item(if(blue)2932 else 2912),Item(if(blue)630 else 2904))
        for(i in 0 until p.getSkills().maxSkills){
            val level=when(i){
                kit.skills.first()->25
                in kit.skills->15
                Skills.HITPOINTS->10
                Skills.ATTACK,Skills.STRENGTH->if(kit.skills.first() in listOf(Skills.MAGIC,Skills.RANGED))1 else 10
                Skills.DEFENCE->if(kit.name=="Range Tank")20 else 10
                Skills.RANGED->if(kit.worn.first().id in 800..869)10 else 1
                else->1
            }
            p.getSkills().setBaseLevel(i,level)
        }
        if(kit.name=="Range Tank")p.getSkills().setBaseLevel(Skills.DEFENCE,20)
        for(item in outfit){
            val slot=item.getDef().equipSlot
            check(slot>=0 && p.equipment[slot]==null){"Bad slot $slot in ${kit.name} for ${item.id}"}
            p.equipment[slot]=Item(item)
        }
        kit.bag.forEach{check(p.inventory.add(it.id,it.amount).completed==it.amount)}
        for(id in listOf(590,1351,1265,2347,303,946))if(!p.inventory.contains(id) && !p.equipment.contains(id) &&
            !(id==1351&&p.inventory.contains(1353)) && !(id==1265&&p.inventory.contains(1269)))check(p.inventory.add(id).completed==1)
        check(p.inventory.add(333,4).completed==4)
        p.runEnergy=10000.0
        p.setVarp(org.alter.api.cfg.Varp.RUN_MODE_VARP,1)
    }
    private fun bot(p:Player,side:Int,index:Int){
        issue(p,side,kits[index]);Arena.join(p,side,kits[index].name)
    }
    private fun enter(p:Player,side:Int,index:Int){
        val mode=(p as? org.alter.game.model.entity.Client)?.draftMode?:0
        Siege.configure(mode,side)
        val kit=kits[index]
        issue(p,side,kit)
        p.calculateAndSetCombatLevel()
        p.sendCombatLevelText()
        p.sendWeaponComponentInformation()
        p.sendRunEnergy(10000)
        Arena.join(p,side,kit.name)
        p.moveTo(entry(p,side))
        p.message("RuneClash: ${teams[side]} / ${kit.name}. Run is on.")
        p.message("Death drops unprotected gear and supplies. Tools stay. Use ::risk to inspect.")
        p.message("Settlement > Castle facilities shows recipes, timers and walking directions.")
        p.message(if(side==0)"South gallery: box and larder. East garden: pool and herbs." else "North gallery: box and larder. West garden: pool and herbs.")
        Practice.fill(world,mode,side,::bot)
        if(Siege.defence){
            p.message("Invasion! The first wave arrives in 90 seconds. Ring the bell in the far corner to start early.")
            p.message("Build outside the gates. Right-click a defence to upgrade it. Defeat bosses every fifth wave.")
        }else{
        p.message("Destroy the enemy core. Right-click Attack. Escort a vanguard to stop retaliation.")
        p.message("Win hunts or kill bosses for reinforcements. A lit beacon empowers the next wave.")
        }
        p.message(if(side==0)"Fish northeast of the north gate, or southwest of the west gate." else "Fish southwest of the south gate, or northeast of the east gate.")
        println("RuneClash entered ${teams[side]} / ${kit.name} at ${p.tile.x},${p.tile.z}")
    }
    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            var party:ColonyParty?=null
            onLogin {
                if(player is org.alter.game.model.entity.Client){
                    party=ColonyParty(player)
                    player.timers[monitor]=1
                }
            }
            onTimer(monitor){
                party?.tick()
                player.timers[monitor]=1
            }
            onLogout {
                if(player is org.alter.game.model.entity.Client){
                    party?.close()
                    party=null
                }
            }
        } else if (java.lang.Boolean.getBoolean("runeclash")) {
            require(kits.size==24 && kits.all{it.skills.distinct().size==5})
            onWorldInit {
                if(java.lang.Boolean.getBoolean("runeclash.audit") && Integer.getInteger("runeclash.sim",0)>0) world.queue{
                    wait(1)
                    val mode=Integer.getInteger("runeclash.sim",0)
                    if(mode==6){
                        // Two runners at full speed on the two lane paths. A third
                        // tests the shortest path after the first pair has finished.
                        for(lane in 0..2){
                            val path=if(lane==2)Siege.shortcut else Siege.route(lane,0)
                            val p=Practice.spawn(world,0,0,1,::bot)
                            p.getSkills().setBaseLevel(Skills.HITPOINTS,90)
                            p.getSkills().setBaseLevel(Skills.DEFENCE,90)
                            p.moveTo(path.first());wait(2)
                            val before=Practice.deaths
                            var reached=0
                            for(i in 0..195){
                                if(p.isDead() || Practice.deaths!=before)break
                                val k=(reached..minOf(path.lastIndex,reached+5)).minBy{path[it].getDistance(p.tile)}
                                reached=k
                                if(k>=path.lastIndex-4)break
                                p.resetInteractions()
                                p.walkRoute(java.util.ArrayDeque(path.subList(k+1,minOf(path.size,k+4))),org.alter.game.model.move.MovementQueue.StepType.FORCED_RUN)
                                wait(1)
                            }
                            val died=Practice.deaths!=before || p.isDead()
                            println("Runner result: path $lane, $reached/${path.lastIndex} tiles, hp ${p.getCurrentHp()}, died $died")
                            check(reached>=30 && died)
                            Practice.clear()
                            wait(8)
                        }
                        println("Practice cleanup passed.")
                        return@queue
                    }
                    if(mode==5){
                        MechanicsAudit.run(world,kits.size,::bot)
                        println("Practice cleanup passed.")
                        return@queue
                    }
                    val side=if(mode==1)0 else 1
                    Siege.configure(mode,side)
                    Practice.spawn(world,side,side*5+4,2,::bot)
                    Practice.fill(world,mode,side,::bot)
                    check(Practice.size()==if(mode==1)10 else if(mode>=3)5 else 1)
                    println("Practice started: ${Practice.size()} server players")
                    repeat(4){wait(170);println("Party "+Practice.report())}
                    println("Simulation result: mode $mode players ${Practice.size()} deaths ${Practice.deaths} meals ${Practice.meals} switches ${Practice.switches} prayers ${Practice.prayers} PvP ${Practice.clashes} forts ${Practice.builds} peak raiders ${Siege.peak} HUD ${Siege.hud(side)}")
                    check(if(mode==1)Practice.clashes>0 else Siege.hud(side).split("|")[9].toInt()>=2)
                    if(mode==4)check(Siege.peak in 20..Invasion.LIMIT)
                    if(mode!=2)check(Practice.builds>0)
                    Practice.clear()
                    check(Arena.roster.isEmpty() && Practice.size()==0)
                    println("Practice cleanup passed.")
                }
                if(java.lang.Boolean.getBoolean("runeclash.audit")){
                    for(side in 0..1)for(kit in kits){
                        val t=Player(world)
                        issue(t,side,kit)
                        check(t.isRunning() && listOf(WEAPON,BOOTS,GLOVES,CAPE,AMULET,RING).all{t.equipment[it.id]!=null})
                    }
                    println("Draft audit passed: 48 loadouts, tools, team equipment and run mode.")
                }
            }
            val book=org.alter.plugins.content.magic.MagicSpells
            if(!book.isLoaded())book.loadSpellRequirements(world)
            for(button in listOf(21,44))onSpellOnItem(218,button,149,0){
                Dismantle.cast(player,player.attr[org.alter.game.model.attr.INTERACTING_ITEM_SLOT]!!,button==44)
            }
            val recallButtons=setOf(5,6,7,103,104,148)
            for(button in (book.teleports()+recallButtons).distinct())onButton(218,button){
                if(button in recallButtons)Engagement.recall(player)
                else player.message("This route is closed. Use Fort Recall to return to your settlement.")
            }
            onCommand("recall",description="Recall to your guild chest"){Engagement.recall(player)}
            onCommand("map",description="Toggle the arena map"){Intel.toggle(player)}
            onLogin {
                val p = player
                (p as? org.alter.game.model.entity.Client)?.logPackets = false
                p.setVarbit(4608,1)
                p.timers[monitor] = 1
                val client=p as? org.alter.game.model.entity.Client
                if(client!=null && client.draftSide in teams.indices && client.draftKit in kits.indices &&
                    roster.values.count{it==client.draftSide}<5)enter(p,client.draftSide,client.draftKit)
                else {p.moveTo(lobby);draft(p)}
            }
            onLogout { if(player is org.alter.game.model.entity.Client)Practice.clear();Arena.leave(player); drafting.remove(player) }
            onPlayerPreDeath { Practice.died(player);Arena.death(player) }
            onPlayerDeath { roster[player]?.let{player.moveTo(entry(player,it))} }
            for(i in 0..4){
                onButton(399,20+i){ Arena.read(player,i,true) }
                onButton(429,20+i){ Arena.read(player,i,false) }
            }
            onButton(399,25){Arena.read(player,5,true)}
            onButton(399,26){Arena.switchPage(player)}
            for(i in 0..8)onButton(707,20+i){ Arena.bank(player,i) }
            onButton(162,567){player.teamChat=false; Arena.refresh(player)}
            onButton(162,568){player.teamChat=true; Arena.refresh(player)}
            onButton(275,7){ Arena.close(player) }
            onButton(275,13){ Arena.action(player) }
            for(g in listOf(429,707))onInterfaceOpen(g){ Arena.invalidate(player,g) }
            onTimer(monitor) {
                val p = player
                p.timers[monitor] = 1
                val side = roster[p]
                if(side!=null) { Engagement.tick(p); Fort.vision(p,side);Intel.send(p,side); if(world.currentCycle%2==0)Arena.refresh(p) }
                if (side == null) {
                    if (p.tile != lobby) p.moveTo(lobby)
                    if (p !in drafting) draft(p)
                } else if (!ArenaBounds.allows(p.tile)) {
                    p.moveTo(entry(p, side))
                }
            }
            onCommand("risk",description="Check your items at risk") { Arena.risk(player) }
            onCommand("lobby",description="New draft") { player.message("Reopen RuneClash to start a fresh local session.") }
            onCommand("supplies", description = "Open your bank at your Castle Wars spawn") {
                val side = roster[player]
                if (side != null && player.tile.isWithinRadius(entries[side], 8)) player.openBank()
                else player.message("Return to your team's spawn to bank.")
            }
        }
    }

    private fun entry(p:Player, side:Int):Tile {
        val base = entries[side]
        for (radius in 0..5) for (dx in -radius..radius) for (dz in -radius..radius) {
            val tile = Tile(base.x + dx, base.z + dz, 0)
            if (ArenaBounds.allows(tile) && roster.keys.none { it !== p && it.tile == tile } &&
                listOf(Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST).count { world.canTraverse(tile,it,p) && world.canTraverse(tile.step(it),Direction.between(tile.step(it),tile),p) } >= 3) return tile
        }
        return base
    }

    // Fallback for a full side or a standalone development client.
    private fun draft(p:Player){
        if(!drafting.add(p))return
        p.queue(TaskPriority.STRONG){
            try{
                wait(2)
                while(p !in roster){
                    val side=options(p,*teams.toTypedArray(),title="Choose team")-1
                    if(side !in teams.indices||roster.values.count{it==side}>=5)continue
                    val i=(p as? org.alter.game.model.entity.Client)?.draftKit?:0
                    enter(p,side,i.coerceIn(kits.indices))
                }
            }finally{drafting.remove(p)}
        }
    }
}

