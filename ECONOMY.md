# RuneClash | The cost of coming back

Everything costs items, work or time. There are no coins, treasury, shops, Grand Exchange, player trade window or generic resource tokens. Gold ore and bars are crafting ingredients only. Teammates supply one another through the guild chest and take supplies to the field themselves.

## What survives death

Use the later, single-use parchment proposal for the first test. It supersedes automatic protection for equipped items. That distinction matters in a game where a player can swap several items in a tick.

| What the player carries | Result at death |
| --- | --- |
| All levels and XP | Keep everything |
| Permanent skilling tools such as a hammer, axe, pickaxe, tinderbox or mould | Keep in either slot. Mark the actual tool, so a spare combat item cannot masquerade as one |
| Equipment with a parchment, worn or in the bag | Keep the exact item. Consume its protection once. Drop the recipe ingredients at the death tile |
| Unprotected gear, including starter combat equipment | Drop it, even if worn. Cheap replacements give a reason to keep the smith busy |
| Fresh boss item | Initially unprotected. Use it immediately if eligible, at full risk, or extract it |
| All remaining consumables | Drop food, potion doses, runes, arrows, thrown ammunition and bait, including equipped ammunition and pouch contents |
| Gathered resources, unbound ingredients and spare supplies | Drop them. A skill tool is protected, its fuel and output are not |
| Items at home | Unchanged. A death never spends the chest's reserves |

Show a live **Kept / Dropped / Protection spent** preview in town and on inspection. A change of weapon, clothing, bag or spellbook never changes a binding. Do not allow a protected item to transfer to another player while protected. Store it in an owner-only slot or release its binding for no refund before contributing it to the team.

## Parchment workshop

OSRS [Trouver parchment](https://oldschool.runescape.wiki/w/Trouver_parchment) locks selected untradeables under specific death rules. Here the team builds a workshop in town and uses item-specific materials instead. Parchment is the name of the process. There is no separate currency or universal blank to stockpile.

1. Pin an item's recipe before it drops. Show what is banked, missing or committed. A plan to hunt a whip around minute 30 can create a logging trip and a gem hunt at minute 20.
2. Build the workshop from planks and stone with a hammer. Only the owner's home workshop can apply protection. It must be intact. No field parchments.
3. Choose one eligible item and confirm the cost. Atomically take the ingredients from the chest and bind one charge to that particular item and owner. Reject insufficient resources or a second charge without taking anything.
4. Death removes the binding even in PvE. Put its material payout and ordinary drops into one contested pile. Neither side receives a remote deposit. The killer can loot it, a teammate can recover it or a third player can take it. Test a 100-tick recovery window. Expire abandoned piles. Resolve simultaneous pickup requests once in server order.
5. Respawn with the returned item **unprotected**. Reapply protection, leave it at home, or venture back out at risk. Losing the workshop stops new bindings. Existing bindings remain valid.

| Test item | Full recipe and default payout | Reduced payout to compare |
| --- | --- | --- |
| Shortbow | 1 log + 1 flax | 1 flax |
| Black or white platebody | 1 oak log + 1 iron bar | 1 oak log |
| Abyssal whip | 1 ruby + 2 magic logs | 1 magic log |

Recipes are illustrative RuneClash costs. Faction variants always share a recipe. A cheap item may take less effort to replace than to protect. Test the full payout first. If winning teams start funding their own next set of protections entirely from kills, compare the reduced column. It removes the remaining ingredients from circulation.

## Fighting again

Test eight ticks (4.8 seconds) before spawning in the protected guild chest room. Start with the same delay every time. Measure actual return time before scaling it. Allow immediate browsing while dead, with manual withdrawals after respawn. Preserve the special attack recovery clock. No free food, ammo, tools or automatic replacement kits. The exit ends protection. Players inside cannot attack, heal outside, scout through the walls or block attackers reaching the core.

A 40-step sprint takes 12 seconds. With six seconds to bank and equip, a five-player wipe can give the winners about **22.8 seconds** before the first equally distant defender returns. At the home gate it could be much less. Test a close siege separately. If endlessly returning empty players can stall it, first stop unarmed presence alone from interrupting capture or repairs. Require an effective action.

**Empty kills.** Test a small, shared combat XP reward for the first enemy defeat of a given opponent per team per 200 ticks (two minutes). Split it among active participants. Give it even if the victim has no items. Give no repeat bounty within the window, no kill reward for an environmental death and no extra physical drops. Track empty runs and repeat kills. Look for deliberate feeding before increasing the reward.

## What the accounting test tells us

Run [tools/wipe_test.py](tools/wipe_test.py) with Python 3.10 or later. It checks a paid binding, a blocked field attempt, insufficient materials, switching slots, a second death without renewal, tool retention, ammunition, empty inventories and travel time.

Suppose five players each carry a protected whip, a hammer and four food. All five die. The team keeps all five whips and hammers. The pile contains 20 food, five rubies and ten magic logs under full payout, or 20 food and five magic logs under reduced payout. Renewing all five costs five rubies and ten magic logs either way. Recovering the full pile can therefore finance the next set of bindings. The original cost was paid before death. Never subtract it a second time on death.

These are inventory counts and return-time examples. There is no win-rate prediction. In live tests record which side banks the ingredients, how many players take cheaper gear, time from death to useful action, repeat deaths and whether the team can still contest another objective. Keep foundations cheap to rebuild and alternative resource routes open.
