package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.objs.OpObjT
import org.alter.game.message.MessageHandler
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.attr.INTERACTING_GROUNDITEM_ATTR
import org.alter.game.model.attr.INTERACTING_ITEM
import org.alter.game.model.attr.INTERACTING_ITEM_SLOT
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import org.alter.game.model.move.GroundItemRouteAction
import org.alter.game.model.move.stopMovement
import java.lang.ref.WeakReference

class OpObjTHandler : MessageHandler<OpObjT> {
    override fun consume(
        client: Client,
        message: OpObjT,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        val slot = message.selectedSub
        val sobj = message.selectedObj
        val tile = Tile(message.x, message.z, actor.tile.height)
        if (!tile.viewableFrom(actor.tile, Player.TILE_VIEW_DISTANCE) &&
            !tile.viewableFrom(client.tile, Player.TILE_VIEW_DISTANCE)) {
            return
        }
        val chunk = client.world.chunks.getOrCreate(tile)
        val groundItem =
            chunk.getEntities<GroundItem>(tile, EntityType.GROUND_ITEM).firstOrNull {
                it.item == message.id && (it.canBeViewedBy(actor) || it.canBeViewedBy(client))
            } ?: return

        if (message.selectedInterfaceId == 149) {
            if (slot !in 0 until actor.inventory.capacity || !actor.lock.canItemInteract()) return
            val invItem = actor.inventory[slot] ?: return
            if (invItem.id != sobj) return
            actor.attr[INTERACTING_ITEM] = WeakReference(invItem)
            actor.attr[INTERACTING_ITEM_SLOT] = slot
        }

        log(
            client,
            "Item on ground item: item=%d, slot=%d, ground=%d, x=%d, y=%d",
            sobj,
            slot,
            message.id,
            message.x,
            message.z,
        )
        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.stopMovement()
        actor.interruptQueues()
        actor.resetInteractions()
        actor.attr[INTERACTING_OPT_ATTR] = GroundItemRouteAction.ITEM_ON_GROUND_ITEM_OPTION
        actor.attr[INTERACTING_GROUNDITEM_ATTR] = WeakReference(groundItem)
        actor.executePlugin(GroundItemRouteAction.walkPlugin)
    }
}
