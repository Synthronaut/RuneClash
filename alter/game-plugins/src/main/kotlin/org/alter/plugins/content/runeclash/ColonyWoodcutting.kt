package org.alter.plugins.content.runeclash

import org.alter.api.Skills
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.DynamicObject
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.move.*
import kotlin.math.abs

/** One temporary settlement. All mutations, including tree respawns, run on Alter's tick. */
internal class ColonyWoodcutting(private val world: World,private val registry:ColonyRegistry,private val nav:ColonyNavigation) {
    companion object {
        const val BASE_MIN_X = 3205
        const val BASE_MAX_X = 3229
        const val BASE_MIN_Z = 3202
        const val BASE_MAX_Z = 3234
        const val BASE_BUFFER = 2

        fun inBaseBuffer(t: Tile): Boolean =
            t.height == 0 &&
                t.x in (BASE_MIN_X - BASE_BUFFER)..(BASE_MAX_X + BASE_BUFFER) &&
                t.z in (BASE_MIN_Z - BASE_BUFFER)..(BASE_MAX_Z + BASE_BUFFER)
    }

    val store = Tile(3222,3218,0)
    var settlement:ColonySettlement?=null
    fun inside(t:Tile)=settlement?.takeIf{it.pad!=null}?.contains(t,BASE_BUFFER)?:inBaseBuffer(t)
    var baseTether = false
    var onDeliver: ((worker: String, resource: String, added: Int, stock: Int, target: Int) -> Unit)? = null
    private class Plan(val sites:Set<Tile>, val log: Int, val level: Int, val xp: Double) {
        var target = 0
        var stock = 0
        var zone:Zone?=null
        val trees get()=sites.filter{zone?.contains(it)!=false}
        var scout:Scout?=null
        var reason = "Finding trees"
        val failed=mutableMapOf<Tile,Int>()
        var job: Job? = null
        var retry = 0
    }
    private class Zone(a:Tile,b:Tile){
        val x=minOf(a.x,b.x)..maxOf(a.x,b.x)
        val z=minOf(a.z,b.z)..maxOf(a.z,b.z)
        fun contains(t:Tile)=t.x in x && t.z in z
        override fun toString()="${x.first},${z.first},${x.last},${z.last}"
    }
    private class Scout(val worker:Player,val goal:Tile)
    private var priority=1
    private val plans = listOf(
        Plan(registry.logs,1511,1,25.0),
        Plan(registry.oaks,1521,15,37.5)
    )
    private class Job(val worker:Player, val tree:GameObject, val stand:Tile, val quota:Int) {
        var swing = 0
        // Only deliver these exact objects. A player can move, use or drop them en route.
        val cargo=mutableListOf<Item>()
        val carried get()=cargo.count{log->worker.inventory.any{it===log}}
        var returning = false
        var reroutes = 0
    }
    private data class Stump(val original:GameObject, val replacement:DynamicObject, val until:Int)
    private val stumps = mutableMapOf<Tile,Stump>()
    private var tick = 0
    private fun axe(p:Player):Int? {
        val level=p.getSkills().getCurrentLevel(Skills.WOODCUTTING)
        // Bronze through rune. An axe in the pack works without the Attack level to wield it.
        for ((id,required,animation) in axes) {
            if (level>=required && (p.equipment[3]?.id==id || p.inventory.contains(id))) return animation
        }
        return null
    }
    private val axes=listOf(
        Triple(23673,61,8324), // Crystal
        Triple(20011,61,7264), // 3rd age
        Triple(13241,61,2117), // Infernal
        Triple(6739,61,2846),  // Dragon
        Triple(1359,41,867),Triple(1357,31,869),Triple(1355,21,871),
        Triple(1361,11,873),Triple(1353,6,875),Triple(1349,1,877),Triple(1351,1,879))

    fun area(index:Int, a:Tile, b:Tile):String {
        val plan=plans.getOrNull(index) ?: return "Unknown wood"
        cancel(plan)
        plan.zone=Zone(a,b)
        plan.retry=0
        plan.failed.clear()
        plan.reason="Area marked"
        return "${plan.trees.size} known trees"
    }
    fun anywhere(index:Int){
        val plan=plans.getOrNull(index)?:return
        plan.zone=null
        plan.retry=0
        plan.failed.clear()
    }
    fun prefer(index:Int){if(index in plans.indices)priority=index}
    fun target(index:Int,change:Int){
        val plan=plans.getOrNull(index)?:return
        if(change !in -999..999)return
        plan.target=(plan.target+change).coerceIn(0,999)
        if(plan.target<=plan.stock)cancel(plan)
        if(plan.trees.isEmpty())plan.reason="Finding trees"
        plan.retry=0
    }
    fun withdraw(index:Int,p:Player):String{
        val plan=plans.getOrNull(index)?:return "Unknown wood"
        if(p.tile.height!=store.height || !store.isWithinRadius(p.tile,1))return "Move to the stockpile"
        if(plan.stock==0)return "Stockpile empty"
        if(p.inventory.add(plan.log).completed!=1)return "Backpack full"
        plan.stock--
        return "Took one log"
    }
    private fun supplyRoute(t:Tile)=nav.path(t,store)?.takeIf{path->!baseTether || path.all(::inside)}
    private fun cancel(plan:Plan){
        plan.scout?.worker?.stopMovement()
        plan.scout=null
        val job=plan.job?:return
        job.worker.stopMovement()
        if(job.swing>0)job.worker.animate(-1)
        // Any already cut wood remains a real item in this worker's backpack.
        plan.job=null
    }
    fun interrupt(p:Player){plans.filter{it.job?.worker===p || it.scout?.worker===p}.forEach(::cancel)}
    fun task(p:Player):String? {
        if(plans.any{it.scout?.worker===p})return "Scouting"
        val job=plans.firstNotNullOfOrNull{it.job?.takeIf { j -> j.worker===p }}?:return null
        return when { job.returning -> "Hauling"; job.swing>0 -> "Chopping"; else -> "To tree" }
    }
    fun goal(p:Player):Tile? {
        plans.firstNotNullOfOrNull{it.scout?.takeIf{s->s.worker===p}}?.let{return it.goal}
        val job=plans.firstNotNullOfOrNull{it.job?.takeIf { j -> j.worker===p }}?:return null
        return if(job.returning)store else job.tree.tile
    }
    private fun scout(plan:Plan,p:Player){
        val zone=plan.zone
        val goals=if(zone==null)registry.frontier(p.tile) else {
            // Sample unexplored cells in the requested area, starting at its
            // centre. Looking at a map rectangle never enumerates its objects.
            val mid=Tile((zone.x.first+zone.x.last)/2,(zone.z.first+zone.z.last)/2,0)
            val candidates=mutableListOf(mid)
            for(x in zone.x step 8)for(z in zone.z step 8){
                if(candidates.size>=512)break
                val t=Tile(x,z,0)
                if(!registry.known(t))candidates.add(t)
            }
            candidates
        }
        for(t in goals.asSequence().filter{!registry.known(it) && it !in plan.failed && (!baseTether || inside(it))}.take(4)){
            val route=nav.path(p.tile,t,near=3)
            if(route.isNullOrEmpty() || (baseTether && route.any { !inside(it) })){plan.failed[t]=tick+50;continue}
            plan.scout=Scout(p,route.last())
            nav.walk(p,route)
            println("Colony scouting ${p.username} to ${t.x},${t.z} steps=${route.size}")
            return
        }
        plan.reason=if(baseTether)"Base tether ON" else if(zone==null)"No route to explore" else "No known trees in area"
    }
    private fun assign(plan:Plan,available:List<Player>){
        plan.failed.entries.removeIf{it.value<=tick}
        val skilled=available.filter { it.getSkills().getCurrentLevel(Skills.WOODCUTTING)>=plan.level }
        val equipped=skilled.filter { axe(it)!=null }
        val crew=equipped.filter { it.inventory.freeSlotCount>0 }
            .sortedByDescending{it.getSkills().getCurrentLevel(Skills.WOODCUTTING)}
        plan.reason=when {
            available.isEmpty() -> "Need an idle helper"
            skilled.isEmpty() -> "Need Woodcutting ${plan.level}"
            equipped.isEmpty() -> "Need an axe"
            crew.isEmpty() -> "Backpack full"
            else -> "Trees regrowing"
        }
        if(baseTether && !inside(store)){plan.reason="Stockpile beyond tether";return}
        val sites=if(baseTether) plan.trees.filter(::inside) else plan.trees
        for(p in crew){
            if(baseTether && !inside(p.tile))continue
            if(sites.isEmpty()){
                if(baseTether)plan.reason="Base tether ON" else scout(plan,p)
                break
            }
            val trees=sites.asSequence().filter{it !in stumps && it !in plan.failed}
                .sortedBy{it.getChebyshevDistance(p.tile)+it.getChebyshevDistance(store)}
            for(tile in trees.take(6)){
                val tree=world.getObject(tile,10)?:continue
                if(tree.id==1342 || !tree.getDef().actions.any{it.equals("Chop down",true)})continue
                plan.reason="No round trip"
                val path=nav.path(p.tile,tile,tree=tree)
                val stand=path?.lastOrNull()?:p.tile
                if(path==null || (baseTether && (!inside(stand) || path.any { !inside(it) })) || supplyRoute(stand)==null){plan.failed[tile]=tick+30;continue}
                val quota=minOf(plan.target-plan.stock,p.inventory.freeSlotCount,if(plan.level==1)1 else 3)
                plan.job=Job(p,tree,stand,quota)
                nav.walk(p,path)
                println("Colony wood ${p.username} tree=${tree.id} ${tile.x},${tile.z} steps=${path.size} quota=$quota")
                return
            }
        }
        plan.retry=tick+4
    }
    private fun advance(plan:Plan,j:Job){
        val p=j.worker
        if(p.getCurrentHp()<=0){cancel(plan);return}
        if(p.hasMoveDestination())return
        if(j.returning){
            if(p.tile!=store && j.reroutes++<3){
                val route=supplyRoute(p.tile)
                if(route!=null){nav.walk(p,route);return}
            }
            if(p.tile==store){
                val before=plan.stock
                for(log in j.cargo){
                    if(plan.stock>=plan.target)break
                    val slot=p.inventory.indexOfFirst{it===log}
                    if(slot>=0)plan.stock+=p.inventory.remove(plan.log,1,beginSlot=slot).completed
                }
                val added=plan.stock-before
                if(added>0)onDeliver?.invoke(p.username,if(plan.level==1)"Logs" else "Oak logs",added,plan.stock,plan.target)
                println("Colony delivered ${p.username} ${plan.log} ${plan.stock}/${plan.target}")
            }
            cancel(plan)
            return
        }
        val t=j.tree.tile
        val animation=axe(p)
        if(world.getObject(t,10)!==j.tree){
            if(j.carried>0){
                val route=supplyRoute(p.tile)
                if(route!=null){j.returning=true;j.reroutes=0;nav.walk(p,route);return}
            }
            cancel(plan);return
        }
        if(p.tile!=j.stand){
            if(j.reroutes++<2){
                val route=nav.path(p.tile,t,tree=j.tree)
                if(!route.isNullOrEmpty() && (!baseTether || route.all(::inside))){nav.walk(p,route);return}
            }
            plan.failed[t]=tick+30
            if(j.carried>0){
                val route=supplyRoute(p.tile)
                if(route!=null){j.returning=true;j.reroutes=0;nav.walk(p,route);return}
            }
            cancel(plan);return
        }
        if(animation==null || p.getSkills().getCurrentLevel(Skills.WOODCUTTING)<plan.level){
            if(j.carried>0){
                val route=supplyRoute(p.tile)
                if(route!=null){j.returning=true;j.reroutes=0;nav.walk(p,route);return}
            }
            cancel(plan);return
        }
        if(p.inventory.freeSlotCount==0){
            if(j.carried>0){
                val route=supplyRoute(p.tile)
                if(route!=null){j.returning=true;j.reroutes=0;nav.walk(p,route);return}
            }
            cancel(plan);return
        }
        if(j.carried<minOf(j.quota,plan.target-plan.stock)){
            if(j.swing==0){p.faceTile(t);p.animate(animation);j.swing=4;return}
            if(--j.swing>0)return
            val cut=p.inventory.add(plan.log).items.firstOrNull()
            if(cut==null){cancel(plan);return}
            p.addXp(Skills.WOODCUTTING,plan.xp)
            j.cargo.add(cut.item)
            if(j.carried<minOf(j.quota,plan.target-plan.stock))return
        }
        val deplete=world.colonyDepleteObject
        if(deplete!=null){
            deplete(j.tree,1342,true)
        }else{
            val stump=DynamicObject(j.tree,1342)
            world.spawn(stump)
            stumps[t]=Stump(j.tree,stump,tick+30)
        }
        val path=supplyRoute(p.tile)
        if(path==null){cancel(plan);return}
        j.returning=true
        nav.walk(p,path)
    }
    private fun restore(s:Stump){
        if(world.getObject(s.original.tile,10)===s.replacement)world.spawn(DynamicObject(s.original))
    }
    fun update(available:List<Player>,paused:Boolean){
        if(paused)return
        tick++
        stumps.entries.removeIf { (_,s) -> if(tick<s.until)false else {restore(s);true} }
        for(index in listOf(priority,1-priority)){
            val plan=plans[index]
            val scout=plan.scout
            if(scout!=null){
                if(scout.worker.getCurrentHp()<=0 || (baseTether && (!inside(scout.goal) || !inside(scout.worker.tile)))){cancel(plan);continue}
                if(plan.trees.isEmpty() && scout.worker.hasMoveDestination())continue
                // Commit the explorer to the discovered site even when the user
                // has switched to them to watch the trip.
                cancel(plan)
                if(axe(scout.worker)!=null && plan.trees.isNotEmpty()){
                    assign(plan,listOf(scout.worker))
                    continue
                }
            }
            val job=plan.job
            if(job!=null){
                if(baseTether && (!inside(store)||!inside(job.worker.tile))){cancel(plan);continue}
                if(baseTether && !job.returning && (!inside(job.tree.tile) || !inside(job.stand))){
                    if(job.cargo.isNotEmpty()){
                        val route=supplyRoute(job.worker.tile)
                        if(route!=null){job.returning=true;nav.walk(job.worker,route);continue}
                    }
                    cancel(plan);continue
                }
                advance(plan,job);continue
            }
            if(plan.target<=plan.stock || tick<plan.retry)continue
            assign(plan,available.filter { task(it)==null && !it.hasMoveDestination() && it.getCurrentHp()>0 })
        }
    }
    fun resume(){
        for(plan in plans){
            plan.scout?.let{s->nav.path(s.worker.tile,s.goal)?.let{nav.walk(s.worker,it)}}
            val j=plan.job?:continue
            val dest=if(j.returning)store else j.stand
            if(j.worker.tile!=dest)nav.path(j.worker.tile,dest)?.let{nav.walk(j.worker,it)}
        }
    }
    fun snapshot():String=plans.joinToString("|"){plan->
        val j=plan.job
        val reason=when{
            plan.scout!=null -> plan.scout!!.worker.username+"  ·  Scouting"
            j!=null -> j.worker.username+"  ·  "+task(j.worker)
            plan.target==0 -> "Off"
            plan.stock>=plan.target -> "Target met"
            else -> plan.reason
        }
        val available=plan.sites.filterNot {
            it in stumps || world.getObject(it, 10)?.let { o ->
                o.id == 1342 || !o.getDef().actions.any { a -> a.equals("Chop down", true) }
            } ?: true
        }.joinToString(":"){registry.pack(it).toString()}
        "${plan.target},${plan.stock},${j?.carried?:0},${plan.zone?:"0,0,0,0"},${plan.trees.size},$reason,$available,${if(plan===plans[priority])1 else 0}"
    }
    fun stockOf(index: Int): Int = plans.getOrNull(index)?.stock ?: 0
    fun exportPlan(index: Int): String {
        val p = plans.getOrNull(index) ?: return "0,0,0,0,0,0"
        val z = p.zone
        return if (z == null) "${p.target},${p.stock},0,0,0,0"
        else "${p.target},${p.stock},${z.x.first},${z.z.first},${z.x.last},${z.z.last}"
    }
    fun exportPriority(): Int = priority
    fun restoreState(savedPriority: Int, p0: String, p1: String) {
        if (savedPriority in plans.indices) priority = savedPriority
        listOf(p0, p1).forEachIndexed { idx, raw ->
            val parts = raw.split(",").mapNotNull { it.toIntOrNull() }
            if (parts.size == 6) {
                val plan = plans[idx]
                plan.target = parts[0].coerceIn(0, 999)
                plan.stock = parts[1].coerceIn(0, 999)
                plan.zone = if (parts[2] > 0 && parts[4] > 0) Zone(Tile(parts[2], parts[3], 0), Tile(parts[4], parts[5], 0)) else null
                plan.reason = if (plan.target == 0) "Off" else if (plan.stock >= plan.target) "Target met" else "Finding trees"
            }
        }
    }
    fun close(){plans.forEach(::cancel);stumps.values.forEach(::restore)}
}
