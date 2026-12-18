package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.buttons.If3Button
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.INTERACTING_ITEM_ID
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.attr.INTERACTING_SLOT_ATTR
import org.alter.game.model.entity.Client

/**
 * @author Tom <rspsmods@gmail.com>
 */
class IfButton1Handler : MessageHandler<If3Button> {
    override fun consume(
        client: Client,
        message: If3Button,
    ) {
        val interfaceId = message.interfaceId
        val component = message.componentId
        val option = message.op
        if(client.world.colonyMode){
            if(interfaceId==370 || client.world.planningSettlement)return
            if(interfaceId==218 && component in setOf(7,31,103,104,148) && option!=1)return
            if(interfaceId==149 && message.obj==8013 && option !in setOf(2,7,10))return
        }
        val survivor = client.controlledSurvivor
        val visibleOnClient = client.interfaces.isVisible(interfaceId)
        val visibleOnSurvivor = survivor != null && survivor.interfaces.isVisible(interfaceId)
        if (!visibleOnClient && !visibleOnSurvivor) {
            return
        }
        log(
            client,
            "Click button: component=[%d:%d], option=%d, slot=%d, item=%d",
            interfaceId,
            component,
            option,
            message.sub,
            message.obj,
        )

        // Visibility belongs to the socket. Route survivor-owned panels & orbs
        // to the selected body while keeping gameframe chrome on the observer.
        val actor = when {
            interfaceId == 149 && component == 0 -> client.controlledSurvivor
            interfaceId == 387 && component in 15..25 -> client.controlledSurvivor
            interfaceId == 218 || interfaceId == 201 -> client.controlledSurvivor
            interfaceId == 541 -> client.controlledSurvivor
            interfaceId == 593 -> client.controlledSurvivor
            interfaceId == 77 && component == 4 -> client.controlledSurvivor
            interfaceId == 160 && component == 19 && option == 1 -> client.controlledSurvivor
            interfaceId == 160 && (component == 27 || component == 35) -> client.controlledSurvivor
            interfaceId == 116 && (component == 30 || component == 71) -> client.controlledSurvivor
            visibleOnSurvivor && !visibleOnClient -> survivor
            else -> null
        } ?: client
        if (actor !== client && interfaceId == 149) {
            if (message.sub !in 0 until actor.inventory.capacity ||
                actor.inventory[message.sub]?.id != message.obj) return
        }
        actor.attr[INTERACTING_OPT_ATTR] = option
        actor.attr[INTERACTING_ITEM_ID] = message.obj
        actor.attr[INTERACTING_SLOT_ATTR] = message.sub

        if (client.world.plugins.executeButton(actor, interfaceId, component)) {
            return
        }

        if (client.world.devContext.debugButtons) {
            client.writeMessage(
                "Unhandled button action: [component=[$interfaceId:$component], option=$option, slot=${message.sub}, item=${message.obj}]",
            )
        }
    }
}
