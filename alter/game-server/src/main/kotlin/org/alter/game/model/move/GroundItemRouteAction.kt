package org.alter.game.model.move

import dev.openrune.cache.CacheManager.getItem
import org.alter.game.model.Direction
import org.alter.game.model.attr.GROUNDITEM_PICKUP_TRANSACTION
import org.alter.game.model.attr.INTERACTING_GROUNDITEM_ATTR
import org.alter.game.model.attr.INTERACTING_ITEM
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.entity.Entity
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.queue.TaskPriority
import org.alter.game.plugin.Plugin
import org.alter.game.service.log.LoggerService
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.routefinder.loc.LocShapeConstants
import java.lang.ref.WeakReference

/**
 * This class is responsible for moving towards a [GroundItem].
 *
 * @author Tom <rspsmods@gmail.com>
 */
object GroundItemRouteAction {
    /**
     * The option used to specify that a walk action should execute item on
     * ground item plugins when destination is reached.
     */
    internal const val ITEM_ON_GROUND_ITEM_OPTION = -1
    val walkPlugin: Plugin.() -> Unit = take@{
        val player = ctx as Player
        val item = player.attr[INTERACTING_GROUNDITEM_ATTR]?.get() ?: return@take
        val opt = player.attr[INTERACTING_OPT_ATTR]!!
        if (player.tile.sameAs(item.tile)) {
            handleAction(player, item, opt)
            return@take
        }
        player.queue(TaskPriority.WEAK) {
            terminateAction = {
                player.stopMovement()
                player.setMapFlag()
            }
            val tileFlags = player.world.collision.get(item.tile.x, item.tile.z, item.tile.height)
            val onTable = (tileFlags and CollisionFlag.LOC) != 0
            val route = if (onTable) {
                player.world.smartRouteFinder.findRoute(
                    level = item.tile.height,
                    srcX = player.tile.x,
                    srcZ = player.tile.z,
                    destX = item.tile.x,
                    destZ = item.tile.z,
                    destWidth = 1,
                    destLength = 1,
                    locShape = LocShapeConstants.CENTREPIECE_STRAIGHT,
                )
            } else {
                player.world.smartRouteFinder.findRoute(
                    level = item.tile.height,
                    srcX = player.tile.x,
                    srcZ = player.tile.z,
                    destX = item.tile.x,
                    destZ = item.tile.z,
                )
            }
            player.walkRoute(route, MovementQueue.StepType.NORMAL)
            while (player.hasMoveDestination()) {
                wait(1)
            }
            // @TODO Add logic for Ground Item Plugin options.
            if (player.tile.sameAs(item.tile)) {
                handleAction(player, item, opt)
            } else if (!player.hasMoveDestination()) {
                val dx = kotlin.math.abs(player.tile.x - item.tile.x)
                val dz = kotlin.math.abs(player.tile.z - item.tile.z)
                val cardinal = dx + dz == 1
                val oppDir = Direction.between(item.tile, player.tile)
                val outgoingFlags = player.world.collision.get(player.tile.x, player.tile.z, player.tile.height)
                val wallBlocked = player.isRouteBlocked(item.tile) || (outgoingFlags and Direction.getDirectionFlag(oppDir)) != 0
                if (cardinal && !wallBlocked && (onTable || (tileFlags and CollisionFlag.LOC) == 0)) {
                    player.lock()
                    player.faceTile(item.tile)
                    player.animate(832, 4)
                    wait(2)
                    handleAction(player, item, opt)
                    player.unlock()
                } else {
                    player.writeMessage(Entity.YOU_CANT_REACH_THAT)
                }
            } else {
                player.writeMessage(Entity.YOU_CANT_REACH_THAT)
            }
        }
    }

    private fun handleAction(
        p: Player,
        groundItem: GroundItem,
        opt: Int,
    ) {
        if (!p.world.isSpawned(groundItem) || !groundItem.canBeViewedBy(p)) {
            p.writeMessage(Entity.TOO_LATE)
            return
        }
        if (opt == 3) {
            if (!p.world.plugins.canPickupGroundItem(p, groundItem.item)) {
                return
            }
            // One ground entity per Take. An unsuccessful request must not respawn
            // the item, reset its lifetime, change its owner or discard its attributes.
            val add = p.inventory.add(item = groundItem.item, amount = groundItem.amount, assureFullInsertion = false)
            if (add.completed == 0) {
                p.writeMessage("You don't have enough inventory space.")
                return
            }
            add.items.forEach { it.item.attr.putAll(groundItem.attr) }
            val left = groundItem.amount - add.completed
            if (left > 0) {
                val origRespawn = groundItem.respawnCycles
                groundItem.respawnCycles = -1
                p.world.remove(groundItem)
                groundItem.amount = left
                p.world.spawn(groundItem)
                groundItem.respawnCycles = origRespawn
            } else {
                p.world.remove(groundItem)
            }
            p.playSound(2582)
            p.attr[GROUNDITEM_PICKUP_TRANSACTION] = WeakReference(add)
            p.world.plugins.executeGlobalGroundItemPickUp(p)
            p.world.colonyGroundItemPickedUp?.invoke(p, groundItem)
            p.world.getService(LoggerService::class.java, searchSubclasses = true)
                ?.logItemPickUp(p, Item(groundItem.item, add.completed))
        } else if (opt == ITEM_ON_GROUND_ITEM_OPTION) {
            val item = p.attr[INTERACTING_ITEM]?.get() ?: return
            val handled = p.world.plugins.executeItemOnGroundItem(p, item.id, groundItem.item)

            if (!handled && p.world.devContext.debugItemActions) {
                p.writeMessage("Unhandled item on ground item action: [item=${item.id}, ground=${groundItem.item}]")
            }
        } else {
            val handled = p.world.plugins.executeGroundItem(p, groundItem.item, opt)
            if (!handled && p.world.devContext.debugItemActions) {
                val definition = getItem(groundItem.item)
                p.writeMessage("Unhandled ground item action: [item=${groundItem.item}, option=[$opt, ${definition.options[opt - 1]}]]")
            }
        }
    }
}
