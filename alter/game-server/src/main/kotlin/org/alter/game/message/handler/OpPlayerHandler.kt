package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.players.OpPlayer
import org.alter.game.model.move.PawnPathAction
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.attr.INTERACTING_PLAYER_ATTR
import org.alter.game.model.entity.Client
import java.lang.ref.WeakReference

/**
 * @author Triston Plummer ("Dread")
 */
class OpPlayerHandler : MessageHandler<OpPlayer> {
    override fun consume(
        client: Client,
        message: OpPlayer,
    ) {
        val index = message.index
        // The interaction option id.
        val option = message.op
        // The index of the option in the player's option array.
        val optionIndex = option - 1

        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client

        if (!actor.lock.canPlayerInteract()) {
            return
        }

        val other = client.world.players[index] ?: return

        if (client.options[optionIndex] == null || other == actor || other == client) {
            return
        }

        log(client, "Player option: name=%s, opt=%d", other.username, option)

        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.interruptQueues()
        actor.resetInteractions()

        actor.attr[INTERACTING_PLAYER_ATTR] = WeakReference(other)
        actor.attr[INTERACTING_OPT_ATTR] = option
        actor.executePlugin(PawnPathAction.walkPlugin)
    }
}
