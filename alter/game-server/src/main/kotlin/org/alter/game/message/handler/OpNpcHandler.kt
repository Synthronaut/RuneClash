package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.npcs.OpNpc
import org.alter.game.model.move.PawnPathAction
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.CLIENT_KEY_COMBINATION
import org.alter.game.model.attr.INTERACTING_NPC_ATTR
import org.alter.game.model.attr.INTERACTING_OPT_ATTR
import org.alter.game.model.entity.Client
import java.lang.ref.WeakReference

class OpNpcHandler : MessageHandler<OpNpc> {
    override fun consume(
        client: Client,
        message: OpNpc,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val npc = client.world.npcs[message.index] ?: return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        log(client, "Npc option %d: index=%d, movement=%b, npc=%s", message.op, message.index, message.controlKey, npc)
        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.attr[CLIENT_KEY_COMBINATION] = if (message.controlKey) 2 else 0
        if (message.op == 2 && npc.def.actions.getOrNull(1).equals("Attack", ignoreCase = true)) {
            actor.attack(npc)
        } else {
            actor.attr[INTERACTING_OPT_ATTR] = message.op
            actor.attr[INTERACTING_NPC_ATTR] = WeakReference(npc)
            actor.executePlugin(PawnPathAction.walkPlugin)
        }
    }
}
