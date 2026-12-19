package org.alter.plugins.content.runeclash

import java.nio.file.Files
import java.nio.file.Paths
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.objs.OpObj
import net.rsprot.protocol.game.incoming.players.OpPlayerT
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.isInterfaceVisible
import org.alter.api.ext.openInterface
import org.alter.api.ext.openOverlayInterface
import org.alter.game.Server
import org.alter.game.message.handler.IfButton1Handler
import org.alter.game.message.handler.OpPlayerTHandler
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.message.handler.OpObjHandler
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.item.Item
import org.alter.game.model.skill.SkillSet
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.game.model.timer.ATTACK_DELAY
import org.alter.game.service.GameService
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.SequentialSynchronizationTask
import org.junit.BeforeClass

class ColonySystemsAuditTest {

    companion object {
        private lateinit var world: World
        private lateinit var gameService: GameService

        @BeforeClass
        @JvmStatic
        fun bootWorld() {
            System.setProperty("colony", "true")
            System.setProperty("runeclash.guest", "true")
            val server = Server()
            server.startServer(Paths.get("../data/api.yml"))
            val tempProps = Files.createTempFile("colony-sys-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43607)
            val portLine = Regex("(?m)^game-port: [0-9]+")
            val source = Files.readString(Paths.get("../colony.yml"))
            require(portLine.findAll(source).count() == 1)
            Files.writeString(tempProps, source.replace(portLine, "game-port: $testPort"))
            world = server.startGame(
                filestore = Paths.get("../data/cache"),
                gameProps = tempProps,
                devProps = Paths.get("../dev-settings.yml"),
            )
            gameService = world.getService(GameService::class.java)!!
            GameService::class.java.getDeclaredField("pause").apply { isAccessible = true }.setBoolean(gameService, true)
        }
    }

    private fun createObserver(startTile: Tile = Tile(3222, 3218, 0)): Pair<Client, MutableList<OutgoingGameMessage>> {
        val packets = mutableListOf<OutgoingGameMessage>()
        val obs = object : Client(world) {
            override fun write(vararg messages: OutgoingGameMessage) {
                packets.addAll(messages)
            }

            override fun channelFlush() {}
        }
        obs.username = "SysObs_${System.nanoTime() % 10000}"
        obs.uid = PlayerUID("sysobs-${System.nanoTime()}")
        obs.tile = startTile
        obs.interfaces.displayMode = DisplayMode.RESIZABLE_NORMAL
        world.register(obs)
        obs.playerInfo = world.network.playerInfoProtocol.alloc(obs.index, OldSchoolClientType.DESKTOP)
        obs.npcInfo = world.network.npcInfoProtocol.alloc(obs.index, OldSchoolClientType.DESKTOP)
        obs.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(obs.index, OldSchoolClientType.DESKTOP)
        obs.initiated = true
        world.plugins.executeLogin(obs)
        obs.openOverlayInterface(DisplayMode.RESIZABLE_NORMAL)
        obs.openInterface(InterfaceDestination.SKILLS)
        obs.openInterface(InterfaceDestination.INVENTORY)
        return obs to packets
    }

    private fun createSurvivor(name: String, tile: Tile): Player {
        val s = Player(world)
        s.username = name
        s.uid = PlayerUID("syssurv-$name-${System.nanoTime()}")
        s.tile = tile
        s.xpRate = 1.0
        world.register(s)
        s.playerInfo = world.network.playerInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
        s.npcInfo = world.network.npcInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
        s.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
        s.initiated = true
        return s
    }

    private fun tick(ticks: Int = 1) {
        val cycle = PlayerCycleTask()
        val sync = SequentialSynchronizationTask()
        repeat(ticks) {
            Thread.sleep(15)
            cycle.execute(world, gameService)
            Thread.sleep(15)
            sync.execute(world, gameService)
        }
    }

    private fun buildColonyHarness(obs: Client, saveDir: java.nio.file.Path): ColonyHarness {
        val clock = ColonyClock()
        val weather = ColonyWeather()
        val registry = ColonyRegistry(world)
        val nav = ColonyNavigation(world)
        val wood = ColonyWoodcutting(world, registry, nav)
        val roster = ColonyRoster(world, nav)
        val recruitment = ColonyRecruitment(roster)
        val settlement = ColonySettlement(world, roster, registry, nav, wood).also { wood.settlement = it }
        val travel = ColonyHomeTravel(settlement, roster, wood)
        val persistence = ColonyWorldPersistence(world)
        val save = ColonySave(world, roster, clock, weather, registry, wood, recruitment, settlement, travel, persistence)
        val log = ColonyLog(obs)
        return ColonyHarness(clock, weather, registry, nav, wood, roster, recruitment, settlement, travel, persistence, save, log, saveDir)
    }

    private data class ColonyHarness(
        val clock: ColonyClock,
        val weather: ColonyWeather,
        val registry: ColonyRegistry,
        val nav: ColonyNavigation,
        val wood: ColonyWoodcutting,
        val roster: ColonyRoster,
        val recruitment: ColonyRecruitment,
        val settlement: ColonySettlement,
        val travel: ColonyHomeTravel,
        val persistence: ColonyWorldPersistence,
        val save: ColonySave,
        val log: ColonyLog,
        val dir: java.nio.file.Path,
    ) {
        fun close() {
            wood.close()
            settlement.close()
            roster.close()
        }
    }

    @Test
    fun `control - accepted pickup stays with its actor after a focus change`() {
        val (obs, _) = createObserver()
        val roster = ColonyRoster(world, ColonyNavigation(world))
        val tile = Tile(3224, 3218, 0)
        val drop = GroundItem(532, 1, tile, owner = null)
        try {
            fun member(id: Long, name: String, z: Int, food: Int): Player {
                val profile = SurvivorProfile(id, name, "Scout", Skills.WOODCUTTING,
                    listOf(Skills.WOODCUTTING, Skills.MINING), "founder", 0L)
                return roster.spawn(SurvivorStart(profile, Tile(3222, z, 0), pack = listOf(Item(food)))).p
            }
            val a = member(41, "Rowan", 3218, 333)
            val b = member(73, "Elin", 3221, 329)
            fun select(id: Long) {
                roster.select(id)
                obs.controlledSurvivor = roster.current.p
            }
            fun counts() = listOf(a, b, obs).map { it.inventory.getItemCount(532) }
            select(41)
            tick()
            assertEquals(a.getCurrentHp(), b.getCurrentHp())
            world.spawn(drop)
            assertTrue(world.isSpawned(drop))
            val take = OpObj(532, tile.x, tile.z, false, 3)
            obs.controlledSurvivor = null
            OpObjHandler().consume(obs, take)
            tick(3)
            assertEquals(listOf(0, 0, 0), counts())
            assertTrue(world.isSpawned(drop))
            println("ControlTrace selection gap ignored Take, ground=1 packs[41,73,observer]=${counts()}")
            select(41)
            OpObjHandler().consume(obs, take)
            assertTrue(world.isSpawned(drop), "Must switch before pickup completes")
            select(73)
            tick(15)
            println("ControlTrace issued=41 focus=${roster.focus} ground=${world.isSpawned(drop)} packs[41,73,observer]=${counts()}")
            assertEquals(listOf(1, 0, 0), counts())
            assertFalse(world.isSpawned(drop))
            assertEquals(73L, roster.focus)
            assertEquals(1, a.inventory.getItemCount(333))
            assertEquals(1, b.inventory.getItemCount(329))
            select(41)
            assertTrue(obs.controlledSurvivor === a)
            roster.remove(41)
            select(73)
            assertNull(roster.find(41))
            assertTrue(obs.controlledSurvivor === b)
            assertEquals(0, b.inventory.getItemCount(532))
        } finally {
            obs.controlledSurvivor = null
            if (world.isSpawned(drop)) world.remove(drop)
            roster.close()
            world.unregister(obs)
        }
    }

    @Test
    fun `batch 2A - woodcutting high-tier axe, upper-floor withdraw guard, and draynor recruitment persistence`() {
        val (obs, _) = createObserver(Tile(3222, 3218, 0))
        val dir = Files.createTempDirectory("colony-2a-test-")
        val h = buildColonyHarness(obs, dir)
        try {
            val profile = SurvivorProfile(1L, "Alaric", "Scout", Skills.WOODCUTTING, listOf(Skills.WOODCUTTING, Skills.MINING), "founder", 0L)
            val m = h.roster.spawn(SurvivorStart(profile, Tile(3222, 3218, 0), pack = listOf(Item(6739), Item(1511))))
            h.roster.select(1L)

            // Dragon axe (6739) requires Woodcutting 61: validate upper-floor withdraw is rejected.
            h.wood.target(0, 5)
            m.p.tile = Tile(3222, 3218, 1) // upstairs at exact same x,z
            assertEquals("Move to the stockpile", h.wood.withdraw(0, m.p), "Upper-floor survivor must not withdraw floor-0 stockpile")
            m.p.tile = Tile(3222, 3218, 0)

            // Check Dragon axe works on live ColonyWoodcutting assignment check:
            m.p.getSkills().setBaseLevel(Skills.WOODCUTTING, 61)
            val treeTile = Tile(3229, 3218, 0)
            world.chunks.getOrCreate(treeTile)
            h.registry.observe(m.p)
            h.wood.update(listOf(m.p), paused = false)
            assertFalse(h.wood.snapshot().contains("Need an axe"), "Dragon axe (6739) must be recognized by ColonyWoodcutting")

            // Draynor recruitment rejects upper floor discovery/eligibility.
            m.p.tile = Tile(3087, 3230, 1)
            h.recruitment.observe(h.log)
            assertEquals(ColonyRecruitment.Phase.UNDISCOVERED, h.recruitment.phase, "Upper floor must not discover Draynor docks")
            assertEquals("Bring 1 log to the docks", h.recruitment.review(m))

            // Ground floor discovers, reviews, and accepts once (consuming 1 log).
            m.p.tile = Tile(3087, 3230, 0)
            h.recruitment.observe(h.log)
            assertEquals(ColonyRecruitment.Phase.READY, h.recruitment.phase)
            assertEquals("Review fisher offer", h.recruitment.review(m))
            assertEquals(ColonyRecruitment.Phase.OFFERED, h.recruitment.phase)
            assertEquals("Fisher recruited", h.recruitment.accept(m, ticks = 100L, log = h.log))
            assertEquals(ColonyRecruitment.Phase.RECRUITED, h.recruitment.phase)
            assertEquals(2, h.roster.members.size, "Recruit must join roster")
            assertEquals(0, m.p.inventory.getItemCount(1511), "1 log must be consumed")

            // Duplicate accept refused.
            assertEquals("Review at Draynor first", h.recruitment.accept(m, ticks = 105L, log = h.log))
            assertEquals(2, h.roster.members.size)

            // Save & reload preserves RECRUITED phase without duplicating the recruit.
            h.save.write(dir, "Test2A", 120L)
            val h2 = buildColonyHarness(obs, dir)
            try {
                val ticks = h2.save.read(dir.resolve("world.dat"))
                assertEquals(120L, ticks)
                assertEquals(ColonyRecruitment.Phase.RECRUITED, h2.recruitment.phase)
                assertEquals(2, h2.roster.members.size)
                assertEquals(1, h2.roster.members.count { it.profile.source == "draynor" })
            } finally {
                h2.close()
            }
        } finally {
            h.close()
            world.unregister(obs)
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `batch 2B - atomic handoff, partial stacks, doses, full-pack swap, and OpPlayerT combat safety`() {
        val start = Tile(3222, 3218, 0)
        world.chunks.getOrCreate(start)
        val (obs, _) = createObserver(start)
        val a = createSurvivor("HandoffA", start)
        val b = createSurvivor("HandoffB", Tile(3223, 3218, 0))
        try {
            // Partial stack: 100 + 5 bronze arrows (882), give 30 -> 70 / 35 (total 105)
            a.inventory[0] = Item(882, 100)
            b.inventory[0] = Item(882, 5)
            val r1 = ColonyHandoff.give(a, b, fromSlot = 0, amount = 30)
            assertTrue(r1 is ColonyHandoff.Result.Success, "Expected arrow handoff success, got $r1")
            assertEquals(70, a.inventory.getItemCount(882))
            assertEquals(35, b.inventory.getItemCount(882))

            // Runes (556), individual food (379), Prayer potion(2) (141), and weapon (1321) not auto-equipped
            a.inventory[1] = Item(556, 50)
            a.inventory[2] = Item(379, 1)
            a.inventory[3] = Item(141, 1)
            a.inventory[4] = Item(1321, 1)
            assertTrue(ColonyHandoff.give(a, b, 1, 20) is ColonyHandoff.Result.Success)
            assertTrue(ColonyHandoff.give(a, b, 2) is ColonyHandoff.Result.Success)
            assertTrue(ColonyHandoff.give(a, b, 3) is ColonyHandoff.Result.Success)
            assertTrue(ColonyHandoff.give(a, b, 4) is ColonyHandoff.Result.Success)
            assertEquals(30, a.inventory.getItemCount(556))
            assertEquals(20, b.inventory.getItemCount(556))
            assertEquals(1, b.inventory.getItemCount(379))
            assertEquals(1, b.inventory.getItemCount(141), "Prayer potion(2) exact dose ID must be preserved")
            assertEquals(1, b.inventory.getItemCount(1321), "Weapon must enter backpack")
            assertNull(b.equipment[3], "Weapon handoff must NOT auto-equip")

            // Failure cases leave BOTH inventories completely unchanged
            val snapA = (0 until 28).map { a.inventory[it]?.let { it.id to it.amount } }
            val snapB = (0 until 28).map { b.inventory[it]?.let { it.id to it.amount } }
            assertTrue(ColonyHandoff.give(a, a, 0, 1) is ColonyHandoff.Result.Failure, "Self-handoff must fail")
            assertTrue(ColonyHandoff.give(a, b, 0, 999) is ColonyHandoff.Result.Failure, "Insufficient qty must fail")
            assertTrue(ColonyHandoff.give(a, b, 10) is ColonyHandoff.Result.Failure, "Empty slot must fail")
            b.tile = Tile(3222, 3218, 1)
            assertTrue(ColonyHandoff.give(a, b, 0, 1) is ColonyHandoff.Result.Failure, "Different floor must fail")
            b.tile = Tile(3228, 3218, 0)
            assertTrue(ColonyHandoff.give(a, b, 0, 1) is ColonyHandoff.Result.Failure, "Out of range must fail")
            b.tile = Tile(3223, 3218, 0)
            b.setCurrentHp(0)
            assertTrue(ColonyHandoff.give(a, b, 0, 1) is ColonyHandoff.Result.Failure, "Incapacitated recipient must fail")
            b.setCurrentHp(b.getMaxHp())
            assertEquals(snapA, (0 until 28).map { a.inventory[it]?.let { it.id to it.amount } })
            assertEquals(snapB, (0 until 28).map { b.inventory[it]?.let { it.id to it.amount } })

            // Full-inventory atomic swap (28/28 vs 28/28)
            for (s in 0 until 28) {
                a.inventory[s] = Item(315, 1) // cooked shrimps
                b.inventory[s] = Item(333, 1) // trout
            }
            a.inventory[0] = Item(1333, 1) // rune scimitar
            b.inventory[0] = Item(1127, 1) // rune platebody
            assertTrue(ColonyHandoff.give(a, b, 0) is ColonyHandoff.Result.Failure, "Give into full pack must fail")
            assertEquals(1333, a.inventory[0]?.id)
            assertEquals(1127, b.inventory[0]?.id)

            val swapRes = ColonyHandoff.swap(a, 0, b, 0)
            assertTrue(swapRes is ColonyHandoff.Result.Success, "Full-pack atomic swap must succeed, got $swapRes")
            assertEquals(1127, a.inventory[0]?.id)
            assertEquals(1333, b.inventory[0]?.id)
            assertEquals(0, a.inventory.freeSlotCount)
            assertEquals(0, b.inventory.freeSlotCount)

            // Native OpPlayerTHandler mid-combat safety & pause guard
            b.inventory[0] = null
            obs.controlledSurvivor = a
            world.colonyItemOnSurvivor = { actor, target, slot, objId ->
                if (actor.inventory[slot]?.id == objId) ColonyHandoff.give(actor, target, slot) is ColonyHandoff.Result.Success else false
            }
            a.timers[ACTIVE_COMBAT_TIMER] = 10
            a.timers[ATTACK_DELAY] = 4

            // Blocked while paused
            world.colonyPaused = true
            OpPlayerTHandler().consume(obs, OpPlayerT(b.index, false, CombinedId(149, 0), 0, 1127))
            assertEquals(1127, a.inventory[0]?.id, "OpPlayerT handoff must be blocked while paused")

            // Allowed while unpaused and preserves combat timers
            world.colonyPaused = false
            OpPlayerTHandler().consume(obs, OpPlayerT(b.index, false, CombinedId(149, 0), 0, 1127))
            assertNull(a.inventory[0], "OpPlayerT handoff must move item out of A")
            assertEquals(1127, b.inventory[0]?.id, "OpPlayerT handoff must deliver item to B")
            assertEquals(10, a.timers[ACTIVE_COMBAT_TIMER], "Handoff must NOT clear ACTIVE_COMBAT_TIMER")
            assertEquals(4, a.timers[ATTACK_DELAY], "Handoff must NOT clear ATTACK_DELAY")
        } finally {
            world.colonyPaused = false
            world.colonyItemOnSurvivor = null
            obs.controlledSurvivor = null
            world.unregister(a)
            world.unregister(b)
            world.unregister(obs)
        }
    }

    @Test
    fun `batch 2C - live slayer assignment, kill tracking, guide refresh, save reload, level-up unlocks, and cancel`() {
        val start = Tile(3222, 3218, 0)
        val (obs, packets) = createObserver(start)
        val dir = Files.createTempDirectory("colony-2c-test-")
        val h = buildColonyHarness(obs, dir)
        val goblin = Npc(3029, Tile(3223, 3218, 0), world)
        world.spawn(goblin)
        try {
            val profile = SurvivorProfile(1L, "Bran", "Hunter", Skills.SLAYER, listOf(Skills.SLAYER, Skills.ATTACK), "founder", 0L)
            val m = h.roster.spawn(SurvivorStart(profile, start))
            h.roster.select(1L)
            obs.controlledSurvivor = m.p
            ColonySkillGuides.viewerResolver = { obs }

            // Assign a low-tier task deterministically
            val assigned = ColonySlayer.assignTask(m.p, Random(42))
            assertTrue(assigned.total > 0 && assigned.remaining == assigned.total)
            assertEquals(assigned, ColonySlayer.assignTask(m.p, Random(99)), "assignTask must not overwrite active task")

            // Set explicit 2-Goblin task near Slayer 5 (note ColonyRoster sets xpRate = 4.0).
            val xpJustBelow5 = SkillSet.getXpForLevel(5) - 10.0
            m.p.getSkills().setBaseXp(Skills.SLAYER, xpJustBelow5)
            ColonySkillGuides.setSlayerTask(
                m.p,
                ColonySkillGuides.SlayerTask("Goblins", remaining = 2, total = 2, location = "Lumbridge", master = "Survival Board"),
            )

            // Open Slayer guide (320:15 -> 119)
            packets.clear()
            IfButton1Handler().consume(obs, If3Button(CombinedId(320, 15), -1, -1, 1))
            assertTrue(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID))
            assertTrue(packets.filterIsInstance<IfSetText>().any { it.text.contains("2/2 Goblins") })

            // Kill 1 Goblin -> live refresh to 1/2
            val allSlayerMsgs = mutableListOf<String>()
            packets.clear()
            ColonySlayer.onNpcKilled(m.p, goblin, obs)
            allSlayerMsgs += packets.filterIsInstance<MessageGame>().map { it.message }
            assertEquals(1, ColonySkillGuides.getSlayerTask(m.p)?.remaining)
            assertTrue(packets.filterIsInstance<IfSetText>().any { it.text.contains("1/2 Goblins") }, "Open Slayer guide must refresh to 1/2")

            // Save & reload preserves active Slayer task + stats!
            h.save.write(dir, "Test2C", 200L)
            val h2 = buildColonyHarness(obs, dir)
            try {
                h2.save.read(dir.resolve("world.dat"))
                val reloaded = h2.roster.members.first().p
                val savedTask = ColonySkillGuides.getSlayerTask(reloaded)
                assertNotNull(savedTask, "Active Slayer task must survive save/reload")
                assertEquals("Goblins", savedTask.monster)
                assertEquals(1, savedTask.remaining)
                assertEquals(2, savedTask.total)
            } finally {
                h2.close()
            }

            // Kill final Goblin -> completes task, increments streak/points, fires [Slayer] + [Level Up] + [Unlocked] Crawling hands!
            packets.clear()
            ColonySlayer.onNpcKilled(m.p, goblin, obs)
            allSlayerMsgs += packets.filterIsInstance<MessageGame>().map { it.message }
            assertNull(ColonySkillGuides.getSlayerTask(m.p), "Task must clear on completion")
            assertEquals(1, m.p.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR])
            assertEquals(10, m.p.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR])
            assertTrue(m.p.getSkills().getBaseLevel(Skills.SLAYER) >= 5, "Slayer must reach level 5+")
            assertTrue(allSlayerMsgs.any { it.contains("[Slayer]") && it.contains("completed") && it.contains("Goblins") }, "Missing completion msg: $allSlayerMsgs")
            assertTrue(allSlayerMsgs.any { it.contains("[Level Up]") && it.contains("Slayer level") }, "Missing Slayer level-up msg: $allSlayerMsgs")
            assertTrue(allSlayerMsgs.any { it.contains("[Unlocked]") && it.contains("Crawling hands") }, "Missing Crawling hands unlock msg: $allSlayerMsgs")

            // Cancel with < 30 points resets streak to 0
            ColonySkillGuides.setSlayerTask(m.p, ColonySkillGuides.SlayerTask("Rats", 10, 10, "Lumbridge"))
            ColonySlayer.cancelTask(m.p)
            assertNull(ColonySkillGuides.getSlayerTask(m.p))
            assertEquals(0, m.p.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR])

            // Cancel with >= 30 points deducts 30 and preserves streak
            ColonySkillGuides.setSlayerStats(m.p, streak = 4, points = 50)
            ColonySkillGuides.setSlayerTask(m.p, ColonySkillGuides.SlayerTask("Cows", 12, 12, "Lumbridge"))
            ColonySlayer.cancelTask(m.p)
            assertNull(ColonySkillGuides.getSlayerTask(m.p))
            assertEquals(4, m.p.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR])
            assertEquals(20, m.p.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR])
        } finally {
            ColonySkillGuides.viewerResolver = null
            obs.controlledSurvivor = null
            world.remove(goblin)
            h.close()
            world.unregister(obs)
            dir.toFile().deleteRecursively()
        }
    }
}
