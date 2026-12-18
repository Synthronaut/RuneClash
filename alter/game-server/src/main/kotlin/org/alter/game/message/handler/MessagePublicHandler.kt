package org.alter.game.message.handler

import net.rsprot.protocol.game.incoming.messaging.MessagePublic
import org.alter.game.message.MessageHandler
import org.alter.game.model.entity.Client
import org.alter.game.service.log.LoggerService

/**
 * @author Tom <rspsmods@gmail.com>
 */
class MessagePublicHandler : MessageHandler<MessagePublic> {
    override fun consume(
        client: Client,
        message: MessagePublic,
    ) {
        if (org.alter.game.model.ArenaBounds.active) {
            if (client.arenaSide < 0) return
            val channel = if (client.teamChat) "<col=65dfff>[Team]" else "<col=ffc35c>[All]"
            val body = message.message.replace('<','(').replace('>',')').take(150)
            val sender = client.username.replace('<','(').replace('>',')')
            client.world.players.forEach { other ->
                if (other.arenaSide >= 0 && (!client.teamChat || client.arenaSide == other.arenaSide))
                    other.writeMessage("$channel $sender</col>: $body")
            }
            return
        }
        if (message.type == 1 && client.world.colonyCommand?.invoke(client, message.message) == true) return
        if (message.type == 0 && message.message.startsWith("/") && client.world.colonyCommand?.invoke(client, message.message.drop(1)) == true) return
        if (message.type == 0 && client.world.colonyChat?.invoke(client, message.message) == true) return
        client.avatar.extendedInfo.setChat(
            message.colour,
            message.effect,
            client.privilege.icon,
            message.type == 1,
            message.message,
            pattern = message.pattern?.asByteArray(),
        )
        client.world.getService(LoggerService::class.java, searchSubclasses = true)?.logPublicChat(client, message.message)
    }
}
