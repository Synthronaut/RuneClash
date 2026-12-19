package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.game.Server
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.region.Chunk
import org.alter.game.model.region.ChunkCoords
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Lazily spawns static world ground items from `data/cfg/spawns/item_spawns.yml`
 * as chunks are created, deduplicating against already-spawned items (e.g. SpawnPlugin).
 */
class ColonyStaticItemSpawnsPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    data class SpawnSpec(
        val id: Int,
        val x: Int,
        val z: Int,
        val height: Int,
        val amount: Int,
        val respawnTime: Int,
    )

    companion object {
        @Volatile
        var loadedCount: Int = 0
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            onWorldInit {
                val path = listOf(
                    Paths.get("../data/cfg/spawns/item_spawns.yml"),
                    Paths.get("data/cfg/spawns/item_spawns.yml"),
                ).firstOrNull { Files.isRegularFile(it) } ?: run {
                    println("ColonyStaticItemSpawnsPlugin: item_spawns.yml not found.")
                    return@onWorldInit
                }

                val seen = HashSet<String>(4096)
                val byChunk = HashMap<ChunkCoords, MutableList<SpawnSpec>>(512)
                var total = 0

                val text = Files.readString(path)
                val pattern = Regex(
                    """(?m)^-\s+id:\s*(\d+)\s*\r?\n\s+x:\s*(\d+)\s*\r?\n\s+z:\s*(\d+)\s*\r?\n\s+height:\s*(\d+)\s*\r?\n\s+amount:\s*(\d+)(?:\s*\r?\n\s+respawnTime:\s*(\d+))?""",
                )
                for (m in pattern.findAll(text)) {
                    val id = m.groupValues[1].toIntOrNull() ?: continue
                    val x = m.groupValues[2].toIntOrNull() ?: continue
                    val z = m.groupValues[3].toIntOrNull() ?: continue
                    val height = m.groupValues[4].toIntOrNull() ?: continue
                    val amount = m.groupValues[5].toIntOrNull() ?: continue
                    val respawnTime = m.groupValues.getOrNull(6)?.toIntOrNull() ?: GroundItem.DEFAULT_RESPAWN_CYCLES
                    if (id < 0 || amount <= 0 || x !in 1..16382 || z !in 1..16382 || height !in 0..3) continue
                    if (runCatching { getItem(id) }.isFailure) continue
                    val dedupKey = "$id:$x:$z:$height"
                    if (!seen.add(dedupKey)) continue
                    val spec = SpawnSpec(id, x, z, height, amount, respawnTime.coerceAtLeast(1))
                    val coords = Tile(x, z, height).chunkCoords
                    byChunk.getOrPut(coords) { mutableListOf() }.add(spec)
                    total++
                }

                loadedCount = total

                fun spawnForChunk(chunk: Chunk) {
                    val specs = byChunk[chunk.coords] ?: return
                    for (spec in specs) {
                        val tile = Tile(spec.x, spec.z, spec.height)
                        val alreadyPresent = chunk.getEntities<GroundItem>(tile, EntityType.GROUND_ITEM)
                            .any { it.item == spec.id }
                        if (!alreadyPresent) {
                            val gi = GroundItem(spec.id, spec.amount, tile)
                            gi.respawnCycles = spec.respawnTime
                            world.spawn(gi)
                        }
                    }
                }

                val prev = world.chunks.onChunkCreated
                world.chunks.onChunkCreated = { chunk ->
                    prev?.invoke(chunk)
                    spawnForChunk(chunk)
                }

                for (coords in byChunk.keys) {
                    val existing = world.chunks.get(coords, createIfNeeded = false)
                    if (existing != null) {
                        spawnForChunk(existing)
                    }
                }

                println("ColonyStaticItemSpawnsPlugin: indexed $total unique static ground item spawns across ${byChunk.size} chunks.")
            }
        }
    }
}
