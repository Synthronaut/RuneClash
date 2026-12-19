# Survivor control and colony orders

## Decision for Phase 0.3

Keep one human session and one persistent server character for each living survivor. The player can take control of any survivor, give several survivors different orders, then watch someone else while those orders run. There is no permanent leader requirement. Losing the founder removes that survivor permanently. It does not end a viable colony or transfer the founder's actions to a successor.

The [roster](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyRoster.kt) already stores independent characters by stable ID. The [party](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyParty.kt) follows one of them. Keep this foundation. A single viewport can show one backpack while multiple characters act on the same world tick.

## What the player controls

The choice of character and the choice of work are separate. The following are proposed behavior and acceptance criteria for later implementation.

| Player action | Expected result |
| --- | --- |
| Select a survivor or pan the camera | Inspect them without cancelling work, changing priorities or assigning an action to the observer. |
| Click a destination, item, opponent or workstation | Give the selected survivor an immediate command. Interrupt only their conflicting task at a safe boundary. Keep their physical cargo accounted for. |
| Queue personal tasks | Carry them out in order. Preserve unfinished steps when switching characters. Show the reason and a retry option for a blocked step. |
| Set work priorities | Set allowed work and preferences per survivor. A disabled job stays disabled even when no one else is qualified. |
| Issue a colony order | Give an outcome, quantity, destination and priority. Available survivors divide the work according to their abilities and current resources. |
| Hold or resume a survivor | Hold stops new automatic assignments. Resume permits work again. Looking away alone never releases a hold. |

Use explicit safety rules for emergencies. Warn before sending someone outside allowed areas or into danger. A shortage of feathers cannot silently authorize combat or spend the settlement's last emergency supplies. A death alone never orders another survivor to recover loot.

### Control during a switch

1. Keep survivor ID, action, target and the original item or slot together. Never resolve a queued action by the current roster row. For a group instruction, create a separate action for each named member.
2. During a switch block ambiguous clicks until selection, camera and inventory agree. Clear stale spell and dialogue state. Refuse a switch with an unresolved drag or open context menu. Explain blocked input to the player.
3. Recheck identity and eligibility before execution. A valid accepted action can finish after focus moves. If the actor dies or the target changes, cancel safely. Never redirect an old click to the newly selected survivor.
4. Keep control of a character independent of camera position. A detached camera grants no extra range. The observer never receives items, experience or damage on behalf of a missing survivor.

The current client uses [sequenced orders and a selection acknowledgement](rsprox/colony/PartyControls.java) plus survivor ID in varp 3999. Native clicks arrive separately. [The pickup handler](alter/game-server/src/main/kotlin/org/alter/game/message/handler/OpObjHandler.kt) chooses the actor at receipt. A delayed native packet that arrives after a switch is a distinct risk from a duplicate order file. Verify both paths before deciding whether the protocol needs an action ID tied to a selection change.

## Phase 0.3 evidence and limits

| Check | Observed outcome |
| --- | --- |
| Server pickup | An empty selection ignored Take. Actor 41 then accepted Take. Focus changed to 73 before completion. Only 41 received the item. Gear and supplies remained separate. |
| Native equal-HP switch | Two characters at 20/20 HP switched both ways with distinct weapons and food in the same slot. With the camera detached, the plugin consumed inventory and world presses before the new selection was acknowledged. |
| Native order and offscreen work | Rowan set a target of one log. While the player controlled Briar near (3211, 3425), Elin chopped in Lumbridge and delivered one log to (3222, 3218). Elin received 100 XP. Replaying the old request left the target at one. |
| Offline replay | A deliberately delayed inventory token held input. Removing ID 2 during a switch to ID 3 cleared pending input and kept ID 3 selected despite a row change. This replay uses the compiled plugin with simulated client state. |

One equal-HP run logged a party status write failure even though the switch checks passed. A standalone Windows stress test of the same replacement pattern recorded 0 failures in 4,000 replacements without a reader. With continuous concurrent reads, two runs recorded 774 and 779 access denials per 1,000 replacements. This identifies a plausible failure mechanism. The in-game log lacks the exception type and the diagnostic deliberately increases contention.

Before widening automation, record the exception type, the last published sequence and the next successful update. Verify that the client recovers after a missed publication and never runs a command twice. A delayed native packet, a live death coinciding with a switch and sustained multi-worker scheduling still require separate tests. The failed movement after Rowan's death remains a distinct open issue.

## One order to make 10,000 mithril arrows

Interpret “make 10,000” as a one-time production order for 10,000 **new** arrows delivered to a chosen store. Existing ingredients reduce work. Finished arrows already in storage do not count toward newly made output. “Keep 10,000 in stock” would be a separate recurring instruction that counts existing stock and replenishes withdrawals.

| Work that can run concurrently | What must arrive before the next step |
| --- | --- |
| Cut suitable trees, haul logs and cut shafts | Shafts at the fletching location |
| Acquire feathers through allowed sources | One feather per shaft for headless arrows |
| Mine mithril and coal, haul ore and fuel to a furnace | One mithril ore and four coal per bar under the current smelting rule |
| Smelt bars and move them to an anvil | Smith the specified arrowtips using a hammer |
| Join feathers to shafts, then attach tips | Deliver finished arrows to the designated store and count each delivery once |

Workers should start as soon as the next batch is possible. A fletcher can use existing shafts and feathers while a miner gathers ore. If coal runs out, the order should name the shortage. Other useful steps can continue within storage and safety limits.

For example, suppose Elin is hauling 20 bars when the player takes direct control of her to fight. Those 20 bars stay in her pack. They cannot simultaneously appear at the anvil or be promised to a second smith. The player can resume the haul, hand them to another survivor or release them from the order. A smith can keep working with previously delivered bars.

The order screen should give the player enough information to intervene without managing every trip. A proposed display might show **4,500 of 10,000 delivered**, **150 in transit**, **60 ready for pickup** and **5,290 still to make**. Selecting the remaining quantity should reveal the next shortage, assigned workers and any blocked route. Cancelling the order should leave all 4,710 produced arrows where they physically are.

### Example from empty stores

For planning only, assume 15 tips per bar, 15 shafts per ordinary log and a final assembly step that accepts a partial batch. These are proposed recipe parameters where the current game lacks the operation.

- 667 ordinary logs yield 10,005 shafts. Reserve 10,000 feathers and use 10,000 shafts.
- 667 mithril ore and 2,668 coal yield 667 bars, producing 10,005 tips.
- Assemble 666 batches of 15 and a last batch of 10. Deliver exactly 10,000 arrows. Keep the five shafts and five tips as reusable stock.

If a recipe requires full batches, show the surplus before accepting the order. Calculate quantities from real recipes and available inputs each time. For example, 300 existing headless arrows remove 300 shafts and 300 feathers from demand while tip demand stays unchanged.

### Rules that keep work reliable

- Subtract usable stock and outstanding commitments before creating more work. Each unit can belong to only one reservation. Respect reserves for other orders and survival needs.
- Assign reachable steps to eligible workers. Check skills, tools, nearby threats, storage space, station availability, travel and return routes. Use priority first, then suitability and travel time. Avoid switching workers every tick.
- Reuse the same server checks for direct and autonomous work. Pay real costs, consume actual materials, grant XP to the worker, and move goods using inventories, handoffs or storage. Do not award progress merely for assigning a job.
- Track requested, in progress, waiting for delivery and delivered quantities separately. On interruption release unused claims. If a worker dies, carried goods remain on the ground under the death rules. Respect the player's choice about recovery.
- Save order IDs, remaining quantities, worker claims, cargo and deliveries. On reload reconcile against real inventory and storage before assigning replacements. Retrying a completed delivery must never award it twice.

## What exists and what needs building

| Evidence in this checkout | Limit |
| --- | --- |
| [Woodcutting](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWoodcutting.kt) has resource targets, priorities, routes, chopping, hauling and a stockpile. | Two specialized plans with targets capped at 999. No general production queue. |
| [Gathering](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyGatheringSkillsPlugin.kt) defines coal and mithril rocks. [Processing](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyProcessingSkillsPlugin.kt) has mithril smelting, shafts and feathering. | Knife use can select a bow instead of shafts based on level. Explicit product choice, feather sourcing, mithril tip production and final assembly need verification or implementation in Survival. The older Castle shortcut from ore to arrows cannot validate that chain. |
| [Handoffs](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyHandoff.kt) and save records provide reusable parts. | There is no demonstrated system for allocating the same supplies across competing orders or resuming this chain after a save. |

### First implementation milestone after the audit

Prove a **30-arrow order** before scaling up. Give two workers enough materials for 15 arrows, with the rest available through approved gathering. Interrupt one worker, switch survivors, save with goods in transit and reload. Require exactly 30 delivered, correct XP and no duplicate work. Repeat with two orders competing for the same bar, a missing hammer, an unreachable furnace and a worker death. Then run at 10,000, measuring tick time and outstanding tasks. A successful small order cannot establish performance at colony scale.
