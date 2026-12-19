package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager
import org.alter.api.CommonClientScripts
import org.alter.api.GameframeTab
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.cfg.Sound
import org.alter.api.cfg.Varbit
import org.alter.api.cfg.Varp
import org.alter.api.ext.*
import org.alter.game.model.Tile
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.move.*
import org.alter.plugins.content.interfaces.equipstats.EquipmentStats
import org.alter.plugins.content.interfaces.worldmap.WorldMap
import org.alter.plugins.content.mechanics.prayer.Prayers
import java.nio.file.*
import java.util.UUID

/** One local campaign. Only the observer has a socket.
 * All orders and route mutations run on the Alter tick, never the UI thread. */
internal class ColonyParty(private val observer:Player) {
    private val world=observer.world
    private val folder=Paths.get("../../rsprox/colony")
    private val session=UUID.randomUUID().toString()
    private var sequence=0L
    private var campaignTicks=0L
    private val clock=ColonyClock()
    private val weather=ColonyWeather()
    private val monsterBuffs=ColonyMonsterBuffs(clock,weather)
    private val focus get()=roster.focus
    private var detached:Tile?=null
    private var paused=false
    private var status="Ready"
    private var nextStatus=""
    private val registry=ColonyRegistry(world)
    private val nav=ColonyNavigation(world)
    private val wood=ColonyWoodcutting(world,registry,nav)
    private val log=ColonyLog(observer)
    private val examine=ColonyExamine(world,clock,monsterBuffs)
    private lateinit var commands: ColonyCommands
    private val saveDir:Path?
    private val worldName:String
    private val roster=ColonyRoster(world,nav)
    private val party get()=roster.members
    private val recruitment=ColonyRecruitment(roster)
    private val settlement=ColonySettlement(world,roster,registry,nav,wood).also{wood.settlement=it}
    private val travel=ColonyHomeTravel(settlement,roster,wood)
    private val persistence=ColonyWorldPersistence(world)
    private val saves=ColonySave(world,roster,clock,weather,registry,wood,recruitment,settlement,travel,persistence)
    private fun busy(m:ColonyRoster.Member)=settlement.busy(m.profile.id)||travel.busy(m.profile.id)
    private fun cancel(m:ColonyRoster.Member){settlement.interrupt(m);travel.interrupt(m)}
    private var loadFailed=false
    private val qa=System.getenv("COLONY_TEST")=="1"
    private fun startRoster(file:Path?):Boolean{
        if(file!=null && Files.exists(file)){
            campaignTicks=saves.read(file)
            return true
        }
        val mode=if(qa)System.getenv("COLONY_CHECK").orEmpty() else "founder"
        val start=when(mode){
            "founder","founder2","recruit","recruit2","invalid","solo" -> listOf(FounderFactory.create(saveDir))
            "equal" -> FounderFactory.fixture(2).let { (a,b) ->
                // QA only. Identical Hitpoints must not hide a stale backpack after a switch.
                listOf(a,b.copy(xp=b.xp+(3 to a.xp.getValue(3))))
            }
            "four" -> FounderFactory.fixture(4)
            "ten" -> FounderFactory.fixture(10)
            else -> FounderFactory.fixture(3)
        }
        start.forEach{roster.spawn(it)}
        return false
    }
    private val syncedVarps=listOf(
        43,83,84,172,173,300,301,
        CacheManager.getVarbit(Varbit.USING_QUICK_PRAYERS).varp,
        CacheManager.getVarbit(Varbit.WEAPON_TYPE_VARBIT).varp,
        CacheManager.getVarbit(5314).varp,
        CacheManager.getVarbit(Prayers.RIGOUR_UNLOCK_VARBIT).varp,
        CacheManager.getVarbit(Prayers.AUGURY_UNLOCK_VARBIT).varp,
        CacheManager.getVarbit(Prayers.PRESERVE_UNLOCK_VARBIT).varp,
        CacheManager.getVarbit(3909).varp,
        CacheManager.getVarbit(org.alter.plugins.content.combat.Combat.SELECTED_AUTOCAST_VARBIT).varp,
        CacheManager.getVarbit(org.alter.plugins.content.combat.Combat.DEFENSIVE_MAGIC_CAST_VARBIT).varp
    ).distinct()
    private fun syncSelected(){
        val s=roster.current.p
        observer.controlledSurvivor=s
        observer.sendRunEnergy(s.runEnergy.toInt())
        observer.setVarbit(Varbit.COMBAT_LEVEL_VARBIT,s.combatLevel)
        observer.runClientScript(CommonClientScripts.COMABT_LEVEL_SUMMARY,46661634,46661635,s.combatLevel)
        s.sendWeaponComponentInformation()
        syncedVarps.forEach{s.syncVarp(it)}
        s.pendingSelectionSyncId = roster.focus.toInt()
        ColonySkillGuides.refreshIfOpen(observer, s)
    }
    private fun applyBaseTether(enabled: Boolean, announce: Boolean) {
        wood.baseTether = enabled
        observer.setVarbit(Varbit.PK_PREVENT_SKULL, if (enabled) 1 else 0)
        status = if (enabled) "Base tether ON" else "Base tether OFF"
        if (announce) {
            log.colony(
                if (enabled) "Base tether <col=7ce88c>ON</col> - autonomous survivors locked to settlement (+2 tile buffer)."
                else "Base tether <col=ffd382>OFF</col> - autonomous survivors may roam beyond base."
            )
        }
        if (enabled) enforceBaseTether()
    }
    private fun enforceBaseTether() {
        if (!wood.baseTether || paused) return
        for (m in party) {
            if (busy(m) || m.manual || m.p.getCurrentHp() <= 0) continue
            val g = m.goal
            if (g != null && !wood.inside(g)) {
                m.halt("Base tether")
            }
            if (!wood.inside(m.p.tile) && m.goal == null && wood.task(m.p) == null && !m.p.hasMoveDestination()) {
                nav.path(m.p.tile, settlement.pad?:wood.store)?.let { route ->
                    nav.walk(m.p, route)
                    m.activity = "To base"
                }
            }
        }
    }
    init {
        val activeFile = folder.resolve("active-world.txt")
        var resolvedDir: Path? = null
        var resolvedName = "Survival"
        if (Files.isRegularFile(activeFile)) {
            val lines = runCatching { Files.readAllLines(activeFile) }.getOrNull().orEmpty()
            val wid = lines.getOrNull(0)?.trim().orEmpty()
            if (wid.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
                resolvedDir = folder.resolve("saves").resolve(wid)
                resolvedName = lines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } ?: wid
            }
        }
        saveDir = resolvedDir
        worldName = resolvedName
        observer.setVarbit(Varbit.SIDESTONES_ARRAGEMENT_VARBIT, 0)
        observer.setVarbit(Varbit.TRANSPARENT_CHATBOX, 1)
        observer.setVarbit(Varbit.TRANSPARENT_SIDE_PANEL, 1)
        observer.setVarbit(Varbit.CLICK_THROUGH_TRANSPARENT_CHATBOX, 0)
        observer.setVarbit(Varbit.CHATBOX_UNLOCKED, 1)
        observer.setVarbit(Varbit.SHOW_WIKI_ENTITY_LOOKUP, 1)
        observer.setVarbit(Varbit.DISABLE_XP_TILL_LEVEL_VARBIT, 0)
        ColonySkillGuides.survivorMetaProvider = { p ->
            party.firstOrNull { it.p === p }?.profile?.let {
                ColonySkillGuides.SurvivorSkillMeta(it.affinity, it.focuses)
            }
        }
        ColonySkillGuides.viewerResolver = { observer }
        if (observer.interfaces.displayMode != DisplayMode.RESIZABLE_NORMAL) {
            observer.toggleDisplayInterface(DisplayMode.RESIZABLE_NORMAL)
        }
        observer.focusTab(GameframeTab.INVENTORY)
        world.colonyCampaignTicks = { campaignTicks }
        world.colonyInClaimedBase = { t -> settlement.contains(t) || settlement.site.occupied(t) }
        world.colonyDepleteObject = { obj, replId, permIfClaim -> persistence.depleteObject(obj, replId, permIfClaim, campaignTicks) }
        world.colonyDepleteNpc = { npc -> persistence.depleteFishingSpot(npc, campaignTicks) }
        world.colonyStaticItemPickedUp = { gi -> persistence.scheduleStaticRespawn(gi, campaignTicks) }
        val saveFile = saveDir?.resolve("world.dat")
        val loaded=try{startRoster(saveFile)} catch(e:Exception){
            loadFailed=true
            roster.close()
            status="Load failed. Save protected."
            log.warn(status)
            println("Colony load refused: ${e.message}")
            false
        }
        party.forEach{registry.observe(it.p)}
        registry.onDiscover = { kind, tile -> log.discovery("<col=7ce88c>$kind</col> charted at (${tile.x}, ${tile.z}).") }
        registry.announceDiscoveries = true
        wood.onDeliver = { worker, res, added, stock, target ->
            val hitTarget = if (stock >= target) " <col=ffe680>(Target met!)</col>" else ""
            log.colony("<col=ffd382>$worker</col> delivered $added $res ($stock/$target).$hitTarget")
        }
        commands = ColonyCommands(
            world = world,
            clock = clock,
            weather = weather,
            log = log,
            examine = examine,
            rosterProvider = {
                party.map { m ->
                    val s = m.p
                    ColonyCommands.RosterEntry(
                        name = s.username,
                        hp = s.getCurrentHp(),
                        maxHp = s.getMaxHp(),
                        task = wood.task(s) ?: m.activity,
                        manual = m.manual,
                        x = s.tile.x,
                        z = s.tile.z,
                        weapon = s.equipment[3]?.getName() ?: "Unarmed",
                    )
                }
            },
            isPaused = { paused },
            onTogglePause = {
                paused = !paused
                world.colonyPaused = paused
                if (!paused) {
                    party.forEach { it.start() }
                    wood.resume()
                }
                status = if (paused) "Paused" else "Resumed"
                log.colony(if (paused) "Game paused." else "Game resumed.")
            },
            onSave = {
                if (saveDir == null) {
                    status = "Temporary session"
                    log.warn("Temporary QA session - no world save directory bound.")
                } else if(saveWorld(true)){
                    status = "World saved"
                    log.colony("Saved world <col=ffd382>$worldName</col>.")
                }
            },
            onHealAll = {
                party.forEach {
                    it.p.setCurrentHp(it.p.getMaxHp())
                    it.lowHpWarned = false
                }
                party.size
            },
            onWeatherChanged = { status = weather.summary() },
            onGiveScroll = { scrollId ->
                if (party.isEmpty()) {
                    false
                } else {
                    val survivor = roster.current.p
                    val added = survivor.inventory.add(scrollId, 1).hasSucceeded()
                    if (added) {
                        val label = PrayerScrollsPlugin.byItemId(scrollId)?.label ?: "Prayer scroll"
                        log.colony("Granted <col=ffd382>$label</col> scroll to <col=7ce88c>${survivor.username}</col>.")
                    }
                    added
                }
            },
            onGiveItem = { itemId, qty ->
                if (party.isEmpty()) {
                    false
                } else {
                    val survivor = roster.current.p
                    val tx = runCatching { survivor.inventory.add(itemId, qty) }.getOrNull()
                    if (tx != null && tx.hasSucceeded()) {
                        val itemName = runCatching { CacheManager.getItem(itemId).name }.getOrDefault("Item #$itemId")
                        log.colony("Granted ${qty}x <col=ffd382>$itemName</col> to <col=7ce88c>${survivor.username}</col>.")
                        true
                    } else {
                        false
                    }
                }
            },
            onTestDrop = { npcId ->
                if (party.isEmpty()) {
                    0
                } else {
                    val tables = world.plugins.npcCombatDefs[npcId]?.LootTables
                    if (tables.isNullOrEmpty()) {
                        0
                    } else {
                        val survivor = roster.current.p
                        val sourceName = runCatching { CacheManager.getNpc(npcId).name }.getOrDefault("NPC #$npcId")
                        ColonyLootPlugin.spawnDrops(world, tables, survivor.tile, survivor, observer, sourceName)
                    }
                }
            },
            onTestHit = { dmg, src ->
                if (party.isEmpty()) {
                    false
                } else {
                    val s = roster.current.p
                    if (src != null) s.lastDamageCause = "Slain by $src"
                    s.hit(damage = dmg, type = org.alter.api.HitType.HIT)
                    true
                }
            },
            onTestPoison = { initialDmg ->
                if (party.isEmpty()) {
                    false
                } else {
                    val s = roster.current.p
                    org.alter.plugins.content.mechanics.poison.Poison.poison(s, initialDmg)
                    s.hit(damage = initialDmg, type = org.alter.api.HitType.POISON)
                    true
                }
            },
            onAdvanceDays = { n ->
                travel.skipCalendar(n.toLong() * ColonyClock.TICKS_PER_DAY)
                campaignTicks += n.toLong() * ColonyClock.TICKS_PER_DAY
                persistence.tick(campaignTicks)
            },
            onHandoff = { targetName, slot1Based, qty ->
                val from = roster.current.p
                val to = party.firstOrNull { it.p.username.equals(targetName, ignoreCase = true) }?.p
                if (to == null) {
                    log.warn("No survivor named '$targetName'.")
                } else {
                    when (val res = ColonyHandoff.give(from, to, slot1Based - 1, qty)) {
                        is ColonyHandoff.Result.Success -> log.colony(res.message)
                        is ColonyHandoff.Result.Failure -> log.warn(res.reason)
                    }
                }
            },
            onSwap = { targetName, mySlot1Based, theirSlot1Based ->
                val from = roster.current.p
                val to = party.firstOrNull { it.p.username.equals(targetName, ignoreCase = true) }?.p
                if (to == null) {
                    log.warn("No survivor named '$targetName'.")
                } else {
                    when (val res = ColonyHandoff.swap(from, mySlot1Based - 1, to, theirSlot1Based - 1)) {
                        is ColonyHandoff.Result.Success -> log.colony(res.message)
                        is ColonyHandoff.Result.Failure -> log.warn(res.reason)
                    }
                }
            },
            onSlayer = { subcmd ->
                val s = roster.current.p
                when (subcmd) {
                    null, "status" -> {
                        val task = ColonySkillGuides.getSlayerTask(s)
                        val streak = s.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] ?: 0
                        val pts = s.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] ?: 0
                        if (task == null) {
                            log.colony("<col=ffd382>${s.username}</col> has no Slayer task (Streak: $streak, Points: $pts). Use <col=ffd382>/slayer task</col>.")
                        } else {
                            log.colony("<col=ffd382>${s.username}</col> Slayer task: <col=7ce88c>${task.remaining}/${task.total} ${task.monster}</col> (${task.location}) | Streak: $streak | Points: $pts.")
                        }
                    }
                    "task", "new", "assign" -> {
                        val existing = ColonySkillGuides.getSlayerTask(s)
                        if (existing != null) {
                            log.warn("${s.username} already has a task: ${existing.remaining}/${existing.total} ${existing.monster}.")
                        } else {
                            val task = ColonySlayer.assignTask(s)
                            log.colony("<col=ffd382>${s.username}</col> assigned Slayer task: <col=7ce88c>${task.total} ${task.monster}</col> (${task.location}).")
                        }
                    }
                    "cancel", "skip" -> {
                        log.colony(ColonySlayer.cancelTask(s))
                    }
                    else -> log.warn("Usage: /slayer [status|task|cancel]")
                }
            },
        )
        observer.setVarbit(Varbit.PK_PREVENT_SKULL, if (wood.baseTether) 1 else 0)
        world.colonyExamine = { p, id, type -> examine.handle(p, id, type) }
        world.colonyReturn = { p,entry -> travel.start(p,entry,campaignTicks) }
        world.colonyItemOnSurvivor = { actor, target, slot, objId ->
            val validActor = party.any { it.p === actor }
            val validTarget = party.any { it.p === target }
            if (!validActor || !validTarget) {
                false
            } else if (slot !in 0 until actor.inventory.capacity || actor.inventory[slot]?.id != objId) {
                log.warn("Item moved before handoff.")
                false
            } else {
                when (val res = ColonyHandoff.give(actor, target, slot)) {
                    is ColonyHandoff.Result.Success -> {
                        log.colony(res.message)
                        true
                    }
                    is ColonyHandoff.Result.Failure -> {
                        log.warn(res.reason)
                        false
                    }
                }
            }
        }
        world.colonyPlayerAct = { p ->
            wood.interrupt(p)
            party.firstOrNull { it.p === p }?.let { m ->
                cancel(m)
                m.manual = true
                m.halt("Idle")
            }
        }
        world.colonyBaseTetherToggle = { _, enabled -> applyBaseTether(enabled, announce = true) }
        world.colonySaveAndQuit = {
            if (saveDir != null && !loadFailed) {
                if (saveWorld(true)) {
                    status = "World saved"
                    log.colony("Saved world <col=ffd382>$worldName</col>. Logging out...")
                }
            }
        }
        world.colonyGroundItemPickedUp = { picker, gi ->
            if (gi.item == 526) {
                val rec = roster.fallenRecords.values.firstOrNull {
                    !it.bonesRecovered && it.x == gi.tile.x && it.z == gi.tile.z && it.plane == gi.tile.height
                }
                if (rec != null) {
                    rec.visited = true
                    rec.bonesRecovered = true
                    val affinityName = Skills.getSkillName(world, rec.profile.affinity)
                    log.memorial(
                        "<col=7ce88c>${picker.username}</col> recovered <col=ffaaaa>${rec.profile.name}</col>'s bones! " +
                            "Tombstone Memorial ready to build (<col=ffe680>+${rec.memorialXp} $affinityName XP</col>)."
                    )
                }
            }
        }
        world.colonyCommand = { p, raw -> commands.execute(p, raw) }
        world.colonyChat = { _, text -> log.note(text); true }
        world.colonyNpcAttackMul = { npc, style ->
            val b = monsterBuffs.evaluate(npc.def.name, npc.def.combatLevel, npc.combatDef)
            var m = b.atkMultiplier
            if (style == 1 && b.rangedPenalty) m *= 0.90
            m
        }
        world.colonyNpcDamageMul = { npc, _ ->
            monsterBuffs.evaluate(npc.def.name, npc.def.combatLevel, npc.combatDef).dmgMultiplier
        }
        world.colonyNpcForceAggro = { npc ->
            monsterBuffs.evaluate(npc.def.name, npc.def.combatLevel, npc.combatDef).nocturnalAggro
        }
        if(party.isNotEmpty()){
            syncSelected()
            observer.moveTo(roster.current.p.tile)
            log.narrative(if (loaded) "Loaded world: $worldName (${clock.summary()})." else "Started world: $worldName (${clock.summary()}).")
            log.cmd("1-9 survivors, WASD camera, M world map, K hotkeys, F11 fullscreen, Enter to chat, <col=ffd382>/help</col> for commands.")
        }else if(!loadFailed)status="No survivors remain"
        if (saveDir != null && !loadFailed) saveWorld(false)
        publish()
    }
    private fun command(line:String) {
        val f=line.split(" ")
        if(f.size!=5)return
        val id=f[0].toLongOrNull()?:return
        val slot=f[2].toLongOrNull()?:return
        if(id<=sequence)return
        sequence=id
        val m=roster.find(slot)?:return
        val x=f[3].toIntOrNull()?:return
        val z=f[4].toIntOrNull()?:return
        if(qa && f[1]=="masonry" && System.getenv("COLONY_CHECK")=="masonry" && saveDir==null){
            status=try{ColonyConstructionCheck.run(settlement,roster,travel)}
            catch(ex:Exception){ex.printStackTrace(); "Masonry failed "+ex.message}
            println(status)
            return
        }
        if(f[1]=="build"){
            settlement.quote="-"
            world.planningSettlement=x==1
            if(x==0 && z==0)detached=null
            return
        }
        if(world.planningSettlement && f[1].startsWith("look:")){
            if(slot!=focus || x !in 1..16382 || z !in 1..16382)return
            settlement.quote=if(travel.busy(slot))"Already returning" else settlement.plan(m,f[1].split(':'),Tile(x,z,0))
            return
        }
        if(world.planningSettlement && f[1].startsWith("site:")){
            if(slot!=focus || x !in 1..16382 || z !in 1..16382)return
            status=if(travel.busy(slot))"Already returning" else settlement.plan(m,f[1].split(':'),Tile(x,z,0))
            log.colony(status)
            return
        }
        if(world.planningSettlement && f[1]!="pan")return
        if(f[1] in listOf("stop","walk","patrol","explore","auto"))cancel(m)
        when(f[1]){
            "review"->{status=recruitment.review(m);return}
            "invite"->{
                status=recruitment.accept(m,campaignTicks,log)
                if(saveDir!=null)saveWorld(false)
                return
            }
            "anywhere"->{wood.anywhere(x);status="All known sites";return}
            "prefer"->{wood.prefer(x);return}
            "logs","oak" -> {
                if(x !in 0..268435455 || z !in 0..268435455)return
                status=wood.area(if(f[1]=="logs")0 else 1,Tile(x/16384,x%16384,0),Tile(z/16384,z%16384,0))
                return
            }
            "target"->{wood.target(x,z);return}
            "take"->{status=wood.withdraw(x,m.p);return}
            "auto"->{
                m.manual=!m.manual
                m.selectedAuto=!m.manual
                wood.interrupt(m.p)
                m.halt("Idle")
                status=m.p.username+if(m.manual)" on hold" else " available"
                return
            }
            "map"->{
                val visible = observer.isInterfaceVisible(WorldMap.WORLD_MAP_INTERFACE_ID)
                if (!visible) {
                    observer.sendWorldMapTile()
                    observer.playSound(Sound.INTERFACE_SELECT1, 100)
                    observer.openInterface(interfaceId = WorldMap.WORLD_MAP_INTERFACE_ID, dest = InterfaceDestination.WORLD_MAP, fullscreen = false)
                    observer.setInterfaceEvents(interfaceId = WorldMap.WORLD_MAP_INTERFACE_ID, component = 21, range = 0..4, setting = InterfaceEvent.ClickOp1)
                    observer.timers[WorldMap.UPDATE_TIMER] = 1
                } else if (x == 0) {
                    observer.closeInterface(WorldMap.WORLD_MAP_INTERFACE_ID)
                    observer.openOverlayInterface(observer.interfaces.displayMode)
                    observer.attr.remove(WorldMap.LAST_TILE)
                    observer.timers.remove(WorldMap.UPDATE_TIMER)
                }
                return
            }
            "tab"->{
                GameframeTab.values().firstOrNull { it.id == x }?.let { observer.focusTab(it) }
                return
            }
            "save"->{
                if (saveDir == null) {
                    status = "Temporary session"
                    log.warn("Temporary session - open from Main Menu to save.")
                } else if(saveWorld(true)){
                    status = "World saved"
                    log.colony("Saved world <col=ffd382>$worldName</col>.")
                }
                return
            }
            "time"->{
                if (x == 0) clock.setMinute(z) else if (x == 1) {
                    clock.addDays(z)
                    travel.skipCalendar(z.toLong() * ColonyClock.TICKS_PER_DAY)
                    campaignTicks += z.toLong() * ColonyClock.TICKS_PER_DAY
                    persistence.tick(campaignTicks)
                }
                status = clock.summary()
                log.time(status)
                return
            }
            "tether"->{
                applyBaseTether(x != 0, announce = true)
                return
            }
        }
        if(x !in 0..16383||z !in 0..16383)return
        val dest=Tile(x,z,m.p.tile.height)
        when(f[1]){
            "focus"->{
                roster.select(slot)
                syncSelected()
                if (observer.interfaces.isVisible(EquipmentStats.EQUIPMENTSTATS_INTERFACE_ID)) {
                    EquipmentStats.sendBonuses(observer)
                }
                detached=null
                observer.cameraDetached=false
                status="Following "+m.p.username
            }
            "pan"->if(slot==focus && observer.tile.isWithinRadius(dest,40))detached=dest
            "stop"->{wood.interrupt(m.p);m.manual=true;m.halt("Idle");status=m.p.username+" stopped"}
            "pause"->{
                paused=!paused
                world.colonyPaused=paused
                if(!paused){
                    party.forEach{it.start()}
                    wood.resume()
                }
                status=if(paused)"Paused" else "Resumed"
            }
            "walk","patrol","explore"->{
                wood.interrupt(m.p)
                m.manual=true
                m.halt("Idle")
                if(dest==m.p.tile)return
                val path=if(f[1]=="explore")nav.path(m.p.tile,dest,near=2) else null
                if(f[1]=="explore" && path==null){m.halt("Blocked");status="No walking route";return}
                m.goal=if(path==null)dest else path.lastOrNull()?:return
                if(f[1]=="patrol")m.other=m.p.tile
                if(paused)m.activity="Queued"
                else if(path==null)m.start()
                else {nav.walk(m.p,path);m.activity="Moving"}
                status=m.p.username+" "+f[1]+" "+x+", "+z
            }
            else->return
        }
        if(f[1]!="pan")println("Colony order "+line+" / "+status)
    }
    private fun publish(){
        val safeStatus=status.replace("|","-")
        val data=listOf(session,sequence,focus,if(paused||world.planningSettlement)1 else 0,safeStatus).joinToString("|")+"|"+
            "roster2|"+party.joinToString(";"){m->
                val goal=wood.goal(m.p)?:m.goal
                listOf(m.profile.id,m.p.username,m.p.tile.x,m.p.tile.z,wood.task(m.p)?:m.activity,m.steps,m.legs,goal?.x?:0,goal?.z?:0,
                    m.p.getCurrentHp(),m.p.getMaxHp(),if(m.manual)1 else 0,m.profile.background,m.profile.affinity,m.profile.focuses[0],m.profile.focuses[1]).joinToString(",")
            }+"|"+recruitment.snapshot()+"|"+wood.snapshot()+"|"+wood.store.x+","+wood.store.z+"|"+registry.snapshot()+"|"+
            party.joinToString(";"){m->
                val s=m.p.getSkills()
                val weapon=(m.p.equipment[3]?.getName()?:"Unarmed").replace("|"," ").replace(","," ").replace(";"," ")
                listOf(m.profile.id,m.p.inventory.freeSlotCount,
                    s.getCurrentLevel(Skills.WOODCUTTING),s.getCurrentLevel(Skills.FISHING),
                    s.getCurrentLevel(Skills.COOKING),s.getCurrentLevel(Skills.MINING),
                    s.getCurrentLevel(Skills.SMITHING),s.getCurrentLevel(Skills.CONSTRUCTION),
                    s.getCurrentLevel(Skills.ATTACK),s.getCurrentLevel(Skills.STRENGTH),
                    s.getCurrentLevel(Skills.DEFENCE),s.getCurrentLevel(Skills.RANGED),
                    s.getCurrentLevel(Skills.MAGIC),s.getCurrentLevel(Skills.PRAYER),
                    weapon).joinToString(",")
            }+"|"+clock.snapshot()+"|"+weather.snapshot()+"|"+(if (wood.baseTether) "1" else "0")+"|"+settlement.snapshot()+
            "|fallen|"+roster.fallenRecords.values.joinToString(";") { rec ->
                val safeCause = rec.cause.replace("|", " ").replace(",", " ").replace(";", " ")
                val affinityName = Skills.getSkillName(world, rec.profile.affinity)
                listOf(
                    rec.profile.id, rec.profile.name, rec.x, rec.z, safeCause, affinityName,
                    rec.memorialXp, if (rec.visited) 1 else 0, if (rec.bonesRecovered) 1 else 0,
                    rec.diedDay, rec.diedTime,
                ).joinToString(",")
            }
        if(data==nextStatus)return
        val temp=folder.resolve("party.tmp")
        Files.writeString(temp,data)
        Files.move(temp,folder.resolve("party.txt"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
        nextStatus=data
    }
    private fun saveWorld(announce:Boolean):Boolean {
        val dir=saveDir?:return false
        if(loadFailed)return false
        return try{
            saves.write(dir,worldName,campaignTicks)
            if(announce)println("Colony saved world ${dir.fileName} ticks=$campaignTicks")
            true
        }catch(e:Exception){
            status="Save failed"
            log.warn("Save failed. Check server.log.")
            println("Colony save failed: ${e.message}")
            false
        }
    }

    fun tick(){
        if(loadFailed || party.isEmpty())return
        nav.beginTick()
        try{
            Files.newDirectoryStream(folder,session+"-*.order").use{stream->
                for(path in stream.toList().sorted().take(32)){
                    if(Files.size(path)<100)command(Files.readString(path))
                    Files.deleteIfExists(path)
                }
            }
        }catch(e:java.io.IOException){println("Colony inbox: "+e.message)}
        if(!paused && !world.planningSettlement){
            campaignTicks++
            val beforeDay = clock.totalDay()
            val beforeSeason = clock.season()
            val beforePhase = clock.phase()
            clock.advance()
            val afterDay = clock.totalDay()
            val afterSeason = clock.season()
            val afterPhase = clock.phase()
            val nextSeason = ColonyClock.SEASONS[(clock.seasonIndex() + 1) % ColonyClock.SEASONS.size]
            if (afterDay > beforeDay) {
                log.time("Dawn breaks - ${clock.summary()}.")
                if (afterSeason != beforeSeason) {
                    log.season("$afterSeason has arrived! ${ColonyClock.DAYS_PER_SEASON} days until $nextSeason.")
                } else if (clock.dayOfSeason() == ColonyClock.DAYS_PER_SEASON - 2) {
                    log.season("3 days remain in $afterSeason before $nextSeason arrives.")
                }
            } else if (afterPhase != beforePhase && (afterPhase == "Dusk" || afterPhase == "Night")) {
                if (afterPhase == "Night") log.warn("Night falls (${clock.timeText()}). Darkness descends - nocturnal monsters grow stronger!")
                else log.time("Dusk settles (${clock.timeText()}).")
            }
            val newWeather = weather.advance(afterSeason)
            if (newWeather != null) {
                if (newWeather == ColonyWeather.Type.STORM) {
                    log.warn("A fierce storm rolls in (${weather.etaText()}). Storm-attuned monsters grow stronger!")
                } else {
                    log.weather("Weather shifts to <col=ffd382>${newWeather.label}</col> (Next: ${weather.next.label} in ${weather.etaText()}).")
                }
            }
            persistence.tick(campaignTicks)
            party.forEach{
                it.update()
                registry.observe(it.p)
                val hp = it.p.getCurrentHp()
                val maxHp = it.p.getMaxHp()
                if (hp > 0 && hp * 10 <= maxHp * 3 && !it.lowHpWarned) {
                    it.lowHpWarned = true
                    log.warn("<col=ffd382>${it.p.username}</col> is critically wounded (<col=ff7a5c>$hp/$maxHp HP</col>)!")
                } else if (hp * 10 >= maxHp * 4) {
                    it.lowHpWarned = false
                }
            }
        }
        val previous=focus
        val deaths=party.filter{it.p.getCurrentHp()<=0}
        for(member in deaths){
            cancel(member)
            wood.interrupt(member.p)
            if(member.profile.id==focus)observer.controlledSurvivor=null
            val dTile = member.p.tile
            val cause = member.p.lastDamageCause
                ?: member.p.damageMap.getMostDamage()?.let { killer ->
                    when (killer) {
                        is org.alter.game.model.entity.Npc -> "Slain by ${killer.name}"
                        is Player -> "Slain by ${killer.username}"
                        else -> null
                    }
                }
                ?: "Succumbed to injuries"
            val affinityName = Skills.getSkillName(world, member.profile.affinity)
            val memorialXp = maxOf(25, (member.p.getSkills().getCurrentXp(member.profile.affinity) * 0.10).toInt())
            roster.fallenRecords[member.profile.id] = ColonyRoster.FallenRecord(
                profile = member.profile,
                x = dTile.x,
                z = dTile.z,
                plane = dTile.height,
                cause = cause,
                diedDay = clock.totalDay(),
                diedTime = clock.timeText(),
                diedSeason = clock.season(),
                diedYear = clock.year(),
                memorialXp = memorialXp,
            )
            for (bag in listOf(member.p.inventory, member.p.equipment)) {
                for (sl in 0 until bag.capacity) {
                    val dropped = bag[sl] ?: continue
                    val floor = org.alter.game.model.entity.GroundItem(dropped.id, dropped.amount, dTile, owner = null)
                    floor.timeUntilPublic = 0
                    floor.timeUntilDespawn = 30_000
                    floor.persistenceTier = 2
                    floor.expireCampaignTick = campaignTicks + ColonyWorldPersistence.YEAR_TICKS
                    floor.copyAttr(dropped.attr)
                    world.spawn(floor)
                }
                bag.removeAll()
            }
            val bones = org.alter.game.model.entity.GroundItem(526, 1, dTile, owner = null)
            bones.timeUntilPublic = 0
            bones.timeUntilDespawn = 30_000
            bones.persistenceTier = 3
            bones.expireCampaignTick = -1L
            world.spawn(bones)
            log.death(member.p.username, "$cause at (${dTile.x}, ${dTile.z})", clock)
            log.memorial(
                "Visit <col=ffaaaa>${member.p.username}</col>'s body at (<col=ffd382>${dTile.x}, ${dTile.z}</col>) to reclaim gear and bones - " +
                    "building their Tombstone Memorial grants <col=ffe680>+$memorialXp $affinityName XP</col>!"
            )
            roster.remove(member.profile.id)
        }
        for (m in party) {
            if (m.p.getCurrentHp() <= 0) continue
            for (rec in roster.fallenRecords.values) {
                if (!rec.visited && m.p.tile.height == rec.plane && m.p.tile.isWithinRadius(Tile(rec.x, rec.z, rec.plane), 2)) {
                    rec.visited = true
                    val affinityName = Skills.getSkillName(world, rec.profile.affinity)
                    log.memorial(
                        "<col=7ce88c>${m.p.username}</col> visited <col=ffaaaa>${rec.profile.name}</col>'s body at (${rec.x}, ${rec.z}). " +
                            "Bring back their bones to build their Tombstone Memorial (<col=ffe680>+${rec.memorialXp} $affinityName XP</col>)!"
                    )
                }
            }
        }
        recruitment.observe(log)
        if(party.isEmpty()){
            status="No survivors remain"
            saveWorld(false)
            publish()
            return
        }
        if(previous!=focus){detached=null;observer.cameraDetached=false;syncSelected()}
        if(!world.planningSettlement){
        if(!paused){
            val result=settlement.tick()
            val returned=travel.tick(campaignTicks)
            if(result!=null){status=result;log.colony(result)}
            if(result!=null||returned)saveWorld(false)
        }
        enforceBaseTether()
        wood.update(party.filter { !busy(it) && !it.manual && (it.p!==roster.current.p || it.selectedAuto || party.size==1) && it.goal==null && (!wood.baseTether || wood.inside(it.p.tile)) }.map{it.p},paused)
        }
        observer.cameraDetached = detached != null
        val panTarget = detached
        // Keep the invisible observer synced to the active camera target so native OSRS cameraMode=0
        // follows the survivor smoothly via SynchronizationTask without teleport rubber-banding.
        if (panTarget != null && observer.tile != panTarget) {
            observer.moveTo(panTarget)
        }
        if(saveDir!=null && (deaths.isNotEmpty() || (!paused && !world.planningSettlement && campaignTicks>0 && campaignTicks%50L==0L)))saveWorld(false)
        try{publish()}catch(e:java.io.IOException){println("Colony status: "+e.message)}
    }
    fun close(){
        world.planningSettlement=false
        world.colonyPaused=false
        world.colonyReturn=null
        world.colonyItemOnSurvivor=null
        world.colonyExamine=null
        world.colonyPlayerAct=null
        world.colonyBaseTetherToggle=null
        world.colonySaveAndQuit=null
        world.colonyGroundItemPickedUp=null
        world.colonyCampaignTicks=null
        world.colonyInClaimedBase=null
        world.colonyDepleteObject=null
        world.colonyDepleteNpc=null
        world.colonyStaticItemPickedUp=null
        world.colonyCommand=null
        world.colonyChat=null
        world.colonyNpcAttackMul=null
        world.colonyNpcDamageMul=null
        world.colonyNpcForceAggro=null
        ColonySkillGuides.survivorMetaProvider=null
        ColonySkillGuides.viewerResolver=null
        wood.close()
        saveWorld(true)
        settlement.close()
        observer.controlledSurvivor=null
        roster.close()
        Files.deleteIfExists(folder.resolve("party.txt"))
    }
}
