package org.alter.plugins.content.runeclash

import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.alter.api.ClientScript
import org.alter.api.CommonClientScripts
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.InterfaceEvent
import org.alter.api.ext.closeInterface
import org.alter.api.ext.isInterfaceVisible
import org.alter.api.ext.openInterface
import org.alter.api.ext.runClientScript
import org.alter.api.ext.setComponentHidden
import org.alter.api.ext.setComponentText
import org.alter.api.ext.setInterfaceEvents
import org.alter.api.ext.setInterfaceUnderlay
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.model.skill.SkillSet

/**
 * Dynamic, editable Skill Guide registry and native OSRS interface 119 renderer.
 *
 * Single source of truth for:
 *  - Every skill's unlock entries shown in the scrollable Skill Guide window (interface 119).
 *  - Dynamic top header sections (e.g. active Slayer task, streak, points).
 *  - Level-up unlock announcements emitted to the chatbox.
 *
 * Keep all rendered strings CP1252-safe ASCII for OSRS bitmap fonts.
 */
object ColonySkillGuides {

    const val GUIDE_INTERFACE_ID = 119
    const val REFERENCE_GUIDE_INTERFACE_ID = 860
    const val TITLE_COMPONENT = 4
    const val CLOSE_COMPONENT = 7
    const val SWITCH_VIEW_COMPONENT = 8
    const val FIRST_LINE_COMPONENT = 10
    const val MAX_LINES = 200
    const val SCROLL_SCRIPT_ID = 2523

    data class SkillUnlock(
        val level: Int,
        val title: String,
        val category: String = "Unlocks",
        val detail: String = "",
        val announceOnLevelUp: Boolean = true,
    )

    data class DynamicSection(
        val title: String,
        val lines: List<String>,
    )

    data class SlayerTask(
        val monster: String,
        val remaining: Int,
        val total: Int,
        val location: String = "",
        val master: String = "",
        val notes: String = "",
    )

    data class SurvivorSkillMeta(
        val affinitySkill: Int = -1,
        val focusSkills: List<Int> = emptyList(),
    )

    val COLONY_SLAYER_TASK_ATTR = AttributeKey<SlayerTask>()
    val COLONY_SLAYER_STREAK_ATTR = AttributeKey<Int>()
    val COLONY_SLAYER_POINTS_ATTR = AttributeKey<Int>()
    val OPEN_SKILL_GUIDE_SKILL_ATTR = AttributeKey<Int>()
    val OPEN_SKILL_GUIDE_BIT_ATTR = AttributeKey<Int>()
    val OPEN_SKILL_GUIDE_LINES_ATTR = AttributeKey<Int>()

    /** Wired by ColonyParty so open guides highlight the survivor's Affinity / Focus skills. */
    @Volatile
    var survivorMetaProvider: ((Player) -> SurvivorSkillMeta?)? = null

    /** Optional hook invoked when Slayer task state changes so live viewers refresh automatically. */
    @Volatile
    var viewerResolver: ((Player) -> Player?)? = null

    private val unlocksBySkill = ConcurrentHashMap<Int, CopyOnWriteArrayList<SkillUnlock>>()
    private val dynamicHeaders = ConcurrentHashMap<Int, ConcurrentHashMap<String, (Player) -> DynamicSection?>>()

    init {
        resetToDefaults()
    }

    // =========================================================================
    // Editable Registry API
    // =========================================================================

    fun getUnlocks(skill: Int): List<SkillUnlock> =
        unlocksBySkill[skill]
            ?.toList()
            ?.sortedBy { it.level }
            .orEmpty()

    fun setUnlocks(skill: Int, unlocks: List<SkillUnlock>) {
        unlocksBySkill[skill] = CopyOnWriteArrayList(unlocks)
    }

    fun addUnlock(skill: Int, unlock: SkillUnlock) {
        unlocksBySkill.computeIfAbsent(skill) { CopyOnWriteArrayList() }.add(unlock)
    }

    fun removeUnlocks(skill: Int, predicate: (SkillUnlock) -> Boolean) {
        unlocksBySkill[skill]?.removeIf(predicate)
    }

    fun unlocksInRange(skill: Int, fromLevelInclusive: Int, toLevelInclusive: Int): List<SkillUnlock> {
        if (toLevelInclusive < fromLevelInclusive) return emptyList()
        return getUnlocks(skill).filter {
            it.announceOnLevelUp && it.level in fromLevelInclusive..toLevelInclusive
        }
    }

    fun registerDynamicHeader(skill: Int, key: String, provider: (Player) -> DynamicSection?) {
        dynamicHeaders.computeIfAbsent(skill) { ConcurrentHashMap() }[key] = provider
    }

    fun unregisterDynamicHeader(skill: Int, key: String) {
        dynamicHeaders[skill]?.remove(key)
    }

    fun resetToDefaults() {
        unlocksBySkill.clear()
        dynamicHeaders.clear()
        buildDefaultUnlocks().forEach { (skill, list) ->
            unlocksBySkill[skill] = CopyOnWriteArrayList(list)
        }
        registerDefaultDynamicHeaders()
    }

    // =========================================================================
    // Slayer Task Helper API
    // =========================================================================

    fun setSlayerTask(survivor: Player, task: SlayerTask?) {
        if (task == null) {
            survivor.attr.remove(COLONY_SLAYER_TASK_ATTR)
        } else {
            survivor.attr[COLONY_SLAYER_TASK_ATTR] = task
        }
        refreshOpenViewerFor(survivor, Skills.SLAYER)
    }

    fun getSlayerTask(survivor: Player): SlayerTask? = survivor.attr[COLONY_SLAYER_TASK_ATTR]

    fun setSlayerStats(survivor: Player, streak: Int, points: Int) {
        survivor.attr[COLONY_SLAYER_STREAK_ATTR] = streak.coerceAtLeast(0)
        survivor.attr[COLONY_SLAYER_POINTS_ATTR] = points.coerceAtLeast(0)
        refreshOpenViewerFor(survivor, Skills.SLAYER)
    }

    /**
     * Decrements the active Slayer task by 1 kill.
     * Clears the task and awards streak + points when remaining reaches 0.
     * Returns true if the survivor had an active task.
     */
    fun recordSlayerKill(survivor: Player, pointsOnComplete: Int = 10): Boolean {
        val task = survivor.attr[COLONY_SLAYER_TASK_ATTR] ?: return false
        val next = task.remaining - 1
        if (next <= 0) {
            survivor.attr.remove(COLONY_SLAYER_TASK_ATTR)
            val streak = (survivor.attr[COLONY_SLAYER_STREAK_ATTR] ?: 0) + 1
            val points = (survivor.attr[COLONY_SLAYER_POINTS_ATTR] ?: 0) + pointsOnComplete
            survivor.attr[COLONY_SLAYER_STREAK_ATTR] = streak
            survivor.attr[COLONY_SLAYER_POINTS_ATTR] = points
        } else {
            survivor.attr[COLONY_SLAYER_TASK_ATTR] = task.copy(remaining = next)
        }
        refreshOpenViewerFor(survivor, Skills.SLAYER)
        return true
    }

    private fun refreshOpenViewerFor(subject: Player, skill: Int) {
        val resolved = viewerResolver?.invoke(subject)
        if (resolved != null) {
            refreshIfOpen(resolved, subject, onlyIfSkill = skill)
            return
        }
        val activeObserver = subject.world.players.firstOrNull { p ->
            p.controlledSurvivor === subject
        }
        if (activeObserver != null) {
            refreshIfOpen(activeObserver, subject, onlyIfSkill = skill)
        } else {
            refreshIfOpen(subject, subject, onlyIfSkill = skill)
        }
    }

    private fun registerDefaultDynamicHeaders() {
        registerDynamicHeader(Skills.SLAYER, "slayer_task") { subject ->
            val task = subject.attr[COLONY_SLAYER_TASK_ATTR]
            val streak = subject.attr[COLONY_SLAYER_STREAK_ATTR] ?: 0
            val points = subject.attr[COLONY_SLAYER_POINTS_ATTR] ?: 0
            val lines = mutableListOf<String>()
            if (task != null) {
                val loc = if (task.location.isNotBlank()) " (${task.location})" else ""
                lines += "Task: <col=005f00>${task.remaining}/${task.total} ${task.monster}</col>$loc"
                if (task.master.isNotBlank()) lines += "Master: ${task.master}"
                if (task.notes.isNotBlank()) lines += "Notes: ${task.notes}"
            } else {
                lines += "Task: <col=46320a>None assigned</col>"
                lines += "Assigned Slayer tasks will appear here automatically."
            }
            lines += "Streak: $streak  |  Slayer Points: $points"
            DynamicSection("Current Slayer Task", lines)
        }
    }

    // =========================================================================
    // Native Interface 119 Renderer
    // =========================================================================

    fun open(viewer: Player, subject: Player, skill: Int, guideBit: Int) {
        val skillName = Skills.getSkillName(viewer.world, skill)
        val skills = subject.getSkills()
        val curLvl = skills.getCurrentLevel(skill)
        val baseLvl = skills.getBaseLevel(skill)
        val xp = skills.getCurrentXp(skill).toLong()

        val lines = buildList {
            add("<col=000080>${subject.username}</col> - Level <col=005f00>$curLvl/$baseLvl</col>  |  XP: <col=46320a>${formatInt(xp)}</col>")
            if (baseLvl < 99) {
                val nextXp = SkillSet.getXpForLevel(baseLvl + 1).toLong()
                val remaining = (nextXp - xp).coerceAtLeast(0L)
                add("Next level (${baseLvl + 1}) at ${formatInt(nextXp)} XP (${formatInt(remaining)} XP remaining)")
            } else {
                add("<col=005f00>Maximum level reached (99)!</col>")
            }

            survivorMetaProvider?.invoke(subject)?.let { meta ->
                when {
                    meta.affinitySkill == skill -> add("Specialty: <col=8b4513>Affinity Skill</col>")
                    skill in meta.focusSkills -> add("Specialty: <col=005f00>Focus Skill</col>")
                }
            }

            // Dynamic sections (e.g., Slayer task) render at the very top above unlocks.
            dynamicHeaders[skill]?.values?.forEach { provider ->
                val section = runCatching { provider(subject) }.getOrNull() ?: return@forEach
                add("")
                add("<col=46320a>--- ${section.title} ---</col>")
                section.lines.forEach { add(it) }
            }

            // Unlock entries grouped by category in stable declaration order.
            val entries = getUnlocks(skill)
            if (entries.isNotEmpty()) {
                val grouped = LinkedHashMap<String, MutableList<SkillUnlock>>()
                for (entry in entries) {
                    grouped.getOrPut(entry.category) { mutableListOf() }.add(entry)
                }
                for ((category, items) in grouped) {
                    add("")
                    add("<col=46320a>--- $category ---</col>")
                    for (item in items) {
                        val color = if (baseLvl >= item.level) "005f00" else "7c0808"
                        val detail = if (item.detail.isNotBlank()) " (${item.detail})" else ""
                        add("<col=$color>Lv ${item.level}</col> - ${item.title}$detail")
                    }
                }
            } else {
                add("")
                add("No guide entries registered yet for $skillName.")
            }
        }.take(MAX_LINES)

        val prevLines = viewer.attr[OPEN_SKILL_GUIDE_LINES_ATTR] ?: 0
        viewer.attr[OPEN_SKILL_GUIDE_SKILL_ATTR] = skill
        viewer.attr[OPEN_SKILL_GUIDE_BIT_ATTR] = guideBit

        if (!viewer.isInterfaceVisible(GUIDE_INTERFACE_ID)) {
            viewer.setInterfaceUnderlay(color = -1, transparency = -1)
            viewer.openInterface(interfaceId = GUIDE_INTERFACE_ID, dest = InterfaceDestination.MAIN_SCREEN, isModal = true)
        }
        viewer.setComponentHidden(GUIDE_INTERFACE_ID, SWITCH_VIEW_COMPONENT, false)
        viewer.setComponentText(GUIDE_INTERFACE_ID, TITLE_COMPONENT, "$skillName Guide")

        for (i in lines.indices) {
            viewer.setComponentText(GUIDE_INTERFACE_ID, FIRST_LINE_COMPONENT + i, lines[i])
        }
        for (i in lines.size until prevLines) {
            viewer.setComponentText(GUIDE_INTERFACE_ID, FIRST_LINE_COMPONENT + i, "")
        }
        viewer.attr[OPEN_SKILL_GUIDE_LINES_ATTR] = lines.size
        viewer.runClientScript(ClientScript(id = SCROLL_SCRIPT_ID), 1, lines.size)
    }

    fun openClassicReference(viewer: Player, guideBit: Int) {
        viewer.attr.remove(OPEN_SKILL_GUIDE_SKILL_ATTR)
        viewer.attr.remove(OPEN_SKILL_GUIDE_LINES_ATTR)
        viewer.runClientScript(CommonClientScripts.MAIN_MODAL_OPEN, -1, -3)
        viewer.openInterface(interfaceId = REFERENCE_GUIDE_INTERFACE_ID, dest = InterfaceDestination.MAIN_SCREEN, isModal = true)
        viewer.runClientScript(ClientScript("skill_guide_v2_init"), guideBit, 0)
        viewer.setInterfaceEvents(interfaceId = REFERENCE_GUIDE_INTERFACE_ID, component = 7, range = 0..200, setting = InterfaceEvent.ClickOp1)
    }

    fun refreshIfOpen(viewer: Player, subject: Player, onlyIfSkill: Int? = null) {
        if (!viewer.isInterfaceVisible(GUIDE_INTERFACE_ID)) return
        val skill = viewer.attr[OPEN_SKILL_GUIDE_SKILL_ATTR] ?: return
        if (onlyIfSkill != null && skill != onlyIfSkill) return
        val bit = viewer.attr[OPEN_SKILL_GUIDE_BIT_ATTR] ?: 1
        open(viewer, subject, skill, bit)
    }

    fun close(viewer: Player) {
        if (viewer.isInterfaceVisible(GUIDE_INTERFACE_ID)) {
            viewer.closeInterface(InterfaceDestination.MAIN_SCREEN)
        }
        viewer.attr.remove(OPEN_SKILL_GUIDE_SKILL_ATTR)
        viewer.attr.remove(OPEN_SKILL_GUIDE_BIT_ATTR)
        viewer.attr.remove(OPEN_SKILL_GUIDE_LINES_ATTR)
    }

    private fun formatInt(value: Long): String =
        NumberFormat.getIntegerInstance(Locale.US).format(value)

    // =========================================================================
    // Default Unlock Registry (All 23 OSRS Skills)
    // =========================================================================

    private fun buildDefaultUnlocks(): Map<Int, List<SkillUnlock>> = mapOf(
        Skills.ATTACK to listOf(
            SkillUnlock(1, "Bronze weapons", "Melee Weapons"),
            SkillUnlock(1, "Iron weapons", "Melee Weapons"),
            SkillUnlock(5, "Steel weapons", "Melee Weapons"),
            SkillUnlock(10, "Black weapons", "Melee Weapons"),
            SkillUnlock(20, "Mithril weapons", "Melee Weapons"),
            SkillUnlock(30, "Adamant weapons", "Melee Weapons"),
            SkillUnlock(40, "Rune weapons", "Melee Weapons"),
            SkillUnlock(50, "Granite maul & leaf-bladed sword", "Melee Weapons"),
            SkillUnlock(60, "Dragon weapons", "Melee Weapons"),
            SkillUnlock(70, "Abyssal whip & Barrows weapons", "Melee Weapons"),
            SkillUnlock(75, "Godswords & Abyssal tentacle", "Melee Weapons"),
            SkillUnlock(80, "Blade of saeldor & Ghrazi rapier", "Melee Weapons"),
        ),
        Skills.STRENGTH to listOf(
            SkillUnlock(1, "Increased melee max hit", "Combat", announceOnLevelUp = false),
            SkillUnlock(5, "Black & White warhammers", "Weapons"),
            SkillUnlock(20, "Mithril halberd (with 10 Attack)", "Weapons"),
            SkillUnlock(30, "Adamant halberd (with 15 Attack)", "Weapons"),
            SkillUnlock(40, "Rune halberd (with 20 Attack)", "Weapons"),
            SkillUnlock(50, "Granite maul (with 50 Attack)", "Weapons"),
            SkillUnlock(60, "Tzhaar-ket-om (Obsidian maul)", "Weapons"),
            SkillUnlock(70, "Dharok's greataxe (with 70 Attack)", "Weapons"),
        ),
        Skills.DEFENCE to listOf(
            SkillUnlock(1, "Bronze & Iron armour", "Armour"),
            SkillUnlock(5, "Steel armour", "Armour"),
            SkillUnlock(10, "Black & White armour", "Armour"),
            SkillUnlock(20, "Mithril & Studded leather armour", "Armour"),
            SkillUnlock(30, "Adamant & Proselyte armour", "Armour"),
            SkillUnlock(40, "Rune & Green d'hide body", "Armour"),
            SkillUnlock(45, "Berserker & Archer helms", "Armour"),
            SkillUnlock(50, "Granite armour", "Armour"),
            SkillUnlock(60, "Dragon armour", "Armour"),
            SkillUnlock(65, "Chivalry prayer (with 60 Prayer)", "Prayers"),
            SkillUnlock(70, "Barrows, Piety, Rigour & Augury", "Armour"),
            SkillUnlock(75, "Serpentine & Primordial gear", "Armour"),
        ),
        Skills.RANGED to listOf(
            SkillUnlock(1, "Shortbow, longbow & bronze/iron arrows", "Bows & Arrows"),
            SkillUnlock(5, "Oak bows & steel arrows", "Bows & Arrows"),
            SkillUnlock(20, "Willow bows & mithril arrows", "Bows & Arrows"),
            SkillUnlock(30, "Maple bows & adamant arrows", "Bows & Arrows"),
            SkillUnlock(40, "Yew bows & rune arrows", "Bows & Arrows"),
            SkillUnlock(50, "Magic bows & amethyst arrows", "Bows & Arrows"),
            SkillUnlock(61, "Rune crossbow", "Crossbows"),
            SkillUnlock(70, "Karil's crossbow & Crystal bow", "Weapons"),
            SkillUnlock(75, "Toxic blowpipe & Twisted buckler", "Weapons"),
            SkillUnlock(1, "Leather armour", "Armour"),
            SkillUnlock(20, "Studded leather armour", "Armour"),
            SkillUnlock(40, "Green dragonhide", "Armour"),
            SkillUnlock(50, "Blue dragonhide", "Armour"),
            SkillUnlock(60, "Red dragonhide", "Armour"),
            SkillUnlock(70, "Black dragonhide & Armadyl armour", "Armour"),
        ),
        Skills.PRAYER to listOf(
            SkillUnlock(1, "Thick Skin", "Prayers", "+5% Defence"),
            SkillUnlock(4, "Burst of Strength", "Prayers", "+5% Strength"),
            SkillUnlock(7, "Clarity of Thought", "Prayers", "+5% Attack"),
            SkillUnlock(8, "Sharp Eye", "Prayers", "+5% Ranged"),
            SkillUnlock(9, "Mystic Will", "Prayers", "+5% Magic"),
            SkillUnlock(10, "Rock Skin", "Prayers", "+10% Defence"),
            SkillUnlock(13, "Superhuman Strength", "Prayers", "+10% Strength"),
            SkillUnlock(16, "Improved Reflexes", "Prayers", "+10% Attack"),
            SkillUnlock(19, "Rapid Restore", "Prayers", "2x stat restore"),
            SkillUnlock(22, "Rapid Heal", "Prayers", "2x HP restore"),
            SkillUnlock(25, "Protect Item", "Prayers"),
            SkillUnlock(26, "Hawk Eye", "Prayers", "+10% Ranged"),
            SkillUnlock(27, "Mystic Lore", "Prayers", "+10% Magic"),
            SkillUnlock(28, "Steel Skin", "Prayers", "+15% Defence"),
            SkillUnlock(31, "Ultimate Strength", "Prayers", "+15% Strength"),
            SkillUnlock(34, "Incredible Reflexes", "Prayers", "+15% Attack"),
            SkillUnlock(37, "Protect from Magic", "Prayers"),
            SkillUnlock(40, "Protect from Missiles", "Prayers"),
            SkillUnlock(43, "Protect from Melee", "Prayers"),
            SkillUnlock(44, "Eagle Eye", "Prayers", "+15% Ranged"),
            SkillUnlock(45, "Mystic Might", "Prayers", "+15% Magic"),
            SkillUnlock(46, "Retribution", "Prayers"),
            SkillUnlock(49, "Redemption", "Prayers"),
            SkillUnlock(52, "Smite", "Prayers"),
            SkillUnlock(55, "Preserve", "Scroll Prayers", "Requires scroll"),
            SkillUnlock(60, "Chivalry", "Scroll Prayers", "Requires scroll & 65 Def"),
            SkillUnlock(70, "Piety", "Scroll Prayers", "Requires scroll & 70 Def"),
            SkillUnlock(74, "Rigour", "Scroll Prayers", "Requires scroll & 70 Def"),
            SkillUnlock(77, "Augury", "Scroll Prayers", "Requires scroll & 70 Def"),
        ),
        Skills.MAGIC to listOf(
            SkillUnlock(1, "Wind Strike", "Combat Spells", "Max hit 2"),
            SkillUnlock(5, "Water Strike", "Combat Spells", "Max hit 4"),
            SkillUnlock(9, "Earth Strike", "Combat Spells", "Max hit 6"),
            SkillUnlock(13, "Fire Strike", "Combat Spells", "Max hit 8"),
            SkillUnlock(17, "Wind Bolt", "Combat Spells", "Max hit 9"),
            SkillUnlock(23, "Water Bolt", "Combat Spells", "Max hit 10"),
            SkillUnlock(29, "Earth Bolt", "Combat Spells", "Max hit 11"),
            SkillUnlock(35, "Fire Bolt", "Combat Spells", "Max hit 12"),
            SkillUnlock(41, "Wind Blast", "Combat Spells", "Max hit 13"),
            SkillUnlock(47, "Water Blast", "Combat Spells", "Max hit 14"),
            SkillUnlock(53, "Earth Blast", "Combat Spells", "Max hit 15"),
            SkillUnlock(59, "Fire Blast", "Combat Spells", "Max hit 16"),
            SkillUnlock(62, "Wind Wave", "Combat Spells", "Max hit 17"),
            SkillUnlock(65, "Water Wave", "Combat Spells", "Max hit 18"),
            SkillUnlock(70, "Earth Wave", "Combat Spells", "Max hit 19"),
            SkillUnlock(75, "Fire Wave", "Combat Spells", "Max hit 20"),
            SkillUnlock(81, "Wind Surge", "Combat Spells", "Max hit 21"),
            SkillUnlock(85, "Water Surge", "Combat Spells", "Max hit 22"),
            SkillUnlock(90, "Earth Surge", "Combat Spells", "Max hit 23"),
            SkillUnlock(95, "Fire Surge", "Combat Spells", "Max hit 24"),
            SkillUnlock(25, "Varrock Teleport", "Utility & Teleports"),
            SkillUnlock(31, "Lumbridge Teleport", "Utility & Teleports"),
            SkillUnlock(37, "Falador Teleport", "Utility & Teleports"),
            SkillUnlock(45, "Camelot Teleport", "Utility & Teleports"),
            SkillUnlock(51, "Ardougne Teleport", "Utility & Teleports"),
            SkillUnlock(55, "High Level Alchemy", "Utility & Teleports"),
        ),
        Skills.RUNECRAFTING to listOf(
            SkillUnlock(1, "Air runes", "Runes"),
            SkillUnlock(2, "Mind runes", "Runes"),
            SkillUnlock(5, "Water runes", "Runes"),
            SkillUnlock(9, "Earth runes", "Runes"),
            SkillUnlock(14, "Fire runes", "Runes"),
            SkillUnlock(20, "Body runes", "Runes"),
            SkillUnlock(27, "Cosmic runes", "Runes"),
            SkillUnlock(35, "Chaos runes", "Runes"),
            SkillUnlock(44, "Nature runes", "Runes"),
            SkillUnlock(54, "Law runes", "Runes"),
            SkillUnlock(65, "Death runes", "Runes"),
            SkillUnlock(77, "Blood runes", "Runes"),
            SkillUnlock(90, "Soul runes", "Runes"),
            SkillUnlock(95, "Wrath runes", "Runes"),
        ),
        Skills.CONSTRUCTION to listOf(
            SkillUnlock(1, "Camp basics & shelter foundations", "Settlement"),
            SkillUnlock(10, "Storage crates & benches", "Settlement"),
            SkillUnlock(20, "Workbenches & workshop stations", "Settlement"),
            SkillUnlock(30, "Walls, gates & camp defences", "Settlement"),
            SkillUnlock(45, "Upgraded crafting stations", "Settlement"),
            SkillUnlock(60, "Fortified watchtowers & shrines", "Settlement"),
            SkillUnlock(75, "Masterwork halls & memorials", "Settlement"),
        ),
        Skills.HITPOINTS to listOf(
            SkillUnlock(10, "Starting Hitpoints (10 max HP)", "Vitality", announceOnLevelUp = false),
            SkillUnlock(25, "Hardened survivor (25 max HP)", "Vitality"),
            SkillUnlock(50, "Veteran vitality (50 max HP)", "Vitality"),
            SkillUnlock(75, "Seasoned endurance (75 max HP)", "Vitality"),
            SkillUnlock(99, "Peak vitality (99 max HP)", "Vitality"),
        ),
        Skills.AGILITY to listOf(
            SkillUnlock(1, "Draynor Village rooftop & basic shortcuts", "Courses & Shortcuts"),
            SkillUnlock(10, "Draynor rooftop course", "Courses & Shortcuts"),
            SkillUnlock(20, "Al Kharid rooftop course", "Courses & Shortcuts"),
            SkillUnlock(30, "Varrock rooftop course", "Courses & Shortcuts"),
            SkillUnlock(40, "Canifis rooftop course", "Courses & Shortcuts"),
            SkillUnlock(50, "Falador rooftop course", "Courses & Shortcuts"),
            SkillUnlock(60, "Seers' Village rooftop course", "Courses & Shortcuts"),
            SkillUnlock(70, "Taverley Dungeon pipe shortcut", "Courses & Shortcuts"),
            SkillUnlock(80, "Rellekka rooftop course", "Courses & Shortcuts"),
            SkillUnlock(90, "Ardougne rooftop course", "Courses & Shortcuts"),
        ),
        Skills.HERBLORE to listOf(
            SkillUnlock(1, "Clean grimy guam leaf", "Herb Cleaning"),
            SkillUnlock(25, "Clean grimy ranarr weed", "Herb Cleaning"),
            SkillUnlock(40, "Clean grimy irit leaf", "Herb Cleaning"),
            SkillUnlock(54, "Clean grimy kwuarm", "Herb Cleaning"),
            SkillUnlock(59, "Clean grimy snapdragon", "Herb Cleaning"),
            SkillUnlock(65, "Clean grimy cadantine", "Herb Cleaning"),
            SkillUnlock(70, "Clean grimy dwarf weed", "Herb Cleaning"),
            SkillUnlock(3, "Attack potion", "Potions", "Guam + eye of newt"),
            SkillUnlock(38, "Prayer potion", "Potions", "Ranarr + snape grass"),
            SkillUnlock(45, "Super attack potion", "Potions", "Irit + eye of newt"),
            SkillUnlock(55, "Super strength potion", "Potions", "Kwuarm + limpwurt root"),
            SkillUnlock(63, "Super restore potion", "Potions", "Snapdragon + red spiders' eggs"),
            SkillUnlock(66, "Super defence potion", "Potions", "Cadantine + white berries"),
            SkillUnlock(72, "Ranging potion", "Potions", "Dwarf weed + wine of Zamorak"),
        ),
        Skills.THIEVING to listOf(
            SkillUnlock(1, "Pickpocket Men & Women", "Pickpocketing"),
            SkillUnlock(5, "Baker's stall", "Stalls"),
            SkillUnlock(10, "Pickpocket Farmers", "Pickpocketing"),
            SkillUnlock(25, "Pickpocket Warriors", "Pickpocketing"),
            SkillUnlock(38, "Pickpocket Master Farmers", "Pickpocketing"),
            SkillUnlock(40, "Pickpocket Guards", "Pickpocketing"),
            SkillUnlock(55, "Pickpocket Ardougne Knights", "Pickpocketing"),
            SkillUnlock(70, "Pickpocket Paladins", "Pickpocketing"),
            SkillUnlock(80, "Pickpocket Heroes", "Pickpocketing"),
            SkillUnlock(85, "Pickpocket Elves", "Pickpocketing"),
        ),
        Skills.CRAFTING to listOf(
            SkillUnlock(1, "Spin wool into ball of wool", "Spinning"),
            SkillUnlock(10, "Spin flax into bow string", "Spinning"),
            SkillUnlock(1, "Leather gloves & boots", "Leather"),
            SkillUnlock(14, "Leather body", "Leather"),
            SkillUnlock(20, "Cut uncut sapphire", "Gems"),
            SkillUnlock(27, "Cut uncut emerald", "Gems"),
            SkillUnlock(34, "Cut uncut ruby", "Gems"),
            SkillUnlock(43, "Cut uncut diamond", "Gems"),
            SkillUnlock(63, "Green dragonhide body", "Leather"),
            SkillUnlock(71, "Blue dragonhide body", "Leather"),
            SkillUnlock(77, "Red dragonhide body", "Leather"),
            SkillUnlock(84, "Black dragonhide body", "Leather"),
        ),
        Skills.FLETCHING to listOf(
            SkillUnlock(1, "Arrow shafts & headless arrows", "Arrows"),
            SkillUnlock(5, "Shortbow (u) & string shortbow", "Bows"),
            SkillUnlock(10, "Longbow (u) & string longbow", "Bows"),
            SkillUnlock(20, "Oak shortbow", "Bows"),
            SkillUnlock(25, "Oak longbow", "Bows"),
            SkillUnlock(35, "Willow shortbow", "Bows"),
            SkillUnlock(40, "Willow longbow", "Bows"),
            SkillUnlock(50, "Maple shortbow", "Bows"),
            SkillUnlock(55, "Maple longbow", "Bows"),
            SkillUnlock(65, "Yew shortbow", "Bows"),
            SkillUnlock(70, "Yew longbow", "Bows"),
            SkillUnlock(80, "Magic shortbow", "Bows"),
            SkillUnlock(85, "Magic longbow", "Bows"),
        ),
        Skills.SLAYER to listOf(
            SkillUnlock(1, "Goblins, rats, cows & basic pests", "Slayer Monsters"),
            SkillUnlock(5, "Crawling hands", "Slayer Monsters"),
            SkillUnlock(10, "Cave bugs", "Slayer Monsters"),
            SkillUnlock(15, "Banshees", "Slayer Monsters"),
            SkillUnlock(20, "Rockslugs", "Slayer Monsters"),
            SkillUnlock(30, "Pyrefiends", "Slayer Monsters"),
            SkillUnlock(40, "Basilisks", "Slayer Monsters"),
            SkillUnlock(45, "Infernal mages", "Slayer Monsters"),
            SkillUnlock(50, "Bloodvelds", "Slayer Monsters"),
            SkillUnlock(55, "Turoths", "Slayer Monsters"),
            SkillUnlock(60, "Aberrant spectres", "Slayer Monsters"),
            SkillUnlock(65, "Dust devils", "Slayer Monsters"),
            SkillUnlock(70, "Kurasks", "Slayer Monsters"),
            SkillUnlock(75, "Gargoyles", "Slayer Monsters"),
            SkillUnlock(80, "Nechryael", "Slayer Monsters"),
            SkillUnlock(85, "Abyssal demons", "Slayer Monsters"),
            SkillUnlock(91, "Cerberus", "Slayer Monsters"),
            SkillUnlock(95, "Alchemical Hydra", "Slayer Monsters"),
        ),
        Skills.HUNTER to listOf(
            SkillUnlock(1, "Crimson swifts (bird snare)", "Trapping"),
            SkillUnlock(9, "Copper longtails", "Trapping"),
            SkillUnlock(19, "Tropical wagtails", "Trapping"),
            SkillUnlock(29, "Swamp lizards (net trap)", "Trapping"),
            SkillUnlock(43, "Spotted kebbits (falconry)", "Trapping"),
            SkillUnlock(53, "Grey chinchompas (box trap)", "Trapping"),
            SkillUnlock(63, "Red chinchompas (box trap)", "Trapping"),
            SkillUnlock(73, "Black chinchompas (box trap)", "Trapping"),
            SkillUnlock(83, "Dragon implings", "Implings"),
        ),
        Skills.MINING to listOf(
            SkillUnlock(1, "Clay, copper & tin rocks", "Ores & Rocks"),
            SkillUnlock(15, "Iron rocks", "Ores & Rocks"),
            SkillUnlock(20, "Silver rocks", "Ores & Rocks"),
            SkillUnlock(30, "Coal rocks", "Ores & Rocks"),
            SkillUnlock(40, "Gold rocks", "Ores & Rocks"),
            SkillUnlock(55, "Mithril rocks", "Ores & Rocks"),
            SkillUnlock(70, "Adamantite rocks", "Ores & Rocks"),
            SkillUnlock(85, "Runite rocks", "Ores & Rocks"),
            SkillUnlock(1, "Bronze & Iron pickaxes", "Pickaxes"),
            SkillUnlock(6, "Steel pickaxe", "Pickaxes"),
            SkillUnlock(21, "Mithril pickaxe", "Pickaxes"),
            SkillUnlock(31, "Adamant pickaxe", "Pickaxes"),
            SkillUnlock(41, "Rune pickaxe", "Pickaxes"),
            SkillUnlock(61, "Dragon, Infernal & Crystal pickaxes", "Pickaxes"),
        ),
        Skills.SMITHING to listOf(
            SkillUnlock(1, "Bronze bars & bronze dagger", "Smelting & Smithing"),
            SkillUnlock(5, "Bronze scimitar", "Smelting & Smithing"),
            SkillUnlock(15, "Iron bars & iron dagger", "Smelting & Smithing"),
            SkillUnlock(18, "Bronze platebody", "Smelting & Smithing"),
            SkillUnlock(20, "Silver bars & iron scimitar", "Smelting & Smithing"),
            SkillUnlock(30, "Steel bars & steel dagger", "Smelting & Smithing"),
            SkillUnlock(33, "Iron platebody", "Smelting & Smithing"),
            SkillUnlock(35, "Steel scimitar", "Smelting & Smithing"),
            SkillUnlock(40, "Gold bars", "Smelting & Smithing"),
            SkillUnlock(48, "Steel platebody", "Smelting & Smithing"),
            SkillUnlock(50, "Mithril bars & mithril dagger", "Smelting & Smithing"),
            SkillUnlock(55, "Mithril scimitar", "Smelting & Smithing"),
            SkillUnlock(68, "Mithril platebody", "Smelting & Smithing"),
            SkillUnlock(70, "Adamant bars & adamant dagger", "Smelting & Smithing"),
            SkillUnlock(75, "Adamant scimitar", "Smelting & Smithing"),
            SkillUnlock(85, "Runite bars & rune dagger", "Smelting & Smithing"),
            SkillUnlock(88, "Adamant platebody", "Smelting & Smithing"),
            SkillUnlock(90, "Rune scimitar", "Smelting & Smithing"),
            SkillUnlock(99, "Rune platebody", "Smelting & Smithing"),
        ),
        Skills.FISHING to listOf(
            SkillUnlock(1, "Raw shrimps", "Small Net"),
            SkillUnlock(15, "Raw anchovies", "Small Net"),
            SkillUnlock(5, "Raw sardine", "Bait"),
            SkillUnlock(10, "Raw herring", "Bait"),
            SkillUnlock(25, "Raw pike", "Bait"),
            SkillUnlock(20, "Raw trout", "Fly Lure"),
            SkillUnlock(30, "Raw salmon", "Fly Lure"),
            SkillUnlock(40, "Raw lobster", "Lobster Pot"),
            SkillUnlock(35, "Raw tuna", "Harpoon"),
            SkillUnlock(50, "Raw swordfish", "Harpoon"),
            SkillUnlock(76, "Raw shark", "Harpoon"),
        ),
        Skills.COOKING to listOf(
            SkillUnlock(1, "Shrimps, anchovies, chicken, beef & bread", "Food"),
            SkillUnlock(15, "Trout", "Food"),
            SkillUnlock(25, "Salmon", "Food"),
            SkillUnlock(30, "Tuna & karambwan", "Food"),
            SkillUnlock(40, "Lobster", "Food"),
            SkillUnlock(45, "Swordfish", "Food"),
            SkillUnlock(62, "Monkfish", "Food"),
            SkillUnlock(80, "Shark", "Food"),
        ),
        Skills.FIREMAKING to listOf(
            SkillUnlock(1, "Normal logs", "Fires"),
            SkillUnlock(15, "Oak logs", "Fires"),
            SkillUnlock(30, "Willow logs", "Fires"),
            SkillUnlock(45, "Maple logs", "Fires"),
            SkillUnlock(60, "Yew logs", "Fires"),
            SkillUnlock(75, "Magic logs", "Fires"),
        ),
        Skills.WOODCUTTING to listOf(
            SkillUnlock(1, "Regular, evergreen & dead trees", "Trees"),
            SkillUnlock(15, "Oak trees", "Trees"),
            SkillUnlock(30, "Willow trees", "Trees"),
            SkillUnlock(35, "Teak trees", "Trees"),
            SkillUnlock(45, "Maple trees", "Trees"),
            SkillUnlock(50, "Mahogany trees", "Trees"),
            SkillUnlock(60, "Yew trees", "Trees"),
            SkillUnlock(75, "Magic trees", "Trees"),
            SkillUnlock(90, "Redwood trees", "Trees"),
            SkillUnlock(1, "Bronze & Iron axes", "Axes"),
            SkillUnlock(6, "Steel axe", "Axes"),
            SkillUnlock(11, "Black axe", "Axes"),
            SkillUnlock(21, "Mithril axe", "Axes"),
            SkillUnlock(31, "Adamant axe", "Axes"),
            SkillUnlock(41, "Rune axe", "Axes"),
            SkillUnlock(61, "Dragon, Infernal & Crystal axes", "Axes"),
        ),
        Skills.FARMING to listOf(
            SkillUnlock(1, "Potatoes & wheat foraging", "Crops"),
            SkillUnlock(5, "Onions", "Crops"),
            SkillUnlock(7, "Cabbages", "Crops"),
            SkillUnlock(9, "Guam leaf herb", "Herbs"),
            SkillUnlock(15, "Oak tree patch", "Trees"),
            SkillUnlock(30, "Willow tree patch", "Trees"),
            SkillUnlock(32, "Ranarr weed herb", "Herbs"),
            SkillUnlock(44, "Irit leaf herb", "Herbs"),
            SkillUnlock(56, "Kwuarm herb", "Herbs"),
            SkillUnlock(62, "Snapdragon herb", "Herbs"),
            SkillUnlock(67, "Cadantine herb", "Herbs"),
            SkillUnlock(79, "Dwarf weed herb", "Herbs"),
        ),
    )
}
