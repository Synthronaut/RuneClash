package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.entity.Player

/** Shared costs so the build prompt and debit cannot diverge. */
object Construction {
    data class Cost(val level:Int,val ticks:Int,val parts:List<Pair<Int,Int>>){
        val materials get()=parts.joinToString(", "){"${it.second} ${getItem(it.first).name.lowercase()}"}
        fun spend(p:Player):Boolean{
            if(p.getSkills().getBaseLevel(Skills.CONSTRUCTION)<level){p.message("You need level $level Construction.");return false}
            if(!p.inventory.contains(2347)||parts.any{(id,q)->p.inventory.getItemCount(id)<q}){
                p.message("Bring a hammer and $materials.");return false
            }
            parts.forEach{(id,q)->check(p.inventory.remove(id,q).completed==q)}
            return true
        }
    }
    val station=listOf(Cost(1,10,listOf(1511 to 2)),Cost(20,20,listOf(1511 to 4,440 to 2)),
        Cost(55,30,listOf(1515 to 2,447 to 3,2351 to 1)))
    val tower=listOf(Cost(1,15,listOf(1511 to 2,440 to 2)),Cost(25,20,listOf(1521 to 2,447 to 2)),
        Cost(60,30,listOf(1515 to 2,449 to 2,451 to 1)))
}
