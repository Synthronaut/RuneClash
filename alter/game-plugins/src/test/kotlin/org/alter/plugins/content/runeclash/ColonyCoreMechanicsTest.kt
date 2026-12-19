package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.locs.OpLoc
import net.rsprot.protocol.game.incoming.locs.OpLocT
import net.rsprot.protocol.game.incoming.misc.user.MoveGameClick
import net.rsprot.protocol.game.incoming.npcs.OpNpc
import net.rsprot.protocol.game.incoming.objs.OpObj
import net.rsprot.protocol.game.incoming.resumed.ResumePauseButton
import net.rsprot.protocol.game.outgoing.interfaces.IfOpenSub
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.inv.UpdateInvFull
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.openInterface
import org.alter.api.ext.openOverlayInterface
import org.alter.api.ext.openShop
import org.alter.api.ext.setVarp
import org.alter.game.Server
import org.alter.game.message.handler.ClickMapHandler
import org.alter.game.message.handler.IfButton1Handler
import org.alter.game.message.handler.OpLocHandler
import org.alter.game.message.handler.OpLocTHandler
import org.alter.game.message.handler.OpNpcHandler
import org.alter.game.message.handler.OpObjHandler
import org.alter.game.message.handler.ResumePauseButtonHandler
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.service.GameService
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.SequentialSynchronizationTask
import org.junit.BeforeClass
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ColonyCoreMechanicsTest {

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
            val tempProps = Files.createTempFile("colony-test-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43599)
            val portLine = Regex("(?m)^game-port: [0-9]+")
            val source = Files.readString(Paths.get("../colony.yml"))
            require(portLine.findAll(source).count() == 1)
            val yml = source.replace(portLine, "game-port: $testPort")
            Files.writeString(tempProps, yml)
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
        observer.username = "ObsTest_${System.nanoTime()}"
        observer.uid = PlayerUID("obs-${System.nanoTime()}")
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
        survivor.username = "SurvTest_${System.nanoTime()}"
        survivor.uid = PlayerUID("surv-${System.nanoTime()}")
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
            Thread.sleep(20)
            cycle.execute(world, gameService)
            Thread.sleep(20)
            sync.execute(world, gameService)
        }
    }

    private fun if3OpForItemOption(itemId: Int, optionName: String): Int {
        val idx = getItem(itemId).interfaceOptions.indexOfFirst { it?.equals(optionName, ignoreCase = true) == true }
        assertTrue(idx >= 0, "Option '$optionName' not found on item $itemId")
        return when (idx + 1) {
            1 -> 2
            2 -> 3
            3 -> 4
            4 -> 6
            else -> idx + 1
        }
    }

    @Test
    fun `lumbridge altar pray-at works with valid rotation`() {
        val (obs, surv, packets) = createPair(Tile(3221, 3215, 0))
        try {
            val altarTile = Tile(3222, 3215, 0)
            world.chunks.getOrCreate(altarTile)
            val altar = world.getObject(altarTile, 10)
            assertNotNull(altar, "Altar missing at (3222, 3215)")
            assertEquals(409, altar.id)
            assertTrue(altar.rot in 0..3, "Altar rot out of range: ${altar.rot}")

            surv.getSkills().setBaseLevel(Skills.PRAYER, 10)
            surv.getSkills().setCurrentLevel(Skills.PRAYER, 2)
            packets.clear()

            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            tick(4)

            assertEquals(10, surv.getSkills().getCurrentLevel(Skills.PRAYER))
            assertTrue(
                packets.any { it is MessageGame && it.message.contains("recharge your Prayer points") },
                "Expected prayer recharge message, got: $packets",
            )
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `lumbridge kitchen table pickups and floor knife work 1-to-1`() {
        val (obs, surv, _) = createPair(Tile(3208, 3212, 0))
        try {
            val tableSpawns = listOf(
                Triple(1923, 3208, 3214), // Bowl
                Triple(1931, 3209, 3214), // Pot
                Triple(946, 3205, 3212),  // Knife (table)
                Triple(1935, 3211, 3212), // Jug
            )
            for ((itemId, x, z) in tableSpawns) {
                val t = Tile(x, z, 0)
                world.chunks.getOrCreate(t)
                val before = surv.inventory.getItemCount(itemId)
                OpObjHandler().consume(obs, OpObj(itemId, x, z, false, 3))
                tick(15)
                assertTrue(
                    surv.inventory.getItemCount(itemId) == before + 1,
                    "Failed to pick up table item $itemId at ($x, $z); pos=${surv.tile} inv=${surv.inventory.rawItems.filterNotNull()}",
                )
            }

            // Also verify floor knife at (3224, 3202)
            surv.tile = Tile(3222, 3202, 0)
            obs.tile = Tile(3222, 3202, 0)
            val floorTile = Tile(3224, 3202, 0)
            world.chunks.getOrCreate(floorTile)
            val knivesBefore = surv.inventory.getItemCount(946)
            OpObjHandler().consume(obs, OpObj(946, 3224, 3202, false, 3))
            tick(10)
            assertEquals(knivesBefore + 1, surv.inventory.getItemCount(946), "Floor knife pickup failed")
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `bones bury via inventory click and offer on altar`() {
        val (obs, surv, packets) = createPair(Tile(3221, 3215, 0))
        try {
            surv.inventory.add(526, 1)
            val buryOp = if3OpForItemOption(526, "Bury")
            packets.clear()

            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 526, buryOp))
            tick(4)

            assertNull(surv.inventory[0], "Bones were not consumed when buried")
            assertEquals(18.0, surv.getSkills().getCurrentXp(Skills.PRAYER), 0.01)
            assertTrue(packets.any { it is MessageGame && it.message.contains("bury the bones") })

            // Offer on Lumbridge altar
            surv.inventory.add(526, 1)
            OpLocTHandler().consume(obs, OpLocT(409, 3222, 3215, false, CombinedId(149, 0), 0, 526))
            tick(5)
            assertEquals(0, surv.inventory.getItemCount(526))
            assertEquals(18.0 + 63.0, surv.getSkills().getCurrentXp(Skills.PRAYER), 0.01)

            // Eat Bread (2309) via IfButton1Handler (149:0) restores HP
            surv.inventory.removeAll()
            surv.getSkills().setBaseLevel(Skills.HITPOINTS, 10)
            surv.getSkills().setCurrentLevel(Skills.HITPOINTS, 4)
            surv.inventory.add(2309, 1)
            val eatOp = if3OpForItemOption(2309, "Eat")
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 2309, eatOp))
            tick(4)
            assertEquals(0, surv.inventory.getItemCount(2309), "Bread was not consumed when eaten")
            assertTrue(
                surv.getSkills().getCurrentLevel(Skills.HITPOINTS) > 4,
                "Eating bread did not restore HP: ${surv.getSkills().getCurrentLevel(Skills.HITPOINTS)}",
            )

            // Equip Bronze sword (1277) via IfButton1Handler (149:0, op 3) into equipment[3]
            surv.inventory.removeAll()
            surv.inventory.add(1277, 1)
            val wieldOp = if3OpForItemOption(1277, "Wield")
            assertEquals(3, wieldOp, "Expected Bronze sword Wield op to be 3")
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 1277, wieldOp))
            tick(2)
            assertEquals(1277, surv.equipment[3]?.id, "Bronze sword did not equip into weapon slot 3")
            assertNull(surv.inventory[0], "Bronze sword remained in inventory after equipping")
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `water filling at lumbridge kitchen sink, emptying, pot warning, and bread dough`() {
        val (obs, surv, packets) = createPair(Tile(3208, 3213, 0))
        try {
            var sink: GameObject? = null
            for (wx in 3205..3213) {
                for (wz in 3210..3217) {
                    val t = Tile(wx, wz, 0)
                    world.chunks.getOrCreate(t)
                    val o = world.getObject(t, 10)
                    if (o != null && o.getDef().name?.lowercase()?.contains("sink") == true) {
                        sink = o
                        break
                    }
                }
                if (sink != null) break
            }
            assertNotNull(sink, "Lumbridge kitchen sink not found")

            val containers = listOf(1935 to 1937, 1923 to 1921, 1925 to 1929, 229 to 227)
            for ((emptyId, filledId) in containers) {
                surv.inventory.removeAll()
                surv.inventory.add(emptyId, 1)
                OpLocTHandler().consume(
                    obs,
                    OpLocT(sink.id, sink.tile.x, sink.tile.z, false, CombinedId(149, 0), 0, emptyId),
                )
                tick(12)
                assertEquals(1, surv.inventory.getItemCount(filledId), "Failed to fill $emptyId -> $filledId")
            }

            // Empty all 4 filled containers via real If3Button op
            for ((emptyId, filledId) in containers) {
                surv.inventory.removeAll()
                surv.inventory.add(filledId, 1)
                val emptyOp = if3OpForItemOption(filledId, "Empty")
                IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, filledId, emptyOp))
                tick(2)
                assertEquals(1, surv.inventory.getItemCount(emptyId), "Empty option failed on filled item $filledId -> $emptyId")
            }

            // Pot on sink explains pot cannot hold water
            surv.inventory.removeAll()
            surv.inventory.add(1931, 1)
            packets.clear()
            OpLocTHandler().consume(
                obs,
                OpLocT(sink.id, sink.tile.x, sink.tile.z, false, CombinedId(149, 0), 0, 1931),
            )
            tick(10)
            assertTrue(
                packets.any { it is MessageGame && it.message.contains("pot can't hold water") },
                "Pot on sink warning missing: $packets",
            )

            // Mix Pot of flour (1933) + Jug of water (1937) -> Bread dough (2307)
            surv.inventory.removeAll()
            surv.inventory.add(1933, 1)
            surv.inventory.add(1937, 1)
            val handledMix = world.plugins.executeItemOnItem(surv, 1933, 1937)
            assertTrue(handledMix, "Bread dough mixing not bound")
            assertEquals(1, surv.inventory.getItemCount(2307))
            assertEquals(1, surv.inventory.getItemCount(1931))
            assertEquals(1, surv.inventory.getItemCount(1935))
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `hans age, hans talk-to, cook talk-to, and shops forward to observer`() {
        val (obs, surv, packets) = createPair(Tile(3221, 3219, 0))
        try {
            var hans: Npc? = null
            var cook: Npc? = null
            for (i in 0 until world.npcs.capacity) {
                val n = world.npcs[i] ?: continue
                if (n.def.name.equals("Hans", true)) hans = n
                if (n.def.name.equals("Cook", true)) cook = n
            }
            assertNotNull(hans, "Hans NPC missing")
            assertNotNull(cook, "Cook NPC missing")

            val ageIdx = hans.def.actions.indexOfFirst { it?.equals("Age", true) == true }
            assertTrue(ageIdx >= 0, "Hans missing Age option: ${hans.def.actions.toList()}")
            packets.clear()
            OpNpcHandler().consume(obs, OpNpc(hans.index, false, ageIdx + 1))
            tick(4)
            assertTrue(packets.any { it is IfOpenSub }, "Hans Age did not forward IfOpenSub")
            assertTrue(
                packets.any { it is IfSetText && it.text.contains("how long", ignoreCase = true) },
                "Expected Hans Age player prompt",
            )
            packets.clear()
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(217, 5), -1))
            tick(2)
            assertTrue(
                packets.any { it is IfSetText && it.text.contains("You've spent") },
                "Expected Hans Age time response, got: $packets",
            )
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(231, 5), -1))
            tick(1)

            // Cook talk-to
            surv.tile = Tile(3209, 3214, 0)
            obs.tile = Tile(3209, 3214, 0)
            val cookTalkIdx = cook.def.actions.indexOfFirst { it?.equals("Talk-to", true) == true }
            assertTrue(cookTalkIdx >= 0)
            packets.clear()
            OpNpcHandler().consume(obs, OpNpc(cook.index, false, cookTalkIdx + 1))
            tick(4)
            assertTrue(
                packets.any { it is IfSetText && it.text.contains("Hello there, cook!") },
                "Cook dialogue did not open/forward: $packets",
            )
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(217, 5), -1))
            tick(1)
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(217, 5), -1))
            tick(1)
            ResumePauseButtonHandler().consume(obs, ResumePauseButton(CombinedId(231, 5), -1))
            tick(1)

            // General Store shop + IfButton1Handler routing
            packets.clear()
            surv.openShop("Lumbridge General Store")
            tick(1)
            assertTrue(packets.any { it is IfOpenSub && it.interfaceId == 300 }, "Shop 300 did not forward")
            assertTrue(packets.any { it is UpdateInvFull }, "Shop inventory did not forward")
            packets.clear()
            IfButton1Handler().consume(obs, If3Button(CombinedId(300, 16), 1, -1, 1))
            tick(1)
            assertTrue(
                packets.any { it is MessageGame },
                "Shop value click was blocked by IfButton1Handler",
            )
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `smooth 1-to-1 camera sync matches survivor walk and run on same tick`() {
        val (obs, surv, _) = createPair(Tile(3222, 3218, 0))
        try {
            // Walk 1 tile east via ClickMapHandler
            ClickMapHandler().consume(obs, MoveGameClick(3223, 3218, 0))
            tick(2)
            assertEquals(Tile(3223, 3218, 0), surv.tile)
            assertEquals(surv.tile, obs.tile, "Observer lagged behind walk step")

            // Run 2 tiles north via ClickMapHandler (clear space south->north at 3223,3218 -> 3223,3216)
            surv.runEnergy = 10000.0
            surv.setVarp(173, 1)
            ClickMapHandler().consume(obs, MoveGameClick(3223, 3216, 0))
            tick(2)
            assertEquals(Tile(3223, 3216, 0), surv.tile)
            assertEquals(surv.tile, obs.tile, "Observer lagged behind run step")
        } finally {
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `lumbridge staircase and door work 1-to-1`() {
        val (obs, surv, _) = createPair(Tile(3205, 3209, 0))
        try {
            val stairsTile = Tile(3204, 3207, 0)
            world.chunks.getOrCreate(stairsTile)
            val stairs = world.getObject(stairsTile, 10)
            assertNotNull(stairs, "Lumbridge staircase missing at (3204, 3207)")
            val climbIdx = stairs.getDef().actions.indexOfFirst { it?.equals("Climb-up", true) == true }
                .takeIf { it >= 0 } ?: stairs.getDef().actions.indexOfFirst { it?.equals("Climb", true) == true }
            assertTrue(climbIdx >= 0, "Stairs missing Climb-up/Climb: ${stairs.getDef().actions.toList()}")
            OpLocHandler().consume(obs, OpLoc(stairs.id, 3204, 3207, false, climbIdx + 1))
            tick(6)
            assertEquals(1, surv.tile.height, "Staircase Climb-up did not move survivor to plane 1")
            assertEquals(surv.tile, obs.tile, "Observer did not follow plane change")

            // Climb back down to plane 0
            val upperStairs = world.getObject(Tile(3204, 3207, 1), 10)
            assertNotNull(upperStairs, "Upper Lumbridge staircase missing at (3204, 3207, 1)")
            val downIdx = upperStairs.getDef().actions.indexOfFirst { it?.equals("Climb-down", true) == true }
                .takeIf { it >= 0 } ?: upperStairs.getDef().actions.indexOfFirst { it?.equals("Climb", true) == true }
            assertTrue(downIdx >= 0, "Upper stairs missing Climb-down/Climb: ${upperStairs.getDef().actions.toList()}")
            OpLocHandler().consume(obs, OpLoc(upperStairs.id, 3204, 3207, false, downIdx + 1))
            tick(6)
            assertEquals(0, surv.tile.height, "Staircase Climb-down did not return survivor to plane 0")
            assertEquals(surv.tile, obs.tile, "Observer did not follow plane change back down")

            // Verify Lumbridge Castle kitchen corridor door 12348 at (3207, 3217, 0) opens cleanly
            val doorTile = Tile(3207, 3217, 0)
            world.chunks.getOrCreate(doorTile)
            val kitchenDoor = world.getObject(doorTile, 0)
            assertNotNull(kitchenDoor, "Lumbridge kitchen corridor door missing at $doorTile")
            assertEquals(12348, kitchenDoor.id)
            val openIdx = kitchenDoor.getDef().actions.indexOfFirst { it?.equals("Open", ignoreCase = true) == true }
            assertTrue(openIdx >= 0, "Door 12348 missing Open action")
            surv.tile = Tile(3207, 3216, 0)
            obs.tile = surv.tile
            OpLocHandler().consume(obs, OpLoc(12348, 3207, 3217, false, openIdx + 1))
            tick(6)
            val kitchenDoorAfter = world.getObject(doorTile, 0)
            assertTrue(
                kitchenDoorAfter == null || kitchenDoorAfter.id != 12348,
                "Lumbridge door 12348 at $doorTile did not change state after Open",
            )

            // Verify Lumbridge Castle courtyard double doors 12349 (3213, 3221, 0) & 12350 (3213, 3222, 0) both open
            val leftDoorTile = Tile(3213, 3221, 0)
            val rightDoorTile = Tile(3213, 3222, 0)
            world.chunks.getOrCreate(leftDoorTile)
            world.chunks.getOrCreate(rightDoorTile)
            val leftDoor = world.getObject(leftDoorTile, 0)
            val rightDoor = world.getObject(rightDoorTile, 0)
            assertNotNull(leftDoor, "Courtyard door 12349 missing at $leftDoorTile")
            assertNotNull(rightDoor, "Courtyard door 12350 missing at $rightDoorTile")
            assertEquals(12349, leftDoor.id)
            assertEquals(12350, rightDoor.id)
            val dblOpenIdx = leftDoor.getDef().actions.indexOfFirst { it?.equals("Open", ignoreCase = true) == true }
            assertTrue(dblOpenIdx >= 0, "Door 12349 missing Open action")
            surv.tile = Tile(3214, 3221, 0)
            obs.tile = surv.tile
            OpLocHandler().consume(obs, OpLoc(12349, 3213, 3221, false, dblOpenIdx + 1))
            tick(6)
            val leftAfter = world.getObject(leftDoorTile, 0)
            val rightAfter = world.getObject(rightDoorTile, 0)
            assertTrue(
                leftAfter == null || leftAfter.id != 12349,
                "Courtyard door 12349 at $leftDoorTile did not open",
            )
            assertTrue(
                rightAfter == null || rightAfter.id != 12350,
                "Courtyard door 12350 at $rightDoorTile did not open with 12349",
            )
        } finally {
            cleanupPair(obs, surv)
        }
    }
}
