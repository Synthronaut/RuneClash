package org.alter.plugins.content.runeclash

import org.alter.game.model.Tile
import org.alter.game.model.item.Item

/** Identity lasts for the campaign, including after a member leaves the live roster. */
internal data class SurvivorProfile(
    val id:Long, val name:String, val background:String, val affinity:Int,
    val focuses:List<Int>, val source:String, val joined:Long
) {
    init {
        require(id>0 && id<Long.MAX_VALUE && name.matches(Regex("[A-Za-z][A-Za-z0-9 ]{0,11}")) && name==name.trim())
        require(background.matches(Regex("[A-Za-z ]{1,24}")) && source.matches(Regex("[a-z0-9_-]+")))
        require(affinity in 0..22 && focuses.distinct().size==2 && focuses.size==2 && focuses.all { it in 0..22 })
        require(joined>=0)
    }
    fun encode()=listOf(name,background,affinity,focuses[0],focuses[1],source,joined).joinToString(",")
    companion object {
        fun decode(id:Long,value:String):SurvivorProfile {
            val f=value.split(",")
            require(f.size==7)
            return SurvivorProfile(id,f[0],f[1],f[2].toInt(),listOf(f[3].toInt(),f[4].toInt()),f[5],f[6].toLong())
        }
    }
}

internal data class SurvivorStart(
    val profile:SurvivorProfile, val tile:Tile,
    val equipment:List<Int> = emptyList(), val pack:List<Item> = emptyList(),
    val xp:Map<Int,Double> = emptyMap()
)
