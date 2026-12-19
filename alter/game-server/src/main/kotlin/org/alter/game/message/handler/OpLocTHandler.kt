package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.locs.OpLocT
import org.alter.game.model.move.ObjectPathAction
import org.alter.game.message.MessageHandler
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.attr.INTERACTING_ITEM
import org.alter.game.model.attr.INTERACTING_ITEM_SLOT
import org.alter.game.model.attr.INTERACTING_OBJ_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GameObject
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.stopMovement
import org.alter.game.model.priv.Privilege
import java.lang.ref.WeakReference

class OpLocTHandler : MessageHandler<OpLocT> {
    override fun consume(
        client: Client,
        message: OpLocT,
    ) {
        if(client.world.colonyMode && (client.world.isColonyFrozen ||
            message.id in org.alter.game.model.region.Chunk.houseFamily))return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        val slot = message.selectedSub
        val sobj = message.selectedObj
        val sloc = message.id

        if (slot < 0 || slot >= actor.inventory.capacity) {
            return
        }

        if (!actor.lock.canItemInteract()) {
            return
        }

        val item = actor.inventory[slot] ?: return

        if (item.id != sobj) {
            return
        }

        // If the player can't move, do nothing
        if (!actor.lock.canMove()) {
            return
        }

        // If the tile is too far away, do nothing
        val tile = Tile(message.x, message.z, actor.tile.height)
        if (!tile.viewableFrom(actor.tile, Player.TILE_VIEW_DISTANCE) &&
            !tile.viewableFrom(client.tile, Player.TILE_VIEW_DISTANCE)) {
            return
        }

        // Get the region chunk that the object would belong to.
        val chunk = client.world.chunks.getOrCreate(tile)
        val obj =
            chunk.getEntities<GameObject>(tile, EntityType.STATIC_OBJECT, EntityType.DYNAMIC_OBJECT).firstOrNull {
                it.id == message.id
            } ?: return

        if (message.controlKey && client.world.privileges.isEligible(client.privilege, Privilege.ADMIN_POWER)) {
            val def = obj.getDef()
            actor.moveTo(
                client.world.findRandomTileAround(obj.tile, radius = 1, centreWidth = def.sizeX, centreLength = def.sizeY) ?: obj.tile,
            )
        }

        log(client, "Item on object: item=%d, slot=%d, obj=%d, x=%d, y=%d", sobj, slot, sloc, message.x, message.z)

        actor.stopMovement()
        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.interruptQueues()
        actor.resetInteractions()

        actor.attr[INTERACTING_ITEM] = WeakReference(item)
        actor.attr[INTERACTING_ITEM_SLOT] = slot
        actor.attr[INTERACTING_OBJ_ATTR] = WeakReference(obj)

        actor.executePlugin(ObjectPathAction.itemOnObjectPlugin)
    }
}
