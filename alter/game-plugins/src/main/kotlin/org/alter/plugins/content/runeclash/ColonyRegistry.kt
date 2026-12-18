package org.alter.plugins.content.runeclash

import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player

/** Shared campaign knowledge. Loading collision for a route or moving the camera
 * must never disclose a cell. Only living survivors call observe(). */
internal class ColonyRegistry(private val world:World) {
    private val cells=linkedSetOf<Tile>()
    private val landmarks=linkedMapOf<Tile,String>()
    val logs=linkedSetOf<Tile>()
    val oaks=linkedSetOf<Tile>()
    var onDiscover: ((kind: String, tile: Tile) -> Unit)? = null
    var announceDiscoveries = false
    private var encoded=""

    private fun cell(t:Tile)=Tile(t.x and -8,t.z and -8,0)
    fun known(t:Tile)=t.height==0 && cell(t) in cells
    fun cellCount() = cells.size
    fun landmarkCount() = landmarks.size
    fun exportCells(): String = cells.joinToString(":") { pack(it).toString() }
    fun exportLandmarks(): String = landmarks.entries.joinToString("|") { (t, k) -> "${pack(t)},$k" }

    fun restore(encodedCells: String, encodedLandmarks: String) {
        cells.clear()
        landmarks.clear()
        logs.clear()
        oaks.clear()
        encoded = ""
        for (token in encodedCells.split(":")) {
            val packed = token.toIntOrNull() ?: continue
            val base = Tile(packed / 16384, packed % 16384, 0)
            if (cells.add(base)) {
                val chunk = world.chunks.getOrCreate(base)
                scanChunk(chunk, false)
            }
        }
        for (token in encodedLandmarks.split("|")) {
            val idx = token.indexOf(',')
            if (idx <= 0) continue
            val packed = token.substring(0, idx).toIntOrNull() ?: continue
            val kind = token.substring(idx + 1)
            val tile = Tile(packed / 16384, packed % 16384, 0)
            if (kind.isNotEmpty() && !landmarks.containsKey(tile)) {
                landmarks[tile] = kind
            }
        }
    }

    private fun scanChunk(chunk: org.alter.game.model.region.Chunk, announce: Boolean) {
        for (obj in chunk.getEntities<GameObject>(EntityType.STATIC_OBJECT, EntityType.DYNAMIC_OBJECT)) {
            if (obj.tile.height != 0) continue
            val def = obj.getDef()
            val name = def.name?.lowercase() ?: continue
            val tile = obj.tile
            if (obj.type == 10 && def.actions.any { it.equals("Chop down", true) }) {
                when (name) {
                    "tree" -> logs.add(tile)
                    "oak", "oak tree" -> oaks.add(tile)
                    "willow", "willow tree" -> if (landmarks.putIfAbsent(tile, "Willow") == null && announce) onDiscover?.invoke("Willow grove", tile)
                    "maple tree" -> if (landmarks.putIfAbsent(tile, "Maple") == null && announce) onDiscover?.invoke("Maple grove", tile)
                    "yew", "yew tree" -> if (landmarks.putIfAbsent(tile, "Yew") == null && announce) onDiscover?.invoke("Yew grove", tile)
                    "magic tree" -> if (landmarks.putIfAbsent(tile, "Magic tree") == null && announce) onDiscover?.invoke("Magic tree", tile)
                }
            }
            val kind = when (name) {
                "furnace", "anvil", "range", "cooking range", "spinning wheel", "altar", "loom" ->
                    name.replaceFirstChar { it.uppercase() }
                "bank booth", "bank chest", "bank deposit box" -> "Bank"
                else -> if (def.actions.any { it.equals("Mine", true) }) "Mine" else continue
            }
            if (landmarks.none { (t, k) -> k == kind && tile.isWithinRadius(t, 5) }) {
                landmarks[tile] = kind
                if (announce) onDiscover?.invoke(kind, tile)
            }
        }
    }

    fun observe(p:Player){
        if(p.getCurrentHp()<=0 || p.tile.height!=0)return
        val here=cell(p.tile)
        for(i in -2..2)for(j in -2..2){
            val base=here.transform(8*i,8*j)
            if(!cells.add(base))continue
            encoded=""
            val chunk=world.chunks.getOrCreate(base)
            scanChunk(chunk, announceDiscoveries)
        }
    }

    // Search the edge of the explored region. No resource data is queried here.
    fun frontier(from:Tile):List<Tile>{
        val result=mutableSetOf<Tile>()
        for(c in cells)for((x,y) in directions){
            val next=c.transform(x,y)
            if(next !in cells)result.add(next.transform(4,4))
        }
        return result.sortedBy{from.getChebyshevDistance(it)}
    }
    private val directions=listOf(8 to 0,-8 to 0,0 to 8,0 to -8)
    fun pack(t:Tile)=t.x*16384+t.z
    fun snapshot():String{
        if(encoded.isEmpty()){
            encoded=cells.joinToString(":"){pack(it).toString()}+"|"+
                landmarks.entries.joinToString(":"){(t,k)->"${pack(t)},$k"}
        }
        return encoded
    }
}
