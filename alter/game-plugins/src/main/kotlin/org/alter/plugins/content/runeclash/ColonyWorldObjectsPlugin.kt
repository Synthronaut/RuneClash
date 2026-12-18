package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getObject
import dev.openrune.cache.CacheManager.getObjects
import org.alter.api.cfg.Sound
import org.alter.api.ext.closeDoor
import org.alter.api.ext.getInteractingGameObj
import org.alter.api.ext.message
import org.alter.api.ext.openDoor
import org.alter.api.ext.options
import org.alter.api.ext.playSound
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.collision.WALL_DIAGONAL
import org.alter.game.model.collision.isClipped
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

/**
 * Provides fallback OSRS door/gate opening & closing and staircase/ladder/trapdoor
 * climbing for any unbound world objects in Survival mode.
 */
class ColonyWorldObjectsPlugin(
    private val repo: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repo, world, server) {

    companion object {
        private val DOOR_NAMES = setOf(
            "door",
            "large door",
            "wooden door",
            "oak door",
            "gate",
            "wooden gate",
            "fence gate",
            "metal gate",
        )
        private const val WALL_CONSTRUCTION_ID = 5053
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                bindFallbackDoors()
                bindFallbackClimbables()
            }
        }
    }

    private fun bindFallbackDoors() {
        for (def in getObjects().values) {
            if (def.id == WALL_CONSTRUCTION_ID) continue
            val lower = def.name?.lowercase() ?: continue
            if (lower !in DOOR_NAMES) continue
            val openOpt = def.actions.indexOfFirst { it?.equals("open", ignoreCase = true) == true } + 1
            if (openOpt > 0 && !repo.hasObjectOption(def.id, openOpt)) {
                val pairId = findDoorPair(def.id, lower, "close")
                if (pairId != null) {
                    runCatching {
                        onObjOption(obj = def.id, option = "open") {
                            val obj = player.getInteractingGameObj()
                            if (obj.rot !in 0..3) return@onObjOption
                            if (obj.type !in 0..3 && obj.type != WALL_DIAGONAL) return@onObjOption
                            world.openDoor(obj, opened = pairId, invertTransform = obj.type == WALL_DIAGONAL)
                            player.playSound(Sound.OPEN_DOOR_SFX)
                        }
                    }
                } else if (!lower.contains("gate")) {
                    runCatching {
                        onObjOption(obj = def.id, option = "open") {
                            val obj = player.getInteractingGameObj()
                            if (obj.rot !in 0..3) return@onObjOption
                            if (obj.type !in 0..3 && obj.type != WALL_DIAGONAL) return@onObjOption
                            if (lower == "large door") {
                                val partner = findAdjacentLargeDoor(obj)
                                if (partner != null) {
                                    world.openDoor(obj, opened = 1522, invertRot = true)
                                    world.openDoor(partner, opened = 1525, invertRot = false)
                                    player.playSound(Sound.OPEN_DOOR_SFX)
                                    return@onObjOption
                                }
                            }
                            world.openDoor(obj, opened = 1536, invertTransform = obj.type == WALL_DIAGONAL)
                            player.playSound(Sound.OPEN_DOOR_SFX)
                        }
                    }
                }
            }
            val closeOpt = def.actions.indexOfFirst { it?.equals("close", ignoreCase = true) == true } + 1
            if (closeOpt > 0) {
                if (!repo.hasObjectOption(def.id, closeOpt)) {
                    val pairId = findDoorPair(def.id, lower, "open") ?: continue
                    runCatching {
                        onObjOption(obj = def.id, option = "close") {
                            val obj = player.getInteractingGameObj()
                            if (obj.rot !in 0..3) return@onObjOption
                            if (obj.type !in 0..3 && obj.type != WALL_DIAGONAL) return@onObjOption
                            world.closeDoor(obj, closed = pairId, invertTransform = obj.type == WALL_DIAGONAL)
                            player.playSound(Sound.CLOSE_DOOR_SFX)
                        }
                    }
                }
            }
        }
    }

    private fun findAdjacentLargeDoor(obj: GameObject): GameObject? {
        for (dx in -1..1) {
            for (dz in -1..1) {
                if (dx == 0 && dz == 0) continue
                val neighbor = world.getObject(obj.tile.transform(dx, dz), obj.type) ?: continue
                val nDef = neighbor.getDef()
                if (nDef.name?.equals("large door", ignoreCase = true) == true &&
                    nDef.actions.any { it?.equals("open", ignoreCase = true) == true }
                ) {
                    return neighbor
                }
            }
        }
        return null
    }

    private fun findDoorPair(id: Int, lowerName: String, targetAct: String): Int? {
        for (candidate in intArrayOf(id + 1, id - 1, id + 2, id - 2)) {
            if (candidate < 0) continue
            val other = runCatching { getObject(candidate) }.getOrNull() ?: continue
            if (other.name?.lowercase() != lowerName) continue
            if (other.actions.any { it?.equals(targetAct, ignoreCase = true) == true }) {
                return candidate
            }
        }
        return null
    }

    private fun bindFallbackClimbables() {
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            val climbable = lower.contains("stair") || lower.contains("ladder") ||
                lower.contains("trapdoor") || lower.contains("spiral")
            if (!climbable) continue
            val isLadder = lower.contains("ladder") || lower.contains("trapdoor")

            val climbUpOpt = def.actions.indexOfFirst { it?.equals("climb-up", ignoreCase = true) == true } + 1
            if (climbUpOpt > 0 && !repo.hasObjectOption(def.id, climbUpOpt)) {
                runCatching {
                    onObjOption(obj = def.id, option = "climb-up") {
                        val obj = player.getInteractingGameObj()
                        climbDelta(player, obj, +1, isLadder)
                    }
                }
            }
            val climbDownOpt = def.actions.indexOfFirst { it?.equals("climb-down", ignoreCase = true) == true } + 1
            if (climbDownOpt > 0 && !repo.hasObjectOption(def.id, climbDownOpt)) {
                runCatching {
                    onObjOption(obj = def.id, option = "climb-down") {
                        val obj = player.getInteractingGameObj()
                        climbDelta(player, obj, -1, isLadder)
                    }
                }
            }
            val climbOpt = def.actions.indexOfFirst { it?.equals("climb", ignoreCase = true) == true } + 1
            if (climbOpt > 0 && !repo.hasObjectOption(def.id, climbOpt)) {
                runCatching {
                    onObjOption(obj = def.id, option = "climb") {
                        val obj = player.getInteractingGameObj()
                        when (player.tile.height) {
                            0 -> climbDelta(player, obj, +1, isLadder)
                            3 -> climbDelta(player, obj, -1, isLadder)
                            else -> player.queue {
                                when (options(player, "Climb up.", "Climb down.")) {
                                    1 -> climbDelta(player, obj, +1, isLadder)
                                    2 -> climbDelta(player, obj, -1, isLadder)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun climbDelta(player: Player, obj: GameObject, delta: Int, isLadder: Boolean) {
        val targetH = (player.tile.height + delta).coerceIn(0, 3)
        if (targetH == player.tile.height) return
        val dest = findSafeLanding(player.tile, obj.tile, targetH)
        if (dest == null) {
            player.message("You can't climb that from here.")
            return
        }
        if (isLadder) {
            player.queue {
                player.animate(828)
                player.lock()
                wait(2)
                player.moveTo(dest)
                player.unlock()
            }
        } else {
            player.moveTo(dest)
        }
    }

    private fun findSafeLanding(playerTile: Tile, objTile: Tile, height: Int): Tile? {
        val direct = Tile(playerTile.x, playerTile.z, height)
        if (!world.collision.isClipped(direct)) return direct
        for (radius in 1..2) {
            for (dx in -radius..radius) {
                for (dz in -radius..radius) {
                    val candidate = Tile(playerTile.x + dx, playerTile.z + dz, height)
                    if (!world.collision.isClipped(candidate)) return candidate
                    val aroundObj = Tile(objTile.x + dx, objTile.z + dz, height)
                    if (!world.collision.isClipped(aroundObj)) return aroundObj
                }
            }
        }
        return null
    }
}
