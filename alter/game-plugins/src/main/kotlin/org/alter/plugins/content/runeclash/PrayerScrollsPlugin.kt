package org.alter.plugins.content.runeclash

import org.alter.api.ext.getInteractingItemSlot
import org.alter.api.ext.getVarbit
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.api.ext.setVarbit
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.mechanics.prayer.Prayers

/**
 * Allows survivors to read/consume boss-dropped Prayer Unlock Scrolls to permanently
 * unlock Preserve, Chivalry + Piety, Rigour, and Augury per individual survivor.
 */
class PrayerScrollsPlugin(
    r: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(r, world, server) {

    data class ScrollSpec(
        val itemId: Int,
        val varbit: Int,
        val unlockValue: Int,
        val label: String,
        val requirementHint: String,
    )

    companion object {
        val SCROLLS = listOf(
            ScrollSpec(ColonyBestiaryLoader.SCROLL_PRESERVE, Prayers.PRESERVE_UNLOCK_VARBIT, 1, "Preserve", "Requires 55 Prayer"),
            ScrollSpec(ColonyBestiaryLoader.SCROLL_PIETY, 3909, 8, "Chivalry & Piety", "Requires 60/70 Prayer & 65/70 Defence"),
            ScrollSpec(ColonyBestiaryLoader.SCROLL_RIGOUR, Prayers.RIGOUR_UNLOCK_VARBIT, 1, "Rigour", "Requires 74 Prayer & 70 Defence"),
            ScrollSpec(ColonyBestiaryLoader.SCROLL_AUGURY, Prayers.AUGURY_UNLOCK_VARBIT, 1, "Augury", "Requires 77 Prayer & 70 Defence"),
        )

        fun byItemId(id: Int): ScrollSpec? = SCROLLS.firstOrNull { it.itemId == id }
    }

    init {
        if (java.lang.Boolean.getBoolean("colony")) {
            for (spec in SCROLLS) {
                r.bindItem(spec.itemId, 1) {
                    val actor = player
                    if (actor.getVarbit(spec.varbit) >= spec.unlockValue) {
                        actor.message("<col=ff9d4d>[Alert]</col> ${actor.username} has already unlocked <col=ffd382>${spec.label}</col>.")
                        return@bindItem
                    }
                    val slot = actor.getInteractingItemSlot()
                    if (actor.inventory.remove(item = spec.itemId, amount = 1, beginSlot = slot).hasSucceeded()) {
                        actor.setVarbit(spec.varbit, spec.unlockValue)
                        actor.message("<col=ffe680>[Milestone]</col> <col=ffd382>${actor.username}</col> studied the scroll and permanently unlocked <col=7ce88c>${spec.label}</col>!")
                    }
                }
            }
        }
    }
}
