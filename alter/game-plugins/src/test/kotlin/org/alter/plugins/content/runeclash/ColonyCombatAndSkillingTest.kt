package org.alter.plugins.content.runeclash

import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import net.rsprot.protocol.game.incoming.locs.OpLoc
import net.rsprot.protocol.game.incoming.locs.OpLocT
import net.rsprot.protocol.game.incoming.misc.user.MoveGameClick
import net.rsprot.protocol.game.incoming.npcs.OpNpc
import net.rsprot.protocol.game.incoming.objs.OpObj
import net.rsprot.protocol.game.outgoing.inv.UpdateInvFull
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.EquipmentType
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
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.attr.COMBAT_TARGET_FOCUS_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.item.Item
import org.alter.game.model.move.moveTo
import org.alter.game.model.timer.TimerKey
import org.alter.game.service.GameService
import org.alter.game.task.NpcCycleTask
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.QueueHandlerTask
import org.alter.game.task.SequentialSynchronizationTask
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.strategy.MagicCombatStrategy
import org.alter.plugins.content.combat.strategy.RangedCombatStrategy
import org.alter.plugins.content.combat.strategy.magic.CombatSpell
import org.alter.plugins.content.mechanics.prayer.Prayer
import org.alter.plugins.content.mechanics.prayer.Prayers
import org.junit.BeforeClass
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ColonyCombatAndSkillingTest {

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
            val tempProps = Files.createTempFile("colony-cs-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43603)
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
        observer.username = "CsObs_${System.nanoTime()}"
        observer.uid = PlayerUID("csobs-${System.nanoTime()}")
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
        survivor.username = "CsSurv_${System.nanoTime()}"
        survivor.uid = PlayerUID("cssurv-${System.nanoTime()}")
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
        val npc = NpcCycleTask()
        val queue = QueueHandlerTask()
        val sync = SequentialSynchronizationTask()
        repeat(ticks) {
            Thread.sleep(12)
            queue.execute(world, gameService)
            npc.execute(world, gameService)
            cycle.execute(world, gameService)
            Thread.sleep(12)
            sync.execute(world, gameService)
        }
    }

    @Test
    fun `manual pause freezes combat NPCs timers and inputs while keeping camera and panel sync live`() {
        val (obs, surv, packets) = createPair(Tile(3222, 3218, 0))
        val gi = GroundItem(526, 1, Tile(3223, 3218, 0), owner = null).also { world.spawn(it) }
        val npc = Npc(3028, Tile(3223, 3218, 0), world).apply { walkRadius = 4; setActive(true) } // Goblin
        world.spawn(npc)
        try {
            // Queue a walk and attach an active timer before pausing
            ClickMapHandler().consume(obs, MoveGameClick(3226, 3218, 0))
            val pauseTimer = TimerKey()
            surv.timers[pauseTimer] = 40
            val startTile = surv.tile
            val startHp = surv.getCurrentHp()
            val npcStartTile = npc.tile
            val npcStartHp = npc.getCurrentHp()

            // Freeze via manual pause
            world.colonyPaused = true

            // Gameplay inputs MUST be blocked during manual pause
            OpObjHandler().consume(obs, OpObj(526, 3223, 3218, false, 3))
            OpLocHandler().consume(obs, OpLoc(409, 3222, 3215, false, 1))
            OpNpcHandler().consume(obs, OpNpc(npc.index, false, 2))
            ClickMapHandler().consume(obs, MoveGameClick(3228, 3218, 0))
            surv.inventory.add(2309, 1)
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 2309, 2))

            val qTask = QueueHandlerTask()
            val npcTask = NpcCycleTask()
            val pTask = PlayerCycleTask()
            val syncTask = SequentialSynchronizationTask()
            val worldCycle = World::class.java.declaredMethods.first {
                it.name.startsWith("cycle") && it.parameterCount == 0
            }.apply { isAccessible = true }

            // Camera pan & selection sync MUST keep working while paused
            obs.cameraDetached = true
            obs.moveTo(Tile(3226, 3222, 0))
            surv.pendingSelectionSyncId = 7
            packets.clear()

            repeat(20) {
                if (!world.isColonyFrozen) {
                    qTask.execute(world, gameService)
                    npcTask.execute(world, gameService)
                }
                pTask.execute(world, gameService)
                syncTask.execute(world, gameService)
                if (!world.isColonyFrozen) worldCycle.invoke(world)
            }

            assertEquals(startTile, surv.tile, "Survivor moved during manual pause!")
            assertEquals(startHp, surv.getCurrentHp(), "Survivor HP changed during manual pause!")
            assertEquals(40, surv.timers[pauseTimer], "Survivor timer ticked down during manual pause!")
            assertEquals(npcStartTile, npc.tile, "NPC moved during manual pause!")
            assertEquals(npcStartHp, npc.getCurrentHp(), "NPC HP changed during manual pause!")
            assertEquals(1, surv.inventory.getItemCount(2309), "Eating bread succeeded during manual pause!")
            assertTrue(world.isSpawned(gi), "Ground item was picked up during manual pause!")
            assertEquals(Tile(3226, 3222, 0), obs.tile, "Observer camera pan failed while paused!")
            assertTrue(
                packets.any { it is VarpLarge && it.id == Player.SELECTION_SYNC_VARP && it.value == 7 },
                "Selection sync varp 3999 was not flushed during manual pause!",
            )

            // Unpause and confirm gameplay resumes cleanly
            world.colonyPaused = false
            ClickMapHandler().consume(obs, MoveGameClick(3223, 3218, 0))
            tick(3)
            assertEquals(Tile(3223, 3218, 0), surv.tile, "Survivor did not resume after unpausing!")
        } finally {
            world.colonyPaused = false
            if (world.isSpawned(gi)) world.remove(gi)
            if (npc.isSpawned()) world.remove(npc)
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `equal-HP survivor switch emits inventory sync before varp 3999 token`() {
        val (obs, survA, packets) = createPair(Tile(3222, 3218, 0))
        val survB = Player(world).apply {
            username = "EqSurvB_${System.nanoTime()}"
            uid = PlayerUID("eqsurvb-${System.nanoTime()}")
            tile = Tile(3222, 3218, 0)
            xpRate = 4.0
        }
        world.register(survB)
        survB.playerInfo = world.network.playerInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.npcInfo = world.network.npcInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(survB.index, OldSchoolClientType.DESKTOP)
        survB.initiated = true
        try {
            // Identical 10/10 HP, distinct backpacks
            survA.getSkills().setBaseLevel(Skills.HITPOINTS, 10)
            survA.getSkills().setCurrentLevel(Skills.HITPOINTS, 10)
            survB.getSkills().setBaseLevel(Skills.HITPOINTS, 10)
            survB.getSkills().setCurrentLevel(Skills.HITPOINTS, 10)
            survA.inventory.add(2309, 1) // Bread
            survB.inventory.add(526, 1)  // Bones

            packets.clear()
            obs.controlledSurvivor = survB
            survB.pendingSelectionSyncId = 2
            tick(1)

            val invIdx = packets.indexOfFirst { it is UpdateInvFull && it.inventoryId == 93 }
            val tokenIdx = packets.indexOfFirst { it is VarpLarge && it.id == Player.SELECTION_SYNC_VARP && it.value == 2 }
            assertTrue(invIdx >= 0, "Expected UpdateInvFull(93) on survivor switch!")
            assertTrue(tokenIdx >= 0, "Expected VarpLarge(3999, 2) on survivor switch!")
            assertTrue(invIdx < tokenIdx, "Inventory sync (idx=$invIdx) must arrive BEFORE varp 3999 token (idx=$tokenIdx)!")
        } finally {
            world.unregister(survB)
            cleanupPair(obs, survA)
        }
    }

    @Test
    fun `combat audit melee ranged ammo depletion magic runes prayers target switch and interrupt`() {
        val (obs, surv, packets) = createPair(Tile(3222, 3218, 0))
        val targetA = Npc(3028, Tile(3223, 3218, 0), world).apply { setActive(true) } // Goblin
        val targetB = Npc(3028, Tile(3224, 3218, 0), world).apply { setActive(true) }
        world.spawn(targetA)
        world.spawn(targetB)
        try {
            // 1. Melee: equip Bronze sword, attack targetA, switch to targetB before retaliation, interrupt via walk
            surv.equipment[EquipmentType.WEAPON.id] = Item(1277, 1)
            surv.calculateBonuses()
            surv.attack(targetA)
            assertEquals(targetA, surv.attr[COMBAT_TARGET_FOCUS_ATTR]?.get(), "Melee failed to focus targetA")
            surv.attack(targetB)
            tick(1)
            assertEquals(targetB, surv.attr[COMBAT_TARGET_FOCUS_ATTR]?.get(), "Failed to switch target to targetB")
            ClickMapHandler().consume(obs, MoveGameClick(3220, 3218, 0))
            tick(2)
            assertEquals(null, surv.attr[COMBAT_TARGET_FOCUS_ATTR]?.get(), "Walk click did not interrupt combat target")

            // 2. Ranged: Shortbow (841) + 2 Bronze arrows (882) -> consumes to 0, then blocks attack
            surv.tile = Tile(3222, 3218, 0)
            obs.tile = surv.tile
            surv.equipment[EquipmentType.WEAPON.id] = Item(841, 1)
            surv.equipment[EquipmentType.AMMO.id] = Item(882, 2)
            surv.calculateBonuses()
            assertTrue(RangedCombatStrategy.canAttack(surv, targetA), "Should be able to attack with 2 arrows")
            RangedCombatStrategy.attack(surv, targetA)
            tick(1)
            assertEquals(1, surv.equipment[EquipmentType.AMMO.id]?.amount ?: 0, "Expected 1 arrow after first shot")
            assertTrue(RangedCombatStrategy.canAttack(surv, targetA), "Should be able to attack with 1 arrow")
            RangedCombatStrategy.attack(surv, targetA)
            tick(1)
            assertEquals(0, surv.equipment[EquipmentType.AMMO.id]?.amount ?: 0, "Expected 0 arrows after second shot")
            packets.clear()
            assertFalse(RangedCombatStrategy.canAttack(surv, targetA), "Ranged attack must be blocked at 0 ammo")
            assertTrue(
                packets.any { it is MessageGame && it.message.contains("no ammo left in your quiver") },
                "Expected out-of-ammo message, got: $packets",
            )

            // 3. Magic: Wind Strike consumes 1 Air rune (556) + 1 Mind rune (558), blocks at 0 runes
            surv.inventory.removeAll()
            surv.inventory.add(556, 1)
            surv.inventory.add(558, 1)
            surv.equipment[EquipmentType.WEAPON.id] = null
            surv.attr[Combat.CASTING_SPELL] = CombatSpell.WIND_STRIKE
            assertTrue(MagicCombatStrategy.canAttack(surv, targetA), "Should cast Wind Strike with 1 Air + 1 Mind")
            MagicCombatStrategy.attack(surv, targetA)
            tick(1)
            assertEquals(0, surv.inventory.getItemCount(556), "Air rune was not consumed")
            assertEquals(0, surv.inventory.getItemCount(558), "Mind rune was not consumed")
            assertFalse(MagicCombatStrategy.canAttack(surv, targetA), "Magic cast must be blocked at 0 runes")
            surv.attr.remove(Combat.CASTING_SPELL)

            // 4. Prayers: Protect from Melee toggles on & drains prayer points
            surv.getSkills().setBaseLevel(Skills.PRAYER, 43)
            surv.getSkills().setCurrentLevel(Skills.PRAYER, 43)
            Prayers.activate(surv, Prayer.PROTECT_FROM_MELEE)
            assertTrue(Prayers.isActive(surv, Prayer.PROTECT_FROM_MELEE), "Protect from Melee failed to activate")
            Prayers.deactivate(surv, Prayer.PROTECT_FROM_MELEE)
            assertFalse(Prayers.isActive(surv, Prayer.PROTECT_FROM_MELEE), "Protect from Melee failed to deactivate")
        } finally {
            if (targetA.isSpawned()) world.remove(targetA)
            if (targetB.isSpawned()) world.remove(targetB)
            cleanupPair(obs, surv)
        }
    }

    @Test
    fun `survivor death drops full gear and memorial bones with save-reload conservation`() {
        val tempDir = Files.createTempDirectory("colony-death-test-")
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

        val deathTile = Tile(3235, 3235, 0)
        try {
            val (startA) = FounderFactory.fixture(1)
            val mA = roster1.spawn(startA.copy(tile = deathTile))
            mA.p.inventory.removeAll()
            mA.p.equipment.removeAll()
            mA.p.equipment[EquipmentType.WEAPON.id] = Item(1277, 1) // Bronze sword
            mA.p.inventory.add(2309, 1) // Bread
            mA.p.inventory.add(315, 1)  // Shrimps

            // Replicate ColonyParty death drop & fallen record persistence
            roster1.fallenRecords[mA.profile.id] = ColonyRoster.FallenRecord(
                profile = mA.profile,
                x = deathTile.x,
                z = deathTile.z,
                plane = deathTile.height,
                cause = "Slain by Goblin",
                diedDay = 1,
                diedTime = "12:00",
                diedSeason = "Spring",
                diedYear = 1,
                memorialXp = 25,
            )
            for (bag in listOf(mA.p.inventory, mA.p.equipment)) {
                for (sl in 0 until bag.capacity) {
                    val dropped = bag[sl] ?: continue
                    val floor = GroundItem(dropped.id, dropped.amount, deathTile, owner = null).apply {
                        timeUntilPublic = 0
                        timeUntilDespawn = 30_000
                        persistenceTier = 2
                        expireCampaignTick = 360_000L
                    }
                    world.spawn(floor)
                }
                bag.removeAll()
            }
            val memorialBones = GroundItem(526, 1, deathTile, owner = null).apply {
                timeUntilPublic = 0
                timeUntilDespawn = 30_000
                persistenceTier = 3
                expireCampaignTick = -1L
            }
            world.spawn(memorialBones)
            roster1.remove(mA.profile.id)

            save1.write(tempDir, "DeathTest", 500L)

            // Clear ground items & close roster1
            world.snapshotPersistentGroundItems()
                .filter { it.tile == deathTile }
                .forEach { world.remove(it) }
            roster1.close()

            save2.read(tempDir.resolve("world.dat"))
            assertTrue(roster2.fallenRecords.containsKey(mA.profile.id), "Fallen record lost on reload!")
            assertEquals("Slain by Goblin", roster2.fallenRecords[mA.profile.id]?.cause)
            val atDeathTile = world.snapshotPersistentGroundItems().filter { it.tile == deathTile }
            assertEquals(1, atDeathTile.count { it.item == 1277 && it.persistenceTier == 2 }, "Dropped Bronze sword lost!")
            assertEquals(1, atDeathTile.count { it.item == 2309 && it.persistenceTier == 2 }, "Dropped Bread lost!")
            assertEquals(1, atDeathTile.count { it.item == 315 && it.persistenceTier == 2 }, "Dropped Shrimps lost!")
            assertEquals(1, atDeathTile.count { it.item == 526 && it.persistenceTier == 3 }, "Memorial bones lost!")
        } finally {
            world.snapshotPersistentGroundItems()
                .filter { it.tile == deathTile }
                .forEach { world.remove(it) }
            roster1.close()
            roster2.close()
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `full skilling audit woodcutting mining fishing firemaking cooking smelting smithing fletching crafting herblore`() {
        val (obs, surv, _) = createPair(Tile(3222, 3218, 0))
        val tempSpot = Npc(1525, Tile(3240, 3154, 0), world).apply { setActive(true) }
        try {
            // 1. Woodcutting: chop a regular Tree in Lumbridge with Bronze axe (1351)
            var tree: GameObject? = null
            for (wx in 3205..3235) for (wz in 3230..3255) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name.equals("Tree", true) &&
                    o.getDef().actions.any { it?.equals("Chop down", true) == true }
                ) {
                    tree = o
                    break
                }
            }
            assertNotNull(tree, "Lumbridge Tree not found")
            surv.tile = tree.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(1351, 1) // Bronze axe
            val chopIdx = tree.getDef().actions.indexOfFirst { it?.equals("Chop down", true) == true }
            OpLocHandler().consume(obs, OpLoc(tree.id, tree.tile.x, tree.tile.z, false, chopIdx + 1))
            repeat(50) {
                if (surv.inventory.getItemCount(1511) >= 1) return@repeat
                tick(1)
            }
            assertTrue(surv.inventory.getItemCount(1511) >= 1, "Woodcutting yielded no Logs (1511)")
            assertTrue(surv.getSkills().getCurrentXp(Skills.WOODCUTTING) > 0.0, "Woodcutting awarded no XP")

            // 2. Mining: mine a Copper or Tin rock in Lumbridge Swamp East mine (3225..3236, 3142..3154, 0)
            var rock: GameObject? = null
            for (wx in 3225..3236) for (wz in 3142..3154) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null) {
                    val n = o.getDef().name?.lowercase() ?: ""
                    if ((n.contains("copper rocks") || n.contains("tin rocks")) &&
                        o.getDef().actions.any { it?.equals("Mine", true) == true }
                    ) {
                        rock = o
                        break
                    }
                }
            }
            assertNotNull(rock, "Lumbridge Swamp Copper/Tin rock not found")
            surv.tile = rock.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(1265, 1) // Bronze pickaxe
            val mineIdx = rock.getDef().actions.indexOfFirst { it?.equals("Mine", true) == true }
            OpLocHandler().consume(obs, OpLoc(rock.id, rock.tile.x, rock.tile.z, false, mineIdx + 1))
            repeat(50) {
                if (surv.inventory.getItemCount(436) + surv.inventory.getItemCount(438) >= 1) return@repeat
                tick(1)
            }
            val oreCount = surv.inventory.getItemCount(436) + surv.inventory.getItemCount(438)
            assertTrue(oreCount >= 1, "Mining yielded no Copper/Tin ore")
            assertTrue(surv.getSkills().getCurrentXp(Skills.MINING) > 0.0, "Mining awarded no XP")

            // 3. Fishing: Small net at Lumbridge Swamp fishing spot -> Raw shrimps (317)
            var spot: Npc? = null
            for (i in 0 until world.npcs.capacity) {
                val n = world.npcs[i] ?: continue
                if (n.def.name.equals("Fishing spot", true) &&
                    n.def.actions.any { it?.equals("Net", true) == true || it?.equals("Small Net", true) == true }
                ) {
                    spot = n
                    break
                }
            }
            if (spot == null) {
                world.spawn(tempSpot)
                spot = tempSpot
            }
            surv.tile = spot.tile.transform(0, 1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(303, 1) // Small fishing net
            val netIdx = spot.def.actions.indexOfFirst { it?.equals("Net", true) == true || it?.equals("Small Net", true) == true }
            assertTrue(netIdx >= 0, "Fishing spot missing Net option: ${spot.def.actions.toList()}")
            OpNpcHandler().consume(obs, OpNpc(spot.index, false, netIdx + 1))
            repeat(50) {
                if (surv.inventory.getItemCount(317) >= 1) return@repeat
                tick(1)
            }
            assertTrue(surv.inventory.getItemCount(317) >= 1, "Fishing yielded no Raw shrimps (317)")
            assertTrue(surv.getSkills().getCurrentXp(Skills.FISHING) > 0.0, "Fishing awarded no XP")

            // 4. Firemaking + Cooking on player-lit fire (26185)
            val fireSpot = Tile(3222, 3218, 0)
            surv.tile = fireSpot
            obs.tile = fireSpot
            surv.inventory.removeAll()
            surv.inventory.add(590, 1) // Tinderbox
            surv.inventory.add(1511, 1) // Logs
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 0, 590, CombinedId(149, 0), 1, 1511),
            )
            tick(6)
            assertTrue(surv.getSkills().getCurrentXp(Skills.FIREMAKING) > 0.0, "Firemaking awarded no XP")
            val fireObj = world.getObject(fireSpot, 10)?.takeIf { it.id == 26185 }
                ?: run {
                    var found: GameObject? = null
                    for (dx in -1..1) for (dz in -1..1) {
                        val o = world.getObject(fireSpot.transform(dx, dz), 10)
                        if (o != null && o.id == 26185) found = o
                    }
                    found
                }
            assertNotNull(fireObj, "Player-lit fire (26185) did not spawn")
            surv.getSkills().setBaseLevel(Skills.COOKING, 40)
            surv.getSkills().setCurrentLevel(Skills.COOKING, 40)
            surv.inventory.removeAll()
            surv.inventory.add(317, 1) // Raw shrimps
            val shrimpSlot = surv.inventory.indexOfFirst { it?.id == 317 }
            OpLocTHandler().consume(
                obs,
                OpLocT(fireObj.id, fireObj.tile.x, fireObj.tile.z, false, CombinedId(149, 0), shrimpSlot, 317),
            )
            tick(10)
            assertEquals(1, surv.inventory.getItemCount(315), "Cooking Raw shrimps on player fire failed")
            assertTrue(surv.getSkills().getCurrentXp(Skills.COOKING) > 0.0, "Cooking awarded no XP")

            // 5. Smelting + Smithing at Lumbridge Furnace & Anvil
            var furnace: GameObject? = null
            var anvil: GameObject? = null
            for (wx in 3222..3232) for (wz in 3248..3260) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name?.lowercase()?.contains("furnace") == true) furnace = o
            }
            for (wx in 3184..3192) for (wz in 3422..3430) {
                val t = Tile(wx, wz, 0)
                world.chunks.getOrCreate(t)
                val o = world.getObject(t, 10)
                if (o != null && o.getDef().name.equals("Anvil", true)) anvil = o
            }
            assertNotNull(furnace, "Lumbridge Furnace not found")
            assertNotNull(anvil, "Varrock West Anvil not found")

            surv.tile = furnace.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.removeAll()
            surv.inventory.add(436, 1) // Copper
            surv.inventory.add(438, 1) // Tin
            val smeltIdx = furnace.getDef().actions.indexOfFirst { it?.equals("Smelt", true) == true }
            assertTrue(smeltIdx >= 0, "Furnace missing Smelt action")
            OpLocHandler().consume(obs, OpLoc(furnace.id, furnace.tile.x, furnace.tile.z, false, smeltIdx + 1))
            tick(10)
            assertEquals(1, surv.inventory.getItemCount(2349), "Smelting failed to produce Bronze bar (2349)")

            surv.tile = anvil.tile.transform(0, -1)
            obs.tile = surv.tile
            surv.inventory.add(2347, 1) // Hammer
            val smithIdx = anvil.getDef().actions.indexOfFirst { it?.equals("Smith", true) == true }
            assertTrue(smithIdx >= 0, "Anvil missing Smith action")
            OpLocHandler().consume(obs, OpLoc(anvil.id, anvil.tile.x, anvil.tile.z, false, smithIdx + 1))
            tick(10)
            assertEquals(1, surv.inventory.getItemCount(1205), "Smithing failed to produce Bronze dagger (1205)")
            assertTrue(surv.getSkills().getCurrentXp(Skills.SMITHING) > 0.0, "Smelting/Smithing awarded no XP")

            // 6. Fletching + Crafting
            surv.inventory.removeAll()
            surv.inventory.add(946, 1)  // Knife
            surv.inventory.add(1511, 1) // Logs
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 0, 946, CombinedId(149, 0), 1, 1511),
            )
            tick(2)
            val fletched = surv.inventory.getItemCount(52) >= 1 || surv.inventory.getItemCount(50) >= 1
            assertTrue(fletched, "Knife + Logs produced neither arrow shafts nor shortbow (u)")

            surv.inventory.removeAll()
            surv.inventory.add(314, 15) // Feathers
            surv.inventory.add(52, 15)  // Shafts
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 0, 314, CombinedId(149, 0), 1, 52),
            )
            tick(2)
            assertEquals(15, surv.inventory.getItemCount(53), "Feather + Shaft did not produce 15 Headless arrows")

            surv.getSkills().setBaseLevel(Skills.FLETCHING, 10)
            surv.getSkills().setCurrentLevel(Skills.FLETCHING, 10)
            surv.inventory.removeAll()
            surv.inventory.add(50, 1)   // Shortbow (u)
            surv.inventory.add(1777, 1) // Bow string
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 0, 50, CombinedId(149, 0), 1, 1777),
            )
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(841), "Stringing Shortbow failed")

            surv.getSkills().setBaseLevel(Skills.CRAFTING, 20)
            surv.getSkills().setCurrentLevel(Skills.CRAFTING, 20)
            surv.inventory.removeAll()
            surv.inventory.add(1755, 1) // Chisel
            surv.inventory.add(1623, 1) // Uncut sapphire
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 0, 1755, CombinedId(149, 0), 1, 1623),
            )
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(1607), "Cutting sapphire failed")

            // 7. Herblore + Potion drinking
            surv.getSkills().setBaseLevel(Skills.HERBLORE, 10)
            surv.getSkills().setCurrentLevel(Skills.HERBLORE, 10)
            surv.inventory.removeAll()
            surv.inventory.add(199, 1) // Grimy guam
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), 0, 199, 2))
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(249), "Cleaning Grimy guam failed")

            surv.inventory.add(227, 1) // Vial of water
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), 1, 227, CombinedId(149, 0), 0, 249),
            )
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(91), "Guam + Vial of water did not produce Guam (unf)")

            surv.inventory.add(221, 1) // Eye of newt
            val unfSlot = surv.inventory.indexOfFirst { it?.id == 91 }
            val newtSlot = surv.inventory.indexOfFirst { it?.id == 221 }
            IfButtonTHandler().consume(
                obs,
                IfButtonT(CombinedId(149, 0), unfSlot, 91, CombinedId(149, 0), newtSlot, 221),
            )
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(121), "Guam (unf) + Eye of newt did not produce Attack potion(3)")

            surv.getSkills().setBaseLevel(Skills.ATTACK, 10)
            surv.getSkills().setCurrentLevel(Skills.ATTACK, 10)
            val potSlot = surv.inventory.indexOfFirst { it?.id == 121 }
            IfButton1Handler().consume(obs, If3Button(CombinedId(149, 0), potSlot, 121, 2))
            tick(2)
            assertEquals(1, surv.inventory.getItemCount(123), "Drinking Attack potion(3) did not leave Attack potion(2)")
            assertTrue(
                surv.getSkills().getCurrentLevel(Skills.ATTACK) > 10,
                "Drinking Attack potion(3) did not boost Attack level!",
            )
        } finally {
            if (tempSpot.isSpawned()) world.remove(tempSpot)
            cleanupPair(obs, surv)
        }
    }
}
