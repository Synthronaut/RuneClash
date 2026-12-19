package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.resumed.ResumePStringDialog
import org.alter.game.message.MessageHandler
import org.alter.game.model.entity.Client

/**
 * @author Tom <rspsmods@gmail.com>
 */
class ResumePStringDialogHandler : MessageHandler<ResumePStringDialog> {
    override fun consume(
        client: Client,
        message: ResumePStringDialog,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        log(client, "String input dialog: input=%s", message.string)
        actor.queues.submitReturnValue(message.string)
    }
}
