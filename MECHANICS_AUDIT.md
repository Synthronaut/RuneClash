# RuneClash playtest report • 15 December 2026

**All seven offline checks passed.** The local server restarted empty on the new build and loaded 286 NPCs. The launcher found the matching local revision 228.2 target. The [player guide](CASTLE_WARS.md) lists the map, boss orders, facilities and controls.

## What changed because of testing

- The first traversal check exposed a safe central shortcut. Placing lookouts on the routes made the next bot game too lethal, with no PvP. Lookouts now do less damage to groups and vanguard escorts. Practice players coordinate their advances. Boss volleys retain full strength against groups.
- The inventory received different option numbers from those some item handlers expected. Corrected action dispatch, checked the clicked slot, blocked stale actions and handled Empty for vials and arena potions. Eating or burying now uses the clicked item even with duplicates.
- A Trapper could start with headgear they could not put back on. They now start in a leather cowl. Elemental staves provide their corresponding rune in the arena. Crossbows now use the correct ammunition table. The Range Tank can forge iron bolts.
- Fresh supplies keep their recall restriction through common field recipes. Both guaranteed boss prizes must be brought home. The drinking, gear, death and crafting paths have separate checks.
- All six ladder pairs share the same horizontal and vertical offset. The tactical maps cover the same area. Underground travel preserves distance.

## What ran

The offline suite loaded the generated game data and used the server's own actions, collision and tick processing. Each simulation ran for 700 ticks in its own disposable world. The counts below describe a single run. Random targeting and movement will vary.

| Check | Observed result |
| --- | --- |
| World and systems | 28,462 connected surface tiles and 15,913 underground. Both forts had 1,099 reachable tiles. All 100 veins accessible, runite guarded. All 12 beacon sites accessible. |
| 5v5 practice | 10 players, 287 PvP actions, 23 deaths, 33 meals, 12 switches and 29 prayer actions. |
| Solo defence | Three waves reached. Peak of six active raiders. |
| Defence with four allies | Five waves reached. Peak of ten active raiders. |
| Wave 119 stress start | 1,006 scheduled enemies, 48 active at peak. The core fell before the full wave deployed. This checks scheduling and load. Survival through 119 waves is untested. |
| Player interactions | All 24 kits on both teams. 420 equipment round trips. Checked elemental rune costs, missing and incompatible ammo, food and potion delay, exact slots, emptying, burying and stale clicks. All six facilities on each team reached level 3. |
| Solo crossings | A player with 90 Hitpoints and 90 Defence ran each course without eating or praying. Death at 136 of 361 steps, 146 of 356 and 98 of 206 on the shortcut. |

All six simulations cleaned up every test player. The slowest observed 95th-percentile server tick across runs was 8.1 ms or less on this machine. This measures server work only.

The world checks also covered death and recovery of drops, equipment protection, full inventories, prayer drain, combat tags, regeneration, recall interruptions, XP thresholds, campfire cooking, fishing, arrows, jewellery, dismantling, bank separation, sight, tower effects, siege victory and match reset. The encounter tests checked 83 monster profiles, 25 boss stage spawns across eight lairs, advancement callbacks, loot tables, the Giant Mole event, and 22 hunting grounds with five species. These tests trigger transitions directly. They do not play through every boss fight.

The cache comparison verified 451 entries. RuneLite readers decoded 164 interface components, 25 active controls, 46 citadel objects and 78 model references. The draft checked saved choices and validation.

## Remaining uncertainty

A rendered RuneLite session is still needed to judge lighting, model placement, animations, map legibility and real mouse interaction. Long-run economy, optimal routes, full matches, party difficulty and high-wave balance still need tuning. Passing these checks does not verify every inherited Alter feature. The bosses use custom arena stats, loot and attack patterns, with simplified mechanics.

## Repeatability

The [offline runner](rsprox/VerifyRuneClash.ps1) stages both builds, checks the cache, runs the draft headlessly and tests the seven worlds. It checks the logs for errors and missing completion markers because Alter can catch a script exception and still exit successfully. It leaves the live game installed. Detailed results are kept locally in `rsprox/audit.log` and `rsprox/sim1.log` through `rsprox/sim6.log`.
