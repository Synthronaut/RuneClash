package org.alter.plugins.content.runeclash

import kotlin.random.Random
import org.alter.api.Skills
import org.alter.api.ext.message
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player

/**
 * Live Survival Slayer task assignment, NPC death kill tracking, streak/points/XP rewards,
 * cancellation, and save/reload serialization.
 *
 * Syncs directly into [ColonySkillGuides]'s dynamic "Current Slayer Task" header so opening
 * the Slayer skill guide always reflects live progress.
 */
object ColonySlayer {

    data class TaskDef(
        val monster: String,
        val minSlayer: Int,
        val minCombat: Int,
        val minCount: Int,
        val maxCount: Int,
        val location: String,
        val keywords: List<String>,
        val basePoints: Int = 10,
    )

    val taskPool: List<TaskDef> = listOf(
        // Low tier
        TaskDef("Rats", 1, 1, 12, 25, "Lumbridge", listOf("rat")),
        TaskDef("Goblins", 1, 1, 15, 30, "Lumbridge", listOf("goblin")),
        TaskDef("Cows", 1, 1, 12, 25, "Lumbridge Pasture", listOf("cow")),
        TaskDef("Spiders", 1, 1, 12, 25, "Lumbridge", listOf("spider")),
        TaskDef("Skeletons", 1, 1, 12, 25, "Lumbridge Swamp / Sewers", listOf("skeleton")),
        TaskDef("Zombies", 1, 1, 12, 25, "Draynor Sewers", listOf("zombie")),
        // Mid tier
        TaskDef("Crawling hands", 5, 15, 15, 30, "Slayer Tower", listOf("crawling hand"), basePoints = 12),
        TaskDef("Cave bugs", 10, 15, 12, 24, "Lumbridge Swamp Caves", listOf("cave bug"), basePoints = 12),
        TaskDef("Banshees", 15, 20, 15, 30, "Slayer Tower", listOf("banshee"), basePoints = 14),
        TaskDef("Hill Giants", 1, 25, 15, 30, "Edgeville Dungeon", listOf("hill giant"), basePoints = 14),
        TaskDef("Pyrefiends", 30, 35, 15, 30, "Fremennik Slayer Dungeon", listOf("pyrefiend"), basePoints = 16),
        TaskDef("Moss Giants", 1, 35, 15, 30, "Varrock Sewers", listOf("moss giant"), basePoints = 16),
        TaskDef("Basilisks", 40, 45, 15, 30, "Fremennik Slayer Dungeon", listOf("basilisk"), basePoints = 18),
        // High tier
        TaskDef("Bloodvelds", 50, 55, 20, 35, "Slayer Tower", listOf("bloodveld"), basePoints = 20),
        TaskDef("Aberrant spectres", 60, 65, 20, 35, "Slayer Tower", listOf("aberrant spectre"), basePoints = 22),
        TaskDef("Dust devils", 65, 70, 20, 40, "Smoke Dungeon", listOf("dust devil"), basePoints = 24),
        TaskDef("Gargoyles", 75, 75, 20, 40, "Slayer Tower", listOf("gargoyle"), basePoints = 26),
        TaskDef("Nechryael", 80, 80, 20, 40, "Slayer Tower", listOf("nechryael"), basePoints = 28),
        TaskDef("Abyssal demons", 85, 85, 20, 45, "Slayer Tower", listOf("abyssal demon"), basePoints = 30),
    )

    fun assignTask(survivor: Player, random: Random = Random.Default): ColonySkillGuides.SlayerTask {
        ColonySkillGuides.getSlayerTask(survivor)?.let { return it }
        val slayerLvl = survivor.getSkills().getBaseLevel(Skills.SLAYER)
        val combatLvl = survivor.combatLevel
        val eligible = taskPool.filter { slayerLvl >= it.minSlayer && combatLvl >= it.minCombat }
        val chosen = eligible.randomOrNull(random) ?: taskPool.first()
        val count = random.nextInt(chosen.minCount, chosen.maxCount + 1)
        val task = ColonySkillGuides.SlayerTask(
            monster = chosen.monster,
            remaining = count,
            total = count,
            location = chosen.location,
            master = "Survival Board",
        )
        ColonySkillGuides.setSlayerTask(survivor, task)
        return task
    }

    fun matchesTask(task: ColonySkillGuides.SlayerTask, npcName: String): Boolean {
        val lower = npcName.lowercase()
        val def = taskPool.firstOrNull { it.monster.equals(task.monster, ignoreCase = true) }
        if (def != null) {
            return def.keywords.any { lower.contains(it) }
        }
        val stem = task.monster.lowercase().removeSuffix("s")
        return stem.isNotEmpty() && lower.contains(stem)
    }

    fun onNpcKilled(killer: Player, npc: Npc, observer: Player?) {
        val task = ColonySkillGuides.getSlayerTask(killer) ?: return
        if (!matchesTask(task, npc.def.name)) return

        val killXp = if (npc.combatDef.slayerXp > 0.0) {
            npc.combatDef.slayerXp
        } else {
            maxOf(10, npc.combatDef.hitpoints).toDouble()
        }
        killer.addXp(Skills.SLAYER, killXp)

        val pts = taskPool.firstOrNull { it.monster.equals(task.monster, ignoreCase = true) }?.basePoints ?: 10
        ColonySkillGuides.recordSlayerKill(killer, pointsOnComplete = pts)

        val after = ColonySkillGuides.getSlayerTask(killer)
        val recipient = observer ?: killer
        if (after == null) {
            killer.addXp(Skills.SLAYER, task.total * 10.0)
            val streak = killer.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] ?: 0
            val totalPts = killer.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] ?: 0
            recipient.message(
                "<col=ffe680>[Slayer]</col> <col=7ce88c>${killer.username}</col> completed their " +
                    "<col=ffd382>${task.monster}</col> task! Streak: $streak (+$pts pts, total $totalPts)."
            )
        } else if (after.remaining <= 3 || after.remaining % 5 == 0) {
            recipient.message(
                "<col=9cd8ff>[Slayer]</col> <col=ffd382>${killer.username}</col>: " +
                    "${after.remaining}/${after.total} ${after.monster} remaining."
            )
        }
    }

    fun cancelTask(survivor: Player): String {
        val task = ColonySkillGuides.getSlayerTask(survivor)
            ?: return "${survivor.username} has no active Slayer task."
        val points = survivor.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] ?: 0
        val streak = survivor.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] ?: 0
        return if (points >= 30) {
            ColonySkillGuides.setSlayerStats(survivor, streak = streak, points = points - 30)
            ColonySkillGuides.setSlayerTask(survivor, null)
            "Cancelled ${task.monster} task (-30 Slayer points; streak $streak preserved)."
        } else {
            ColonySkillGuides.setSlayerStats(survivor, streak = 0, points = points)
            ColonySkillGuides.setSlayerTask(survivor, null)
            "Cancelled ${task.monster} task (streak reset to 0)."
        }
    }

    private fun sanitize(value: String): String =
        value.replace("|", "/").replace("\r", " ").replace("\n", " ").trim()

    fun encodeForSave(survivor: Player): String {
        val streak = (survivor.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] ?: 0).coerceAtLeast(0)
        val points = (survivor.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] ?: 0).coerceAtLeast(0)
        val task = ColonySkillGuides.getSlayerTask(survivor) ?: return "$streak|$points"
        return listOf(
            streak.toString(),
            points.toString(),
            sanitize(task.monster),
            task.remaining.coerceAtLeast(1).toString(),
            task.total.coerceAtLeast(1).toString(),
            sanitize(task.location),
            sanitize(task.master),
        ).joinToString("|")
    }

    fun restoreFromSave(survivor: Player, raw: String?) {
        if (raw.isNullOrBlank()) {
            survivor.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] = 0
            survivor.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] = 0
            survivor.attr.remove(ColonySkillGuides.COLONY_SLAYER_TASK_ATTR)
            return
        }
        val parts = raw.split("|")
        val streak = parts.getOrNull(0)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val points = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        survivor.attr[ColonySkillGuides.COLONY_SLAYER_STREAK_ATTR] = streak
        survivor.attr[ColonySkillGuides.COLONY_SLAYER_POINTS_ATTR] = points
        if (parts.size >= 5) {
            val monster = parts[2].trim()
            val remaining = parts[3].toIntOrNull() ?: 0
            val total = parts[4].toIntOrNull() ?: 0
            val location = parts.getOrNull(5).orEmpty().trim()
            val master = parts.getOrNull(6).orEmpty().trim()
            if (monster.isNotEmpty() && remaining > 0 && total > 0) {
                survivor.attr[ColonySkillGuides.COLONY_SLAYER_TASK_ATTR] = ColonySkillGuides.SlayerTask(
                    monster = monster,
                    remaining = remaining.coerceAtMost(total),
                    total = total,
                    location = location,
                    master = master,
                )
            } else {
                survivor.attr.remove(ColonySkillGuides.COLONY_SLAYER_TASK_ATTR)
            }
        } else {
            survivor.attr.remove(ColonySkillGuides.COLONY_SLAYER_TASK_ATTR)
        }
    }
}
