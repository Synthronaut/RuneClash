# Vision • internal design, contains spoilers

## Emotional contract

A veteran should recognize the street before realizing what happened on it. The world is alive, annihilated and still dangerous. Aim for maximum dread. A sunny street can be worse than a dark dungeon when the wreckage tells you the defenders opened their own gates. Every inhabited place has evidence of a particular catastrophe. Every apparently quiet route can be crossed by something hunting. There are no magically protected starter tiles. Offer readable warnings, escape routes and opportunities to hide. Give the player agency even when weak.

Begin with one under-equipped founder. A dry night, a meal and someone trustworthy are victories. The world's only durable hope comes from what the player saves, teaches, defends and rebuilds. In late play, a party of masters can cross ground that once terrified them, destroy the source and restore order. Never make restored regions unsafe merely to keep scaling difficulty.

## Secret history • never disclose in opening exposition

Humans deliberately opened the breaches. The gathering at the Grand Exchange was organized to maximize deaths. At first the monsters appear to be the cause. Preserve that interpretation until a player has assembled evidence. Names, motives beyond mass casualties and the ultimate conspirators remain open. Do not make every surviving human complicit.

| Evidence | First reading | Later connection |
|---|---|---|
| A promise of free provisions bearing an official seal | Relief during a shortage | Multiple districts were told to arrive at the same hour |
| A broken wagon across an exit | A failed escape | The axle was removed before the crowd arrived |
| A bell schedule beside a dead watchman | An evacuation order | The bells signaled the breach sequence |
| A list of guards reassigned away from the plaza | Emergency redeployment | The author knew where the first rupture would form |

Use multiple routes to each essential discovery. Killing, losing or refusing one witness must never make the truth inaccessible. Environmental evidence persists in the campaign journal even after clearing ruins. The prototype tollkeeper hints at a gathering. Her dialogue is provisional.

## Design commitments

- Solo first. Optional co-op later. Stable survivor slots, direct orders, pause, work priorities, configurable combat policies and autonomous party members. An expedition and its home can both be in trouble at once.
- A survivor is worth more than equipment. Permanent loss removes skills, unfinished plans and relationships. Wounds should usually allow rescue. Lifeless bodies leave recoverable packs. Nobody respawns at a bank. Last survivor dead ends the run.
- Encounters can produce a recruit, a trade partner, an uneasy departure, deception, robbery or lethal conflict. An armed person may be protecting someone. Telegraph what the player can see, leave room for negotiation and withdrawal, and remember outcomes through dialogue and material consequences. Loot comes from what the person carried. Avoid renewable human loot farming. Human hostility is a single-player feature. A population cap is undecided. Provide refusal, contacts and resettlement even if a cap is adopted.
- One founder gets equal-budget manual allocation, presets or randomization. Gold affinity plus two changeable focuses. Every skill remains trainable. Rare regional recruits have histories, existing XP and fitting gear. Regional diaries guarantee leads. Chance changes conditions. Timed events are campaign-time decisions. Keep personality simulation deferred.
- Current balancing baseline in tests/pacing.py gives focused Construction with affinity about 11.9 productive hours to 99, or 47.6 hours at quarter duty. Three 99s in the sample mixed plan take about 81 simulation hours. Preserve this as the first tuning target. Test XP rates per skill. Most utility by 70–85. Long campaigns derive variety from expedition decisions and restoration rather than extreme grind.
- Desired setting is post-catastrophe Gielinor, subject to authorization. The prototype uses original terrain and characters. Preserve geographical familiarity where permitted. For independent production track rights to art, geography, software and names separately. Never assume a private build grants release rights.
- Free building is foundational. A remote shack, a fortified island and a reclaimed city block must all work. No predefined plots. Build walls, roofs, farms, workshops, stores and defenses on physical tiles. Existing buildings should be habitable and repairable. Keep unsheltered camping available. Skill and local materials govern durable improvements.
- Automation includes meal targets, physical hauling, wear, repair, patrols and ammunition. Deep defenses include terrain engineering, barriers, gatehouses, artillery, traps, magical wards and fallbacks. Attackers roam, besiege, breach, raid and withdraw. Hostility before restoration includes every tile, even a home. An effective defense can still earn practical security.
- Weather follows latitude, altitude, seasons, wind, water and shelter. Clothing matters. Rivers freeze, crop yields vary, routes change. Different monsters inhabit each ecosystem. Sailing and island settlements are strong candidates. The installed API lacks native Sailing.
- Win by closing all regional breaches. Each region has a distinct gauntlet, guardian and material sealing challenge. Closure permanently prevents hostile incursions within its borders. Survival needs remain. Let players continue rebuilding after victory.

## Detailed reference
Read [world pass](../reference/WORLD_AFTER_THE_BREACH.md), [systems](../reference/BREACH_SYSTEMS.md), [survivors](../reference/COLONY_DESIGN.md) and [historical research](../reference/SURVIVAL_FEASIBILITY.md). Treat their examples as proposals. New direction supersedes earlier calls for more restrained devastation. Preserve visual legibility and tactical contrast at maximum narrative intensity.
