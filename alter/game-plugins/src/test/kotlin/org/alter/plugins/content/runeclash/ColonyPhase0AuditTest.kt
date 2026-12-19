package org.alter.plugins.content.runeclash

import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import net.rsprot.protocol.game.incoming.locs.OpLoc
import net.rsprot.protocol.game.incoming.locs.OpLocT
import net.rsprot.protocol.game.incoming.misc.user.MoveGameClick
import net.rsprot.protocol.game.incoming.npcs.OpNpc
import net.rsprot.protocol.game.incoming.objs.OpObj
import net.rsprot.protocol.game.incoming.resumed.ResumePauseButton
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.TriggerOnDialogAbort
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.openInterface
import org.alter.api.ext.openOverlayInterface
import org.alter.game.Server
import org.alter.game.message.handler.ClickMapHandler
import org.alter.game.message.handler.IfButton1Handler
import org.alter.game.message.handler.IfButtonTHandler
import org.alter.game.message.handler.OpLocHandler
import org.alter.game.message.handler.OpLocTHandler
import org.alter.game.message.handler.OpNpcHandler
import org.alter.game.message.handler.OpObjHandler
import org.alter.game.message.handler.ResumePauseButtonHandler
import org.alter.game.model.EntityType
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.collision.isClipped
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.timer.TimerKey
import org.alter.game.service.GameService
import org.alter.game.task.NpcCycleTask
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.QueueHandlerTask
import org.alter.game.task.SequentialSynchronizationTask
import org.junit.BeforeClass
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ColonyPhase0AuditTest {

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
            val tempProps = Files.createTempFile("colony-phase0-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43601)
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

    private fun createPair(startTile: Tile): Triple<Client, Player, MutableList<OutgoingGameMessage>> {
        val packets = mutableListOf<OutgoingGameMessage>()
        val observer = object : Client(world) {
            override fun write(vararg messages: OutgoingGameMessage) {
                packets.addAll(messages)
            }

            override fun channelFlush() {}
        }
        observer.username = "P0Obs_${System.nanoTime()}"
        observer.uid = PlayerUID("p0obs-${System.nanoTime()}")
        observer.tile = startTile
        observer.interfaces.displayMode = DisplayMode.RESIZABLE_NORMAL
        world.register(observer)
        observer.playerInfo = world.network.playerInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.npcInfo = world.network.npcInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.initiated = true
        observer.openOverlayInterface(DisplayMode.RESIZABLE_NORMAL)
        observer.openInterface(InterfaceDestination.INVENTORY)

        val survivor = Player(world)
        survivor.username = "P0Surv_${System.nanoTime()}"
        survivor.uid = PlayerUID("p0surv-${System.nanoTime()}")
        survivor.tile = startTile
        survivor.xpRate = 4.0
        world.register(survivor)
        survivor.playerInfo = world.network.playerInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.npcInfo = world.network.npcInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.initiated = true

        observer.controlledSurvivor = survivor
        tick(1)
        packets.clear()
        return Triple(observer, survivor, packets)
    }

    private fun cleanupPair(observer: Client, survivor: Player) {
        observer.controlledSurvivor = null
        world.unregister(survivor)
        world.unregister(observer)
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

    @Test
    fun `save and reload preserves survivor floor height and over 3000 ground items`() {
        val tempDir = Files.createTempDirectory("colony-save-test-")
        val spawned = mutableListOf<GroundItem>()
        val nav = ColonyNavigation(world)
        val reg1 = ColonyRegistry(world)
        val wood1 = ColonyWoodcutting(world, reg1, nav)
        val roster1 = ColonyRoster(world, nav)
        val clock1 = ColonyClock()
        val weather1 = ColonyWeather()
        val rec1 = ColonyRecruitment(roster1)
        val sett1 = ColonySettlement(world, roster1, reg1, nav, wood1).also { wood1.settlement = it }
        val travel1 = ColonyHomeTravel(sett1, roster1, wood1)
        val persist1 = ColonyWorldPersistence(world)
        val save1 = ColonySave(world, roster1, clock1, weather1, reg1, wood1, rec1, sett1, travel1, persist1)

        val reg2 = ColonyRegistry(world)
        val wood2 = ColonyWoodcutting(world, reg2, nav)
        val roster2 = ColonyRoster(world, nav)
        val clock2 = ColonyClock()
        val weather2 = ColonyWeather()
        val rec2 = ColonyRecruitment(roster2)
        val sett2 = ColonySettlement(world, roster2, reg2, nav, wood2).also { wood2.settlement = it }
        val travel2 = ColonyHomeTravel(sett2, roster2, wood2)
        val persist2 = ColonyWorldPersistence(world)
        val save2 = ColonySave(world, roster2, clock2, weather2, reg2, wood2, rec2, sett2, travel2, persist2)

        try {
            val (startA, startB) = FounderFactory.fixture(2)
            val mA = roster1.spawn(startA.copy(tile = Tile(3206, 3209, 1)))
            val mB = roster1.spawn(startB.copy(tile = Tile(3222, 3218, 0)))
            roster1.select(mA.profile.id)

            // Spawn 3,005 unique persistent ground items (non-stackable bones 526, distinct tiles far out to avoid collisions)
            val baseX = 3300
            val baseZ = 3300
            for (i in 0 until 3005) {
                val gi = GroundItem(526, 1, Tile(baseX + (i % 60), baseZ + (i / 60), 0), owner = null)
                gi.timeUntilPublic = 0
                gi.timeUntilDespawn = 30_000
                gi.persistenceTier = 2
                gi.expireCampaignTick = 360_000L
                world.spawn(gi)
                spawned += gi
            }

            save1.write(tempDir, "Phase0SaveTest", 1234L)
            assertEquals(1, mA.p.tile.height)
            assertEquals(0, mB.p.tile.height)

            // Remove spawned items and close roster1
            spawned.forEach { if (it.isSpawned(world)) world.remove(it) }
            spawned.clear()
            roster1.close()

            val loadedTicks = save2.read(tempDir.resolve("world.dat"))
            assertEquals(1234L, loadedTicks)
            val reloadedA = roster2.members.first { it.profile.id == startA.profile.id }
            val reloadedB = roster2.members.first { it.profile.id == startB.profile.id }
            assertEquals(Tile(3206, 3209, 1), reloadedA.p.tile, "Survivor A lost floor height on reload!")
            assertEquals(Tile(3222, 3218, 0), reloadedB.p.tile, "Survivor B position mismatch on reload!")

            val restoredCount = world.snapshotPersistentGroundItems().count { gi ->
                gi.item == 526 && gi.persistenceTier == 2 && gi.tile.x in baseX until (baseX + 60) && gi.tile.z in baseZ until (baseZ + 55)
            }
            assertEquals(3005, restoredCount, "Ground items were truncated on save/reload (expected 3005, got $restoredCount)")
        } finally {
            // Clean up all test ground items in baseX..baseX+59, baseZ..baseZ+54
            world.snapshotPersistentGroundItems()
                .filter { it.item == 526 && it.tile.x in 3300 until 3360 && it.tile.z in 3300 until 3355 }
                .forEach { world.remove(it) }
            roster1.close()
            roster2.close()
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `altar respects depleted, full, and boosted prayer fidelity`() {
        val (obs, surv, packets) = createPair(Tile(3221, 3215, 0))
        try {
            val altarTile = Tile(3222, 3215, 0)
            world.chunks.getOrCreate(altarTile)
            val altar = world.getObject(altarTile, 10)
            assertNotNull(altar)

            // 1. Depleted: 2/10 -> 10/10 with recharge message and anim 645
            surv.getSkills().setBaseLevel(Skills.PRAYER, 10)
            surv.getSkills().setCurrentLevel(Skills.PRAYER, 2)
            surv.previouslySetAnim = -1
            packets.clear()
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            tick(2)
            assertEquals(10, surv.getSkills().getCurrentLevel(Skills.PRAYER))
            assertTrue(packets.any { it is MessageGame && it.message.contains("recharge your Prayer points") })

            // 2. Full: 10/10 -> stays 10/10, NO anim 645, sends full message
            surv.previouslySetAnim = -1
            packets.clear()
            var playedAnimDuringFull = false
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            repeat(2) {
                PlayerCycleTask().execute(world, gameService)
                if (surv.previouslySetAnim == 645) playedAnimDuringFull = true
                SequentialSynchronizationTask().execute(world, gameService)
            }
            assertEquals(10, surv.getSkills().getCurrentLevel(Skills.PRAYER))
            assertTrue(!playedAnimDuringFull, "Altar played kneel animation 645 at full Prayer!")
            assertTrue(
                packets.any { it is MessageGame && it.message.contains("already have full Prayer points") },
                "Expected full-prayer message, got: $packets",
            )

            // 3. Boosted: 12/10 -> preserves boost (stays 12), NO anim 645
            surv.getSkills().setCurrentLevel(Skills.PRAYER, 12)
            surv.previouslySetAnim = -1
            packets.clear()
            var playedAnimDuringBoosted = false
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            repeat(2) {
                PlayerCycleTask().execute(world, gameService)
                if (surv.previouslySetAnim == 645) playedAnimDuringBoosted = true
                SequentialSynchronizationTask().execute(world, gameService)
            }
            assertEquals(12, surv.getSkills().getCurrentLevel(Skills.PRAYER), "Altar lowered boosted Prayer!")
            assertTrue(!playedAnimDuringBoosted, "Altar played kneel animation 645 while Prayer was boosted!")
            assertTrue(packets.any { it is MessageGame && it.message.contains("already have full Prayer points") })
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `static world item spawns load lazily without duplicates`() {
        val loaded = ColonyStaticItemSpawnsPlugin.loadedCount
        assertTrue(loaded >= 1900, "Expected >= 1900 static item spawns indexed, got $loaded")

        // Verify Lumbridge Kitchen bowl (3208, 3214, 0) is NOT duplicated
        val bowlTile = Tile(3208, 3214, 0)
        val bowlChunk = world.chunks.getOrCreate(bowlTile)
        val bowls = bowlChunk.getEntities<GroundItem>(bowlTile, EntityType.GROUND_ITEM).filter { it.item == 1923 }
        assertEquals(1, bowls.size, "Expected exactly 1 bowl at $bowlTile, found ${bowls.size}")

        // Verify outside-Lumbridge spawns materialize lazily on chunk load:
        // Air rune 556 @ (3150, 3247, 0) and Cheese 1985 @ (3083, 3260, 0)
        val airTile = Tile(3150, 3247, 0)
        val airChunk = world.chunks.getOrCreate(airTile)
        val airs = airChunk.getEntities<GroundItem>(airTile, EntityType.GROUND_ITEM).filter { it.item == 556 }
        assertEquals(1, airs.size, "Expected static Air rune spawn at $airTile")

        val cheeseTile = Tile(3083, 3260, 0)
        val cheeseChunk = world.chunks.getOrCreate(cheeseTile)
        val cheeses = cheeseChunk.getEntities<GroundItem>(cheeseTile, EntityType.GROUND_ITEM).filter { it.item == 1985 }
        assertEquals(1, cheeses.size, "Expected static Cheese spawn at $cheeseTile")

        // Pick up the Air rune via OpObjHandler
        val (obs, surv, _) = createPair(Tile(3150, 3246, 0))
        try {
            OpObjHandler().consume(obs, OpObj(556, 3150, 3247, false, 3))
            tick(6)
            assertEquals(1, surv.inventory.getItemCount(556), "Failed to pick up static Air rune at $airTile")
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `lumbridge to draynor gates, stiles, trapdoors, and world access audit`() {
        val repo = world.plugins
        val keywords = listOf("door", "gate", "stile", "stair", "ladder", "trapdoor")
        var totalPlacements = 0
        var boundOptions = 0
        var unboundOptions = 0
        val unboundSample = linkedSetOf<String>()
        val closedGates = mutableListOf<GameObject>()
        val stiles = mutableListOf<GameObject>()
        val trapdoors = mutableListOf<GameObject>()

        for (wx in 3075..3260) {
            for (wz in 3195..3305) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                for (type in intArrayOf(0, 2, 9, 10)) {
                    val o = world.getObject(t, type) ?: continue
                    val def = o.getDef()
                    val name = def.name ?: continue
                    val lower = name.lowercase()
                    if (keywords.none { lower.contains(it) }) continue
                    totalPlacements++
                    def.actions.forEachIndexed { idx, act ->
                        if (act.isNullOrBlank()) return@forEachIndexed
                        val la = act.lowercase()
                        if (la == "examine") return@forEachIndexed
                        if (repo.hasObjectOption(o.id, idx + 1)) {
                            boundOptions++
                        } else {
                            unboundOptions++
                            if (unboundSample.size < 15) {
                                unboundSample += "${o.id}($name):$act"
                            }
                        }
                    }
                    if (lower.contains("gate") && type == 0 && def.actions.any { it?.equals("Open", true) == true }) {
                        closedGates += o
                    }
                    if (lower == "stile" && def.actions.any { it?.equals("Climb-over", true) == true }) {
                        stiles += o
                    }
                    if (lower.contains("trapdoor") && def.actions.any {
                            it?.equals("Open", true) == true || it?.equals("Climb-down", true) == true
                        }
                    ) {
                        trapdoors += o
                    }
                }
            }
        }

        println(
            "PHASE0_AUDIT[Lumbridge->Draynor]: placements=$totalPlacements boundOpts=$boundOptions " +
                "unboundOpts=$unboundOptions gates=${closedGates.size} stiles=${stiles.size} trapdoors=${trapdoors.size} " +
                "staticSpawns=${ColonyStaticItemSpawnsPlugin.loadedCount} unboundSample=$unboundSample",
        )

        val (obs, surv, _) = createPair(Tile(3222, 3218, 0))
        try {
            // 1. Test a closed 2-tile fence gate (open -> walk through -> close)
            val gate = closedGates.firstOrNull { g -> g.tile.x in 3220..3260 && g.tile.z in 3250..3305 }
                ?: closedGates.firstOrNull()
            assertNotNull(gate, "No closed fence gate found in Lumbridge->Draynor")
            val gTile = gate.tile
            val gId = gate.id
            val gOpenIdx = gate.getDef().actions.indexOfFirst { it?.equals("Open", true) == true }
            val standOffset = when (gate.rot) {
                0 -> Tile(gTile.x - 1, gTile.z, 0) to Tile(gTile.x + 1, gTile.z, 0)
                1 -> Tile(gTile.x, gTile.z + 1, 0) to Tile(gTile.x, gTile.z - 1, 0)
                2 -> Tile(gTile.x + 1, gTile.z, 0) to Tile(gTile.x - 1, gTile.z, 0)
                else -> Tile(gTile.x, gTile.z - 1, 0) to Tile(gTile.x, gTile.z + 1, 0)
            }
            surv.tile = standOffset.first
            obs.tile = surv.tile
            OpLocHandler().consume(obs, OpLoc(gId, gTile.x, gTile.z, false, gOpenIdx + 1))
            tick(6)
            val gateAfterOpen = world.getObject(gTile, 0)
            assertTrue(gateAfterOpen == null || gateAfterOpen.id != gId, "Gate $gId at $gTile did not open")

            // Walk through the opened gate tile
            ClickMapHandler().consume(obs, MoveGameClick(standOffset.second.x, standOffset.second.z, 0))
            tick(8)
            assertEquals(standOffset.second, surv.tile, "Survivor could not walk through opened gate $gId at $gTile")

            // Close the opened gate back via its opened hinge (1559)
            val openedHinge = run {
                var found: GameObject? = null
                for (dx in -3..3) for (dz in -3..3) {
                    val o = world.getObject(gTile.transform(dx, dz), 0)
                    if (o != null && o.id == 1559) found = o
                }
                found
            }
            if (openedHinge != null) {
                val closeIdx = openedHinge.getDef().actions.indexOfFirst { it?.equals("Close", true) == true }
                assertTrue(closeIdx >= 0, "Opened gate hinge 1559 missing Close action")
                OpLocHandler().consume(obs, OpLoc(1559, openedHinge.tile.x, openedHinge.tile.z, false, closeIdx + 1))
                tick(6)
                assertNotEquals(1559, world.getObject(openedHinge.tile, 0)?.id, "Opened gate hinge 1559 did not close")
            }

            // 2. Test Lumbridge cellar trapdoor (open if closed -> climb down z >= 6400 -> climb up z < 6400)
            val td = trapdoors.firstOrNull { it.tile.x in 3205..3215 && it.tile.z in 3210..3225 }
                ?: trapdoors.firstOrNull()
            if (td != null) {
                val tdTile = td.tile
                surv.tile = tdTile.transform(0, -1)
                obs.tile = surv.tile
                var curTd: GameObject = td
                val tdOpenIdx = curTd.getDef().actions.indexOfFirst { it?.equals("Open", true) == true }
                if (tdOpenIdx >= 0) {
                    OpLocHandler().consume(obs, OpLoc(curTd.id, tdTile.x, tdTile.z, false, tdOpenIdx + 1))
                    tick(6)
                    val afterOpen = world.getObject(tdTile, curTd.type)
                    assertNotNull(afterOpen, "Trapdoor disappeared after Open at $tdTile")
                    assertNotEquals(curTd.id, afterOpen.id, "Trapdoor ${curTd.id} did not change after Open")
                    curTd = afterOpen
                }
                val tdDownIdx = curTd.getDef().actions.indexOfFirst { it?.equals("Climb-down", true) == true }
                assertTrue(tdDownIdx >= 0, "Opened trapdoor ${curTd.id} missing Climb-down: ${curTd.getDef().actions.toList()}")
                OpLocHandler().consume(obs, OpLoc(curTd.id, tdTile.x, tdTile.z, false, tdDownIdx + 1))
                tick(8)
                assertTrue(surv.tile.z >= 6400, "Trapdoor Climb-down did not move survivor underground: ${surv.tile}")

                // Climb back up from cellar ladder
                val cellarLadder = run {
                    var found: GameObject? = null
                    for (dx in -4..4) for (dz in -4..4) {
                        val o = world.getObject(surv.tile.transform(dx, dz), 10)
                        if (o != null && o.getDef().name?.lowercase()?.contains("ladder") == true &&
                            o.getDef().actions.any { it?.equals("Climb-up", true) == true }
                        ) {
                            found = o
                        }
                    }
                    found
                }
                if (cellarLadder != null) {
                    val upIdx = cellarLadder.getDef().actions.indexOfFirst { it?.equals("Climb-up", true) == true }
                    OpLocHandler().consume(obs, OpLoc(cellarLadder.id, cellarLadder.tile.x, cellarLadder.tile.z, false, upIdx + 1))
                    tick(8)
                    assertTrue(surv.tile.z < 6400, "Cellar ladder Climb-up did not return survivor to surface: ${surv.tile}")
                }
            }

            // 3. Test stile climb-over if present
            val stile = stiles.firstOrNull()
            if (stile != null) {
                val sTile = stile.tile
                val startTile = listOf(sTile.transform(-1, 0), sTile.transform(1, 0), sTile.transform(0, -1), sTile.transform(0, 1))
                    .firstOrNull { !world.collision.isClipped(it) }
                if (startTile != null) {
                    surv.tile = startTile
                    obs.tile = startTile
                    val overIdx = stile.getDef().actions.indexOfFirst { it?.equals("Climb-over", true) == true }
                    OpLocHandler().consume(obs, OpLoc(stile.id, sTile.x, sTile.z, false, overIdx + 1))
                    tick(8)
                    assertNotEquals(startTile, surv.tile, "Survivor did not climb over stile ${stile.id} at $sTile")
                }
            }
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `observer never receives loot or actions during selection gap or planning`() {
        val (obs, surv, packets) = createPair(Tile(3222, 3218, 0))
        val testItemTile = Tile(3223, 3218, 0)
        val gi = GroundItem(526, 1, testItemTile, owner = null)
        world.spawn(gi)
        val npc = Npc(3014, Tile(3225, 3218, 0), world).apply { walkRadius = 4; setActive(true) }
        world.spawn(npc)
        try {
            // 1. Selection gap: observer must NOT act or take loot
            obs.controlledSurvivor = null
            obs.inventory.removeAll()
            val obsStart = obs.tile
            OpObjHandler().consume(obs, OpObj(526, testItemTile.x, testItemTile.z, false, 3))
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            OpNpcHandler().consume(obs, OpNpc(npc.index, false, 1))
            ClickMapHandler().consume(obs, MoveGameClick(3226, 3218, 0))
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 526, 2))
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(217, 5), -1))
            tick(4)
            assertEquals(0, obs.inventory.getItemCount(526), "Observer picked up loot during selection gap!")
            assertTrue(world.isSpawned(gi), "Ground item disappeared during selection gap!")
            assertEquals(obsStart, obs.tile, "Observer moved during selection gap!")

            // 2. Settlement planning: 20 ticks frozen (matching GameService gating)
            obs.controlledSurvivor = surv
            world.planningSettlement = true
            val freezeTimer = TimerKey()
            surv.timers[freezeTimer] = 50
            val survStart = surv.tile
            val survHp = surv.getCurrentHp()
            val npcStart = npc.tile
            val qTask = QueueHandlerTask()
            val npcTask = NpcCycleTask()
            val pTask = PlayerCycleTask()
            val syncTask = SequentialSynchronizationTask()

            // Actions submitted during planning must be ignored
            OpObjHandler().consume(obs, OpObj(526, testItemTile.x, testItemTile.z, false, 3))
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            OpNpcHandler().consume(obs, OpNpc(npc.index, false, 1))
            ClickMapHandler().consume(obs, MoveGameClick(3226, 3218, 0))

            val worldCycle = World::class.java.declaredMethods.first {
                it.name.startsWith("cycle") && it.parameterCount == 0
            }.apply { isAccessible = true }
            repeat(20) {
                if (!world.planningSettlement) {
                    qTask.execute(world, gameService)
                    npcTask.execute(world, gameService)
                }
                pTask.execute(world, gameService)
                syncTask.execute(world, gameService)
                if (!world.planningSettlement) worldCycle.invoke(world)
            }

            assertEquals(survStart, surv.tile, "Survivor moved during settlement planning!")
            assertEquals(survHp, surv.getCurrentHp(), "Survivor HP changed during settlement planning!")
            assertEquals(50, surv.timers[freezeTimer], "Survivor timer ticked down during settlement planning!")
            assertEquals(npcStart, npc.tile, "NPC moved during settlement planning!")
            assertEquals(0, surv.inventory.getItemCount(526), "Survivor picked up loot during settlement planning!")

            // Resume after planning: normal walking works cleanly
            world.planningSettlement = false
            ClickMapHandler().consume(obs, MoveGameClick(3223, 3218, 0))
            tick(3)
            assertEquals(Tile(3223, 3218, 0), surv.tile, "Survivor did not resume movement after planning ended")
        } finally {
            world.planningSettlement = false
            if (world.isSpawned(gi)) world.remove(gi)
            if (npc.isSpawned()) world.remove(npc)
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `item conservation, full pack unequip, eating bounds, and dialogue switch isolation`() {
        val (obs, survA, packets) = createPair(Tile(3222, 3218, 0))
        val survB = Player(world).apply {
            username = "P0SurvB_${System.nanoTime()}"
            uid = PlayerUID("p0survb-${System.nanoTime()}")
            tile = Tile(3222, 3218, 0)
            xpRate = 4.0
        }
        world.register(survB)
        survB.playerInfo = world.network.playerInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.npcInfo = world.network.npcInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.initiated = true

        val prevStaticHook = world.colonyStaticItemPickedUp
        val spawned = mutableListOf<GroundItem>()
        try {
            // 1. Full inventory (28 items) Take -> stays on ground
            val fullGi = GroundItem(526, 1, Tile(3222, 3218, 0), owner = null).also { world.spawn(it); spawned += it }
            repeat(28) { survA.inventory.add(2309, 1) }
            packets.clear()
            OpObjHandler().consume(obs, OpObj(526, 3222, 3218, false, 3))
            tick(2)
            assertTrue(world.isSpawned(fullGi), "Full inventory Take removed ground item!")
            assertTrue(packets.any { it is MessageGame && it.message.contains("don't have enough inventory space") })

            // 2. Partial static stack pickup: 27 items + non-stackable 5-bone static spawn
            world.remove(fullGi)
            spawned.remove(fullGi)
            var staticRespawnCount = 0
            world.colonyStaticItemPickedUp = { staticRespawnCount++ }
            val stackTile = Tile(3223, 3218, 0)
            val partialGi = GroundItem(526, 5, stackTile, owner = null).apply { respawnCycles = 50 }
            world.spawn(partialGi)
            spawned += partialGi
            survA.inventory.removeAll()
            repeat(27) { survA.inventory.add(2309, 1) }
            survA.tile = stackTile
            obs.tile = stackTile
            OpObjHandler().consume(obs, OpObj(526, stackTile.x, stackTile.z, false, 3))
            tick(2)
            val invBones = survA.inventory.getItemCount(526)
            val gChunk = world.chunks.getOrCreate(stackTile)
            val groundBones = gChunk.getEntities<GroundItem>(stackTile, EntityType.GROUND_ITEM)
                .filter { it.item == 526 }.sumOf { it.amount }
            assertEquals(1, invBones, "Expected 1 bone picked up into last free slot")
            assertEquals(4, groundBones, "Expected 4 bones remaining on ground")
            assertEquals(0, staticRespawnCount, "Static respawn fired prematurely on partial stack pickup!")
            world.colonyStaticItemPickedUp = prevStaticHook

            // Clear remaining ground bones
            gChunk.getEntities<GroundItem>(stackTile, EntityType.GROUND_ITEM)
                .filter { it.item == 526 }.toList().forEach { world.remove(it) }

            // 3. Wall-blocked pickup across Lumbridge Castle wall (3206, 3214 -> 3204, 3214)
            survA.inventory.removeAll()
            survA.tile = Tile(3207, 3214, 0)
            obs.tile = survA.tile
            val wallGi = GroundItem(526, 1, Tile(3205, 3214, 0), owner = null).also { world.spawn(it); spawned += it }
            // Check an actual wall boundary in Lumbridge Castle (3208, 3210 inside vs outside north/west wall)
            val westWallInside = Tile(3206, 3215, 0)
            val westWallOutside = Tile(3204, 3215, 0)
            world.chunks.getOrCreate(westWallInside)
            world.chunks.getOrCreate(westWallOutside)
            world.remove(wallGi)
            spawned.remove(wallGi)
            // Use the solid wall on Lumbridge Castle outer kitchen west wall (3205, 3216 vs 3204, 3216)
            val blockedTile = Tile(3204, 3216, 0)
            val insideTile = Tile(3205, 3216, 0)
            val blockedGi = GroundItem(526, 1, blockedTile, owner = null).also { world.spawn(it); spawned += it }
            survA.tile = insideTile
            obs.tile = insideTile
            // Verify direct wall/loc separation before asserting if reachable
            if (world.collision.isClipped(blockedTile)) {
                packets.clear()
                OpObjHandler().consume(obs, OpObj(526, blockedTile.x, blockedTile.z, false, 3))
                tick(6)
                assertEquals(0, survA.inventory.getItemCount(526), "Picked up item inside clipped tile!")
                assertTrue(world.isSpawned(blockedGi))
            }
            world.remove(blockedGi)
            spawned.remove(blockedGi)

            // 4. Simultaneous Take by 2 survivors on the same single ground item -> total == 1
            val raceTile = Tile(3222, 3218, 0)
            val raceGi = GroundItem(526, 1, raceTile, owner = null).also { world.spawn(it); spawned += it }
            survA.inventory.removeAll()
            survB.inventory.removeAll()
            survA.tile = raceTile
            survB.tile = raceTile
            obs.tile = raceTile
            OpObjHandler().consume(obs, OpObj(526, raceTile.x, raceTile.z, false, 3))
            obs.controlledSurvivor = survB
            OpObjHandler().consume(obs, OpObj(526, raceTile.x, raceTile.z, false, 3))
            tick(3)
            val totalRace = survA.inventory.getItemCount(526) + survB.inventory.getItemCount(526) +
                if (world.isSpawned(raceGi)) 1 else 0
            assertEquals(1, totalRace, "Item conservation violated on simultaneous Take! total=$totalRace")

            // 5. Full-backpack unequip (387:18 weapon slot) leaves weapon equipped
            obs.controlledSurvivor = survA
            survA.inventory.removeAll()
            repeat(28) { survA.inventory.add(2309, 1) }
            survA.equipment[3] = org.alter.game.model.item.Item(1277, 1)
            obs.openInterface(InterfaceDestination.EQUIPMENT)
            IfButton1Handler().consume(obs, If3Button(CombinedId(387, 18), -1, 1277, 1))
            tick(2)
            assertEquals(1277, survA.equipment[3]?.id, "Full-pack unequip dropped/deleted equipped Bronze sword!")
            assertEquals(28, survA.inventory.occupiedSlotCount, "Full-pack unequip altered inventory count!")

            // 6. Eating Bread (2309): 8/10 -> 10/10 capped, 10/10 -> stays 10/10
            survA.inventory.removeAll()
            survA.getSkills().setBaseLevel(Skills.HITPOINTS, 10)
            survA.getSkills().setCurrentLevel(Skills.HITPOINTS, 8)
            survA.inventory.add(2309, 2)
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 2309, 2))
            tick(3)
            assertEquals(10, survA.getSkills().getCurrentLevel(Skills.HITPOINTS), "Bread healed past max HP!")
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 2309, 2))
            tick(3)
            assertEquals(10, survA.getSkills().getCurrentLevel(Skills.HITPOINTS), "Full-HP bread altered HP!")

            // 7. Dialogue focus switch sends TriggerOnDialogAbort and isolates survB
            var hans: Npc? = null
            for (i in 0 until world.npcs.capacity) {
                val n = world.npcs[i] ?: continue
                if (n.def.name.equals("Hans", true)) { hans = n; break }
            }
            assertNotNull(hans)
            survA.tile = hans.tile.transform(0, -1)
            obs.tile = survA.tile
            packets.clear()
            OpNpcHandler().consume(obs, OpNpc(hans.index, false, 1))
            tick(3)
            packets.clear()
            obs.controlledSurvivor = survB
            assertTrue(
                packets.any { it === TriggerOnDialogAbort },
                "Switching away from survivor mid-dialogue did not emit TriggerOnDialogAbort!",
            )
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(217, 5), -1))
            tick(2)
        } finally {
            world.colonyStaticItemPickedUp = prevStaticHook
            spawned.forEach { if (world.isSpawned(it)) world.remove(it) }
            world.unregister(survB)
            cleanupPair(obs, survA)
        }
    }

    @Test
    fun `iconic lumbridge world loop dairy cow sheep spinning wheel and windmill`() {
        val (obs, surv, packets) = createPair(Tile(3253, 3272, 0))
        val tempSheep = Npc(2693, Tile(3205, 3260, 0), world).apply { setActive(true) }
        try {
            // 1. Milk Lumbridge Dairy Cow (search cow pen 3245..3265, 3260..3290, 0)
            var cow: GameObject? = null
            for (wx in 3245..3265) for (wz in 3260..3290) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name.equals("Dairy cow", true)) { cow = o; break }
            }
            assertNotNull(cow, "Lumbridge Dairy cow not found")
            surv.tile = cow.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(1925, 1) // Bucket
            val milkIdx = cow.getDef().actions.indexOfFirst { it?.equals("Milk", true) == true }
            assertTrue(milkIdx >= 0, "Dairy cow missing Milk action")
            OpLocHandler().consume(obs, OpLoc(cow.id, cow.tile.x, cow.tile.z, false, milkIdx + 1))
            tick(6)
            assertEquals(1, surv.inventory.getItemCount(1927), "Failed to milk Dairy cow into Bucket of milk (1927)")

            // 2. Shear a Sheep NPC
            var sheep: Npc? = null
            for (i in 0 until world.npcs.capacity) {
                val n = world.npcs[i] ?: continue
                if (n.def.name.equals("Sheep", true) && n.def.actions.any { it?.equals("Shear", true) == true }) {
                    sheep = n
                    break
                }
            }
            if (sheep == null) {
                world.spawn(tempSheep)
                sheep = tempSheep
            }
            surv.tile = sheep.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(1735, 1) // Shears
            val shearIdx = sheep.def.actions.indexOfFirst { it?.equals("Shear", true) == true }
            assertTrue(shearIdx >= 0, "Sheep missing Shear action")
            OpNpcHandler().consume(obs, OpNpc(sheep.index, false, shearIdx + 1))
            tick(6)
            assertEquals(1, surv.inventory.getItemCount(1737), "Failed to shear Sheep for Wool (1737)")

            // 3. Spin Wool at Lumbridge Castle 1st-floor Spinning Wheel (3205..3215, 3210..3220, 1)
            var wheel: GameObject? = null
            for (wx in 3205..3215) for (wz in 3210..3220) {
                val t = Tile(wx, wz, 1)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name.equals("Spinning wheel", true)) { wheel = o; break }
            }
            assertNotNull(wheel, "Lumbridge Castle Spinning wheel not found on plane 1")
            surv.tile = wheel.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(1737, 1) // Wool
            val spinIdx = wheel.getDef().actions.indexOfFirst { it?.equals("Spin", true) == true }
            assertTrue(spinIdx >= 0, "Spinning wheel missing Spin action")
            OpLocHandler().consume(obs, OpLoc(wheel.id, wheel.tile.x, wheel.tile.z, false, spinIdx + 1))
            tick(6)
            assertEquals(1, surv.inventory.getItemCount(1759), "Failed to spin Wool into Ball of wool (1759)")
            assertTrue(surv.getSkills().getCurrentXp(Skills.CRAFTING) > 0.0, "Spinning Wool awarded no Crafting XP")

            // 4. Full Windmill grain -> flour -> bread dough -> bread loop
            var hopper: GameObject? = null
            var controls: GameObject? = null
            var flourBin: GameObject? = null
            for (wx in 3160..3172) for (wz in 3300..3312) {
                val t2 = Tile(wx, wz, 2)
                world.chunks.getOrCreate(t2)
                val o2 = world.getObject(t2, 10)
                if (o2 != null) {
                    val n = o2.getDef().name?.lowercase()
                    if (n == "hopper") hopper = o2
                    if (n == "hopper controls") controls = o2
                }
                val t0 = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t0)
                val o0 = world.getObject(t0, 10)
                if (o0 != null) {
                    val d0 = o0.getDef()
                    val isBin = d0.name.equals("Flour bin", true) || d0.transforms?.any { tid ->
                        tid > 0 && runCatching { dev.openrune.cache.CacheManager.getObject(tid).name.equals("Flour bin", true) }.getOrDefault(false)
                    } == true
                    if (isBin) flourBin = o0
                }
            }
            assertNotNull(hopper, "Lumbridge Mill hopper missing on plane 2")
            assertNotNull(controls, "Lumbridge Mill hopper controls missing on plane 2")
            assertNotNull(flourBin, "Lumbridge Mill flour bin missing on plane 0")

            surv.inventory.removeAll()
            surv.inventory.add(1947, 1) // Grain
            surv.inventory.add(1931, 1) // Pot
            surv.inventory.add(1937, 1) // Jug of water

            surv.tile = hopper.tile.transform(0, -1)
            obs.tile = surv.tile
            OpLocTHandler().consume(obs, OpLocT(hopper.id, hopper.tile.x, hopper.tile.z, false, CombinedId(149, 0), 0, 1947))
            tick(5)
            assertEquals(0, surv.inventory.getItemCount(1947), "Grain was not placed into hopper")

            surv.tile = controls.tile.transform(0, -1)
            obs.tile = surv.tile
            val opIdx = controls.getDef().actions.indexOfFirst { it?.equals("Operate", true) == true }
            assertTrue(opIdx >= 0, "Hopper controls missing Operate action")
            OpLocHandler().consume(obs, OpLoc(controls.id, controls.tile.x, controls.tile.z, false, opIdx + 1))
            tick(5)

            surv.tile = flourBin.tile.transform(0, -1)
            obs.tile = surv.tile
            val emptyIdx = flourBin.getDef().actions.indexOfFirst { it?.equals("Empty", true) == true }
            val binOp = if (emptyIdx >= 0) emptyIdx + 1 else 1
            OpLocHandler().consume(obs, OpLoc(flourBin.id, flourBin.tile.x, flourBin.tile.z, false, binOp))
            tick(5)
            assertEquals(1, surv.inventory.getItemCount(1933), "Flour bin did not fill Pot into Pot of flour (1933)")

            // Mix Pot of flour (1933) + Jug of water (1937) -> Bread dough (2307) via IfButtonTHandler
            val flourSlot = surv.inventory.indexOfFirst { it?.id == 1933 }
            val waterSlot = surv.inventory.indexOfFirst { it?.id == 1937 }
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), flourSlot, 1933, CombinedId(149, 0), waterSlot, 1937),
            )
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(2307), "Failed to mix Bread dough (2307)")

            // Cook Bread dough (2307) on Lumbridge Castle Range -> Bread (2309) at Cooking 40
            var range: GameObject? = null
            for (wx in 3208..3214) for (wz in 3211..3216) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name?.lowercase()?.contains("range") == true) { range = o; break }
            }
            assertNotNull(range, "Lumbridge Castle cooking range not found")
            surv.getSkills().setBaseLevel(Skills.COOKING, 40)
            surv.getSkills().setCurrentLevel(Skills.COOKING, 40)
            surv.tile = range.tile.transform(0, -1)
            obs.tile = surv.tile
            val doughSlot = surv.inventory.indexOfFirst { it?.id == 2307 }
            packets.clear()
            OpLocTHandler().consume(obs, OpLocT(range.id, range.tile.x, range.tile.z, false, CombinedId(149, 0), doughSlot, 2307))
            tick(8)
            assertEquals(1, surv.inventory.getItemCount(2309), "Failed to cook Bread dough into Bread (2309)")
        } finally {
            if (tempSheep.isSpawned()) world.remove(tempSheep)
            cleanupPair(obs, surv)
        }
    }
}
