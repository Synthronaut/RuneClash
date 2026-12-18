package org.alter.plugins.content.runeclash

import org.alter.game.model.*
import org.alter.game.model.region.ChunkCoords
import org.alter.game.model.entity.*
import org.alter.plugins.content.runeclash.ColonyStructureCatalog as Catalog

/** Final state by undirected tile edge. A zero-HP original is a cache tombstone.
 * A player wall never owns the cache slot of a breached original. */
internal class ColonyWorldEdits(private val site:ColonyPlacement){
    class Segment(val id:Long,val at:Tile,val r:Int,val original:Int,var hp:Int,var live:GameObject?){
        val key get()=Catalog.edge(at,r)
        fun encode()="$id:${Catalog.encode(at)}:$r:$original:$hp"
    }
    private val edges=linkedMapOf<Pair<Tile,Tile>,Segment>()
    private val chunks=mutableMapOf<ChunkCoords,MutableSet<Segment>>()
    private var next=1L
    private fun register(s:Segment){
        edges[s.key]=s
        for(t in s.key.toList())chunks.getOrPut(t.chunkCoords){linkedSetOf()}.add(s)
    }
    private fun forget(s:Segment){
        edges.remove(s.key)
        for(t in s.key.toList())chunks[t.chunkCoords]?.remove(s)
    }
    fun nearby(t:Tile)=chunks[t.chunkCoords].orEmpty().toList()
    fun touches(t:Tile)=nearby(t).any{it.key.first==t || it.key.second==t}
    fun save()=listOf("edits.next=$next","edits.walls="+edges.values.joinToString(";"){it.encode()})
    fun restore(data:Map<String,String>){
        next=data.getValue("edits.next").toLong()
        require(next in 1 until Long.MAX_VALUE)
        val ids=hashSetOf<Long>()
        val slots=hashSetOf<Tile>()
        for(raw in data.getValue("edits.walls").split(';').filter{it.isNotEmpty()}){
            val a=raw.split(':')
            require(a.size==5)
            val s=Segment(a[0].toLong(),Catalog.tile(a[1]),a[2].toInt(),a[3].toInt(),a[4].toInt(),null)
            require(s.id in 1 until next && ids.add(s.id) && s.r in 0..3 && s.hp in 0..100)
            require(s.key !in edges && slots.add(s.at) && s.key.toList().all{site.ready(it)})
            if(s.original!=0){
                val o=requireNotNull(site.original(s.at,s.r))
                require(o.tile==s.at && o.id==s.original && o.rot==s.r)
                s.live=o
            }else require(site.freeEdge(s.at) && site.step(s.at,Catalog.across(s.at,s.r)))
            register(s)
        }
        for(s in edges.values){
            if(s.hp==0 && s.original!=0){site.remove(s.live!!);s.live=null}
            if(s.hp>0 && s.original==0)s.live=site.add(Catalog.WALL,s.at,s.r)
        }
    }
    private fun anchor(t:Tile,r:Int):Pair<Tile,Int>?{
        val b=Catalog.across(t,r)
        if(!site.step(t,b)||!site.step(b,t))return null
        return listOf(t to r,b to (r xor 2)).firstOrNull{(a,_)->
            site.freeEdge(a) && nearby(a).none{it.at==a}
        }
    }
    fun error(op:String,t:Tile,r:Int):String? {
        val b=Catalog.across(t,r)
        if(!site.ready(t)||!site.ready(b))return "Unsupported terrain"
        val s=edges[Catalog.edge(t,r)]
        if(s?.live!=null && site.objects(s.at).none{it===s.live})return "Wall changed"
        return when(op){
            "wall"->when{
                s!=null->"Edge occupied. Repair a breach instead."
                anchor(t,r)==null->"Blocked edge or occupied wall slot"
                else->null
            }
            "strike"->when{
                s?.hp==0->"Already breached"
                s==null && site.original(t,r)==null->"Select an ordinary straight wall"
                else->null
            }
            "repair"->when{
                s==null||s.hp==100->"No damage on this edge"
                s.hp==0 && !site.freeEdge(s.at)->"Wall slot obstructed"
                else->null
            }
            "remove"->if(s==null||s.original!=0)"Select a built wall" else null
            else->"Unknown structure"
        }
    }
    fun salvage(t:Tile,r:Int)= (edges[Catalog.edge(t,r)]?.hp?:0)>0
    private fun restoreOriginal(s:Segment)=site.world.chunks.getOrCreate(s.at)
        .restoreColonyWall(site.world,s.at,s.original,s.r)
    fun commit(op:String,t:Tile,r:Int):String{
        require(error(op,t,r)==null)
        if(op=="wall"){
            val (a,rot)=anchor(t,r)!!
            val obj=site.add(Catalog.WALL,a,rot)
            register(Segment(next++,a,rot,0,100,obj))
            return "Wall built"
        }
        val s=edges[Catalog.edge(t,r)]?:run{
            val o=site.original(t,r)!!
            Segment(next++,o.tile,o.rot,o.id,100,o).also(::register)
        }
        when(op){
            "remove"->{s.live?.let(site::remove);forget(s);return "Wall dismantled"}
            "strike"->{
                if(s.hp<=50){site.remove(s.live!!);s.live=null}
                s.hp=maxOf(0,s.hp-50)
                return if(s.hp==0)"Wall breached" else "Wall damaged - ${s.hp}/100"
            }
            else->{
                if(s.hp==0)s.live=if(s.original==0)site.add(Catalog.WALL,s.at,s.r) else restoreOriginal(s)
                s.hp=100
                return "Wall repaired"
            }
        }
    }
    fun close(){
        for(s in edges.values){
            if(s.original==0)s.live?.let(site::remove)
            else if(s.live==null && site.world.chunks.getOrCreate(s.at).hiddenLocation(s.at,s.original))restoreOriginal(s)
        }
    }
}
