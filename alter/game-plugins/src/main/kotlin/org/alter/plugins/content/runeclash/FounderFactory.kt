package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.game.model.Tile
import org.alter.game.model.item.Item
import org.alter.game.model.skill.SkillSet
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

internal object FounderFactory {
    private val refuge=Tile(3222,3218,0)
    private val defaults=mapOf(8 to 20,22 to 15,11 to 10)
    private fun xp(level:Int)=SkillSet.getXpForLevel(level)

    /** Menu data is untrusted. Only the server can select items, level limits and spawn. */
    fun create(dir:Path?):SurvivorStart {
        val props=Properties()
        val file=dir?.resolve("meta.properties")
        if(file!=null && Files.isRegularFile(file))Files.newBufferedReader(file).use{props.load(it)}
        val background=props.getProperty("founder.background","Forester")
        val name=props.getProperty("founder.name","Rowan")
        val points=props.getProperty("founder.xp")?.split(",")?.map{it.toInt()}
            ?: List(23){xp(defaults[it]?:if(it==3)10 else 1).toInt()}
        require(points.size==23 && points[3]>=xp(10) && points.all{it>=0 && it<=xp(25)})
        require(points.sum()-xp(10)<=20000)
        val affinity=props.getProperty("founder.affinity","8").toInt()
        val focuses=props.getProperty("founder.focus","8,22").split(",").map{it.toInt()}
        val profile=SurvivorProfile(1,name,background,affinity,focuses,"founder",0)
        val special=when(background){
            "Forester" -> 1511
            "Angler" -> 303
            "Builder" -> 2347
            "Miner" -> 1265
            "Wanderer" -> 1277
            else -> error("Unsupported background")
        }
        return SurvivorStart(profile,refuge,listOf(1351),listOf(Item(333),Item(590),Item(special)),
            points.indices.associateWith{points[it].toDouble()})
    }

    // Never used for new campaigns. Preserve the exact native regression starting state.
    fun fixture(count:Int):List<SurvivorStart> {
        fun make(id:Long,name:String,job:String,tile:Tile,gear:List<Int>,bag:List<Item>,hp:Int,
                 vararg levels:Pair<Int,Int>):SurvivorStart{
            val f=levels.take(2).map{it.first}
            return SurvivorStart(SurvivorProfile(id,name,job,f[0],f,"legacy",0),tile,gear,bag,
                (levels.toMap()+ (Skills.HITPOINTS to hp)).mapValues{xp(it.value)})
        }
        val originals=listOf(
            make(1,"Rowan","Forester",refuge,listOf(1351,1021,1101,1067),
                listOf(Item(333),Item(1277),Item(1511),Item(590)),20,8 to 25,0 to 10,1 to 5),
            make(2,"Elin","Angler",Tile(3222,3221,0),listOf(841,1007,1129,1095,882),
                listOf(Item(329),Item(1351),Item(303)),16,4 to 23,10 to 22),
            make(3,"Briar","Scholar",Tile(3211,3425,0),listOf(1381,577,1011),
                listOf(Item(379),Item(1379),Item(558,50),Item(556,80)),14,6 to 28,7 to 18))
        return List(count){i->originals.getOrNull(i)?:make(i+1L,"Tester ${i+1}","Builder",
            refuge.transform(1,i-6),listOf(1351),listOf(Item(333)),10+i,8 to i+1,22 to 3)}
    }
}
