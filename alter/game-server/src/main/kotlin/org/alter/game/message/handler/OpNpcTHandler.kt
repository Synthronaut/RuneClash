package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.npcs.OpNpcT
import org.alter.game.message.MessageHandler
import org.alter.game.model.attr.*
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Entity
import java.lang.ref.WeakReference

@Suppress("UNREACHABLE_CODE")
class OpNpcTHandler : MessageHandler<OpNpcT> {
    override fun consume(
        client: Client,
        message: OpNpcT,
    ) {
        if (client.world.colonyMode && client.world.isColonyFrozen) return
        val npc = client.world.npcs[message.index] ?: return
        val actor = if (client.world.colonyMode) client.controlledSurvivor ?: return else client
        val parent = message.selectedInterfaceId
        val child = message.selectedComponentId

        if (!actor.lock.canNpcInteract()) {
            return
        }

        client.closeInterfaceModal()
        if (actor !== client) {
            actor.closeInterfaceModal()
            client.world.colonyPlayerAct?.invoke(actor)
        }
        actor.interruptQueues()
        actor.resetInteractions()
        val verify = message.selectedObj
        actor.attr[INTERACTING_NPC_ATTR] = WeakReference(npc)
        actor.attr[INTERACTING_COMPONENT_PARENT] = parent
        actor.attr[INTERACTING_COMPONENT_CHILD] = child

        /**
         * Switch case between interface ids.
         * On item use npc does not imediatly turn to player.
         *
         */
        if (child == 0) {
            if (client.world.plugins.executeItemOnNpc(actor, npc.id, verify)
                || client.world.plugins.executeItemOnNpc(actor, verify)) {
                return
            }
            if (client.world.devContext.debugItemActions) {
                actor.writeMessage("Unhandled item on npc [ $verify on ${npc.id}] ] ")
            }
        } else {
            if (!client.world.plugins.executeSpellOnNpc(actor, parent, child)) {
                actor.writeMessage(Entity.NOTHING_INTERESTING_HAPPENS)
                if (client.world.devContext.debugMagicSpells) {
                    actor.writeMessage("Unhandled magic spell: [$parent, $child] out here")
                }
            }
        }
    }
}
