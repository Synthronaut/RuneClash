package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.locs.OpLoc
import org.alter.game.model.move.ObjectPathAction
import org.alter.game.message.MessageHandler
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.attr.INTERACTING_OBJ_ATTR
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.stopMovement
import org.alter.game.model.priv.Privilege
import java.lang.ref.WeakReference

/**
 * @author Tom <rspsmods@gmail.com>
 */
class OpLocHandler : MessageHandler<OpLoc> {
    override fun consume(
        client: Client,
        message: OpLoc,
    ) {
        if(client.world.colonyMode && (client.world.isColonyFrozen ||
            message.id in org.alter.game.model.region.Chunk.houseFamily))return
        // NOTE: OP3 used to just be Ground Item action 3
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        /*
         * If tile is too far away, don't process it.
         */
        val tile = Tile(message.x, message.z, actor.tile.height)
        if (!tile.viewableFrom(actor.tile, Player.TILE_VIEW_DISTANCE) &&
            !tile.viewableFrom(client.tile, Player.TILE_VIEW_DISTANCE)) {
            return
        }

        /*
         * If player can't move, we don't do anything.
         */
        if (!actor.lock.canMove()) {
            return
        }

        /*
         * Get the region chunk that the object would belong to.
         */
        val chunk = client.world.chunks.getOrCreate(tile)
        val obj =
            chunk.getEntities<GameObject>(tile, EntityType.STATIC_OBJECT, EntityType.DYNAMIC_OBJECT).firstOrNull {
                it.id == message.id
            } ?: return

        log(client, "Object action %d: id=%d, x=%d, y=%d, movement=%b", message.op, message.id, message.x, message.z, message.controlKey)

        actor.stopMovement()
        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.interruptQueues()
        actor.resetInteractions()

        if (message.controlKey && client.world.privileges.isEligible(client.privilege, Privilege.ADMIN_POWER)) {
            val def = obj.getDef()
            actor.moveTo(
                client.world.findRandomTileAround(obj.tile, radius = 1, centreWidth = def.sizeX, centreLength = def.sizeY) ?: obj.tile,
            )
        }

        actor.attr[INTERACTING_OPT_ATTR] = message.op
        actor.attr[INTERACTING_OBJ_ATTR] = WeakReference(obj)
        actor.executePlugin(ObjectPathAction.objectInteractPlugin)
    }
}
