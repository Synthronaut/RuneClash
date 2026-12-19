package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.objs.OpObj
import org.alter.game.model.move.GroundItemRouteAction
import org.alter.game.model.move.stopMovement
import org.alter.game.message.MessageHandler
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.attr.CLIENT_KEY_COMBINATION
import org.alter.game.model.attr.INTERACTING_GROUNDITEM_ATTR
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import java.lang.ref.WeakReference

/**
 * @author Tom <rspsmods@gmail.com>
 */
class OpObjHandler : MessageHandler<OpObj> {
    override fun consume(
        client: Client,
        message: OpObj,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        /*
         * If tile is too far away, don't process it.
         */
        val tile = Tile(message.x, message.z, actor.tile.height)
        if (!tile.viewableFrom(actor.tile, Player.TILE_VIEW_DISTANCE) &&
            !tile.viewableFrom(client.tile, Player.TILE_VIEW_DISTANCE)) {
            return
        }
        if (!actor.lock.canGroundItemInteract()) {
            return
        }
        log(
            client,
            "Ground Item action %d: item=%d, x=%d, y=%d, movement=%b",
            message.op,
            message.id,
            message.x,
            message.z,
            message.controlKey,
        )
        /*
         * Get the region chunk that the object would belong to.
         */
        val chunk = client.world.chunks.getOrCreate(tile)
        val item =
            chunk.getEntities<GroundItem>(tile, EntityType.GROUND_ITEM).firstOrNull {
                it.item == message.id && (it.canBeViewedBy(actor) || it.canBeViewedBy(client))
            } ?: run { client.writeMessage("That item is no longer there."); return }
        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.interruptQueues()
        actor.stopMovement()
        actor.resetInteractions()
        actor.attr[CLIENT_KEY_COMBINATION] = if (message.controlKey) 2 else 0
        actor.attr[INTERACTING_OPT_ATTR] = message.op
        actor.attr[INTERACTING_GROUNDITEM_ATTR] = WeakReference(item)
        actor.executePlugin(GroundItemRouteAction.walkPlugin)
    }
}
