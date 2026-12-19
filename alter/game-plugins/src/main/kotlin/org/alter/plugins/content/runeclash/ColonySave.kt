package org.alter.plugins.content.runeclash

import org.alter.api.cfg.Varbit
import org.alter.api.cfg.Varp
import org.alter.api.ext.*
import org.alter.game.info.PlayerInfo
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.item.Item
import org.alter.plugins.content.mechanics.prayer.Prayers
import java.nio.file.*

/** Decode a complete campaign before enabling any writes. Never recover by
 * silently spawning a fresh party over an existing save. */
internal class ColonySave(private val world: World, private val roster:ColonyRoster, private val clock:ColonyClock,
    private val weather:ColonyWeather,
    private val registry:ColonyRegistry, private val wood:ColonyWoodcutting,
    private val recruitment:ColonyRecruitment, private val settlement:ColonySettlement,
    private val travel:ColonyHomeTravel, private val persistence:ColonyWorldPersistence) {
    private val party get()=roster.members

    fun write(dir:Path,worldName:String,campaignTicks:Long){
        Files.createDirectories(dir)
        val lines = mutableListOf<String>()
        lines.add("version=3")
        lines.addAll(settlement.save())
        lines.add(travel.save())
        lines.add("roster="+party.joinToString(","){it.profile.id.toString()})
        lines.add("fallen="+roster.fallen.joinToString(";"){it.id.toString()+","+it.encode()})
        lines.add("encounter.draynor="+recruitment.encode())
        lines.add("ticks=$campaignTicks")
        lines.add("clock=${clock.ticks}")
        lines.add("weather=${weather.exportState()}")
        lines.add("focus=${roster.focus}")
        lines.add("registry.cells=${registry.exportCells()}")
        lines.add("registry.landmarks=${registry.exportLandmarks()}")
        lines.add("wood.priority=${wood.exportPriority()}")
        lines.add("wood.plan.0=${wood.exportPlan(0)}")
        lines.add("wood.plan.1=${wood.exportPlan(1)}")
        lines.add("baseTether=${if (wood.baseTether) 1 else 0}")
        val recordsEncoded = roster.fallenRecords.values.joinToString(";") { rec ->
            val safeCause = rec.cause.replace(";", " ").replace(",", " ").replace("\n", " ")
            listOf(
                rec.profile.id, rec.x, rec.z, rec.plane, safeCause,
                rec.diedDay, rec.diedTime, rec.diedSeason, rec.diedYear, rec.memorialXp,
                if (rec.visited) 1 else 0,
                if (rec.bonesRecovered) 1 else 0,
                if (rec.memorialBuilt) 1 else 0,
            ).joinToString(",")
        }
        lines.add("fallen.records=$recordsEncoded")
        lines.addAll(persistence.saveLines())
        val groundEncoded = world.snapshotPersistentGroundItems()
            .joinToString(";") { gi ->
                "${gi.item}:${gi.amount}:${gi.tile.x}:${gi.tile.z}:${gi.tile.height}:${gi.persistenceTier}:${gi.expireCampaignTick}"
            }
        lines.add("ground.items=$groundEncoded")
        party.forEach { m ->
            val idx=m.profile.id
            lines.add("member.$idx.profile="+m.profile.encode())
            lines.add("member.$idx.selectedAuto="+m.selectedAuto)
            val p = m.p
            lines.add("member.$idx.info=${p.username},${p.tile.x},${p.tile.z},${if(m.manual)1 else 0},${p.getCurrentHp()},${p.runEnergy},${p.getVarp(Varp.WEAPON_ATTACK_STYLE)},${p.getVarp(Varp.AUTO_RETALIATE)},${p.getVarp(Varp.SPECIAL_ENERGY)},${p.getVarp(Varp.PRAYER_ENABLED_BASE)},${p.getVarp(Varp.QUICK_PRAYER_ENABLED_BASE)},${p.getVarbit(Varbit.USING_QUICK_PRAYERS)}")
            lines.add("member.$idx.plane=${p.tile.height}")
            lines.add("member.$idx.unlocks=${p.getVarbit(Prayers.RIGOUR_UNLOCK_VARBIT)},${p.getVarbit(Prayers.AUGURY_UNLOCK_VARBIT)},${p.getVarbit(Prayers.PRESERVE_UNLOCK_VARBIT)},${p.getVarbit(3909)}")
            lines.add("member.$idx.slayer=${ColonySlayer.encodeForSave(p)}")
            val sk = p.getSkills()
            lines.add("member.$idx.skills=" + (0 until sk.maxSkills).joinToString(";") { s -> "${sk.getCurrentXp(s)},${sk.getCurrentLevel(s)}" })
            lines.add("member.$idx.inv=" + (0 until p.inventory.capacity).mapNotNull { sl -> p.inventory[sl]?.let { "$sl:${it.id}:${it.amount}" } }.joinToString(";"))
            lines.add("member.$idx.equip=" + (0 until p.equipment.capacity).mapNotNull { sl -> p.equipment[sl]?.let { "$sl:${it.id}:${it.amount}" } }.joinToString(";"))
        }
        val tmp = dir.resolve("world.tmp")
        Files.write(tmp, lines)
        Files.move(tmp, dir.resolve("world.dat"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)

        val metaFile = dir.resolve("meta.properties")
        val props = java.util.Properties()
        if (Files.isRegularFile(metaFile)) {
            Files.newBufferedReader(metaFile).use { props.load(it) }
        }
        props.setProperty("id", dir.fileName.toString())
        props.setProperty("name", worldName)
        if (!props.containsKey("createdAt")) props.setProperty("createdAt", System.currentTimeMillis().toString())
        props.setProperty("lastPlayedAt", System.currentTimeMillis().toString())
        props.setProperty("ticks", campaignTicks.toString())
        props.setProperty("explored", registry.cellCount().toString())
        props.setProperty("landmarks", registry.landmarkCount().toString())
        props.setProperty("logs", wood.stockOf(0).toString())
        props.setProperty("oaks", wood.stockOf(1).toString())
        props.setProperty("count",party.size.toString())
        props.setProperty("hpSummary",party.take(3).joinToString(" | ") { "${it.p.getCurrentHp()}/${it.p.getMaxHp()}" }+
            if(party.size>3)" +${party.size-3}" else if(party.isEmpty())"Fallen" else "")
        props.setProperty("daySummary", "${clock.summary()} | ${weather.current.label}")
        val metaTmp = dir.resolve("meta.tmp")
        Files.newBufferedWriter(metaTmp).use { props.store(it, "Survival world metadata") }
        Files.move(metaTmp, metaFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)

    }

    fun read(file:Path):Long{
        val map=linkedMapOf<String,String>()
        for(line in Files.readAllLines(file)){
            val pos=line.indexOf('=')
            require(pos>0 && map.put(line.substring(0,pos),line.substring(pos+1))==null)
        }
        val version=map.getValue("version").toInt()
        require(version in 1..3){"Unsupported save version"}
        val ticks=map.getValue("ticks").toLong()
        clock.ticks=map.getValue("clock").toLong()
        require(ticks>=0 && clock.ticks>=0)
        weather.restoreState(map["weather"], clock.season())
        val ids=if(version==1)listOf(1L,2L,3L) else map.getValue("roster").split(",").filter{it.isNotEmpty()}.map{it.toLong()}
        require(ids.distinct().size==ids.size && ids.size==map.keys.count{it.startsWith("member.") && it.endsWith(".info")})
        if(version>=2)for(line in map.getValue("fallen").split(";").filter{it.isNotEmpty()}){
            roster.fallen.add(SurvivorProfile.decode(line.substringBefore(',').toLong(),line.substringAfter(',')))
        }
        val fallenIds=roster.fallen.map{it.id}
        require(fallenIds.distinct().size==fallenIds.size && ids.none{it in fallenIds})
        require(ids.isNotEmpty() || roster.fallen.isNotEmpty())
        val focus=map.getValue("focus").toLong()+if(version==1)1 else 0
        require(focus in ids || (ids.isEmpty() && focus==0L))
        registry.restore(map.getValue("registry.cells"),map.getValue("registry.landmarks"))
        wood.restoreState(map.getValue("wood.priority").toInt(),map.getValue("wood.plan.0"),map.getValue("wood.plan.1"))
        wood.baseTether = map["baseTether"] == "1"
        val legacy=if(version==1)FounderFactory.fixture(3) else emptyList()
        for(id in ids){
            val idx=if(version==1)id-1 else id
            val info=map.getValue("member.$idx.info").split(",")
            require(info.size==12)
            val x=info[1].toInt()
            val z=info[2].toInt()
            require(x in 1..16383 && z in 1..16383)
            val profile=if(version==1)legacy[idx.toInt()].profile.copy(name=info[0])
                        else SurvivorProfile.decode(id,map.getValue("member.$idx.profile"))
            require(profile.name==info[0])
            val plane = map["member.$idx.plane"]?.toIntOrNull()?.also { require(it in 0..3) } ?: 0
            val m=roster.spawn(SurvivorStart(profile,Tile(x,z,plane)))
            val p=m.p
            require(info[3]=="0"||info[3]=="1")
            m.manual=info[3]=="1"
            if(version>=2)m.selectedAuto=map.getValue("member.$idx.selectedAuto").toBooleanStrict()
            val sk = p.getSkills()
            val skRaw = map.getValue("member.$idx.skills").split(";")
            require(skRaw.size==sk.maxSkills)
            skRaw.forEachIndexed { s,value ->
                val (xp,level)=value.split(",")
                val points=xp.toDouble()
                require(points in 0.0..200000000.0 && level.toInt() in 0..255)
                sk.setXp(s,points)
                sk.setCurrentLevel(s,level.toInt())
            }
            p.setCurrentHp((info[4].toInt()).coerceIn(0, p.getMaxHp()))
            p.runEnergy = info[5].toDouble().also{require(it.isFinite())}
            p.setVarp(Varp.WEAPON_ATTACK_STYLE, info[6].toInt())
            p.setVarp(Varp.AUTO_RETALIATE, info[7].toInt())
            p.setVarp(Varp.SPECIAL_ENERGY, info[8].toInt())
            p.setVarp(Varp.PRAYER_ENABLED_BASE, info[9].toInt())
            p.setVarp(Varp.QUICK_PRAYER_ENABLED_BASE, info[10].toInt())
            p.setVarbit(Varbit.USING_QUICK_PRAYERS, info[11].toInt())
            val unlocks = map.getValue("member.$idx.unlocks").split(",")
            require(unlocks.size==4)
            p.setVarbit(Prayers.RIGOUR_UNLOCK_VARBIT, unlocks[0].toInt())
            p.setVarbit(Prayers.AUGURY_UNLOCK_VARBIT, unlocks[1].toInt())
            p.setVarbit(Prayers.PRESERVE_UNLOCK_VARBIT, unlocks[2].toInt())
            p.setVarbit(3909, unlocks[3].toInt())
            ColonySlayer.restoreFromSave(p, map["member.$idx.slayer"])
            for((key,bag) in listOf("inv" to p.inventory,"equip" to p.equipment)){
                bag.removeAll()
                val raw=map.getValue("member.$idx.$key")
                if(raw.isNotEmpty())for(token in raw.split(";")){
                    val (slot,id,amount)=token.split(":").also{require(it.size==3)}.map{it.toInt()}
                    require(slot in 0 until bag.capacity && bag[slot]==null && amount>0 && id>=0)
                    val item=Item(id,amount)
                    if(key=="equip")require(item.getDef().equipSlot==slot)
                    bag[slot]=item
                }
            }
            p.calculateBonuses()
            p.calculateAndSetCombatLevel()
            p.sendWeaponComponentInformation()
            Prayers.refreshOverhead(p)
            PlayerInfo(p).syncAppearance()
        }
        if(ids.isNotEmpty())roster.select(focus)
        if(version>=2)recruitment.restore(map.getValue("encounter.draynor"))
        if(version<3){
            val backup=file.resolveSibling("world.v$version.bak")
            if(!Files.exists(backup))Files.copy(file,backup)
            require(Files.mismatch(file,backup)==-1L){"Version $version backup mismatch"}
        }
        val fallenById = roster.fallen.associateBy { it.id }
        val recRaw = map["fallen.records"].orEmpty()
        if (recRaw.isNotEmpty()) {
            for (token in recRaw.split(";")) {
                if (token.isEmpty()) continue
                val f = token.split(",")
                if (f.size < 13) continue
                val id = f[0].toLongOrNull() ?: continue
                val profile = fallenById[id] ?: continue
                roster.fallenRecords[id] = ColonyRoster.FallenRecord(
                    profile = profile,
                    x = f[1].toIntOrNull() ?: continue,
                    z = f[2].toIntOrNull() ?: continue,
                    plane = f[3].toIntOrNull() ?: 0,
                    cause = f[4],
                    diedDay = f[5].toIntOrNull() ?: 1,
                    diedTime = f[6],
                    diedSeason = f[7],
                    diedYear = f[8].toIntOrNull() ?: 1,
                    memorialXp = f[9].toIntOrNull() ?: 25,
                    visited = f[10] == "1",
                    bonesRecovered = f[11] == "1",
                    memorialBuilt = f[12] == "1",
                )
            }
        }
        val groundRaw = map["ground.items"].orEmpty()
        if (groundRaw.isNotEmpty()) {
            for (token in groundRaw.split(";")) {
                if (token.isEmpty()) continue
                val parts = token.split(":")
                if (parts.size != 5 && parts.size != 7) continue
                val itemId = parts[0].toIntOrNull() ?: continue
                val amount = parts[1].toIntOrNull() ?: continue
                val gx = parts[2].toIntOrNull() ?: continue
                val gz = parts[3].toIntOrNull() ?: continue
                val gp = parts[4].toIntOrNull() ?: continue
                if (itemId >= 0 && amount > 0 && gx in 1..16382 && gz in 1..16382) {
                    val floor = GroundItem(itemId, amount, Tile(gx, gz, gp), owner = null)
                    floor.timeUntilPublic = 0
                    floor.timeUntilDespawn = 30_000
                    if (parts.size == 7) {
                        floor.persistenceTier = parts[5].toIntOrNull() ?: 0
                        floor.expireCampaignTick = parts[6].toLongOrNull() ?: -1L
                    }
                    world.spawn(floor)
                }
            }
        }
        persistence.restore(map)
        // Reconstruct cleared land before validating walls, work and the pad.
        // Otherwise a cached tree can block its former footprint on reload.
        if(version==3){
            settlement.restore(map)
            travel.restore(map.getValue("return.deadlines"),ticks)
        }
        return ticks
    }
}
