package org.alter.plugins.content.runeclash

import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.outgoing.interfaces.IfCloseSub
import net.rsprot.protocol.game.outgoing.interfaces.IfOpenSub
import net.rsprot.protocol.game.outgoing.interfaces.IfSetHide
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import net.rsprot.protocol.game.outgoing.misc.player.UpdateStat
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.cfg.Varbit
import org.alter.api.ext.getVarbit
import org.alter.api.ext.isInterfaceVisible
import org.alter.api.ext.openInterface
import org.alter.api.ext.openOverlayInterface
import org.alter.game.Server
import org.alter.game.message.handler.IfButton1Handler
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.skill.SkillSet
import org.alter.game.service.GameService
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.SequentialSynchronizationTask
import org.junit.BeforeClass

class ColonySkillGuideTest {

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
            val tempProps = Files.createTempFile("colony-sg-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43605)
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

    private fun createObserverAndSurvivors(
        startTile: Tile = Tile(3222, 3218, 0),
        survivorCount: Int = 1,
    ): Triple<Client, List<Player>, MutableList<OutgoingGameMessage>> {
        val packets = mutableListOf<OutgoingGameMessage>()
        val observer = object : Client(world) {
            override fun write(vararg messages: OutgoingGameMessage) {
                packets.addAll(messages)
            }

            override fun channelFlush() {}
        }
        observer.username = "SgObs_${System.nanoTime()}"
        observer.uid = PlayerUID("sgobs-${System.nanoTime()}")
        observer.tile = startTile
        observer.interfaces.displayMode = DisplayMode.RESIZABLE_NORMAL
        world.register(observer)
        observer.playerInfo = world.network.playerInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.npcInfo = world.network.npcInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.initiated = true
        world.plugins.executeLogin(observer)
        observer.openOverlayInterface(DisplayMode.RESIZABLE_NORMAL)
        observer.openInterface(InterfaceDestination.SKILLS)
        observer.openInterface(InterfaceDestination.INVENTORY)

        val survivors = (0 until survivorCount).map { idx ->
            val s = Player(world)
            s.username = "SgSurv${idx + 1}_${System.nanoTime() % 10000}"
            s.uid = PlayerUID("sgsurv-$idx-${System.nanoTime()}")
            s.tile = startTile
            s.xpRate = 1.0
            world.register(s)
            s.playerInfo = world.network.playerInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
            s.npcInfo = world.network.npcInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
            s.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(s.index, OldSchoolClientType.DESKTOP)
            s.initiated = true
            s
        }

        observer.controlledSurvivor = survivors.first()
        tick(1)
        return Triple(observer, survivors, packets)
    }

    private fun cleanup(observer: Client, survivors: List<Player>) {
        world.colonyPaused = false
        observer.controlledSurvivor = null
        ColonySkillGuides.survivorMetaProvider = null
        ColonySkillGuides.viewerResolver = null
        ColonySkillGuides.resetToDefaults()
        survivors.forEach { world.unregister(it) }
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

    private fun clickButton(observer: Client, interfaceId: Int, componentId: Int, op: Int = 1) {
        IfButton1Handler().consume(
            observer,
            If3Button(CombinedId(interfaceId, componentId), -1, -1, op),
        )
    }

    @Test
    fun `skills tab login sets xp tooltip varbit and syncs all 23 stats on switch`() {
        val (obs, survivors, packets) = createObserverAndSurvivors(survivorCount = 2)
        try {
            assertEquals(0, obs.getVarbit(Varbit.DISABLE_XP_TILL_LEVEL_VARBIT), "XP-till-level tooltip varbit must be enabled (0)")
            val initialStats = packets.filterIsInstance<UpdateStat>().map { it.stat }.toSet()
            assertTrue((0..22).all { it in initialStats }, "All 23 skills must send UpdateStat on initial select; got $initialStats")

            packets.clear()
            obs.controlledSurvivor = survivors[1]
            tick(1)
            val switchedStats = packets.filterIsInstance<UpdateStat>().map { it.stat }.toSet()
            assertTrue((0..22).all { it in switchedStats }, "All 23 skills must send UpdateStat on survivor switch; got $switchedStats")
        } finally {
            cleanup(obs, survivors)
        }
    }

    @Test
    fun `clicking woodcutting opens native interface 119, switches to 860 reference, and closes cleanly`() {
        val (obs, survivors, packets) = createObserverAndSurvivors()
        try {
            val surv = survivors.first()
            surv.getSkills().setBaseLevel(Skills.WOODCUTTING, 20)
            packets.clear()

            clickButton(obs, 320, 22) // Woodcutting
            assertTrue(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID), "Interface 119 must be open")

            val openPkt = packets.filterIsInstance<IfOpenSub>().lastOrNull()
            assertNotNull(openPkt)
            assertEquals(ColonySkillGuides.GUIDE_INTERFACE_ID, openPkt.interfaceId)

            val hideSwitch = packets.filterIsInstance<IfSetHide>().lastOrNull {
                it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID && it.componentId == ColonySkillGuides.SWITCH_VIEW_COMPONENT
            }
            assertNotNull(hideSwitch, "Switch View button must be explicitly shown")
            assertFalse(hideSwitch.hidden)

            val texts = packets.filterIsInstance<IfSetText>().filter { it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID }
            assertEquals("Woodcutting Guide", texts.firstOrNull { it.componentId == ColonySkillGuides.TITLE_COMPONENT }?.text)
            assertTrue(texts.any { it.text.contains(surv.username) && it.text.contains("20/20") })
            assertTrue(texts.any { it.text.contains("Oak trees") && it.text.contains("<col=005f00>Lv 15</col>") })
            assertTrue(texts.any { it.text.contains("Willow trees") && it.text.contains("<col=7c0808>Lv 30</col>") })

            val scrollScript = packets.filterIsInstance<RunClientScript>().lastOrNull { it.id == ColonySkillGuides.SCROLL_SCRIPT_ID }
            assertNotNull(scrollScript, "CS2 scroll sizing script 2523 must run")
            assertEquals(1, scrollScript.values[0])
            assertTrue((scrollScript.values[1] as Int) > 10)

            // Switch to vanilla 860 reference view and close it.
            packets.clear()
            clickButton(obs, ColonySkillGuides.GUIDE_INTERFACE_ID, ColonySkillGuides.SWITCH_VIEW_COMPONENT)
            assertTrue(obs.isInterfaceVisible(860), "Switch View must open vanilla reference 860")
            clickButton(obs, 860, 4)
            assertFalse(obs.isInterfaceVisible(860), "860 close button must close modal")

            // Re-open 119 and close via native close button 119:7.
            clickButton(obs, 320, 22)
            assertTrue(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID))
            packets.clear()
            clickButton(obs, ColonySkillGuides.GUIDE_INTERFACE_ID, ColonySkillGuides.CLOSE_COMPONENT)
            assertFalse(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID), "119:7 must close dynamic skill guide")
            assertTrue(packets.any { it is IfCloseSub })
        } finally {
            cleanup(obs, survivors)
        }
    }

    @Test
    fun `slayer guide renders dynamic task header, custom unlocks, and live kill updates`() {
        val (obs, survivors, packets) = createObserverAndSurvivors()
        try {
            val surv = survivors.first()
            ColonySkillGuides.setSlayerStats(surv, streak = 3, points = 45)
            ColonySkillGuides.setSlayerTask(
                surv,
                ColonySkillGuides.SlayerTask(
                    monster = "Goblins",
                    remaining = 24,
                    total = 40,
                    location = "Lumbridge",
                    master = "Turael",
                ),
            )
            ColonySkillGuides.addUnlock(
                Skills.SLAYER,
                ColonySkillGuides.SkillUnlock(12, "Campfire Trophy Rack", "Survival Unlocks"),
            )
            packets.clear()

            clickButton(obs, 320, 15) // Slayer
            val texts = packets.filterIsInstance<IfSetText>().filter { it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID }
            assertEquals("Slayer Guide", texts.firstOrNull { it.componentId == ColonySkillGuides.TITLE_COMPONENT }?.text)

            val taskIdx = texts.indexOfFirst { it.text.contains("Current Slayer Task") }
            val monsterIdx = texts.indexOfFirst { it.text.contains("Slayer Monsters") }
            assertTrue(taskIdx in 0 until monsterIdx, "Dynamic Slayer task header must appear above unlock list")
            assertTrue(texts.any { it.text.contains("24/40 Goblins") && it.text.contains("Lumbridge") })
            assertTrue(texts.any { it.text.contains("Streak: 3") && it.text.contains("Slayer Points: 45") })
            assertTrue(texts.any { it.text.contains("Campfire Trophy Rack") })

            // Record a kill and confirm open guide auto-refreshes to 23/40.
            packets.clear()
            assertTrue(ColonySkillGuides.recordSlayerKill(surv))
            val updated = packets.filterIsInstance<IfSetText>().filter { it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID }
            assertTrue(updated.any { it.text.contains("23/40 Goblins") }, "Open Slayer guide must live-refresh after kill")
        } finally {
            cleanup(obs, survivors)
        }
    }

    @Test
    fun `skill guide works while paused and refreshes when switching survivors`() {
        val (obs, survivors, packets) = createObserverAndSurvivors(survivorCount = 2)
        try {
            val a = survivors[0]
            val b = survivors[1]
            a.getSkills().setBaseLevel(Skills.ATTACK, 5)
            b.getSkills().setBaseLevel(Skills.ATTACK, 45)
            ColonySkillGuides.survivorMetaProvider = { p ->
                if (p === b) ColonySkillGuides.SurvivorSkillMeta(affinitySkill = Skills.ATTACK) else null
            }

            world.colonyPaused = true
            packets.clear()

            // Open Attack guide while paused.
            clickButton(obs, 320, 1)
            assertTrue(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID), "Skill guide must open while paused")
            val textsA = packets.filterIsInstance<IfSetText>().filter { it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID }
            assertTrue(textsA.any { it.text.contains(a.username) && it.text.contains("5/5") })
            assertTrue(textsA.any { it.text.contains("Rune weapons") && it.text.contains("<col=7c0808>Lv 40</col>") })

            // Switch survivor while guide stays open; ColonySkillGuides.refreshIfOpen simulates ColonyParty.syncSelected.
            packets.clear()
            obs.controlledSurvivor = b
            ColonySkillGuides.refreshIfOpen(obs, b)
            val textsB = packets.filterIsInstance<IfSetText>().filter { it.interfaceId == ColonySkillGuides.GUIDE_INTERFACE_ID }
            assertTrue(textsB.any { it.text.contains(b.username) && it.text.contains("45/45") })
            assertTrue(textsB.any { it.text.contains("Affinity Skill") })
            assertTrue(textsB.any { it.text.contains("Rune weapons") && it.text.contains("<col=005f00>Lv 40</col>") })

            // Close while still paused.
            clickButton(obs, ColonySkillGuides.GUIDE_INTERFACE_ID, ColonySkillGuides.CLOSE_COMPONENT)
            assertFalse(obs.isInterfaceVisible(ColonySkillGuides.GUIDE_INTERFACE_ID), "Skill guide must close while paused")
        } finally {
            cleanup(obs, survivors)
        }
    }

    @Test
    fun `addXp emits level-up and unlock chat messages without duplicates for active and offscreen survivors`() {
        val (obs, survivors, packets) = createObserverAndSurvivors(survivorCount = 2)
        try {
            val active = survivors[0]
            val offscreen = survivors[1]
            active.getSkills().setBaseLevel(Skills.WOODCUTTING, 1)
            offscreen.getSkills().setBaseLevel(Skills.MINING, 1)

            // Active survivor: 1 -> 15 (unlocks Steel axe 6, Black axe 11, Oak trees 15)
            packets.clear()
            active.addXp(Skills.WOODCUTTING, SkillSet.getXpForLevel(15))
            val msgs1 = packets.filterIsInstance<MessageGame>().map { it.message }
            assertEquals(1, msgs1.count { it.contains("[Level Up]") && it.contains(active.username) && it.contains("Woodcutting level 15") }, "Expected single Level Up message, got: $msgs1")
            assertTrue(msgs1.any { it.contains("[Unlocked]") && it.contains("Woodcutting 6") && it.contains("Steel axe") }, "Missing Steel axe unlock: $msgs1")
            assertTrue(msgs1.any { it.contains("[Unlocked]") && it.contains("Woodcutting 11") && it.contains("Black axe") }, "Missing Black axe unlock: $msgs1")
            assertTrue(msgs1.any { it.contains("[Unlocked]") && it.contains("Woodcutting 15") && it.contains("Oak trees") }, "Missing Oak trees unlock: $msgs1")

            // Multi-level jump: 15 -> 31 (unlocks Mithril axe 21, Willow trees 30, Adamant axe 31)
            packets.clear()
            val delta15to31 = SkillSet.getXpForLevel(31) - active.getSkills().getCurrentXp(Skills.WOODCUTTING)
            active.addXp(Skills.WOODCUTTING, delta15to31)
            val msgs2 = packets.filterIsInstance<MessageGame>().map { it.message }
            assertEquals(1, msgs2.count { it.contains("[Level Up]") && it.contains("Woodcutting level 31") }, "Expected single Level Up message, got: $msgs2")
            assertTrue(msgs2.any { it.contains("Woodcutting 21") && it.contains("Mithril axe") })
            assertTrue(msgs2.any { it.contains("Woodcutting 30") && it.contains("Willow trees") })
            assertTrue(msgs2.any { it.contains("Woodcutting 31") && it.contains("Adamant axe") })

            // Offscreen (unfocused) survivor still announces to observer!
            packets.clear()
            offscreen.addXp(Skills.MINING, SkillSet.getXpForLevel(15))
            val msgs3 = packets.filterIsInstance<MessageGame>().map { it.message }
            assertEquals(1, msgs3.count { it.contains("[Level Up]") && it.contains(offscreen.username) && it.contains("Mining level 15") }, "Offscreen survivor must announce to observer: $msgs3")
            assertTrue(msgs3.any { it.contains("Mining 6") && it.contains("Steel pickaxe") })
            assertTrue(msgs3.any { it.contains("Mining 15") && it.contains("Iron rocks") })
        } finally {
            cleanup(obs, survivors)
        }
    }
}
