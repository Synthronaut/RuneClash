package org.alter.plugins.content.runeclash

import org.alter.game.model.Tile
import org.alter.game.model.entity.GameObject

internal object ColonyStructureCatalog {
    const val STANDARD=7138
    const val WALL=5053
    const val LOG=1511
    val directions=listOf(-1 to 0,0 to 1,1 to 0,0 to -1)
    fun across(t:Tile,r:Int)=directions[r].let{t.transform(it.first,it.second)}
    fun edge(t:Tile,r:Int):Pair<Tile,Tile>{
        val b=across(t,r)
        return if(r==0||r==3)b to t else t to b
    }
    fun plainWall(o:GameObject):Boolean{
        if(o.type!=0)return false
        val d=o.getDef()
        // Rev 228 leaves Lumbridge's straight masonry unnamed. These three
        // static families use wall models 634 / 678. Never match "null" alone.
        return (o.id in setOf(1631,1902,1911) || d.name.equals("Wall",true)) && d.solid!=0 && d.varbit<0 && d.varp<0 &&
            d.actions.none{!it.isNullOrBlank() && !it.equals("null",true)}
    }
    fun encode(t:Tile)="${t.x},${t.z},${t.height}"
    fun tile(s:String):Tile{
        val v=s.split(",").map(String::toInt)
        require(v.size==3&&v[0] in 1..16382&&v[1] in 1..16382&&v[2]==0)
        return Tile(v[0],v[1],0)
    }
}
