package org.alter.plugins.content.interfaces.skillguides

import org.alter.api.Skills

enum class SkillGuide(val child: Int, val bit: Int, val skillId: Int) {
    ATTACK(child = 1, bit = 1, skillId = Skills.ATTACK),
    STRENGTH(child = 2, bit = 2, skillId = Skills.STRENGTH),
    DEFENCE(child = 3, bit = 5, skillId = Skills.DEFENCE),
    RANGED(child = 4, bit = 3, skillId = Skills.RANGED),
    PRAYER(child = 5, bit = 7, skillId = Skills.PRAYER),
    MAGIC(child = 6, bit = 4, skillId = Skills.MAGIC),
    RUNECRAFTING(child = 7, bit = 12, skillId = Skills.RUNECRAFTING),
    CONSTRUCTION(child = 8, bit = 22, skillId = Skills.CONSTRUCTION),
    HITPOINTS(child = 9, bit = 6, skillId = Skills.HITPOINTS),
    AGILITY(child = 10, bit = 8, skillId = Skills.AGILITY),
    HERBLORE(child = 11, bit = 9, skillId = Skills.HERBLORE),
    THIEVING(child = 12, bit = 10, skillId = Skills.THIEVING),
    CRAFTING(child = 13, bit = 11, skillId = Skills.CRAFTING),
    FLETCHING(child = 14, bit = 19, skillId = Skills.FLETCHING),
    SLAYER(child = 15, bit = 20, skillId = Skills.SLAYER),
    HUNTER(child = 16, bit = 23, skillId = Skills.HUNTER),
    MINING(child = 17, bit = 13, skillId = Skills.MINING),
    SMITHING(child = 18, bit = 14, skillId = Skills.SMITHING),
    FISHING(child = 19, bit = 15, skillId = Skills.FISHING),
    COOKING(child = 20, bit = 16, skillId = Skills.COOKING),
    FIREMAKING(child = 21, bit = 17, skillId = Skills.FIREMAKING),
    WOODCUTTING(child = 22, bit = 18, skillId = Skills.WOODCUTTING),
    FARMING(child = 23, bit = 21, skillId = Skills.FARMING),
    ;

    companion object {
        val values = enumValues<SkillGuide>()
    }
}
