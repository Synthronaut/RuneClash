package org.alter.plugins.content.runeclash

import org.alter.game.model.*
import org.alter.game.model.entity.*
import org.alter.plugins.content.runeclash.ColonyStructureCatalog as Catalog
import org.alter.api.Skills
import org.alter.api.Spellbook
import org.alter.api.ext.*
import org.alter.game.model.region.Chunk
import org.alter.game.model.collision.rayCast
import org.alter.game.model.skill.SkillSet
import org.alter.game.model.item.Item
import org.alter.game.model.move.*
import org.alter.plugins.content.magic.MagicSpells

/** Disposable opt-in integration fixture, invoked over the QA client session.
 * No admin command, production item grant or alternate placement path. */
internal object ColonyConstructionCheck{
    fun run(home:ColonySettlement,roster:ColonyRoster,travel:ColonyHomeTravel):String{
        check(System.getenv("COLONY_TEST")=="1" && System.getenv("COLONY_CHECK")=="masonry")
        val site=home.site
        val w=site.world
        val edits=ColonyWorldEdits(site)
        fun mask(t:Tile)=w.collision[t.x,t.z,0]
        val failures=Chunk.houseSites.filter{(t,placement)->
            val chunk=w.chunks.getOrCreate(t)
            !chunk.hiddenLocation(t,placement.first)||site.objects(t).any{it.id in Chunk.houseFamily}
        }
        println("Masonry portals: missing=$failures")
        check(failures.isEmpty()){"portal removal"}
        check(site.objects(Tile(2436,3096,0)).any{it.id==4387}){"unrelated portal"}
        val seam=(3136..3327).map{Tile(3200,it,0)}.first{t->
            (-2..1).all{x->(-1..1).all{z->site.freeEdge(t.transform(x,z))}} &&
                (0..3).all{edits.error("wall",t,it)==null}
        }
        val chunk=w.chunks.getOrCreate(seam)
        val total=chunk.changeCount()
        for(r in 0..3){
            val b=Catalog.across(seam,r)
            val before=mask(seam) to mask(b)
            repeat(3){
                edits.commit("wall",seam,r)
                println("Masonry edge $seam $r masks $before -> ${mask(seam)},${mask(b)}")
                check(!site.step(seam,b) && !site.step(b,seam)){"walking"}
                check(!w.lineValidator.rayCast(seam,b,true)){"projectiles"}
                check(edits.error("wall",b,r xor 2)!=null)
                if(r==0){
                    check(!site.step(seam,b.transform(0,1)) && !site.step(seam,b.transform(0,-1))){"diagonal"}
                    check(!w.stepValidator.canTravel(0,seam.x,seam.z,-1,0,2)){"2x2"}
                }
                repeat(2){edits.commit("strike",b,r xor 2)}
                check(site.step(seam,b) && before==(mask(seam) to mask(b))){"breach"}
                edits.commit("repair",seam,r)
                check(!site.step(b,seam)){"repair"}
                edits.commit("remove",seam,r)
                check(before==(mask(seam) to mask(b)) && edits.error("remove",seam,r)!=null){"dismantle"}
                check(total==chunk.changeCount()){"growing update list"}
            }
        }
        val old=(3190..3245).asSequence().flatMap{x->(3190..3250).asSequence().flatMap{z->
            val t=Tile(x,z,0)
            site.objects(t).asSequence().filter{o->o is StaticObject && Catalog.plainWall(o) &&
                site.original(t,o.rot)===o && site.clear(t) && site.clear(Catalog.across(t,o.rot)) &&
                !site.step(t,Catalog.across(t,o.rot)) && site.objects(t).count{it.type in 0..3}==1}
        }}.firstOrNull{obj->edits.error("wall",obj.tile,(obj.rot+1)%4)==null}
        check(old!=null){"no original"}
        val t=old.tile
        val r=old.rot
        val b=Catalog.across(t,r)
        val side=(r+1)%4
        val corner=Catalog.across(t,side)
        println("Masonry original ${old.id} at $t rot $r")
        val originalChunk=w.chunks.getOrCreate(t)
        val originalCount=originalChunk.changeCount()
        edits.commit("wall",t,side)
        check(!site.step(t,corner) && !site.step(t,b))
        repeat(2){edits.commit("strike",t,r)}
        check(site.step(t,b) && !site.step(t,corner)){"old breach"}
        edits.commit("repair",t,r)
        check(!site.step(t,b) && !site.step(t,corner)){"old repair"}
        edits.commit("remove",t,side)
        check(!site.step(t,b)&&site.step(t,corner)){"old join"}
        check(originalChunk.changeCount()==originalCount && site.original(t,r)===old){"cache restoration"}
        edits.close()
        val m=roster.current
        val p=m.p
        fun claim(t:Tile,rev:Long)=home.plan(m,listOf("site","claim","0",rev.toString(),"Haven"),t)
        check(!claim(Tile(3210,3425,0),0).startsWith("Order"))
        check(!claim(p.tile,0).startsWith("Order"))
        p.moveTo(Tile(3224,3219,0))
        val a=Tile(3224,3218,0)
        check(claim(a,0).startsWith("Order")){"claim"}
        repeat(8){home.tick()}
        check(home.pad!=null && home.revision==1L && !claim(a,0).startsWith("Order")){"stale"}
        p.getSkills().setBaseXp(Skills.MAGIC,SkillSet.getXpForLevel(60))
        var now=1000L
        for(id in listOf(7,103,104,148,31)){
            val spell=MagicSpells.getAllMetadata().first{it.interfaceId==218&&it.component==id}
            p.setSpellbook(Spellbook.values.first{it.id==spell.spellbook.coerceAtLeast(0)})
            println("Masonry spell $id ${spell.name} book ${spell.spellbook}")
            if(id==31){
                travel.start(p,id,now)
                check(!travel.busy(m.profile.id))
                p.equipment[3]=Item(1381)
                p.inventory.add(563,1);p.inventory.add(557,1)
            }
            travel.start(p,id,now)
            check(travel.busy(m.profile.id)){"cast $id"}
            check(travel.tick(now+10)){"resolve $id"}
            if(id!=31){
                travel.start(p,id,now+11)
                check(!travel.busy(m.profile.id)){"cooldown"}
            }
            now+=600
        }
        check(!p.inventory.contains(563) && !p.inventory.contains(557)){"rune payment"}
        p.inventory.add(8013,1)
        travel.start(p,8013,now)
        p.setCurrentHp(p.getCurrentHp()-1)
        check(!travel.tick(now+3) && p.inventory.contains(8013)){"damage interruption"}
        travel.start(p,8013,now+4)
        check(travel.tick(now+6) && !p.inventory.contains(8013)){"tablet"}
        return "Masonry passed"
    }
}
