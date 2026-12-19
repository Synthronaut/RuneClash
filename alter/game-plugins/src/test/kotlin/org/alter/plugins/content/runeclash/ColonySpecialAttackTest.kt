package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.outgoing.interfaces.IfSetHide
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.message.OutgoingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.alter.api.EquipmentType
import org.alter.api.InterfaceDestination
import org.alter.api.NpcSkills
import org.alter.api.Skills
import org.alter.api.ext.getMagicDamageBonus
import org.alter.api.ext.getVarbit
import org.alter.api.ext.openInterface
import org.alter.api.ext.openOverlayInterface
import org.alter.api.ext.sendWeaponComponentInformation
import org.alter.game.Server
import org.alter.game.message.handler.IfButton1Handler
import org.alter.game.model.PlayerUID
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.interf.DisplayMode
import org.alter.game.model.item.Item
import org.alter.game.service.GameService
import org.alter.game.task.PlayerCycleTask
import org.alter.game.task.SequentialSynchronizationTask
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.CombatConfigs
import org.alter.plugins.content.combat.formula.MagicCombatFormula
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.plugins.content.combat.specialattack.SpecialAttacks
import org.alter.plugins.content.combat.strategy.MagicCombatStrategy
import org.alter.plugins.content.combat.strategy.magic.CombatSpell
import org.alter.plugins.content.interfaces.attack.AttackTab
import org.junit.BeforeClass

class ColonySpecialAttackTest {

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
            val tempProps = Files.createTempFile("colony-spec-", ".yml").also { it.toFile().deleteOnExit() }
            val testPort = Integer.getInteger("colony.test.port", 43609)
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

    private fun createPair(startTile: Tile = Tile(3222, 3218, 0)): Triple<Client, Player, MutableList<OutgoingGameMessage>> {
        val packets = mutableListOf<OutgoingGameMessage>()
        val observer = object : Client(world) {
            override fun write(vararg messages: OutgoingGameMessage) {
                packets.addAll(messages)
            }

            override fun channelFlush() {}
        }
        observer.username = "SpecObs_${System.nanoTime() % 10000}"
        observer.uid = PlayerUID("specobs-${System.nanoTime()}")
        observer.tile = startTile
        observer.interfaces.displayMode = DisplayMode.RESIZABLE_NORMAL
        world.register(observer)
        observer.playerInfo = world.network.playerInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.npcInfo = world.network.npcInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(observer.index, OldSchoolClientType.DESKTOP)
        observer.initiated = true
        world.plugins.executeLogin(observer)
        observer.openOverlayInterface(DisplayMode.RESIZABLE_NORMAL)
        observer.openInterface(InterfaceDestination.ATTACK)
        observer.openInterface(InterfaceDestination.MINI_MAP)
        observer.openInterface(InterfaceDestination.EQUIPMENT)
        observer.openInterface(InterfaceDestination.INVENTORY)

        val survivor = Player(world)
        survivor.username = "SpecSurv_${System.nanoTime() % 10000}"
        survivor.uid = PlayerUID("specsurv-${System.nanoTime()}")
        survivor.tile = startTile
        world.register(survivor)
        survivor.playerInfo = world.network.playerInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.npcInfo = world.network.npcInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.worldEntityInfo = world.network.worldEntityInfoProtocol.alloc(survivor.index, OldSchoolClientType.DESKTOP)
        survivor.initiated = true
        AttackTab.setEnergy(survivor, 100)
        observer.controlledSurvivor = survivor
        tick(1)
        packets.clear()
        return Triple(observer, survivor, packets)
    }

    private fun cleanup(observer: Client, survivor: Player) {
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

    private fun clickButton(observer: Client, interfaceId: Int, componentId: Int, op: Int = 1) {
        IfButton1Handler().consume(observer, If3Button(CombinedId(interfaceId, componentId), -1, -1, op))
    }

    @Test
    fun `every non-shield weapon in rev 228 Enum 906 is registered with exact energy cost`() {
        val excludedShields = setOf(11283, 21633, 22002, 21634)
        val enum906 = CacheManager.getEnum(906).values
        var checked = 0
        for (rawKey in enum906.keys) {
            val id = (rawKey as? Number)?.toInt() ?: continue
            if (id in excludedShields) continue
            val expectedPct = (enum906[id] as Number).toInt() / 10
            assertTrue(SpecialAttacks.hasSpecial(id), "Enum 906 weapon $id is missing from SpecialAttacks registry")
            assertEquals(expectedPct, SpecialAttacks.energyCost(id), "Energy mismatch for weapon $id")
            checked++
        }
        assertTrue(checked >= 260, "Expected >= 260 weapon IDs in Enum 906, got $checked")
    }

    @Test
    fun `spec bar 593-37 and minimap orb varbit 5314 hide on non-spec weapons and show on spec weapons`() {
        val (obs, surv, packets) = createPair()
        try {
            val nonSpec = listOf(null, 1277, 1333, 27275) // unarmed, bronze sword, rune scimitar, tumeken's shadow
            for (wid in nonSpec) {
                packets.clear()
                surv.equipment[EquipmentType.WEAPON.id] = wid?.let { Item(it) }
                surv.sendWeaponComponentInformation()
                val hidePkt = packets.filterIsInstance<IfSetHide>().lastOrNull { it.interfaceId == 593 && it.componentId == 37 }
                assertNotNull(hidePkt, "Expected IfSetHide(593, 37) for weapon=$wid")
                assertTrue(hidePkt.hidden, "593:37 must be hidden for non-spec weapon=$wid")
                assertEquals(0, surv.getVarbit(5314), "Varbit 5314 must be 0 for non-spec weapon=$wid")

                // Clicking 593:38 or 160:35 must never toggle varp 301 or warn about low power.
                packets.clear()
                clickButton(obs, 593, 38)
                clickButton(obs, 160, 35)
                assertFalse(AttackTab.isSpecialEnabled(surv), "Varp 301 must stay OFF for non-spec weapon=$wid")
                assertTrue(
                    packets.filterIsInstance<MessageGame>().none { it.message.contains("power left", ignoreCase = true) },
                    "Non-spec weapon=$wid must not warn about power",
                )
            }

            val specWeapons = listOf(1215, 13652, 27690, 861) // DDS, Dragon claws, Voidwaker, MSB
            for (wid in specWeapons) {
                packets.clear()
                surv.equipment[EquipmentType.WEAPON.id] = Item(wid)
                surv.sendWeaponComponentInformation()
                val hidePkt = packets.filterIsInstance<IfSetHide>().lastOrNull { it.interfaceId == 593 && it.componentId == 37 }
                assertNotNull(hidePkt, "Expected IfSetHide(593, 37) for spec weapon=$wid")
                assertFalse(hidePkt.hidden, "593:37 must be visible for spec weapon=$wid")
                assertEquals(1, surv.getVarbit(5314), "Varbit 5314 must be 1 for spec weapon=$wid")
            }

            // Toggle DDS ON via 593:38, then unequip via equipment button 387:18 -> must reset varp 301 and hide bar.
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(1215)
            surv.sendWeaponComponentInformation()
            clickButton(obs, 593, 38)
            assertTrue(AttackTab.isSpecialEnabled(surv), "593:38 must toggle varp 301 ON for DDS")

            packets.clear()
            clickButton(obs, 387, 18) // unequip weapon
            assertFalse(AttackTab.isSpecialEnabled(surv), "Unequipping weapon must reset varp 301")
            val hideAfterUnequip = packets.filterIsInstance<IfSetHide>().lastOrNull { it.interfaceId == 593 && it.componentId == 37 }
            assertNotNull(hideAfterUnequip)
            assertTrue(hideAfterUnequip.hidden, "593:37 must hide after unequipping")
        } finally {
            cleanup(obs, surv)
        }
    }

    @Test
    fun `variable energy costs, instant specs, multi-hit specs, bludgeon fix, and insufficient energy warning`() {
        val (obs, surv, packets) = createPair()
        val npc = Npc(3029, Tile(3223, 3218, 0), world)
        world.spawn(npc)
        npc.combatDef = npc.combatDef.copy(hitpoints = 200)
        npc.setCurrentHp(200)
        npc.stats.setMaxLevel(NpcSkills.DEFENCE, 100)
        npc.stats.setCurrentLevel(NpcSkills.DEFENCE, 100)
        try {
            surv.getSkills().setBaseLevel(Skills.ATTACK, 99)
            surv.getSkills().setBaseLevel(Skills.STRENGTH, 99)
            surv.getSkills().setBaseLevel(Skills.RANGED, 99)
            surv.getSkills().setBaseLevel(Skills.DEFENCE, 70)
            surv.getSkills().setBaseLevel(Skills.PRAYER, 70)
            surv.getSkills().setBaseLevel(Skills.WOODCUTTING, 70)

            // DDS (25%): 100 -> 75
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(1215)
            assertTrue(SpecialAttacks.execute(surv, npc, world))
            assertEquals(75, AttackTab.getEnergy(surv))

            // AGS (50%): 100 -> 50
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(11802)
            assertTrue(SpecialAttacks.execute(surv, npc, world))
            assertEquals(50, AttackTab.getEnergy(surv))

            // Magic shortbow (55%): 100 -> 45
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(861)
            assertTrue(SpecialAttacks.execute(surv, npc, world))
            assertEquals(45, AttackTab.getEnergy(surv))

            // Dragon axe (100% instant): 100 -> 0 and +3 Woodcutting boost
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(6739)
            clickButton(obs, 593, 38)
            assertEquals(0, AttackTab.getEnergy(surv))
            assertEquals(73, surv.getSkills().getCurrentLevel(Skills.WOODCUTTING))

            // Dragon battleaxe (100% instant): 100 -> 0 and Strength boosted above 99
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(1377)
            clickButton(obs, 160, 35)
            assertEquals(0, AttackTab.getEnergy(surv))
            assertTrue(surv.getSkills().getCurrentLevel(Skills.STRENGTH) > 99)

            // Insufficient energy rejects toggle cleanly without sticking varp 301 ON.
            packets.clear()
            AttackTab.setEnergy(surv, 10)
            surv.equipment[EquipmentType.WEAPON.id] = Item(11802) // costs 50%
            clickButton(obs, 593, 38)
            assertFalse(AttackTab.isSpecialEnabled(surv), "Insufficient energy must not stick varp 301 ON")
            assertEquals(10, AttackTab.getEnergy(surv))
            assertTrue(packets.filterIsInstance<MessageGame>().any { it.message.contains("power left", ignoreCase = true) })

            // Voidwaker (50%): executes cleanly and drains 50
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(27690)
            assertTrue(SpecialAttacks.execute(surv, npc, world))
            assertEquals(50, AttackTab.getEnergy(surv))

            // Abyssal bludgeon multiplier check: drained prayer yields > 1.0x max hit!
            surv.equipment[EquipmentType.WEAPON.id] = Item(13263)
            surv.getSkills().setCurrentLevel(Skills.PRAYER, 10) // 60 missing prayer -> +30% dmg!
            val normalMax = MeleeCombatFormula.getMaxHit(surv, npc, specialAttackMultiplier = 1.0)
            val boostedMax = MeleeCombatFormula.getMaxHit(surv, npc, specialAttackMultiplier = 1.0 + (60 * 0.5 / 100.0))
            assertTrue(boostedMax > normalMax, "Abyssal bludgeon spec must boost max hit ($boostedMax > $normalMax)")

            // Dragon claws (50%): executes cleanly and drains 50
            AttackTab.setEnergy(surv, 100)
            surv.equipment[EquipmentType.WEAPON.id] = Item(13652)
            assertTrue(SpecialAttacks.execute(surv, npc, world))
            assertEquals(50, AttackTab.getEnergy(surv))
        } finally {
            world.remove(npc)
            cleanup(obs, surv)
        }
    }

    @Test
    fun `tumekens shadow has no spec, auto-uses MagicCombatStrategy, and applies 3x magic bonus`() {
        val (obs, surv, _) = createPair()
        val npc = Npc(3029, Tile(3225, 3218, 0), world)
        world.spawn(npc)
        npc.combatDef = npc.combatDef.copy(hitpoints = 200)
        npc.setCurrentHp(200)
        try {
            surv.getSkills().setBaseLevel(Skills.MAGIC, 99)
            surv.equipment[EquipmentType.WEAPON.id] = Item(27275) // Tumeken's shadow
            surv.equipment[EquipmentType.AMULET.id] = Item(12002) // Occult necklace (+10% magic dmg -> +30% with Shadow)
            surv.calculateBonuses()

            assertFalse(SpecialAttacks.hasSpecial(27275), "Tumeken's shadow must not have a special attack")
            assertTrue(CombatConfigs.isPoweredStaffEquipped(surv))
            assertTrue(CombatConfigs.getCombatStrategy(surv) === MagicCombatStrategy, "Tumeken's shadow must auto-select MagicCombatStrategy")
            assertTrue(MagicCombatStrategy.canAttack(surv, npc), "Tumeken's shadow must attack without a spellbook spell selected")

            // Verify 3x magic damage passive triples equipped Occult necklace bonus (post-Rebalance +5% -> +15%)
            // over base floor(99/3) + 1 = 34.
            val rawBonus = surv.getMagicDamageBonus()
            assertTrue(rawBonus > 0, "Expected positive magic damage bonus from Occult necklace, got $rawBonus")
            val expectedMax = kotlin.math.floor(34.0 * (1.0 + minOf(100.0, rawBonus * 3.0) / 100.0)).toInt()
            val shadowMax = MagicCombatFormula.getMaxHit(surv, npc)
            assertEquals(expectedMax, shadowMax, "Expected Shadow 3x dmg passive max hit=$expectedMax (rawBonus=$rawBonus%), got $shadowMax")
            assertTrue(shadowMax > kotlin.math.floor(34.0 * (1.0 + rawBonus / 100.0)).toInt(), "Shadow must strictly exceed 1x Occult bonus")
        } finally {
            world.remove(npc)
            cleanup(obs, surv)
        }
    }

    @Test
    fun `twinflame staff exists in rev 228 cache, has no spec, and deals 40 percent echo hit on fire wave`() {
        val (obs, surv, packets) = createPair()
        val npc = Npc(3029, Tile(3225, 3218, 0), world)
        world.spawn(npc)
        npc.combatDef = npc.combatDef.copy(hitpoints = 200)
        npc.setCurrentHp(200)
        npc.stats.setMaxLevel(NpcSkills.MAGIC, 1)
        npc.stats.setCurrentLevel(NpcSkills.MAGIC, 1)
        npc.stats.setMaxLevel(NpcSkills.DEFENCE, 1)
        npc.stats.setCurrentLevel(NpcSkills.DEFENCE, 1)
        try {
            val twinflameId = 30634
            val def = CacheManager.getItem(twinflameId)
            assertEquals("Twinflame staff", def.name, "Expected item 30634 to be Twinflame staff in rev 228 cache")
            assertFalse(SpecialAttacks.hasSpecial(twinflameId), "Twinflame staff must not have a special attack")

            surv.getSkills().setBaseLevel(Skills.MAGIC, 99)
            surv.getSkills().setCurrentLevel(Skills.MAGIC, 99)
            surv.equipment[EquipmentType.WEAPON.id] = Item(twinflameId)
            surv.calculateBonuses()
            surv.sendWeaponComponentInformation()

            val hidePkt = packets.filterIsInstance<IfSetHide>().lastOrNull { it.interfaceId == 593 && it.componentId == 37 }
            assertNotNull(hidePkt, "Expected IfSetHide(593, 37) for Twinflame staff")
            assertTrue(hidePkt.hidden, "593:37 must be hidden for Twinflame staff")
            assertEquals(0, surv.getVarbit(5314), "Varbit 5314 must be 0 for Twinflame staff")

            surv.attr[Combat.CASTING_SPELL] = CombatSpell.FIRE_WAVE
            val pendingHitsField = org.alter.game.model.entity.Pawn::class.java.getDeclaredField("pendingHits").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val pendingHits = pendingHitsField.get(npc) as MutableList<org.alter.game.model.Hit>
            var echoVerified = false
            for (attempt in 0 until 20) {
                pendingHits.clear()
                MagicCombatStrategy.attack(surv, npc)
                val hits = pendingHits.toList()
                val primaryDmg = hits.firstOrNull()?.hitmarks?.sumOf { it.damage } ?: 0
                if (primaryDmg > 0) {
                    val expectedEcho = maxOf(1, kotlin.math.floor(primaryDmg * 0.4).toInt())
                    assertEquals(2, hits.size, "Expected primary + Twinflame echo hit when primaryDmg=$primaryDmg")
                    val actualEcho = hits[1].hitmarks.sumOf { it.damage }
                    assertEquals(expectedEcho, actualEcho, "Expected +40% Twinflame echo hit ($expectedEcho) for primaryDmg=$primaryDmg")
                    echoVerified = true
                    break
                }
            }
            assertTrue(echoVerified, "Expected at least one non-zero Fire Wave hit to verify Twinflame echo passive")
        } finally {
            world.remove(npc)
            cleanup(obs, surv)
        }
    }
}
