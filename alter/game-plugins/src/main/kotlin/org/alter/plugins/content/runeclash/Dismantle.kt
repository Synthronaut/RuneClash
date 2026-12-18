package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.model.World
import org.alter.game.model.container.ItemContainer
import org.alter.game.model.entity.*
import org.alter.game.model.item.ItemAttribute

/** Undo the last recipe, not the shop price. A stack must cover a full batch.
 * Finished arrows have several incompatible origins, so they are not reversible. */
object Dismantle {
    private class Recipe(val batch:Int, val parts:List<Pair<Int,Int>>)
    private val recipes=buildMap{
        fun single(out:Int,vararg parts:Int){put(out,Recipe(1,parts.map{it to 1}))}
        single(1293,2351);single(1175,2351);put(1101,Recipe(1,listOf(2351 to 2)))
        put(863,Recipe(30,listOf(2351 to 1)));put(40,Recipe(45,listOf(2351 to 1)))
        put(52,Recipe(15,listOf(1511 to 1)))
        // One headless arrow is made from one shaft and one feather.
        single(53,52,314)
        single(2351,440);single(1635,444)
        for(id in listOf(50,48,960))single(id,1511)
        single(841,50,1777);single(839,48,1777)
        single(1637,1635,1607);single(2550,1637,564)
        for((i,id) in listOf(1727,1729,1725,1731).withIndex()){
            val amulet=1694+i*2
            single(amulet,1692,1607-2*i);single(id,amulet,564)
        }
    }
    fun cast(p:Player,slot:Int,high:Boolean){
        val bag=p.inventory
        val item=bag[slot]?:return
        val recipe=recipes[item.id]
        val level=if(high)55 else 21
        val fire=if(high)5 else 3
        if(p.arenaSide<0 || p.getSpellbook().id!=0 || p.getSkills().getCurrentLevel(Skills.MAGIC)<level){
            p.message("You need level $level Magic and the standard spellbook.");return
        }
        if(recipe==null){p.message("This item has no reversible workshop recipe.");return}
        if(item.getAttr(ItemAttribute.ARENA_PARCHMENT)!=null){p.message("You cannot dismantle protected equipment.");return}
        if(item.amount<recipe.batch){p.message("Dismantle requires a full batch of ${recipe.batch}.");return}
        val cost=if(p.equipment[3]?.id in listOf(1387,1393,1401))0 else fire
        if(!bag.contains(561)||bag.getItemCount(554)<cost){
            p.message("You need one nature rune and $fire fire runes or a fire staff.");return
        }
        val parts=if(high)recipe.parts else listOf(recipe.parts.first().first to 1)
        val plan=ItemContainer(bag)
        check(plan.remove(item.id,recipe.batch,true,slot).completed==recipe.batch)
        check(plan.remove(561).completed==1)
        if(cost>0)check(plan.remove(554,cost).completed==cost)
        for((id,n) in parts){
            val added=plan.add(id,n)
            if(added.completed!=n){p.message("Free space for the materials first. No runes spent.");return}
            if(item.getAttr(ItemAttribute.ARENA_CARGO)!=null)added.items.forEach{it.item.putAttr(ItemAttribute.ARENA_CARGO,1)}
        }
        for(i in 0 until bag.capacity)bag[i]=plan[i]
        if(p is Client)p.animate(if(high)713 else 712)
        p.message("Recovered "+parts.joinToString(", "){"${it.second} x ${getItem(it.first).name}"}+".")
    }
    fun audit(world:World){
        val p=Player(world)
        p.arenaSide=0
        val bag=p.inventory
        p.getSkills().setBaseLevel(Skills.MAGIC,55)
        bag.add(841);bag.add(561,3);bag.add(554,13);bag.add(1511,bag.freeSlotCount)
        fun spell(high:Boolean){
            p.attr[org.alter.game.model.attr.INTERACTING_ITEM_SLOT]=0
            check(world.plugins.executeSpellOnItem(p,(218 shl 16) or (if(high)44 else 21),149 shl 16))
        }
        spell(true);check(bag.contains(841)&&bag.getItemCount(561)==3)
        bag.remove(1511,28);spell(true)
        check(!bag.contains(841)&&bag.contains(50)&&bag.contains(1777)&&bag.getItemCount(561)==2)
        bag[0]=org.alter.game.model.item.Item(1101);spell(false)
        check(bag.getItemCount(2351)==1&&bag.getItemCount(554)==5)
        bag[6]=bag[0];bag[0]=org.alter.game.model.item.Item(1101);spell(true)
        check(bag.getItemCount(2351)==3&&!bag.contains(561)&&!bag.contains(554))
        println("Dismantle audit passed: both native spell buttons, cost, multi-part refund and full bag rollback.")
    }
}
