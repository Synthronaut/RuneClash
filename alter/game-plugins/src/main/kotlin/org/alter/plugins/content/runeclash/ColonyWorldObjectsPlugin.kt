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
import org.alter.game.model.entity.DynamicObject
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import kotlin.math.abs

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
            "large gate",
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
                bindFallbackStiles()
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
                } else {
                    runCatching {
                        onObjOption(obj = def.id, option = "open", lineOfSightDistance = 1) {
                            val obj = player.getInteractingGameObj()
                            if (obj.rot !in 0..3) return@onObjOption
                            if (obj.type !in 0..3 && obj.type != WALL_DIAGONAL) return@onObjOption
                            val partner = findAdjacentGate(obj)
                            if (partner != null) {
                                val (hingeObj, extObj) = when (obj.rot) {
                                    0 -> if (obj.tile.z <= partner.tile.z) obj to partner else partner to obj
                                    1 -> if (obj.tile.x <= partner.tile.x) obj to partner else partner to obj
                                    2 -> if (obj.tile.z >= partner.tile.z) obj to partner else partner to obj
                                    else -> if (obj.tile.x >= partner.tile.x) obj to partner else partner to obj
                                }
                                val (newRot, hDx, hDz, eDx, eDz) = when (hingeObj.rot) {
                                    0 -> GateTransform(3, -1, 0, -2, 0)
                                    1 -> GateTransform(0, 0, 1, 0, 2)
                                    2 -> GateTransform(1, 1, 0, 2, 0)
                                    else -> GateTransform(2, 0, -1, 0, -2)
                                }
                                world.remove(hingeObj)
                                world.remove(extObj)
                                world.spawn(DynamicObject(1559, hingeObj.type, newRot, hingeObj.tile.transform(hDx, hDz)))
                                world.spawn(DynamicObject(1567, extObj.type, newRot, hingeObj.tile.transform(eDx, eDz)))
                                player.playSound(Sound.OPEN_DOOR_SFX)
                            } else {
                                world.openDoor(obj, opened = 1536, invertTransform = obj.type == WALL_DIAGONAL)
                                player.playSound(Sound.OPEN_DOOR_SFX)
                            }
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

    private data class GateTransform(val rot: Int, val hDx: Int, val hDz: Int, val eDx: Int, val eDz: Int)

    private fun findAdjacentGate(obj: GameObject): GameObject? {
        for (dx in -1..1) {
            for (dz in -1..1) {
                if (dx == 0 && dz == 0) continue
                val neighbor = world.getObject(obj.tile.transform(dx, dz), obj.type) ?: continue
                val nDef = neighbor.getDef()
                val nName = nDef.name?.lowercase() ?: continue
                if (nName.contains("gate") &&
                    nDef.actions.any { it?.equals("open", ignoreCase = true) == true }
                ) {
                    return neighbor
                }
            }
        }
        return null
    }

    private fun bindFallbackStiles() {
        for (def in getObjects().values) {
            val lower = def.name?.lowercase() ?: continue
            if (lower != "stile") continue
            val climbOverOpt = def.actions.indexOfFirst { it?.equals("climb-over", ignoreCase = true) == true } + 1
            if (climbOverOpt <= 0 || repo.hasObjectOption(def.id, climbOverOpt)) continue
            runCatching {
                onObjOption(obj = def.id, option = "climb-over") {
                    val obj = player.getInteractingGameObj()
                    val pTile = player.tile
                    val oTile = obj.tile
                    val alongX = abs(oTile.x - pTile.x) >= abs(oTile.z - pTile.z)
                    val candidates = if (alongX) {
                        val dir = if (pTile.x < oTile.x) 1 else -1
                        listOf(oTile.transform(dir, 0), oTile.transform(dir * 2, 0), pTile.transform(dir * 2, 0))
                    } else {
                        val dir = if (pTile.z < oTile.z) 1 else -1
                        listOf(oTile.transform(0, dir), oTile.transform(0, dir * 2), pTile.transform(0, dir * 2))
                    }
                    val dest = candidates.firstOrNull { !world.collision.isClipped(it) }
                    if (dest == null) {
                        player.message("You can't climb over that from here.")
                        return@onObjOption
                    }
                    player.queue {
                        player.lock()
                        player.animate(839)
                        wait(2)
                        player.moveTo(dest)
                        player.unlock()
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

            if (lower.contains("trapdoor")) {
                val openOpt = def.actions.indexOfFirst { it?.equals("open", ignoreCase = true) == true } + 1
                if (openOpt > 0 && !repo.hasObjectOption(def.id, openOpt)) {
                    val twinId = findTrapdoorTwin(def.id) { other ->
                        other.actions.any {
                            it?.equals("climb-down", ignoreCase = true) == true ||
                                it?.equals("close", ignoreCase = true) == true
                        }
                    }
                    if (twinId != null) {
                        runCatching {
                            onObjOption(obj = def.id, option = "open") {
                                val obj = player.getInteractingGameObj()
                                world.remove(obj)
                                world.spawn(DynamicObject(twinId, obj.type, obj.rot, obj.tile))
                                player.playSound(Sound.OPEN_DOOR_SFX)
                            }
                        }
                    }
                }
                val closeOpt = def.actions.indexOfFirst { it?.equals("close", ignoreCase = true) == true } + 1
                if (closeOpt > 0 && !repo.hasObjectOption(def.id, closeOpt)) {
                    val twinId = findTrapdoorTwin(def.id) { other ->
                        other.actions.any { it?.equals("open", ignoreCase = true) == true }
                    }
                    if (twinId != null) {
                        runCatching {
                            onObjOption(obj = def.id, option = "close") {
                                val obj = player.getInteractingGameObj()
                                world.remove(obj)
                                world.spawn(DynamicObject(twinId, obj.type, obj.rot, obj.tile))
                                player.playSound(Sound.CLOSE_DOOR_SFX)
                            }
                        }
                    }
                }
            }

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

    private fun findTrapdoorTwin(id: Int, predicate: (dev.openrune.cache.filestore.definition.data.ObjectType) -> Boolean): Int? {
        for (candidate in intArrayOf(id + 1, id - 1, id + 2, id - 2)) {
            if (candidate < 0) continue
            val other = runCatching { getObject(candidate) }.getOrNull() ?: continue
            if (other.name?.lowercase()?.contains("trapdoor") != true) continue
            if (predicate(other)) return candidate
        }
        return null
    }

    private fun climbDelta(player: Player, obj: GameObject, delta: Int, isLadder: Boolean) {
        val undergroundDest = when {
            delta == -1 && player.tile.height == 0 && obj.tile.z < 6400 -> {
                val underTile = Tile(obj.tile.x, obj.tile.z + 6400, 0)
                world.chunks.getOrCreate(underTile)
                findSafeLanding(Tile(player.tile.x, player.tile.z + 6400, 0), underTile, 0)
            }
            delta == +1 && player.tile.height == 0 && obj.tile.z >= 6400 -> {
                val surfTile = Tile(obj.tile.x, obj.tile.z - 6400, 0)
                world.chunks.getOrCreate(surfTile)
                findSafeLanding(Tile(player.tile.x, player.tile.z - 6400, 0), surfTile, 0)
            }
            else -> null
        }
        val dest = undergroundDest ?: run {
            val targetH = (player.tile.height + delta).coerceIn(0, 3)
            if (targetH == player.tile.height) return
            findSafeLanding(player.tile, obj.tile, targetH)
        }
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
        world.chunks.getOrCreate(Tile(objTile.x, objTile.z, height))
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
