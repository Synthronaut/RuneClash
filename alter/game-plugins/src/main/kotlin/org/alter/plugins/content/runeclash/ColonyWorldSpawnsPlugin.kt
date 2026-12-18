package org.alter.plugins.content.runeclash

import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.Npc
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Populates OSRS regional monster habitats and fishing spots across Gielinor
 * in Survival Mode so regions outside Lumbridge are alive and dangerous.
 */
class ColonyWorldSpawnsPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    private data class SpawnSpec(
        val id: Int,
        val x: Int,
        val z: Int,
        val height: Int = 0,
        val walkRadius: Int = 6,
    )

    private val spawns = listOf(
        // Lumbridge Farms & River Fishing
        SpawnSpec(1173, 3232, 3295, walkRadius = 6), // Chicken
        SpawnSpec(1173, 3235, 3298, walkRadius = 6),
        SpawnSpec(1174, 3229, 3299, walkRadius = 6),
        SpawnSpec(2790, 3255, 3266, walkRadius = 8), // Cow
        SpawnSpec(2790, 3258, 3274, walkRadius = 8),
        SpawnSpec(2791, 3261, 3269, walkRadius = 8),
        SpawnSpec(2793, 3253, 3281, walkRadius = 8),
        SpawnSpec(1527, 3240, 3242, walkRadius = 0), // Lumbridge river rod fishing spot
        SpawnSpec(1527, 3239, 3252, walkRadius = 0),

        // Lumbridge Swamp
        SpawnSpec(2856, 3205, 3172, walkRadius = 6), // Giant rat
        SpawnSpec(2856, 3195, 3177, walkRadius = 6),
        SpawnSpec(26, 3180, 3178, walkRadius = 6),   // Zombie
        SpawnSpec(85, 3242, 3192, walkRadius = 6),   // Ghost

        // Draynor Shore, Stone Circle & Wizards' Tower
        SpawnSpec(1518, 3086, 3230, walkRadius = 0), // Net/Bait fishing spot
        SpawnSpec(1518, 3085, 3226, walkRadius = 0),
        SpawnSpec(512, 3102, 3164, walkRadius = 5),  // Dark wizard (lvl 7)
        SpawnSpec(510, 3107, 3161, walkRadius = 5),  // Dark wizard (lvl 20)
        SpawnSpec(2005, 3110, 3162, height = 2, walkRadius = 3), // Wizards' tower lesser demon

        // South Varrock Dark Wizards & City Guards
        SpawnSpec(512, 3228, 3369, walkRadius = 5),  // Dark wizard
        SpawnSpec(510, 3231, 3372, walkRadius = 5),
        SpawnSpec(510, 3225, 3373, walkRadius = 5),
        SpawnSpec(399, 3212, 3377, walkRadius = 5),  // Varrock South Guard (melee)
        SpawnSpec(397, 3216, 3379, walkRadius = 5),  // Varrock South Guard (ranged)
        SpawnSpec(399, 3177, 3428, walkRadius = 5),  // Varrock West Guard
        SpawnSpec(397, 3245, 3499, walkRadius = 5),  // Varrock North Guard

        // Barbarian Village & Fishing
        SpawnSpec(3055, 3081, 3421, walkRadius = 6), // Barbarian
        SpawnSpec(3056, 3085, 3416, walkRadius = 6),
        SpawnSpec(3057, 3076, 3427, walkRadius = 6),
        SpawnSpec(1526, 3105, 3433, walkRadius = 0), // Fly fishing spot
        SpawnSpec(1526, 3107, 3427, walkRadius = 0),

        // Edgeville Dungeon & Moss/Hill Giants
        SpawnSpec(2098, 3115, 9846, walkRadius = 6), // Hill Giant
        SpawnSpec(2098, 3119, 9852, walkRadius = 6),
        SpawnSpec(2099, 3112, 9855, walkRadius = 6),
        SpawnSpec(2090, 3161, 9899, walkRadius = 6), // Moss giant
        SpawnSpec(2091, 3167, 9904, walkRadius = 6),
        SpawnSpec(70, 3115, 9909, walkRadius = 6),   // Skeleton

        // Falador & Dwarven Mine & Hobgoblins
        SpawnSpec(399, 2964, 3392, walkRadius = 5),  // Guard
        SpawnSpec(397, 2969, 3395, walkRadius = 5),
        SpawnSpec(290, 3019, 9820, walkRadius = 6),  // Dwarf
        SpawnSpec(292, 3025, 9825, walkRadius = 6),
        SpawnSpec(3049, 2911, 3285, walkRadius = 6), // Hobgoblin
        SpawnSpec(3049, 2905, 3289, walkRadius = 6),

        // Al Kharid Scorpions & Catherby / Karamja Deep Fishing
        SpawnSpec(3024, 3299, 3295, walkRadius = 6), // Scorpion
        SpawnSpec(3024, 3303, 3302, walkRadius = 6),
        SpawnSpec(1517, 2853, 3428, walkRadius = 0), // Catherby Net/Harpoon
        SpawnSpec(1514, 2924, 3178, walkRadius = 0), // Karamja Cage/Harpoon
        SpawnSpec(2005, 2841, 9560, walkRadius = 6), // Karamja Lesser Demon

        // Taverley Dungeon (Mid-High Tier & Blue Dragons)
        SpawnSpec(520, 2932, 9846, walkRadius = 5),  // Chaos druid
        SpawnSpec(520, 2936, 9849, walkRadius = 5),
        SpawnSpec(104, 2858, 9838, walkRadius = 6),  // Hellhound
        SpawnSpec(105, 2864, 9842, walkRadius = 6),
        SpawnSpec(265, 2905, 9798, walkRadius = 7),  // Blue dragon
        SpawnSpec(266, 2912, 9803, walkRadius = 7),
        SpawnSpec(240, 2865, 9770, walkRadius = 6),  // Black demon

        // Wilderness & Endgame Slayer Tower
        SpawnSpec(260, 3150, 3705, walkRadius = 7),  // Green dragon
        SpawnSpec(261, 3156, 3710, walkRadius = 7),
        SpawnSpec(2025, 3288, 3882, walkRadius = 7), // Greater demon (Demonic ruins)
        SpawnSpec(2026, 3294, 3888, walkRadius = 7),
        SpawnSpec(252, 3240, 3830, walkRadius = 7),  // Black dragon
        SpawnSpec(412, 3440, 3545, height = 2, walkRadius = 6), // Gargoyle
        SpawnSpec(8, 3440, 3560, height = 1, walkRadius = 6),   // Nechryael
        SpawnSpec(415, 3420, 3565, height = 2, walkRadius = 6), // Abyssal demon
    )

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                world.queue {
                    wait(1)
                    var added = 0
                    for (s in spawns) {
                        val npc = Npc(s.id, Tile(s.x, s.z, s.height), world)
                        npc.respawns = true
                        npc.walkRadius = s.walkRadius
                        npc.lastFacingDirection = Direction.SOUTH
                        npc.setActive(true)
                        world.spawn(npc)
                        added++
                    }
                    println("ColonyWorldSpawnsPlugin: spawned $added regional Survival NPCs & fishing spots across Gielinor.")
                }
            }
        }
    }
}
