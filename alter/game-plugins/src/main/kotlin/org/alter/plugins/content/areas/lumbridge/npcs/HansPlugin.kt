package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.shop.PurchasePolicy
import org.alter.game.model.shop.ShopItem
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.mechanics.shops.CoinCurrency
import org.alter.rscm.RSCM.getRSCM


class HansPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    val dialogOptions: List<String> = listOf(
        "I'm looking for whoever is in charge of this place.",
        "I have come to kill everyone in this castle!",
        "I don't know. I'm lost. Where am I?",
        "Can you tell me how long I've been here?",
        "Nothing.",
    )

    init {
        spawnNpc("npc.hans", 3221, 3219, 0, 0, Direction.EAST)

        onNpcOption("npc.hans", option = "talk-to")
        {
            player.queue { dialog(player) }
        }

        onNpcOption("npc.hans", option = "age")
        {
            player.queue { age(player) }
        }
    }


    suspend fun QueueTask.dialog(player: Player) {
        val npc = player.getInteractingNpc()

        chatNpc(player, "Hello. What are you doing here?")

        when (options(player, *dialogOptions.toTypedArray())) {
            1 -> {
                chatPlayer(player, "I'm looking for whoever is in charge of this place.")
                chatNpc(player, "Who, the Duke? He's in his study, on the first floor.")
            }

            2 -> {
                chatPlayer(player, "I have come to kill everyone in this castle!")
                npc.forceChat("Help! Help!")
            }

            3 -> {
                chatPlayer(player, "I don't know. I'm lost. Where am I?")
                chatNpc(
                    player,
                    "You are in Lumbridge Castle, in the Kingdom of Misthalin. Across the river, the road leads north to Varrock, and to the west lies Draynor Village."
                )
            }

            4 -> age(player)
            5 -> chatPlayer(player, "Nothing.")
        }
    }

    suspend fun QueueTask.age(player: Player) {
        val ticks = world.colonyCampaignTicks?.invoke() ?: 0L
        val totalSeconds = (ticks * 0.6).toLong()
        val days = totalSeconds / 86400L
        val hours = (totalSeconds % 86400L) / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val timeString = if (totalSeconds < 60L) {
            "You've spent less than a minute in this world."
        } else {
            buildString {
                append("You've spent ")
                append("$days ${if (days == 1L) "day" else "days"}, ")
                append("$hours ${if (hours == 1L) "hour" else "hours"}, ")
                append("$minutes ${if (minutes == 1L) "minute" else "minutes"} in this world.")
            }
        }

        chatPlayer(player, "Can you tell me how long I've been here?")
        chatNpc(player, timeString)
    }
}
