package org.alter.plugins.content.runeclash

import java.util.ArrayDeque
import java.util.PriorityQueue
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.move.*
import kotlin.math.abs

/** Surface travel on the game thread. Queue actual adjacent Alter steps, never
 * move a survivor by teleport. Pathfinder cache reads do not grant map knowledge. */
internal class ColonyNavigation(private val world: World) {
    private class Node(val at:Tile,val parent:Node?,val cost:Int,val estimate:Int)
    private val loaded=hashSetOf<Int>()
    private fun load(t:Tile){
        if(loaded.add(t.regionId))world.chunks.getOrCreate(t)
    }

    // Bound pathological searches (e.g. an offshore click) by work, not by distance.
    private var remaining=0
    fun beginTick(){remaining=24000}
    fun path(from:Tile,goal:Tile,near:Int=0,tree:GameObject?=null):List<Tile>? {
        if(from.height!=0 || goal.height!=0 || goal.x !in 1..16382 || goal.z !in 1..16382)return null
        val open=PriorityQueue(compareBy<Node> { it.cost+it.estimate }.thenBy { it.estimate })
        val distances=hashMapOf(from to 0)
        fun distance(t:Tile):Int{
            val dx=abs(t.x-goal.x)
            val dy=abs(t.z-goal.z)
            return 10*maxOf(dx,dy)+4*minOf(dx,dy)
        }
        open.add(Node(from,null,0,distance(from)))
        var budget=minOf(remaining,12000)
        while(open.isNotEmpty() && budget-- > 0){
            remaining--
            val n=open.poll()
            val t=n.at
            if(distances[t]!=n.cost)continue
            val d=t.getChebyshevDistance(goal)
            if((tree==null && d<=near) || (tree!=null && d<=16)){
                // Use Alter's object shape, rotation, clipping and size rules for
                // the final interaction square. Never chop from a fallback tile.
                val tail=if(tree==null)emptyList() else {
                    val def=tree.getDef()
                    val route=world.smartRouteFinder.findRoute(level=0,srcX=t.x,srcZ=t.z,
                        destX=goal.x,destZ=goal.z,destWidth=def.sizeX,destLength=def.sizeY,
                        locAngle=tree.rot,locShape=tree.type,blockAccessFlags=def.clipMask)
                    if(!route.success || route.alternative)return null
                    route.toTileQueue().toList()
                }
                val result=ArrayDeque<Tile>()
                var step:Node?=n
                while(step!=null && step.parent!=null){
                    result.addFirst(step.at)
                    step=step.parent
                }
                result.addAll(tail)
                return result.toList()
            }
            // Load neighbouring terrain at a boundary before consulting the step
            // validator, including both orthogonal cells of a diagonal step.
            load(t)
            for(dx in -1..1)for(dy in -1..1){
                if(dx==0 && dy==0)continue
                val next=t.transform(dx,dy)
                if(next.x !in 1..16382 || next.z !in 1..16382)continue
                val cost=n.cost+if(dx==0 || dy==0)10 else 14
                if(cost>=(distances[next]?:Int.MAX_VALUE))continue
                if(next.regionId!=t.regionId){
                    load(next)
                    if(dx!=0 && dy!=0){load(t.transform(dx,0));load(t.transform(0,dy))}
                }
                if(!world.stepValidator.canTravel(level=0,x=t.x,z=t.z,offsetX=dx,offsetZ=dy,size=1))continue
                distances[next]=cost
                open.add(Node(next,n,cost,distance(next)))
            }
        }
        return null
    }
    fun walk(p:Player,path:List<Tile>){
        p.stopMovement()
        if(path.isNotEmpty())p.walkRoute(ArrayDeque(path),MovementQueue.StepType.NORMAL)
    }
}
