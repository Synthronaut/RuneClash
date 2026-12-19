package org.alter.plugins.content.runeclash

import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item

/**
 * Single-player atomic survivor-to-survivor item handoff and swap.
 *
 * Designed for direct control during combat and hauling:
 *  - Requires local reach (<= [HANDOFF_RANGE] tiles), same floor, and line of sight.
 *  - Preserves exact item IDs, potion doses, and Item attributes.
 *  - Never auto-equips transferred gear and never clears combat or consumption timers.
 *  - Atomic: every failed validation or insertion leaves both inventories unchanged.
 */
object ColonyHandoff {

    const val HANDOFF_RANGE = 2

    sealed class Result {
        data class Success(val message: String) : Result()
        data class Failure(val reason: String) : Result()
    }

    private fun validatePair(from: Player, to: Player): String? {
        if (from === to) return "Cannot hand items to yourself."
        if (from.getCurrentHp() <= 0) return "Cannot hand items while incapacitated."
        if (to.getCurrentHp() <= 0) return "${to.username} is incapacitated."
        if (from.tile.height != to.tile.height) return "${to.username} must be on the same floor."
        if (!from.tile.isWithinRadius(to.tile, HANDOFF_RANGE)) {
            return "Move closer to ${to.username} to hand over items."
        }
        val los = from.world.lineValidator.hasLineOfSight(
            level = from.tile.height,
            srcX = from.tile.x,
            srcZ = from.tile.z,
            destX = to.tile.x,
            destZ = to.tile.z,
        )
        if (!los) return "Something is blocking the handoff to ${to.username}."
        return null
    }

    /**
     * Transfers [amount] (or full stack when null) from [fromSlot] on [from] to [to].
     */
    fun give(from: Player, to: Player, fromSlot: Int, amount: Int? = null): Result {
        validatePair(from, to)?.let { return Result.Failure(it) }
        if (fromSlot !in 0 until from.inventory.capacity) {
            return Result.Failure("Invalid inventory slot.")
        }
        val src = from.inventory[fromSlot] ?: return Result.Failure("No item in that slot.")
        val qty = amount ?: src.amount
        if (qty <= 0 || qty > src.amount) {
            return Result.Failure("Insufficient quantity to hand over.")
        }

        val def = src.getDef()
        val stackable = def.stackable || def.noted

        if (stackable) {
            val existing = to.inventory.getItemCount(src.id)
            if (existing > 0) {
                if (existing.toLong() + qty.toLong() > Int.MAX_VALUE) {
                    return Result.Failure("${to.username} cannot carry more of that item.")
                }
            } else if (to.inventory.freeSlotCount < 1) {
                return Result.Failure("${to.username}'s backpack is full.")
            }
        } else {
            if (qty != 1) return Result.Failure("Cannot split a non-stackable item.")
            if (to.inventory.freeSlotCount < 1) {
                return Result.Failure("${to.username}'s backpack is full.")
            }
        }

        val backup = Item(src)
        val transferred = Item(src, qty)
        val removed = from.inventory.remove(item = src.id, amount = qty, beginSlot = fromSlot)
        if (removed.completed != qty) {
            from.inventory[fromSlot] = backup
            from.inventory.dirty = true
            return Result.Failure("Could not remove item from ${from.username}'s backpack.")
        }

        val addSucceeded = if (!stackable) {
            val freeSlot = to.inventory.nextFreeSlot
            if (freeSlot >= 0) {
                to.inventory[freeSlot] = transferred
                true
            } else {
                false
            }
        } else {
            val tx = to.inventory.add(transferred)
            tx.completed == qty
        }

        if (!addSucceeded) {
            // Roll back sender cleanly if insertion ever fails.
            from.inventory[fromSlot] = backup
            from.inventory.dirty = true
            return Result.Failure("${to.username}'s backpack could not accept the item.")
        }

        from.inventory.dirty = true
        to.inventory.dirty = true
        return Result.Success("Handed ${qty}x ${transferred.getName()} to ${to.username}.")
    }

    /**
     * Atomically swaps the item at [fromSlot] on [from] with the item at [toSlot] on [to].
     * Works safely even when both backpacks are completely full (28/28).
     */
    fun swap(from: Player, fromSlot: Int, to: Player, toSlot: Int): Result {
        validatePair(from, to)?.let { return Result.Failure(it) }
        if (fromSlot !in 0 until from.inventory.capacity || toSlot !in 0 until to.inventory.capacity) {
            return Result.Failure("Invalid inventory slot.")
        }
        val itemA = from.inventory[fromSlot] ?: return Result.Failure("${from.username} has no item in that slot.")
        val itemB = to.inventory[toSlot] ?: return Result.Failure("${to.username} has no item in that slot.")

        val defA = itemA.getDef()
        val stackA = defA.stackable || defA.noted
        val defB = itemB.getDef()
        val stackB = defB.stackable || defB.noted

        // If the destination already holds another stack of the incoming stackable item, verify no overflow.
        val otherSlotAInTo = if (stackA) {
            (0 until to.inventory.capacity).firstOrNull { it != toSlot && to.inventory[it]?.id == itemA.id }
        } else null
        if (otherSlotAInTo != null) {
            val existing = to.inventory[otherSlotAInTo]!!.amount
            if (existing.toLong() + itemA.amount.toLong() > Int.MAX_VALUE) {
                return Result.Failure("${to.username} cannot carry more ${itemA.getName()}.")
            }
        }

        val otherSlotBInFrom = if (stackB) {
            (0 until from.inventory.capacity).firstOrNull { it != fromSlot && from.inventory[it]?.id == itemB.id }
        } else null
        if (otherSlotBInFrom != null) {
            val existing = from.inventory[otherSlotBInFrom]!!.amount
            if (existing.toLong() + itemB.amount.toLong() > Int.MAX_VALUE) {
                return Result.Failure("${from.username} cannot carry more ${itemB.getName()}.")
            }
        }

        val copyA = Item(itemA)
        val copyB = Item(itemB)
        val backupA = Item(itemA)
        val backupB = Item(itemB)

        // Commit swap with full rollback safety.
        from.inventory[fromSlot] = null
        to.inventory[toSlot] = null

        val okB = if (otherSlotBInFrom != null) {
            val existing = from.inventory[otherSlotBInFrom]!!
            from.inventory[otherSlotBInFrom] = Item(existing, existing.amount + copyB.amount)
            true
        } else {
            from.inventory[fromSlot] = copyB
            true
        }
        val okA = if (otherSlotAInTo != null) {
            val existing = to.inventory[otherSlotAInTo]!!
            to.inventory[otherSlotAInTo] = Item(existing, existing.amount + copyA.amount)
            true
        } else {
            to.inventory[toSlot] = copyA
            true
        }

        if (!okA || !okB) {
            from.inventory[fromSlot] = backupA
            to.inventory[toSlot] = backupB
            from.inventory.dirty = true
            to.inventory.dirty = true
            return Result.Failure("Swap failed; both inventories were left unchanged.")
        }

        from.inventory.dirty = true
        to.inventory.dirty = true
        return Result.Success("Swapped ${copyA.getName()} <-> ${copyB.getName()} with ${to.username}.")
    }
}
