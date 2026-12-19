package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.resumed.ResumePCountDialog
import org.alter.game.message.MessageHandler
import org.alter.game.model.entity.Client

/**
 * @author Tom <rspsmods@gmail.com>
 */
class ResumePCountDialogHandler : MessageHandler<ResumePCountDialog> {
    override fun consume(
        client: Client,
        message: ResumePCountDialog,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        log(client, "Integer input dialog: input=%d", message.count)
        actor.queues.submitReturnValue(Math.max(0, message.count))
    }
}
