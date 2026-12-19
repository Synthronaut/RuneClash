# RuneClash | Survival colony design

## Mandatory instructions for every AI agent

**Follow the user's explicit instructions. Do not reinterpret the goal, invent requirements, or substitute your own approach.** If an instruction is unclear, ask before acting.

1. Before making changes, explain exactly what you propose to do, which files and systems you will touch, what you will run or launch, and how you will verify the result.
2. Wait for the user's explicit approval of that plan. Discussion, enthusiasm, silence, and items in a design document do not authorize implementation.
3. Perform only the approved work. If a blocker requires a different approach, stop, explain the blocker and proposed change, and wait for approval. Do not build a substitute to demonstrate progress.
4. Build on the existing RuneClash infrastructure, Alter server, RuneLite client, and RuneScape world. Keeping the colony project separate does not authorize a replacement engine, custom renderer, standalone imitation, or invented map. Any departure requires explicit approval.
5. Report what actually ran in the native client. Identify offline checks, simulations, and unverified claims separately.

These instructions take precedence over conflicting proposals in earlier project notes.

Direction chosen 18 December 2026. This is the design target, separate from the playable MOBA. See [the engineering assessment](SURVIVAL_FEASIBILITY.md) for evidence, technical risks and rights considerations. The examples, names, balance values and milestones below are proposals to test.

**One player directs a community of mortal adventurers. Start with one founder. Earn every new companion. Choose where to settle, what to master and who to risk when the settlement needs something only a dangerous journey can provide.**

## The Breach

An interdimensional rupture scattered monsters across the world. The old population is gone apart from rare survivors. The buildings remain. Banks have no clerks or global inventory, castles have no garrisons, shops have no automatic restock. An intact vault is valuable because it can physically hold goods behind a strong door. An empty watchtower means nobody is watching the road.

Survivors are the scarcest resource. Death permanently removes the adventurer, their experience and their ability to teach. Equipment can be recovered. A downed rescue window, visible threats and a pause on emergencies give the player a fair chance to prevent most deaths. Losing the last living survivor ends the campaign. Losing the base leaves the option to migrate.

[Campaign systems and client tests](BREACH_SYSTEMS.md) define the current priorities for building, defenses, seasons, regional diaries and progression. The first engineering milestone is client feasibility. The first creative milestone is a settlement whose layout changes how a siege plays out.

[World after the Breach](WORLD_AFTER_THE_BREACH.md) covers the first city art pass, regional climate, medieval defenses, island life and the victory condition. Closing every regional breach permanently wins the campaign.

## Decisions to preserve

- Single-player first. No matchmaking dependency. Leave room for a friend to control a party later.
- The world is continuous and explorable. The desired setting is the original Gielinor geography, using existing terrain and structures where authorized. Retire the MOBA arena from this design. No fixed lanes, plots, symmetrical forts or compulsory match reset.
- Every survivor can attempt to train every skill at any time. Keep ordinary skill requirements on gear, recipes, spells and advanced actions. Classes become backgrounds. No survivor is the indispensable player avatar.
- Keep the texture of Old School combat and skilling. Equipment, attack timing, positioning, protection prayers, runes, ammunition, food, travel and skill milestones matter even when AI carries out the orders.
- Construction is freeform. Distance, knowledge, resources and local conditions determine the difficulty of settlement. Automated defenses are a major investment with supply and maintenance needs.
- People remember what happened. Recruitment, friendships, rivalry, dialogue, wounds and permanent loss change the colony.

## The opening

Start with one founder at a modest refuge. Offer a manual XP budget, editable presets and seeded randomization under identical limits. Show starting levels and highlight affinity skills with a gold border and star. No free kit covering every profession. A lone founder must be able to scavenge or make basic tools, food, fire and shelter without recruiting first.

After recruiting an Angler, a Forester and their new companion find a roofless mill with a working stove. The player draws a short fence, places two bedrolls and queues six cooked portions. An injured traveler mentions a smith trapped across the river. Rain is due. Spend the dry timber on a roof, a defensive position or a rescue crossing. There is no mandatory order.

A recruit should change the next plan. Bringing back the smith opens a way to maintain equipment, but also adds a bed, daily meals and someone the founders may come to care about.

## Earning people through exploration

Landmarks give players a reason to learn the world. The examples are original encounter pitches for the requested setting. Vary who appears, what went wrong and the solution available each campaign. Leave clues at the refuge and along roads. Never make one named recruit essential for progression.

| Possible landmark | Person | What earns their trust | Consequence at home |
|---|---|---|---|
| Lumbridge mill | A miller supporting stranded travelers | Restore production or deliver enough meals to move the group | Improves grain preservation and expects some food to be shared |
| Draynor docks | A cautious fisher | Retrieve a net or escort a relative to safety | Knows productive fishing spots and dislikes solo expeditions |
| Dwarven Mine | A smith with a damaged leg | Brace a passage or carry them out, abandoning some ore | Can teach repairs while recovering, long walks remain difficult |
| Wizards' Tower | A scholar separated from an apprentice | Find the apprentice or bring back evidence of their fate | Helps prepare travel magic and remembers the outcome |
| A remote mountain pass | A veteran guarding a caravan | Relieve the watch and lead the caravan through a storm | Can train a second defender and has a bond with another traveler |

Some survivors join as guests first. Give a clear path to permanent membership. Show the skill sheet and material commitment before accepting. A rejected traveler can remain a contact. Recruitment should never reduce to opening a chest containing an entire person.

## Skills, backgrounds and mastery

Keep the six groups and 24 existing kits in [kits.txt](rsprox/kits.txt) as a source of identities. Rewrite the arena-specific equipment and starting advantages. Two Rangers can have different pasts, skill totals and interests.

| Layer | How it works |
|---|---|
| Background | Determines the starting distribution of XP and a few possessions. An experienced recruit keeps the skills they learned before joining. |
| Affinity | A natural inclination modestly improves learning or enjoyment. A poor match still progresses. |
| Focus | The player chooses a small number of skills for accelerated learning. Changing focus takes practice or mentoring. Learned levels stay. |
| Mastery | A limited set of active advanced techniques defines what this person does exceptionally well. Techniques improve efficiency or tactics. They never lock basic skill access or erase XP. |
| Work priorities | Decide how the survivor spends time today. Independent of long-term focus. A master archer can spend the winter cooking. |

**First balance experiment.** Try two focused skills, two active mastery choices and a modest affinity bonus. Give every skill faster-than-standard progress for equivalent work. For a comparable action worth 100 base XP, try 300 normally, 600 focused and 750 focused with affinity. These are starting ratios. Tune combat, harvesting and artisan work separately by time and materials. A melee specialist should have enough support progression in Attack, Strength, Defence and Hitpoints to remain viable. Test a linked combat focus if two slots unfairly favor a single-skill style.

Use meaningful work and opportunity cost. Learning smithing consumes time at the forge and real metal. Training a replacement takes the mentor off other duties. Award credit for completed work and combat contribution, never idle assignments or a dismantle/rebuild loop that refunds all inputs. Avoid skill decay as the default.

Unlimited time and unrestricted XP eventually allow a generalist to reach every level. Limited active techniques preserve distinct roles even then. If every survivor becomes interchangeable within an ordinary campaign, slow advanced unfocused progress and measure again before imposing caps.

**Example.** A Siege Smith can focus Smithing and Ranged and specialize in recovering ammunition and repairing under fire. A second smith might focus Smithing and Construction and specialize in reinforcing doors and reducing fuel consumption. Both can make a sword when qualified. The decision of whom to send into a dangerous mine still matters.

The existing [Pace.kt](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/Pace.kt) uses a 14,500 XP per credited tick constant with weighting. Keep the familiar level table and replace that match-rate economy for campaigns.

## Autonomous work and the world map

The [survivor control decision](SURVIVOR_CONTROL.md) keeps every survivor independently playable. The long-term goal is one production order that lets available workers organize gathering, processing, hauling and delivery themselves. The 10,000 mithril arrow example defines the intended result and the remaining work.

The [live controls and limits](rsprox/colony/CONTROLS.md) describe the current Survival build. The rest of this section defines the design direction. Patrol is optional. Most independent time should go to production, construction, gathering, defence or an assigned expedition. Never use a fixed radius around home as the rule for where people are allowed to work.

**Start with demand.** Set a colony target such as “keep 100 oak logs in storage.” With 60 stored and 15 already committed for delivery, only 25 remain to assign. Count delivered stock separately from reservations. Release reservations when a worker is reassigned, a path closes or a job fails.

**Let survivors choose.** Check skill level, tools, work priorities, available time, carrying capacity, the resource and the return trip. A qualified woodcutter can claim a reachable grove inside an approved work area. A manual order takes priority. Selecting someone to inspect their pack should leave their current job intact. Make the reason for an idle worker visible, such as “no safe route home” or “needs an axe.”

**Use the native world map for management.** Show the survivor's actual position and the boundary of their intended work area before departure. Selecting either highlights the other, the outbound and return paths, the stockpile, expected yield and last known threats. Allow players to mark allowed areas and exclusions, inspect competing jobs, change priority, recall a worker or assign an escort. Keep the map open when inspecting different people. Following a survivor in the 3D view remains a separate action.

**Safety changes over time.** A marked grove is permission to work there, never a guarantee of safety. Check routes through other zones, darkness, weather and sightings. If a threat cuts off the route, suspend the job, alert the player and retreat to a reachable refuge when possible. Show stale intelligence as uncertain.

**Exploration earns knowledge.** The colony starts with what its survivors have seen. As they travel, add discovered terrain and resources to a shared atlas. Opening the map, scouting with the camera, plotting a route or clicking an unexplored location must never reveal hidden resource positions. A recruit may later bring knowledge of particular places. Record what was learned, from whom and when. Preserve it through deaths and save/load once campaign persistence exists.

Distinguish a remembered place from a live sighting. The site of a boss encounter remains known. A mobile boss, miniboss or raiding party should have a last-seen location and timestamp. Mark other points of interest, including ranges, furnaces, anvils, banks, ruins, shortcuts, docks, unusual trees, ore deposits, fishing grounds and survivor clues. A player who knows the geography can direct a trip into the unknown. A survivor still has to go there.

| Map layer | Decisions it supports |
|---|---|
| People | Find a worker, inspect needs, follow, redirect, recall or assign an escort |
| Resources and workshops | Compare known sites, required level, estimated yield and production chains |
| Threats and territory | Review sightings, excluded areas, breaches, protected routes and reclamation |
| Logistics | Inspect stores, reserved stock, deliveries, outposts and outbound and return routes |
| Conditions | Compare daylight, seasons, exposure and storms along the journey |

**Travel unlock proposal.** Try making the first physical visit to a destination a prerequisite for ordinary destination teleports. For example, walk into Falador before using Falador Teleport. Test whether discovery is shared or personal. A map pin alone never attunes a destination. Retain rune, spell, skill and safety requirements. Home Teleport uses the settlement anchor. This rule awaits the travel milestone.

**Expeditions.** When a high-value resource lies beyond safe solo travel, let the worker report the problem and propose a plan. A runite trip could take a miner, two fighters, a healer, food for the round trip, spare tools, a pack animal and reserved return runes. Preview the cost in time, food, carrying capacity, escorts and lost home defence. Support alternate sites, staging camps, abort conditions, rescue and extraction. Keep remote workers active when the camera is elsewhere.

**Future risk test.** Use two woodcutters with different levels, one axe and two groves. Only the qualified, equipped worker claims the safe grove. Introduce a threat on the route and verify recall, reservation release and the visible shortfall. After safe delivery, the order stops at the requested amount.

## How four adventurers fight under one human

Each character has standing orders, personal safety rules and a short queue. The player can take direct control of anyone, give group commands, pause to issue orders and release them back to their previous assignment. Direct control of one never suspends the others.

### A four-person Bandos trip

This illustrates party behavior for the user's General Graardor example. It is a design exercise, not a verified encounter implementation.

| Assignment | Autonomous behavior | Human decision |
|---|---|---|
| Frontliner | Engage first, maintain a chosen position, use assigned protection and eat at a safe threshold | Choose the engagement tile and whether to continue after supplies run low |
| Ranged attacker | Maintain firing distance, check sight, focus the marked enemy and conserve rare bolts | Choose primary target and ammunition budget |
| Secondary fighter | Intercept a threat to a vulnerable ally when possible and return to the marked target | Decide whether to split damage or focus the boss |
| Magic specialist | Follow a spell list, respect rune reserves, reposition and support a retreat | Commit emergency resources or call the retreat |

These are orders, not MMO threat guarantees or invented healing powers. The enemy can switch targets. A rescue requires an actual available action. AI uses the same movement, equipment, action delays, supplies and vision as a human. It reacts to readable cues and does not inspect future damage rolls.

- **Before leaving** choose food thresholds, allowable potions, prayer policy, preferred targets, retreat route and rune reserve. Warn if gear is close to failure or the return spell is unavailable.
- **During combat** make routine choices automatic. Pause on a downed ally, unavailable exit or exhausted critical resource. Explain decisions in a short log. Avoid repeating the same failed action every tick.
- **When an order conflicts** show what takes precedence. A marked hold position prevents chasing. An emergency retreat overrides normal targeting. A deliberate last stand requires an explicit order. Defer personalities. Never silently violate a hard command.
- **Afterwards** review injuries, food eaten, ammunition lost, gear wear and why a retreat began. Let the player revise the standing rules.

The current [Practice.kt](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/Practice.kt) demonstrates autonomous eating, positioning and prayer choices. The proposed system needs a new decision layer for cooperation, encounter awareness, resource limits, rescue and withdrawal.

## A settlement anywhere people can reach

See [construction, settlement claims and the living world](CONSTRUCTION_SYSTEMS.md) for the decisions and proposed implementation. In Survival the claimed home replaces private housing. Retire the original portal and advertisement network. The long-term goal includes destruction and rebuilding of original architecture. Ordinary doors along routes should open automatically when permitted.

Plan a city with blueprints before supplies exist. Make permanent expansion depend on a visible, expandable boundary and the real difficulty of supplying and defending it. The precise growth rule is open. Keep field work and expedition travel independent of that boundary. Workers fetch materials from physical chests, assemble in stages and carry out repairs. A single automatically sorted view helps the player manage stock. Include beds as furniture and defer compulsory sleep.

Separate three questions. Can we physically get there? Can we put something down? Can we keep people alive there through the next bad week?

Anyone can pitch a basic camp on suitable terrain. Establishing a durable home requires local construction techniques, suitable materials and access. A skilled builder must be present to lead advanced work. Once built, their death does not deactivate the settlement. Others can handle basic upkeep or learn to replace them. Allow alternative solutions, such as hauling expensive prefabricated supports instead of shaping stone onsite.

| Environment | Illustrative Construction milestone | Local problem | Payoff |
|---|---:|---|---|
| Sheltered river valley | 1 | Wet stores and exposed approaches | Water, crops and fish |
| Abandoned town | 15 | Unsafe roofs, multiple entrances and salvage work | Existing rooms, wells and ovens |
| Marsh | 30 | Raised floors, rot, disease | Rare herbs and defensible passages |
| Mountain | 45 | Insulation, fuel and hauling | Ore and narrow passes |
| Desert | 55 | Cisterns, shade and water loss | Minerals and long sight lines |

Treat these as example requirements for improvements, never a global permission check on coordinates. An intact mountain lodge might be easier to occupy than building a brand-new valley fort. Allow building outside the home, along roads and at expedition camps. Reuse roofs, doors, enclosures and fixtures where they work. Track repairs and alterations in the campaign save.

## Survival and the economy

**Progress means reducing dependence on dangerous journeys.** A camp cooks over fires and scavenges tools. Survivors may have to cross a ruined town to use a surviving furnace, anvil, range or spinning wheel. Building a working kitchen, well, forge, loom or sawmill inside the settlement removes a specific vulnerability. A city can support specialist districts, farms, magical workshops, maintained defences, supply convoys and protected satellite settlements. Keep rare mineral deposits geographically valuable throughout the campaign.

**Physical storage.** Keep ordinary RuneScape inventories. Start with local chests and stockpiles, then warehouses, outpost caches, pack animals and carts. Consider expensive magical freight late in progression. The settlement ledger shows quantities by location, what is reserved and what is moving. Production consumes materials where the work happens. A smith in Lumbridge cannot spend ore still on a miner in the Wilderness. A transfer must conserve items through death, dropped packs, cancelled orders and blocked routes.

| Sample ledger | Home | Mining camp | Being hauled | Total |
|---|---:|---:|---:|---:|
| Coal | 42 | 96 | 28 | 166 |
| Iron ore | 18 | 34 | 0 | 52 |
| Runite ore | 2 | 4 | 0 | 6 |

**Banks after the Breach.** Ordinary banking services and the universal bank economy have collapsed. Tell different stories through burnt branches, looted tills, barricaded vaults and sealed strongrooms. Thieving could open a vault containing gold bars, sapphires, rubies, diamonds, rare onyx or jewellery for crafting. Match scarcity to locks, hazards and local history. Reclaiming banks or reconnecting their magical network is explicitly deferred.

**Balance for a few survivors.** A dangerous trip should yield enough for a useful upgrade. Award meaningful XP for real work, including processing and construction, and tune XP independently from material output. Test these recipe costs as examples only.

| Project | Trial ingredients |
|---|---|
| Chair / bed | 1 log / 3 logs and 2 cloth |
| Wall / door / workbench | 2 logs / 3 logs and 1 iron bar / 4 logs |
| Range / furnace | 8 stone and 3 iron bars / 16 stone and 4 iron bars |
| Ballista / reinforced gate | 12 hardwood logs and 6 steel bars / 15 hardwood logs and 10 steel bars |
| Magical defence tower | 12 magic logs, 6 runite bars and runes |

**Supporting skills drive survival.** Farming provides food, fibre, herbs, orchards and managed woodland. A yew seed can replace many hazardous trips after a skilled grower prepares suitable land, waters the sapling and protects it through a long growing season. Allow suitable plots outside conventional farming patches. Try climate-controlled greenhouses, magic groves, sustainable harvesting and regrowth. Fire, pests, storms, disease and raids can destroy years of investment.

Construction brings infrastructure home. Agility opens shortcuts and improves evacuation options. Herblore turns cultivated or scavenged ingredients into remedies and expedition supplies. Runecrafting supports travel, wards and defence. Slayer enables informed preparation for dangerous creatures and resource sites. Preserve opportunity costs when one specialist is needed both at home and abroad.

**Implementation order.** Start with shared discovery and surface navigation. Extend the scheduler across skills, then build physical storage and hauling. Expand map management, travel risk and escorted expeditions as those systems become available. Connect existing workstations to recipes, add constructible counterparts and develop agriculture. Map visibility and meaningful travel must survive every milestone.

| Supply | Competing uses | What the player automates |
|---|---|---|
| Timber | Warmth, shelter, charcoal, shafts, palisades | Keep enough dry fuel for two nights before making arrows |
| Food | Daily meals, travel rations, combat healing | Cook to target, preserve surplus, hold back emergency food |
| Iron | Blades, tools, hinges, armor repairs, ballista bolts | Repair priority gear first, then refill defensive magazines |
| Runes | Combat, utility, emergency travel | Reserve a return cast for each eligible traveler |
| Cloth and hides | Winter clothing, bedding, bandages and equipment repair | Replace torn cold-weather gear before departure |

Track personal hunger, exposure, fatigue and wounds separately from room warmth. Rain wets fuel, a breached door loses heat and injured hands slow repairs. Show predicted time until food, warmth and ammunition run out. Give players time to act.

Equipment wears according to use and damage. Show warning states before a tool fails. Allow field patches and more efficient workshop repairs. Use a single maintenance queue with thresholds so the player does not manually repair twenty nearly identical items. Broken precious gear should usually be repairable. Eating a fish applies its nutrition and immediate combat effect once from the same item.

## Raids, travel and emergency returns

Separate resident creatures from organized attacks. Local dangers make journeys risky. A raid has an origin, approach, objective, warning and retreat condition. Some enemies raid stores, others break gates or attack people. A late-game four-Jad siege is an extreme test of defenses and positioning. Escalation should introduce new problems before multiplying enemy count.

Use walls, traps, crewed or automatic ballistas, magical wards and repair stations. A tower needs ammunition, firing lanes and maintenance. A smith on an expedition means slower repairs at home. Defenses must be capable of repelling ordinary attacks while the colony is away.

**Teleportation is a logistical decision.** Home Teleport always targets the designated settlement anchor. Preview the destination when moving home. Preserve the conditions of ordinary spells. Show which party members can return, who has the runes, and whether combat, location or other restrictions prevent casting. Do not assume a personal spell carries the party or a downed friend. Let the player spend reserved runes deliberately. A prepared return plan should be powerful.

## People the player remembers

Keep contextual dialogue from day one. Defer personality traits and the following social simulation until the colony loop works. Later, give each survivor a motive, individual opinions of others and persistent memories linked to events. Change relationships through shared work, rescue, abandonment, mentorship and broken promises. Benefits might include faster paired work, easier teaching or reduced stress on dangerous trips. Keep effects visible and bounded.

| Event | What could be said | What changes |
|---|---|---|
| A miner leaves ore behind to rescue a friend | “You dropped the whole load for me?” | The rescued survivor trusts the miner more. The ore remains at the mine. |
| A smith teaches an apprentice | “Your first hinge still swings. Mine didn't.” | The apprentice learns faster during their next joint repair. |
| A depleted party gets a raid warning | “I've got runes for one trip. Who's staying with him?” | The return panel highlights the injured traveler and missing supplies. |

Use authored dialogue tied to real game state, with repetition limits. A survivor's death leaves a gap in the work roster, relationships and settlement history. Carrying someone home should remain worth considering even when their replacement would have better levels.

## Future Roadmap: Autonomous Travel, Emergency Recall & Memorials

*(Design specification requested December 18, 2026 — pending explicit approval before implementation.)*

### 1. World Map Auto-Run & Smart Long-Distance Travel

- **Map Waypoint Auto-Run:** Allow selecting any destination tile directly on the World Map so the targeted survivor autonomously navigates and runs there as efficiently as possible without micromanagement.
- **Agility Shortcuts & Utility Usage:** Pathfinding and execution should evaluate and traverse **Agility shortcuts** whenever the traveling survivor meets the required Agility level, and automatically bring/use required **traversal items or gear** (e.g., ropes, light sources, axe/slash tools for webs, stamina/energy restores) along the route so multi-region expeditions are genuinely self-directed.

### 2. Base Emergency Recall ("Return Home" Crisis Button)

- **One-Click Settlement Recall:** Provide an emergency recall control for major base crises (raids, boss sieges, breaches).
- **Distance Threshold & Fallback Routing:** Triggering Emergency Recall instructs every survivor farther than **`~150` tiles** from the settlement anchor to immediately return:
  1. **Teleport First:** Automatically spend carried **teleport runes/tablets** or cast **Home Teleport** if unobstructed and eligible (respecting combat/wilderness/location rules).
  2. **Overland Fallback:** Any survivor unable to teleport immediately begins **auto-running home** via the best route (including eligible shortcuts).

### 3. Death Map Markers, Detailed Cause of Death & Tombstone Memorials

- **World Map Death Icons *(Implemented)*:** Whenever a party member dies, their exact death coordinate is persisted and drawn on the World Map as a **tombstone icon** (with a toggleable `Fallen N` legend filter and hover card showing name, day/time, cause, body coordinates, salvage XP, and visit/bones state).
- **Permanent death and optional recovery.** Death permanently removes the survivor. Gear and remains drop at the death location. The player can direct a living survivor to recover any subset, or leave everything. Death alone issues no movement or looting order. Proximity may record a visit but has no effect on memorial eligibility.
- **Named remains (required).** Show `Bones - Rowan` on the ground and in inventories. Keep the fallen survivor's unique identity through pickup, transfer, storage, dropping and reload. Ordinary bones cannot substitute. The current implementation drops ordinary item 526 and associates pickup by tile. That leaves identity unresolved.
- **Tombstone memorials (pending).** At base, consume the matching named remains once when construction succeeds. Persist the memorial and award the builder the recorded affinity XP once. The fallen survivor stays dead. See [acceptance tests](tools/phase0/README.md#permanent-death-and-optional-recovery).

## Unified World, Resource & Progression Persistence

- **Two-Tier Ground Item Cleanup (`GroundItem.persistenceTier`, `ColonyWorldPersistence.kt`):**
  - Untouched monster/world drops (`ColonyLootPlugin`) remain public for **1 in-game Season** (`90,000` ticks = 15 real-time hours).
  - Player-dropped items (`InventoryPlugin`) and fallen survivor gear remain for **1 in-game Year** (`360,000` ticks = 60 real-time hours).
  - Survivor remains are exempt from cleanup until recovered. Tier 3 currently marks the ground drop. A tier alone cannot identify the deceased.
- **1-Year Static World Spawns & Resource Depletion (`ColonyWorldPersistence.kt`, `ColonyGatheringSkillsPlugin.kt`, `ColonyWoodcutting.kt`):**
  - Static OSRS item spawns (`respawnCycles > 0`, such as Lumbridge tools) remain until picked up, then respawn after **1 in-game Year**.
  - Trees (`2–4` logs), Mining veins (`2–3` ore), Fishing spots (`10` catches), and Forageables/Pickables (Flax, Cabbage, Onion, Potato, Wheat, Nettles, Berry bushes, Fruit trees) deplete for **1 full in-game Year** and persist across save/reload (`resources.objects=`, `resources.fishing=`, `static.respawns=`).
  - Any tree, rock, or forageable cleared inside a claimed settlement perimeter or occupied structure tile is **one-and-done** (leaves no blocking stump and never respawns; existing stumps covered by a later claim are also cleared permanently).
- **Scaled Survival Progression (`ColonyRoster.kt`):** Survivors train with `xpRate = 4.0` so small, high-impact gathering yields meaningful levels without multi-thousand-resource MMO grinding.

## First playable test

1. Use a test save with the founder and first recruit. Control either one, queue separate jobs and watch the other continue. Switch between distant views. Pause both timelines together.
2. Pick a site freely, occupy an existing shelter or build outside, and automate food, heat and a single ammunition-fed defense.
3. Earn a third survivor by resolving a landmark encounter. Give two survivors different focuses and show the difference in their work.
4. Split the party. A raid arrives during a resource trip. Test walking back, using reserved runes and trusting the defenses. Make an injury force a rescue decision.
5. Save and reload after permanent loss. Verify that survivors, relationships, placed objects, inventories and the offscreen party remain consistent.
6. Run a separate four-person combat trial against a test encounter. Control only one survivor. The other three must follow orders, use supplies legally and retreat coherently. Record every forced intervention.

The first technical gate is independent control and distant camera switching. The first design gate is whether the player can name who they need to bring home and explain why. Preserve the existing MOBA as a reference until those tests succeed.


