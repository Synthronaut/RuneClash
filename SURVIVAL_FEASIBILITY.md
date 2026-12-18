# RuneClash | Should the next game be a survival settlement?

Feasibility review, 18 December 2026 · Current Alter 228.2 project · Design and research only

**Yes to a solo survival experiment. Keep the MOBA playable while you test it.** One human directs an entire colony of recruitable, mortal adventurers. Anyone can be selected. Anywhere in the world can become home. The first test is whether you can split the group, build freely, and rescue a wounded scout while life continues back home.

The single most useful playtest question is **“Where would you settle next time, and why?”** If the answer is always “where enemies can't reach me” or “whichever place has the bank”, fix that before expanding the map.

**Rights affect the product decision today.** [Jagex Fan Content Policy §§4.1.6 and 6.1.3](https://legal.jagex.com/docs/policies/fan-content-policy) excludes games using Jagex property and private servers from the general fan permission, with a limited exception for official program modifications. No separate permission was established in this review. Free or local play is not a basis to assume permission. For an independent release, plan original geography, assets, names, client and appropriately licensed technology, or obtain explicit permission covering the intended use. The technical findings below concern the supplied project. The same design test works on an original little river valley. The estimates exclude producing a standalone client, world and art set.

## The game to test first

Imagine settling inside an abandoned mill. Four survivors start clearing it. You drag a wall across the yard, put beds upstairs and queue a stove beside the old hearth. Two survivors leave to get iron. At the mine one is wounded. Their partner can carry them or the ore. Meanwhile, the two at home need that iron to reinforce the door before nightfall.

You pause, jump to the mine, abandon the ore, and order a rescue. Back at the mill you repurpose timber from the half-built bedroom to barricade the door. Everyone might survive, but the next morning you still need iron. **That sequence is the product test.** The upstairs bed is a later technical milestone. The rescue and interrupted construction belong in the first prototype.

## What RimWorld contributes

[RimWorld describes itself as a story generator](https://rimworldgame.com/index.php?lang=en). The useful idea is that an event changes the biographies and capabilities of particular people. The loss of the only medic matters next week, long after the combat ends.

| Reference system | Proposed design |
|---|---|
| [Work priorities](https://rimworldwiki.com/wiki/Work) and [direct prioritization](https://rimworldwiki.com/wiki/Prioritize) | Select portraits or drag over a group. Right-click for a direct order. Otherwise survivors work from priorities, allowed areas and stock targets. Draft for tactical control, release to resume normal work. Pause to issue orders. |
| [Caravans](https://rimworldwiki.com/wiki/Caravan) | Show the route, food margin, danger, cargo capacity and who stays behind. Simulate actual travel. An injury can force a party to dump equipment, camp or send for rescue. The player can take control at the incident. |
| [Recruitment through interaction](https://rimworldwiki.com/wiki/Prisoner) | Prefer rescues, refugees, hired specialists and travelers with conditions for joining. Show skills, traits, needs and expected food costs. A new mouth to feed is also a person who can stand watch. |
| [AI storyteller](https://rimworldgame.com/index.php?lang=en) | Track recent losses and recovery time. Alternate raids with opportunities, storms and quieter periods. Offer an endless high-pressure setting without forcing it on every colony. |

**One human, no indispensable avatar.** Start with three or four adventurers. Every one has a name, appearance, pack, gear, skills, wounds, preferences and history. The founder can die and play continues. Downed survivors can be stabilized, carried, treated or lost permanently. Death releases job reservations, leaves recoverable equipment, records a memorial and removes the person's labor. A rescue opportunity should precede most early deaths. Defeat comes when nobody can carry on, even if the base is intact. Losing the settlement alone permits migration.

**Use Old School skills to create dependence.** A miner with high Smithing is valuable at the ore vein and at the furnace. Sending both skilled healers is risky even if it makes the expedition safer. Let a novice learn while assisting. Use equipment and combat stances per survivor, with optional automatic eating, prayer rules and retreat thresholds. Four simultaneous fights should not demand four sets of precise inventory clicks.

## What makes the reference game work

[Stranded: Alien Dawn's feature description](https://store.steampowered.com/app/1324130/Stranded_Alien_Dawn?l=english) connects survival needs, research, relationships, weather, construction and automated defenses. The important design feature is how often two problems need the same person or supply. A bigger swarm alone doesn't reproduce that.

| System | What the player decides in Stranded | What to borrow for RuneClash |
|---|---|---|
| Labor | Skills, interests, task priorities and schedules determine who gets work done. Drafting workers for a fight pulls them off productive work. [Survivor and activities guide](https://lars-bodin.dk/?page_id=4750) | Give each survivor work preferences and direct orders. Calling the haulers inside stops deliveries. Show the job they dropped. |
| Discovery | Observing a distant plant can unlock a crop needed for winter or medicine. Time spent traveling delays something else. [Early observation choices](https://lars-bodin.dk/?page_id=4750) | Discover a useful recipe on an expedition, then produce it at home. A skill level makes it cheaper or faster. Avoid making the player grind twice to unlock one item. |
| Storage and infrastructure | Perishables and powered refrigeration link food security to construction and maintenance. [Technology reference](https://stranded-alien-dawn.fandom.com/wiki/Technology) | Fish is plentiful near a river. Smoking it costs the same fuel as heating the shelter. Start with one spoilage deadline per batch and show the expected loss. |
| Geography | Saltu combines abundant life with faster decay, illness and crop blight. [Developer journal](https://store.steampowered.com/news/posts/?enddate=1687785268&feed=steam_community_announcements) and [Jungle Update](https://store.steampowered.com/news/app/1324130/view/3669919470496311964) | Give each region an advantage, a predictable hazard and two ways to prepare. Make the best location depend on your plan. |
| Defense | Perimeters and turrets conserve labor. Flying enemies challenge ground funnels. Attack pressure varies with scenario settings and progress. [Player experiences](https://steamcommunity.com/app/1324130/discussions/0/3825289117351676833/) and [community difficulty notes](https://stranded-alien-dawn.fandom.com/wiki/Difficulty) | Telegraph the approach and enemy type. Give walls lasting value. Occasionally threaten an exposed asset with ranged fire or a thief. Avoid secretly scaling every attack to cancel each upgrade. |
| Purpose | Crash Landing is about evacuation, Trading Outpost about buying the planet and Military Outpost about establishing and protecting a relay. [Scenario comparison](https://stranded-alien-dawn.fandom.com/wiki/Scenarios) and [relay discussion](https://steamcommunity.com/app/1324130/discussions/0/3825288583731001150/) | Use one settlement simulation for different goals. Start with restoring a signal beacon. After victory, let the player keep the settlement and face endless raids. |

Military Outpost is the closest fit to the existing code. Crash Landing offers the better model for why a player might care about a place. Evacuating a skilled survivor costs the colony productive capacity. An equivalent choice here could be putting your only carpenter on a rescue wagon for the final journey, leaving you to fix the gate yourself.

## The Old School overlap

These are reference mechanics, not claims that Alter implements every activity.

| Old School precedent | Design implication |
|---|---|
| [Construction hotspots](https://oldschool.runescape.wiki/w/Hotspot) | Predefined furniture slots fit conversions of existing interiors. Outdoor building still needs its own placement rules. Show a ghost, costs and the reason a tile is invalid. |
| [Pest Control](https://oldschool.runescape.wiki/w/Pest_Control/Strategies) | Fighting, defending a vulnerable target and repairing gates can coexist. In solo play, repairs need to buy more time than they cost. |
| [Wintertodt](https://oldschool.runescape.wiki/w/Wintertodt) and [strategies](https://oldschool.runescape.wiki/w/Wintertodt/Strategies) | Warmth, broken braziers and downed pyromancers make skilling actions matter under pressure. Let chopping fuel or fixing shelter avert a loss mid-raid. |
| [Moons of Peril camps](https://oldschool.runescape.wiki/w/Moons_of_Peril/Strategies) | Local food and potion preparation gives noncombat skills immediate value. Limit distant bank access or every settlement has identical logistics. |
| [Managing Miscellania](https://oldschool.runescape.wiki/w/Money_making_guide/Managing_Miscellania) | Assigning labor to resource categories is a viable intermediate step before fully simulated villagers. Make delivery time and upkeep visible. |
| [Desert heat](https://oldschool.runescape.wiki/w/Desert_heat) | Water carried in a pack competes with loot. A cistern, shade or travel at cooler hours could change the economics of a desert base. |
| [Fortis Colosseum](https://oldschool.runescape.wiki/w/Fortis_Colosseum) | Offer optional danger for better rewards. A player could light the beacon early to attract a merchant and a harder attack. |

The friction worth preserving is a trip home with a full pack as the warning sounds. The friction worth removing is repeatedly clicking a tree after you've already established a functioning lumber camp. Let skills progress from doing a job to improving a process to teaching a helper. Keep the player useful at every stage.

## What is actually in this workspace

[Active project note](AI_MUST_READ.md) supersedes the older Godot handoff. [Current guide](CASTLE_WARS.md) describes a local Alter server, a custom revision 228.2 RuneLite setup and one guest at a time. The following source paths are relative to [the RuneClash plugin folder](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash) or [the server folder](alter/game-server/src/main/kotlin/org/alter/game).

| Evidence | Reuse | Change needed |
|---|---|---|
| Invasion.kt and Siege.kt, especially raids, setup and advance | Queued waves, boss milestones, projectiles, protection prayers, core health and 48 active attackers | Routes alternate between two prepared lanes. A stalled marcher takes lethal damage after the counter exceeds 12. A wall can therefore become a free kill. Replace this behavior for survival. |
| Fort.kt, Estate.kt, Construction.kt and Dismantle.kt | Defense effects, materials, timers, upgrades, repair and recycling patterns | Give each placed object its own ID, footprint, orientation, owner, HP and work state. Separate effects from fixed plots. |
| Arena.kt, especially home, sideOf, plot and transfer | Team stores, death drops and journal patterns | Home depends on courtyard geometry and some ownership uses x ≥ 2400. Replace both with a claim and local storage. |
| CastleFieldPlugin.kt around lines 547–555 | Lighting logs already creates a temporary dynamic object at the player's tile | Checking for one type of object is insufficient for permanent placement. Check full footprints and adjacent use tiles. |
| model/World.kt lines 415–436 and model/region/Chunk.kt | Object insertion and removal update the scene and collision | Spawning over an object of the same type on a tile removes it. Protect original objects. Test overlapping collision and restoration after dismantling. |
| Practice.kt, RuneClashMobaPlugin.kt and Pace.kt | Simulated combatants, starting kits and accelerated progression | Combat bots aren't workers. Replace team selection with one background choice and a common survival toolkit. |
| model/ArenaBounds.kt, model/move/PawnMoveExt.kt and plugin/PluginRepository.kt | Existing movement validation and controlled population | Movement is arena-limited and plane zero only. Standard entity spawning is skipped in arena mode. A loaded map does not supply working settlements, NPCs or quest logic. |
| saving/PlayerSaving.kt, [Draft.java](rsprox/Draft.java) and [TacticalMap.java](rsprox/local/TacticalMap.java) | Local launch, journal and map UI patterns | Both draft and guest validation assume modes 0–3. Tactical map sites are hard-coded. Guest play is disposable. Add separate campaign save/load and a local map view. |

The [December 15 audit](MECHANICS_AUDIT.md) recorded three solo waves in 700 ticks. A separate stress start scheduled 1,006 attackers, peaked at 48 and lost the core before all deployed. Its reported server tick timings describe old fixed routes. They cannot predict runtime with changing walls. I inspected source and ran a separate map survey, without rerunning those simulations or playing the game.

**The economy currently rewards fighting so well that it could erase survival.** Every cleared raid supplies four each of logs, iron ore and trout, subject to capacity. The basic goblin reward list also contains all three. The first raid starts after 90 seconds and ordinary downtime is 27 seconds. At that pace a trip away is hard to justify. Replace guaranteed staples with occasional salvage, make the first pantry finite and start the first attack clock after claiming a site. Review free larder food, spring supplies, home recall, death recovery and automatic repairs together.

## Can the whole map work?

**Broad terrain coverage is real. Universal building support is unproven.** I used temporary copies of the original and castle-cache-v8 stores with the bundled Java cache library and Alter's [RegionLoader](alter/plugins/filestore/src/main/kotlin/dev/openrune/cache/filestore/RegionLoader.kt). Across the 256 × 256 possible region indices, 2,365 original terrain records decoded, 2,250 had corresponding location data and 1,632 yielded at least one object placement. The parser returned 4,218,173 placements across all planes. Comparing terrain and location bytes for those original terrain regions found 98 changed in the arena version. These totals include interiors, underground and special areas. They are neither a count of playable regions nor evidence of parity with live Old School.

### A small test of how much room there is

For each original 64 × 64 sample, exclude tiles with the ground blocked bit, a plane-one bridge flag or any ground-level object origin. Slide a square over all positions fully inside the region. Count overlapping windows separately. The test ignores object extent, directional walls, slope, path access, doors, scripts and region seams. It rejects harmless decoration too. Results are a diagnostic of footprint sensitivity, not a list of approved sites.

| Region X,Y | Object placements, all planes | 3×3 candidates | 5×5 candidates |
|---|---:|---:|---:|
| 50,50 · Lumbridge Castle area | 4,728 | 88 | 0 |
| 50,51 · immediately north | 2,338 | 221 | 26 |
| 49,50 · immediately west | 2,517 | 177 | 4 |
| 49,51 · northwest | 2,994 | 149 | 3 |
| 48,50 · Draynor area | 2,560 | 124 | 7 |
| 50,53 · central Varrock | 7,087 | 12 | 0 |

**Make the hearth one tile.** Players can place a blueprint before establishing a home. A hearth provides services to nearby tiles without defining a build boundary. Use small pieces placed independently, with a walkable interaction tile. Make a compact home in town viable and give open ground an advantage for gardens and defensive depth.

### Three levels of building freedom

1. **Build without plots.** Let a player draw a fence, place furniture or start a second camp anywhere a survivor can physically do the work. Protect essential transitions. Explain steep terrain, occupied tiles and clearance problems. If an island has no land approach, plan sea threats or supply problems. Never reject a home just because the raid planner cannot reach it.
2. **Occupy a building.** Begin with one surveyed cottage. Define its sheltered tiles, usable stove, exits and a repairable doorway by hand. Keep original walls intact. Attach upgrades and damage to the save. Never assume every rendered roof defines a safe room. A walled castle with an invulnerable door and free bank would dominate every field.
3. **Expand by region.** Separate “can visit”, “can settle” and “can occupy this building”. Validate ordinary surface tiles automatically, then curate unusual buildings, transport, islands and dungeons. Defer arbitrary wall removal, roofs, new floors and terrain editing. These are much larger rendering and navigation projects.

Keep the world static underneath a per-save list of changes. Simulate occupied sites concurrently and record distant production in campaign ticks. Pause the campaign when closed. Leaving the camera elsewhere must never stop a raid.

### Technical proof before content production

- **Placement** — Use a preview that follows the selected tile. At confirmation, the server checks costs, ownership, full rotated footprint, occupancy, interaction access and escape route again. Reserve materials once. Cancel cleanly on interruption. Test building at a region seam and dismantling beside a natural wall.
- **Raids** — Pick an outer approach connected to the home before considering player barriers. Treat natural cliffs as impassable. Compare walking around a fence with time to break it. Route to a reachable adjacent attack tile. Share a reverse cost map among similar attackers, refresh after construction or breach and stagger updates. Check actual step legality, diagonal corners and projectile sight. If a spawn is impossible, choose another approach and log why. Never credit a blocked enemy as a kill.
- **Persistence** — Give each save a stable ID and schema version. Capture player inventory and skills, structures, damage, storage, consumed nodes, projects, event seed, clocks and pending raids together. Start with safe checkpoints between waves, with a backup and atomic file replacement. Rebuild objects before resuming jobs. Test reload after a repair, a harvest and a death. Keep the existing guest workflow isolated.
- **Workers** — Each colonist needs a reserved job, a destination and a return path. Report “no fuel”, “path blocked” or “storage full”. Release reservations on cancellation. Support recurrent orders such as keeping six meals in storage.
- **Performance** — Benchmark 8, 24 and 48 enemies when the gate opens, closes and falls. Record 95th and 99th percentile server time, longest stall, failed routes and unexplained despawns. Compare against the old mode on the same hardware. Keep the 600 ms movement rhythm. Don't promise a thousand simultaneous enemies.



## The biggest architectural decision

Today you directly control one player. [Practice.kt](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/Practice.kt) lines 17–57 already register additional server Players without sockets, assign identities, issue gear and synchronize appearances. This is useful evidence that a survivor can have a body and stats without another human. Each one also allocates protocol state. Measure its cost before assuming dozens of survivors are cheap.

[Client.java](runelite/runelite-api/src/main/java/net/runelite/api/Client.java) exposes a local player and camera controls. [SynchronizationTask.kt](alter/game-server/src/main/kotlin/org/alter/game/task/SynchronizationTask.kt) builds the visible region around a pawn's coordinates. Moving the camera inside a scene does not automatically load a distant mine. Likewise, selecting a portrait does not redirect the native inventory or movement actions. These observations are from source, without a live camera experiment.

| Decision | Recommendation |
|---|---|
| Who owns the campaign? | A persistent colony and a human controller. Survivors have stable IDs independent of login, camera target or transient actor index. |
| What receives input? | Commands name one or more survivor IDs, a target tile or entity, and the action. Validate the order and let each survivor travel and perform it. Display the selected survivor's inventory, including while the camera follows someone else. |
| What happens off camera? | Fully simulate home and endangered parties. Use a route with time, supplies and encounters for uneventful long trips. Materialize the party at its actual position on inspection or danger. Never let changing cameras duplicate inventory, skip distance or cancel an attack. |
| How does time work? | One shared campaign clock. Pause on a critical alert, queue orders and resume both groups together. Keep client networking responsive while paused. Add fast-forward only after timers, movement and combat agree. |
| What gets saved? | Survivor identities, recruitment and deaths, health, gear, assignments, routes, construction reservations, world changes, weather and raids together. A dead founder must remain dead after reload. |

**Decision gate for the client.** Test selecting three people, ordering different actions and switching the view between two distant groups while both continue to work. Kill the original focal character, then save and resume on a different survivor. If this requires fighting the local-player model for every interaction, choose a purpose-built colony client early. Keep reusable simulation concepts and tests. The older Godot build is a reference for controls, not a finished colony engine. A separate client does not settle rights to the underlying world.

## Making “anywhere” a real promise

The acceptance criterion is that players choose the coordinates. No predefined lots, prescribed starter region, compulsory hearth radius or settlement menu limiting the world to hand-picked sites. A remote road can get a cache of supplies. A scout can pitch a camp. A party can abandon its first settlement, cross the map and start again without a new save.

- **Travel** — Build a region connectivity graph with local paths and explicit links for stairs, doors, ships, ladders and other transitions. Test reachability in both directions. An apparently complete map can still have unreachable islands or rooms. Make formerly quest-dependent passages obey explicit campaign rules.
- **Construction** — Drag walls and floors, rotate workstations, mark doors, stockpiles, growing areas and sleeping spots. A plan creates jobs for clearing, hauling and assembly. Materials live in physical piles. Unreachable blueprints display a reason. Support cancellation, partial refunds, damage, repair and dismantling.
- **Existing buildings** — Detect enclosed spaces from barriers, openings and floors. Treat shelter, ownership, usable fixtures and destructibility as separate properties. Allow beds and storage in an intact building even before its oven has a working recipe. Test a plain cottage, a multi-floor inn and a castle courtyard. Hand-coded cottages alone cannot fulfill the world-scale goal.
- **Fair limits** — A fence across a pass should work. A coastline can be strategically safe. Do not make every location equally vulnerable by spawning enemies indoors. Let safety cost access to supplies, trade or fertile soil. Boats, bridges, tunneling and new storeys are separate construction capabilities. State clearly which terrain is physically supportable.
- **Coverage** — Track terrain decoded, connected travel, valid build actions, shelter detection and raid behavior separately for each region and plane. Sample wilderness, dense cities, islands, bridges, tunnels and instanced areas. A demonstration in one valley is a test of general rules, never evidence of full coverage.

### Why travel should stay dangerous

Before departure, show estimated travel time, known hazards, remaining meals, expected return load and the jobs left uncovered. Allow turn-back rules such as “return at half food” or “avoid combat”. Factor route, daylight, weather, equipment and scouting into warnings. Avoid an invisible dice roll that kills someone offscreen.

For example, a pair carrying 20 units of ore can lose enough capacity after an injury that a rescuer must choose what to drop. Leave the ore as a marked pile. Allow a third survivor to bring food and medicine. The expedition might still succeed a day late. The consequence at home could be an unfinished gate, a missed harvest or a tired cook taking watch.

| Home | Attraction | Pressure | Responses |
|---|---|---|---|
| River bend | Fishing and a narrow approach | Wet fuel, distant stone | Cover logs, preserve fish, build an outpost |
| Northern coast | Fish and sheltered passes | Cold snaps | Insulation, fuel reserves or warm clothing |
| Desert ruins | Ore and long sight lines | Heat and scarce water | Cisterns, light clothing or night trips |
| Wetlands | Herbs and natural choke points | Blight and spoilage | Dry racks, separated beds or medicine |
| Abandoned town | Roofs, ovens and salvage | Multiple entrances and little farmland | Barricades, patrols or supply runs |

## What I would fund first

These are rough planning estimates for one experienced full-time developer using permitted existing infrastructure and provisional art. They are incremental and highly sensitive to the client decision. They exclude rights clearance, building a replacement client, creating an original world and production polish.

| Stage | Focused effort | Evidence required before expanding |
|---|---:|---|
| Control and camera experiment | 1–3 weeks | Three separately selectable survivors, direct and queued orders, pause, distant view switching, founder death and continued control. Reject the client approach early if it fails. |
| Free construction and jobs | 3–6 weeks | The same code works at arbitrary coordinates on open land, inside an existing structure and across a region boundary. Two workers reserve, haul and build without duplication. A raider reroutes or breaks a wall. |
| A playable colony story | 4–8 weeks | Recruit a fourth survivor, split the party, face cold rain and a raid, rescue or lose someone permanently, relocate and reload. Include a working save and recovery path. |
| World and content expansion | Months or longer | Measure transport gaps, building exceptions, simulation cost and repair effort per sampled region. No defensible whole-world completion date yet. |

The first three stages imply roughly **8–17 developer-weeks** under those assumptions. This is the cost of testing the idea, not finishing a world-scale colony sim. A robust independent game is a multi-year planning possibility for a small team. Re-estimate immediately after the camera experiment.

**Playtest the story, not just the frame rate.** Give five solo testers the same starting group and forecast. Let them choose where to settle. Record whether they split the group, how often they override poor work choices, whether they can explain an injury, and what they sacrifice to get someone home. Ask who they remember and where they would settle next. If everyone turtles in the same building, fix logistics. If they keep losing people while looking elsewhere, fix alerts and pause. If nobody cares who died, improve survivor identity and interdependence before adding more enemies.

**Recommendation** — Preserve the MOBA as a working baseline. Treat the colony game as a separate project direction. Its core is a group of people you can direct anywhere, whose losses change what the community can do tomorrow. Prove that before investing in more combat waves.
