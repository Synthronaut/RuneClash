package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.misc.user.MoveMinimapClick
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.CLIENT_KEY_COMBINATION
import org.alter.game.model.move.MovementQueue
import org.alter.game.model.entity.Client
import org.alter.game.model.move.walkTo

class ClickMinimapHandler : MessageHandler<MoveMinimapClick> {
    override fun consume(
        client: Client,
        message: MoveMinimapClick,
    ) {
       if (client.world.colonyMode && client.world.planningSettlement) return
       val actor = client.controlledSurvivor ?: client
       log(client, "Click minimap: x=%d, y=%d, type=%d", message.x, message.z, message.keyCombination)
       client.closeInterfaceModal()
       if (actor !== client) {
           actor.closeInterfaceModal()
           client.world.colonyPlayerAct?.invoke(actor)
       }
       actor.interruptQueues()
       actor.resetInteractions()
       actor.attr[CLIENT_KEY_COMBINATION] = message.keyCombination
       actor.walkTo(message.x, message.z, MovementQueue.StepType.NORMAL)
    }
}
