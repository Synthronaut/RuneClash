package org.alter.plugins.content.interfaces.gameframe.tabs.skills.skillguides

import org.alter.api.*
import org.alter.api.ClientScript
import org.alter.api.CommonClientScripts
import org.alter.api.cfg.*
import org.alter.api.dsl.*
import org.alter.api.ext.*
import org.alter.game.*
import org.alter.game.model.*
import org.alter.game.model.attr.*
import org.alter.game.model.container.*
import org.alter.game.model.container.key.*
import org.alter.game.model.entity.*
import org.alter.game.model.item.*
import org.alter.game.model.queue.*
import org.alter.game.model.shop.*
import org.alter.game.model.skill.SkillSet
import org.alter.game.model.timer.*
import org.alter.game.plugin.*
import org.alter.plugins.content.interfaces.skillguides.SkillGuide
import org.alter.plugins.content.runeclash.ColonySkillGuides

class SkillGuidesPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        val SKILL_ID_VARBIT = 4371
        val SUB_SECTION_VARBIT = 4372
        val NEW_SKILL_GUIDE_INTERFACE = 860
        val NEW_SKILL_GUIDE_INTERFACE_CLOSE_COMPONENT = 4

        onLogin {
            player.setVarbit(Varbit.NEW_STYLE_SKILL_GUIDE_INTERFACE, 1)
            // Ensure native Skills tab (320) hover tooltips display Current XP, Next level, and Remaining XP.
            player.setVarbit(Varbit.DISABLE_XP_TILL_LEVEL_VARBIT, 0)
        }

        SkillGuide.values.forEach { guide ->
            onButton(320, guide.child) {
                if (!player.lock.canInterfaceInteract()) {
                    return@onButton
                }
                if (world.colonyMode) {
                    val subject = (player as? Client)?.controlledSurvivor ?: player
                    ColonySkillGuides.open(
                        viewer = player,
                        subject = subject,
                        skill = guide.skillId,
                        guideBit = guide.bit,
                    )
                } else if (player.getVarbit(Varbit.NEW_STYLE_SKILL_GUIDE_INTERFACE) == 0) {
                    player.setVarbit(SUB_SECTION_VARBIT, 0)
                    player.setVarbit(SKILL_ID_VARBIT, guide.bit)
                    player.setInterfaceEvents(interfaceId = 214, component = 25, from = -1, to = -1, setting = 0)
                    player.setInterfaceUnderlay(color = -1, transparency = -1)
                    player.openInterface(interfaceId = 214, dest = InterfaceDestination.MAIN_SCREEN)
                } else {
                    player.runClientScript(CommonClientScripts.MAIN_MODAL_OPEN, -1, -3)
                    player.openInterface(interfaceId = NEW_SKILL_GUIDE_INTERFACE, dest = InterfaceDestination.MAIN_SCREEN, isModal = true)
                    player.runClientScript(ClientScript("skill_guide_v2_init"), guide.bit, 0)
                    player.setInterfaceEvents(interfaceId = 860, component = 7, 0..200, InterfaceEvent.ClickOp1)
                }
            }
        }

        // Dynamic Survival Skill Guide (native interface 119) buttons
        onButton(ColonySkillGuides.GUIDE_INTERFACE_ID, ColonySkillGuides.CLOSE_COMPONENT) {
            ColonySkillGuides.close(player)
        }
        onButton(ColonySkillGuides.GUIDE_INTERFACE_ID, ColonySkillGuides.SWITCH_VIEW_COMPONENT) {
            val bit = player.attr[ColonySkillGuides.OPEN_SKILL_GUIDE_BIT_ATTR] ?: 1
            ColonySkillGuides.openClassicReference(player, bit)
        }

        onButton(NEW_SKILL_GUIDE_INTERFACE, NEW_SKILL_GUIDE_INTERFACE_CLOSE_COMPONENT) {
            player.closeInterface(InterfaceDestination.MAIN_SCREEN)
        }

        // Classic interface 214 subsection tabs are components 13..26 in rev 228.
        for (section in 13..26) {
            onButton(214, section) {
                player.setVarbit(SUB_SECTION_VARBIT, section - 13)
            }
        }

        // Level-up & unlock chat announcer driven by the same ColonySkillGuides registry.
        setLevelUpLogic {
            val skill = player.attr[LEVEL_UP_SKILL_ID] ?: return@setLevelUpLogic
            val oldXp = player.attr[LEVEL_UP_OLD_XP] ?: 0.0
            val oldLevel = SkillSet.getLevelForXp(oldXp)
            val newLevel = player.getSkills().getBaseLevel(skill)
            if (newLevel <= oldLevel) return@setLevelUpLogic

            player.calculateAndSetCombatLevel()
            player.graphic(if (newLevel >= 99) Graphic.FINAL_LEVEL_UP else Graphic.LEVEL_UP, height = 124)

            val skillName = Skills.getSkillName(world, skill)
            val unlocked = ColonySkillGuides.unlocksInRange(skill, oldLevel + 1, newLevel)
            val groupedUnlocks = unlocked.groupBy { it.level }.toSortedMap()

            if (world.colonyMode) {
                val observer = world.players.firstOrNull { it is Client } as? Client
                if (observer != null) {
                    if (observer.controlledSurvivor === player) {
                        observer.setVarbit(Varbit.COMBAT_LEVEL_VARBIT, player.combatLevel)
                        observer.runClientScript(CommonClientScripts.COMABT_LEVEL_SUMMARY, 46661634, 46661635, player.combatLevel)
                    }
                    observer.message(
                        "<col=ffe680>[Level Up]</col> <col=7ce88c>${player.username}</col> reached <col=ffd382>$skillName level $newLevel</col>!"
                    )
                    for ((lvl, items) in groupedUnlocks) {
                        observer.message(
                            "<col=7ce88c>[Unlocked]</col> <col=ffd382>${player.username}</col> ($skillName $lvl): ${items.joinToString(", ") { it.title }}."
                        )
                    }
                    if (observer.controlledSurvivor === player) {
                        ColonySkillGuides.refreshIfOpen(observer, player, onlyIfSkill = skill)
                    }
                }
            } else {
                player.message("Congratulations, you just advanced a $skillName level. Your $skillName level is now $newLevel.")
                for ((lvl, items) in groupedUnlocks) {
                    player.message("<col=005f00>Unlocked ($skillName $lvl):</col> ${items.joinToString(", ") { it.title }}.")
                }
            }
        }
    }
}
