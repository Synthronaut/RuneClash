package org.alter.plugins.content.runeclash

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.action.EquipAction
import org.alter.game.model.World
import org.alter.game.model.attr.*
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.timer.FOOD_DELAY

/** Disposable players with protocol avatars. Use the same UI handlers as online players. */
object MechanicsAudit {
    private fun casting(p:Player,index:Int){
        val (id,free)=listOf(3273 to 556,3275 to 555,3279 to 554,3277 to 557)[index-8]
        val spells=org.alter.plugins.content.magic.MagicSpells
        val spell=checkNotNull(spells.getMetadata(id))
        fun allowed()=spells.canCast(p,spell.lvl,spell.items,spell.spellbook)
        val bag=p.inventory
        check(!bag.contains(free)&&allowed()){"Kit $index cannot cast ${spell.name}: ${spell.items}"}
        bag.add(free,5)
        val before=spell.items.associate{it.id to bag.getItemCount(it.id)}
        spells.removeRunes(p,spell.items)
        for(r in spell.items){
            val cost=if(r.id==free)0 else r.amount
            check(bag.getItemCount(r.id)==before.getValue(r.id)-cost){"Bad rune cost ${spell.name} ${r.id}"}
        }
        bag.remove(free,5)
        val staff=p.equipment[3]!!
        p.equipment[3]=null
        check(!allowed()){"${spell.name} cast without elemental rune or staff"}
        p.equipment[3]=staff
    }
    private fun ranged(p:Player,index:Int){
        val ranged=org.alter.plugins.content.combat.strategy.RangedCombatStrategy
        check(ranged.canAttack(p,p)){"Kit $index cannot shoot with starting ammo"}
        val ammo=p.equipment[13]!!
        p.equipment[13]=null
        check(!ranged.canAttack(p,p)){"Kit $index fires without ammunition"}
        p.equipment[13]=Item(if(index==4)882 else 9140)
        check(!ranged.canAttack(p,p)){"Kit $index accepts the wrong ammunition"}
        if(index==4){p.equipment[13]=Item(9140);check(ranged.canAttack(p,p))}
        p.equipment[13]=ammo
    }
    fun run(world:World,count:Int,issue:(Player,Int,Int)->Unit){
        check(java.lang.Boolean.getBoolean("runeclash.audit"))
        val problems=linkedSetOf<String>()
        var worn=0
        // 228 item op 1 -> widget op 2, op 2 -> 3, op 4 -> 6 (enum 4303).
        fun click(p:Player,slot:Int,option:Int,expected:Int=p.inventory[slot]!!.id){
            p.attr[INTERACTING_SLOT_ATTR]=slot
            p.attr[INTERACTING_OPT_ATTR]=option
            p.attr[INTERACTING_ITEM_ID]=expected
            check(world.plugins.executeButton(p,149,0))
        }
        for(side in 0..1)for(index in 0 until count){
            val p=Practice.spawn(world,side,0,index,issue)
            val bag=p.inventory
            try{
                val outfit=(0 until p.equipment.capacity).mapNotNull{i->p.equipment[i]?.let{i to Item(it)}}
                val bagItems=bag.filterNotNull().map{Item(it)}
                if(index in 8..11)casting(p,index)
                if(index in listOf(4,6,18))ranged(p,index)
                bag.removeAll()
                for((slot,item) in outfit){
                    check(EquipAction.unequip(p,slot)==EquipAction.Result.SUCCESS)
                    val pos=(0 until bag.capacity).first{bag[it]?.id==item.id}
                    click(p,pos,3)
                    val now=p.equipment[slot]
                    if(now?.id!=item.id||now.amount!=item.amount){
                        problems.add("kit $index cannot re-equip ${item.id} ${getItem(item.id).name} ${getItem(item.id).skillReqs}")
                        p.equipment[slot]=item;bag.removeAll()
                    }else worn++
                }
                for(item in bagItems){
                    val def=getItem(item.id)
                    if(def.equipSlot<0 || def.interfaceOptions.none{it=="Wear"||it=="Wield"})continue
                    def.skillReqs?.forEach{(k,v)->if(p.getSkills().getBaseLevel(k.toInt())<v)problems.add("kit $index backup ${def.name} needs $k=$v")}
                }
                if(index!=0)continue
                p.getSkills().setBaseLevel(Skills.HITPOINTS,50)
                for((id,heal) in listOf(315 to 3,333 to 7,329 to 9,379 to 12)){
                    bag.removeAll();bag[0]=Item(id);bag[26]=Item(id)
                    p.getSkills().setCurrentLevel(Skills.HITPOINTS,10);p.timers.remove(FOOD_DELAY)
                    click(p,26,2,317)
                    check(bag[26]!=null && p.getCurrentHp()==10)
                    click(p,26,2)
                    check(bag[26]==null && bag[0]!=null && p.getCurrentHp()==10+heal){"Eat failed id=$id hp=${p.getCurrentHp()}"}
                    click(p,0,2);check(bag[0]!=null)
                }
                bag.removeAll()
                p.getSkills().setBaseLevel(Skills.PRAYER,40)
                p.getSkills().setCurrentLevel(Skills.PRAYER,1)
                bag[17]=Item(2434)
                click(p,17,2);check(bag[17]?.id==139 && p.getSkills().getCurrentLevel(Skills.PRAYER)==18)
                click(p,17,2);check(bag[17]?.id==139)
                click(p,17,6);check(bag[17]?.id==229){"Empty did not return a vial"}
                val xp=p.getSkills().getCurrentXp(Skills.PRAYER)
                bag[2]=Item(526);bag[22]=Item(526)
                click(p,22,2);check(bag[22]==null && bag[2]!=null && p.getSkills().getCurrentXp(Skills.PRAYER)>xp)
                bag.removeAll()
                Estate.auditUpgrades(p)
            }finally{Practice.clear()}
        }
        problems.forEach{println("Loadout mismatch: $it")}
        check(problems.isEmpty()){ "Unusable starter gear: ${problems.size}" }
        println("Player actions passed: ${count*2} team loadouts, $worn equipment round trips, staff rune costs, ammunition, food slots and delay, drinking, emptying, burying and stale clicks.")
    }
}
