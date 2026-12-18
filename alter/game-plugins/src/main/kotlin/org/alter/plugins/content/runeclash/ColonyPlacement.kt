package org.alter.plugins.content.runeclash

import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.plugins.content.runeclash.ColonyStructureCatalog as Catalog
import org.alter.game.model.collision.addLoc
import org.rsmod.routefinder.flag.CollisionFlag

/** Only surface, single-tile scenery and straight wall slots are writable.
 * All reads and commits happen on the world thread. */
internal class ColonyPlacement(val world:World, private val roster:ColonyRoster){
    fun objects(t:Tile)=world.chunks.getOrCreate(t).getEntities<GameObject>(
        t,EntityType.STATIC_OBJECT,EntityType.DYNAMIC_OBJECT)

    fun ready(t:Tile)=t.height==0 && t.x in 64..4095 && t.z in 1024..4095 &&
        world.chunks.terrainReady(t)

    fun clear(t:Tile)=ready(t) && world.collision[t.x,t.z,0] and
        (CollisionFlag.BLOCK_WALK or CollisionFlag.LOC or CollisionFlag.GROUND_DECOR)==0

    fun occupied(t:Tile)=roster.members.any{it.p.tile==t} ||
        world.npcs.any{n->t.height==n.tile.height && t.x-n.tile.x in 0 until n.getSize() && t.z-n.tile.z in 0 until n.getSize()}

    fun step(a:Tile,b:Tile)=a.getChebyshevDistance(b)==1 && clear(b) &&
        world.stepValidator.canTravel(0,a.x,a.z,b.x-a.x,b.z-a.z,1)

    fun exits(t:Tile)= (0..3).map{Catalog.across(t,it)}.filter{step(t,it)}
    fun openSlot(t:Tile)=clear(t) && objects(t).none{it.type in 9..21}
    fun freeEdge(t:Tile)=clear(t) && objects(t).none{it.type in 0..8}
    fun wall(t:Tile,r:Int)=objects(t).singleOrNull{it.type==0 && it.rot==r}
    fun original(t:Tile,r:Int):GameObject? {
        val other=Catalog.across(t,r)
        val found=listOfNotNull(wall(t,r),wall(other,r xor 2)).singleOrNull()?:return null
        if(found !is StaticObject || !Catalog.plainWall(found))return null
        if(listOf(t,other).any{a->objects(a).any{it!==found && it.type in 1..8}})return null
        return found
    }

    fun add(id:Int,t:Tile,r:Int,type:Int=0):DynamicObject {
        check(objects(t).none{if(type==0)it.type in 0..3 else it.type in 9..21})
        return DynamicObject(id,type,r,t).also{world.spawn(it)}
    }
    fun remove(o:GameObject){
        check(objects(o.tile).any{it===o})
        world.remove(o)
        // A straight wall only changes the two opposed edge masks.
        // A standard has a preflighted empty 1x1 footprint. Never clear terrain.
        for(dx in -1..1)for(dz in -1..1)
            for(other in objects(o.tile.transform(dx,dz)))
                world.collision.addLoc(other,other.getDef())
    }
}
