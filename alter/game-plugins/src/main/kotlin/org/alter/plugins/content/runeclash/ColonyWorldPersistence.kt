package org.alter.plugins.content.runeclash

import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.DynamicObject
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Npc
import org.alter.game.model.region.Chunk

/**
 * Unifies Survival campaign persistence over the 60-day year clock:
 * - Untouched monster/world drops expire after 1 season (90,000 ticks)
 * - Player-dropped items and fallen survivor gear last 1 year (360,000 ticks)
 * - Static world item spawns (e.g. Lumbridge tools) respawn on a 1-year timer
 * - Trees, mining veins, fishing spots, and forageables deplete for 1 year,
 *   or permanently if cleared inside a claimed settlement or built tile.
 */
internal class ColonyWorldPersistence(private val world: World) {

    companion object {
        const val SEASON_TICKS: Long = ColonyClock.DAYS_PER_SEASON * ColonyClock.TICKS_PER_DAY
        const val YEAR_TICKS: Long = 4L * SEASON_TICKS
    }

    data class DepletedObject(
        val x: Int,
        val z: Int,
        val plane: Int,
        val objType: Int,
        val rot: Int,
        val origId: Int,
        var depletedId: Int,
        var respawnAtTick: Long,
        var permanent: Boolean,
    )

    data class DepletedFishingSpot(
        val npcId: Int,
        val x: Int,
        val z: Int,
        val plane: Int,
        val walkRadius: Int,
        val respawnAtTick: Long,
    )

    data class StaticRespawn(
        val itemId: Int,
        val amount: Int,
        val x: Int,
        val z: Int,
        val plane: Int,
        val respawnCycles: Int,
        val respawnAtTick: Long,
    )

    private data class ObjKey(val x: Int, val z: Int, val plane: Int, val objType: Int)

    private val depletedObjects = linkedMapOf<ObjKey, DepletedObject>()
    private val depletedFishing = mutableListOf<DepletedFishingSpot>()
    private val staticRespawns = mutableListOf<StaticRespawn>()

    fun isDepleted(t: Tile, objType: Int = 10): Boolean =
        depletedObjects.containsKey(ObjKey(t.x, t.z, t.height, objType))

    fun depletedObjectCount(): Int = depletedObjects.size
    fun depletedFishingCount(): Int = depletedFishing.size
    fun staticRespawnCount(): Int = staticRespawns.size

    fun depleteObject(
        obj: GameObject,
        replacementId: Int,
        permanentIfClaimed: Boolean,
        campaignTicks: Long,
    ) {
        val t = obj.tile
        val key = ObjKey(t.x, t.z, t.height, obj.type)
        val inClaim = permanentIfClaimed && (world.colonyInClaimedBase?.invoke(t) == true)
        val origId = obj.id
        val type = obj.type
        val rot = obj.rot

        if (obj.isSpawned(world)) {
            world.remove(obj)
        }
        val actualDepletedId = if (!inClaim && replacementId > 0) {
            world.spawn(DynamicObject(replacementId, type, rot, t))
            replacementId
        } else {
            0
        }
        depletedObjects[key] = DepletedObject(
            x = t.x,
            z = t.z,
            plane = t.height,
            objType = type,
            rot = rot,
            origId = origId,
            depletedId = actualDepletedId,
            respawnAtTick = if (inClaim) -1L else campaignTicks + YEAR_TICKS,
            permanent = inClaim,
        )
    }

    fun depleteFishingSpot(spot: Npc, campaignTicks: Long) {
        val t = spot.tile
        val existing = depletedFishing.any { it.x == t.x && it.z == t.z && it.plane == t.height && it.npcId == spot.id }
        if (!existing) {
            depletedFishing.add(
                DepletedFishingSpot(
                    npcId = spot.id,
                    x = t.x,
                    z = t.z,
                    plane = t.height,
                    walkRadius = spot.walkRadius,
                    respawnAtTick = campaignTicks + YEAR_TICKS,
                )
            )
        }
        world.remove(spot)
    }

    fun scheduleStaticRespawn(item: GroundItem, campaignTicks: Long) {
        val t = item.tile
        val already = staticRespawns.any {
            it.x == t.x && it.z == t.z && it.plane == t.height && it.itemId == item.item
        }
        if (!already) {
            staticRespawns.add(
                StaticRespawn(
                    itemId = item.item,
                    amount = item.amount,
                    x = t.x,
                    z = t.z,
                    plane = t.height,
                    respawnCycles = item.respawnCycles.coerceAtLeast(1),
                    respawnAtTick = campaignTicks + YEAR_TICKS,
                )
            )
        }
    }

    fun tick(campaignTicks: Long) {
        // 1. Clean up expired persistent ground items (1 season for NPC drops, 1 year for player/death drops)
        val groundSnapshot = world.snapshotPersistentGroundItems()
        for (gi in groundSnapshot) {
            if (gi.persistenceTier == 3) continue
            val exp = gi.expireCampaignTick
            if (exp in 0L..campaignTicks) {
                world.remove(gi)
            }
        }

        // 2. Restore depleted world objects when 1 year passes (unless claimed/built permanently!)
        if (depletedObjects.isNotEmpty()) {
            val it = depletedObjects.entries.iterator()
            while (it.hasNext()) {
                val rec = it.next().value
                if (rec.permanent) continue
                val t = Tile(rec.x, rec.z, rec.plane)
                if (world.colonyInClaimedBase?.invoke(t) == true) {
                    rec.permanent = true
                    rec.respawnAtTick = -1L
                    if (rec.depletedId > 0) {
                        world.chunks.getOrCreate(t)
                        world.getObject(t, rec.objType)?.takeIf { o -> o.id == rec.depletedId }?.let(world::remove)
                        rec.depletedId = 0
                    }
                    continue
                }
                if (rec.respawnAtTick < 0L || campaignTicks < rec.respawnAtTick) continue
                world.chunks.getOrCreate(t)
                if (rec.depletedId > 0) {
                    world.getObject(t, rec.objType)?.takeIf { o -> o.id == rec.depletedId }?.let(world::remove)
                }
                world.spawn(DynamicObject(rec.origId, rec.objType, rec.rot, t))
                it.remove()
            }
        }

        // 3. Restore depleted fishing spots after 1 year
        if (depletedFishing.isNotEmpty()) {
            val it = depletedFishing.iterator()
            while (it.hasNext()) {
                val rec = it.next()
                if (campaignTicks < rec.respawnAtTick) continue
                val t = Tile(rec.x, rec.z, rec.plane)
                world.chunks.getOrCreate(t)
                val npc = Npc(rec.npcId, t, world)
                npc.walkRadius = rec.walkRadius
                world.spawn(npc)
                it.remove()
            }
        }

        // 4. Restore static world item spawns after 1 year
        if (staticRespawns.isNotEmpty()) {
            val it = staticRespawns.iterator()
            while (it.hasNext()) {
                val rec = it.next()
                if (campaignTicks < rec.respawnAtTick) continue
                val t = Tile(rec.x, rec.z, rec.plane)
                world.chunks.getOrCreate(t)
                val gi = GroundItem(rec.itemId, rec.amount, t, owner = null)
                gi.timeUntilPublic = 0
                gi.timeUntilDespawn = 30_000
                gi.respawnCycles = rec.respawnCycles
                world.spawn(gi)
                it.remove()
            }
        }
    }

    fun saveLines(): List<String> {
        val objLine = depletedObjects.values.joinToString(";") { r ->
            listOf(
                r.x, r.z, r.plane, r.objType, r.rot, r.origId, r.depletedId, r.respawnAtTick,
                if (r.permanent) 1 else 0,
            ).joinToString(",")
        }
        val fishLine = depletedFishing.joinToString(";") { r ->
            listOf(r.npcId, r.x, r.z, r.plane, r.walkRadius, r.respawnAtTick).joinToString(",")
        }
        val staticLine = staticRespawns.joinToString(";") { r ->
            listOf(r.itemId, r.amount, r.x, r.z, r.plane, r.respawnCycles, r.respawnAtTick).joinToString(",")
        }
        return listOf(
            "resources.objects=$objLine",
            "resources.fishing=$fishLine",
            "static.respawns=$staticLine",
        )
    }

    fun restore(map: Map<String, String>) {
        depletedObjects.clear()
        depletedFishing.clear()
        staticRespawns.clear()

        val rawObjs = map["resources.objects"].orEmpty()
        if (rawObjs.isNotEmpty()) {
            for (token in rawObjs.split(";")) {
                if (token.isEmpty()) continue
                val f = token.split(",")
                if (f.size < 9) continue
                val x = f[0].toIntOrNull() ?: continue
                val z = f[1].toIntOrNull() ?: continue
                val plane = f[2].toIntOrNull() ?: continue
                val type = f[3].toIntOrNull() ?: continue
                val rot = f[4].toIntOrNull() ?: continue
                val origId = f[5].toIntOrNull() ?: continue
                val depId = f[6].toIntOrNull() ?: continue
                val respawnTick = f[7].toLongOrNull() ?: continue
                val perm = f[8] == "1"
                val t = Tile(x, z, plane)
                val key = ObjKey(x, z, plane, type)
                depletedObjects[key] = DepletedObject(x, z, plane, type, rot, origId, depId, respawnTick, perm)
                world.chunks.getOrCreate(t)
                world.getObject(t, type)?.takeIf { it.id == origId }?.let(world::remove)
                if (!perm && depId > 0) {
                    world.spawn(DynamicObject(depId, type, rot, t))
                }
            }
        }

        val rawFish = map["resources.fishing"].orEmpty()
        if (rawFish.isNotEmpty()) {
            for (token in rawFish.split(";")) {
                if (token.isEmpty()) continue
                val f = token.split(",")
                if (f.size < 6) continue
                val npcId = f[0].toIntOrNull() ?: continue
                val x = f[1].toIntOrNull() ?: continue
                val z = f[2].toIntOrNull() ?: continue
                val plane = f[3].toIntOrNull() ?: continue
                val walkRad = f[4].toIntOrNull() ?: 0
                val respawnTick = f[5].toLongOrNull() ?: continue
                val rec = DepletedFishingSpot(npcId, x, z, plane, walkRad, respawnTick)
                depletedFishing.add(rec)
                val t = Tile(x, z, plane)
                world.chunks.getOrCreate(t)
                for (i in 0 until world.npcs.capacity) {
                    val n = world.npcs[i] ?: continue
                    if (n.id == npcId && n.tile == t) {
                        world.remove(n)
                        break
                    }
                }
            }
        }

        val rawStatic = map["static.respawns"].orEmpty()
        if (rawStatic.isNotEmpty()) {
            for (token in rawStatic.split(";")) {
                if (token.isEmpty()) continue
                val f = token.split(",")
                if (f.size < 7) continue
                val itemId = f[0].toIntOrNull() ?: continue
                val amount = f[1].toIntOrNull() ?: continue
                val x = f[2].toIntOrNull() ?: continue
                val z = f[3].toIntOrNull() ?: continue
                val plane = f[4].toIntOrNull() ?: continue
                val cycles = f[5].toIntOrNull() ?: 50
                val respawnTick = f[6].toLongOrNull() ?: continue
                staticRespawns.add(StaticRespawn(itemId, amount, x, z, plane, cycles, respawnTick))
                val t = Tile(x, z, plane)
                world.chunks.getOrCreate(t)
                world.getGroundItem { gi ->
                    gi.item == itemId && gi.tile == t && gi.respawnCycles > 0
                }?.let { gi ->
                    // Remove directly from groundItems & chunk without re-scheduling
                    gi.respawnCycles = -1
                    world.remove(gi)
                }
            }
        }
    }
}
