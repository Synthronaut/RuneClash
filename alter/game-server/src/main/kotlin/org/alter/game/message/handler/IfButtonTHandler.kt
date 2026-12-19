package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.*
import org.alter.game.model.entity.Client
import java.lang.ref.WeakReference

class IfButtonTHandler : MessageHandler<IfButtonT> {
    override fun consume(
        client: Client,
        message: IfButtonT,
    ) {
        val fromInterfaceId = message.selectedInterfaceId
        val fromComponent = message.selectedComponentId
        val fromSlot = message.selectedSub
        val fromItemId = message.selectedObj

        val toInterfaceId = message.targetInterfaceId
        val toComponent = message.targetComponentId
        val toSlot = message.targetSub
        val toItemId = message.targetObj

        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        // Spells originate at a spellbook component, not an inventory slot.
        if (fromInterfaceId == 218) {
            if (toInterfaceId != 149 || toComponent != 0 || toSlot !in 0 until actor.inventory.capacity ||
                !actor.lock.canItemInteract()) return
            val target = actor.inventory[toSlot] ?: return
            if (target.id != toItemId) return
            actor.attr[INTERACTING_ITEM] = WeakReference(target)
            actor.attr[INTERACTING_ITEM_SLOT] = toSlot
            actor.attr[INTERACTING_ITEM_ID] = target.id
            if (!client.world.plugins.executeSpellOnItem(actor, (218 shl 16) or fromComponent, 149 shl 16))
                actor.writeMessage("That spell has no effect on this item.")
            return
        }
        if (actor !== client && (fromInterfaceId != 149 || toInterfaceId != 149)) return
        if (fromSlot !in 0 until actor.inventory.capacity || toSlot !in 0 until actor.inventory.capacity) return
        val fromItem = actor.inventory[fromSlot] ?: return
        val toItem = actor.inventory[toSlot] ?: return

        if (fromItem.id != fromItemId || toItem.id != toItemId) {
            return
        }

        if (!actor.lock.canItemInteract()) {
            return
        }

        log(
            client,
            "ButtonT: from_component=[%d,%d], to_component=[%d,%d], from_item=%d, from_slot=%d, to_item=%d, to_slot=%d",
            fromInterfaceId,
            fromComponent,
            toInterfaceId,
            toComponent,
            fromItem.id,
            fromSlot,
            toItem.id,
            toSlot,
        )

        actor.attr[INTERACTING_ITEM] = WeakReference(fromItem)
        actor.attr[INTERACTING_ITEM_ID] = fromItem.id
        actor.attr[INTERACTING_ITEM_SLOT] = fromSlot

        actor.attr[OTHER_ITEM_ATTR] = WeakReference(toItem)
        actor.attr[OTHER_ITEM_ID_ATTR] = toItem.id
        actor.attr[OTHER_ITEM_SLOT_ATTR] = toSlot

        /**
         * @TODO Add support for (Any) Item on item <-- Example: Banker's note
         */
        var handled = client.world.plugins.executeItemOnItem(actor, fromItem.id, toItem.id)

        /**
         * simple catchall registration to allow customizable fallback
         * for all other [on_item_on_item] interactions for a given [Item]
         * not explicitly registered
         *   Note| should be used with prejudice or for flavour
         */
        if (!handled) {
            handled = client.world.plugins.executeItemOnItem(actor, fromItem.id, -1)
            if (handled && client.world.devContext.debugItemActions) {
                client.writeMessage(
                    "Unhandled item on item: [from_item=${fromItem.id}, to_item=${toItem.id}, from_slot=$fromSlot, to_slot=$toSlot, " +
                        "from_component=[$fromInterfaceId:$fromComponent], to_component=[$toInterfaceId:$toComponent]]",
                )
            }
        }

        if (!handled && client.world.devContext.debugItemActions) {
            client.writeMessage(
                "Unhandled item on item: [from_item=${fromItem.id}, to_item=${toItem.id}, from_slot=$fromSlot, to_slot=$toSlot, " +
                    "from_component=[$fromInterfaceId:$fromComponent], to_component=[$toInterfaceId:$toComponent]]",
            )
        }
    }
}
