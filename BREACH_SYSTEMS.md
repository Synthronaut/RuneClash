# The Breach | Campaign systems and first engineering tests

Companion to [the colony design](COLONY_DESIGN.md). Proposed tuning values are experiments. Nothing here changes the running MOBA.

## 1. Client decision comes first

**Verdict** — The installed runtime is worth a bounded experiment. It has not demonstrated independent world streaming or city-scale editing.

Run from the project root with JDK 17 or later and Python 3.10+.

~~~powershell
java -cp "$HOME/.runelite/repository2/*" tools/colony/ClientProbe.java
python tools/colony/pacing.py
~~~

[ClientProbe.java](tools/colony/ClientProbe.java) used the installed patched 1.10.51 API. The focal point setters take doubles, unlike the float signatures in the newer workspace source. Camera mode, scene tile selection and local model placement methods exist. The probe uses simulated 104×104 bounds and real API coordinate conversion. All six checks passed, including the outer zoom configuration check. Keyboard listener registration is also present. See [world and controls](WORLD_AFTER_THE_BREACH.md). The party 206 tiles north was outside the home view and vice versa. Six tiles of a ten-tile wall extending over the scene boundary had no local projection. This tests coordinates only. It does not exercise live scene changes, rendering, input or frame rates.

[Server synchronization](alter/game-server/src/main/kotlin/org/alter/game/task/SynchronizationTask.kt) centers the build area, player rendering and NPC updates on the human pawn. A camera setter alone cannot fetch another region. Keep blueprints, orders and survivor IDs in world coordinates. Draw only the visible portion. Reload the rest on camera movement. Never mistake unseen space for clear land.

**Next experiment in an authorized test environment** — Use a test map and two groups farther apart than one view. Treat the camera as an observer with no inventory, collision, threat or travel powers. Keep orders independent of the observer. Switch 100 times while both parties work, submit a wall across the view boundary, open the distant character's pack and kill the founder. Count missing objects, stale clicks, duplicated stock and interrupted jobs. Measure switch latency and frame time with roofs, snow and a raid active. Pass only if orders, simulation and saves remain correct. If an observer cannot change areas independently or ordinary input keeps controlling the wrong body, use a dedicated colony client before building more content.

**Scope gap** — The installed API and [Alter skill constants](alter/game-api/src/main/kotlin/org/alter/api/Skills.kt) expose 23 skills. [Old School's skill history](https://oldschool.runescape.wiki/w/Skill) includes Sailing. Reserve it in the campaign skill model and plan transport, training, equipment and UI separately. A constant alone supplies no gameplay. [117 HD's seasonal rendering](https://github.com/117HD/RLHD/blob/master/src/main/java/rs117/hd/HdPlugin.java) is a useful visual reference. Compatibility with this client has not been tested.

## 2. Founder and long-term progression

Start at level 1 except baseline Hitpoints 10. Try 16,000 distributable XP and a level 25 creation ceiling. Charge only incremental XP above baseline. Presets and random rolls use the same budget and put the remainder back in the pool. Let the player edit and undo before departure. A Builder can start at Construction 25, Woodcutting 20, Firemaking 15 with 1,277 XP left. A generalist at 20/20/18/14/10 has 276 left. One gold affinity at creation, two changeable focuses. Keep all skills open.

[Pacing model](tools/colony/pacing.py) uses the familiar XP table and synthetic reference rates of 6k, 20k, 50k, 120k and 200k XP per productive hour beginning at levels 1, 30, 50, 70 and 85. Prototype these through better tools, recipes and challenges. Avoid giving the same easy job a huge automatic bump at a level boundary. Construction at 1× simulation speed from level 1 gives the following productive hours.

| Level | Ordinary | Focus | Focus + affinity |
|---|---:|---:|---:|
| 30 | 0.74 | 0.37 | 0.30 |
| 50 | 2.21 | 1.10 | 0.88 |
| 70 | 6.45 | 3.23 | 2.58 |
| 85 | 13.45 | 6.73 | 5.38 |
| 90 | 16.93 | 8.47 | 6.77 |
| 99 | 29.75 | 14.87 | 11.90 |

| Example affinity + focus | Productive hours to 99 | Campaign hours at 25% duty | At 40% duty |
|---|---:|---:|---:|
| Cooking | 8.8 | 35.3 | 22.0 |
| Fishing | 10.4 | 41.4 | 25.9 |
| Construction | 11.9 | 47.6 | 29.7 |
| Ranged | 14.0 | 56.0 | 35.0 |
| Farming | 9.5 | 38.1 | 23.8 |

A survivor spending half their life across Construction, Cooking and Ranged with one affinity and rotating focuses reaches three 99s in about 81 simulated hours in this model. Travel, long periods without resources and fast-forward change the experience. Farming uses equivalent crop cycles. Test combat against actual time in danger. A fighter who only fights 5% of the time needs more XP per encounter. Most functional benefits should come by 70–85. Leave 99 for a signature technique and visible recognition. A dead builder leaves tools, designs and workshop knowledge. An apprentice can train efficiently there without inheriting the deceased's XP.

## 3. Regional diaries and rare survivors

Use guaranteed leads for important recruits and randomness for the circumstances. A dedicated explorer should never be stranded alone by repeated bad rolls. The first diary should be achievable with any background, even in winter. Clues accumulate through ordinary exploration. No mandatory daily logins or real-world cooldowns.

**Draynor example** — Spot a recent cooking fire. Restore a drying rack, secure a route to the water and deliver food or repair a stranded boat. Completing those entries reveals a fisher with a gold Fishing affinity, existing XP and worn specialist gear. Their rescue site and exact skill mix vary by campaign. The rescue starts only when the player accepts the lead. A storm can force the fisher inland, leaving tracks. Delay changes the journey before it costs a life.

A later optional event offers time to escort a skilled stranger or retrieve a rare tool before a crossing floods. Make the stakes visible. Excellent preparation might save both. Never routinely convert a person into a loot roll. Diary milestones can also reveal shelter maps, production techniques and safe routes. Rare wandering survivors remain possible outside diaries.

## 4. Building a city by hand

The [Milestone 2 architecture](CONSTRUCTION_SYSTEMS.md) takes precedence for private housing retirement, surveyed boundaries, chest storage, automatic doors, destructive edits and the construction timing experiment. The boundary governs permanent development. It imposes no harvesting radius. Test automatic storage categories and a few player-defined tabs first. Beds remain in scope for furniture. Sleeping remains deferred.

**Design vocabulary** — Drag wall runs, rectangles, floors, roads and farm rows. Rotate and mirror workshops. Copy a room as a blueprint with a materials list. Show ghost structures before committing stock. Paint storage filters and priorities. Adjust construction order, cancel unfinished sections and save layouts. Identify missing tools, blocked doors, unreachable jobs and materials reserved elsewhere. Let players designate work outside town without extending an invisible radius.

**Structure model** — Track floors, edges, roofs, fixtures and utility connections separately. A wall affects walking, sight, missiles, heat, sound and breach resistance. A roof keeps out rain but holds smoke. Doors can be held, locked, barred or opened for evacuation. Detect enclosure after edits. Recalculate only affected rooms and adjacent paths. Treat building over an existing interior as a reversible change. Defer arbitrary terrain sculpting until basic building is reliable.

**City example** — Settle a wooded hill with open land for custom streets and clear sight lines, or reclaim an eastern city block with roofs and tools already in place. In the city, alleyways hide approaches and blocked streets slow deliveries. A breached building can expose a shared courtyard. Clear rooms, repair doors, establish patrols and quarantine ruins block by block. Secure a bakery, turn a bank into a local storehouse and convert adjoining houses into infirmaries. No abstract city capture button.

**Scale** — A distant wall takes time to reach. Distribute stores, assign hauling routes, mark protected reserves and give each workshop local targets. “Maintain 30 meals” counts fresh available portions plus jobs already in progress. Exclude spoiled, reserved expedition and unreachable stock. Restart at 24 to avoid one-meal errands. A neighborhood losing road access should report exactly what has run out.

## 5. Defense as a construction system

Give players meaningful choices at every distance. All examples are proposed mechanics.

| Layer | Choices | Cost or counterplay |
|---|---|---|
| Reconnaissance | Watch posts, bells, trip cords, distant patrols | Visibility drops in fog. A patrol takes workers away from home. |
| Approaches | Cleared sight lines, trenches, flood channels, brush barriers | Water freezes, fire spreads, hauling takes detours. |
| Perimeter | Timber palisades, masonry, angled entrances, barred doors, fallback gates | Strength, sight, repair material and evacuation speed differ. |
| Control | Spike lanes, snares, freezing glyphs, retractable crossings | Reset time, runes, weather and friendly access matter. |
| Weapons | Bolt throwers, rotating cannons, elevated bows, elemental wards | Arc, minimum range, ammunition weight, reload and target selection differ. |
| Fire control | Hold fire, focus breakers, conserve enchanted bolts, cover a gate | A tower can waste its best ammunition on decoys. Preview coverage and blind spots. |
| Logistics | Ready racks, protected magazines, repair posts, bucket lines | Exposed stores are fast to reach and vulnerable. |
| Recovery | Compartment doors, protected infirmary, rally points, escape tunnels | A retreat can preserve people even when an entire district falls. |

**Example siege** — The river crossing freezes. A watch post sees a force approaching across the ice. The player can reposition a portable thrower, pull back behind the inner wall or spend fuel keeping the channel open. The smith is away. The gate has enough iron for one repair. The cook abandons a meal queue to haul bolts. When the thaw comes, that approach disappears again.

**Raid rules** — Give each attack a source, route, motive and end condition. A food raid may leave after looting, while a breach creature targets an anchor. Avoid spawning enemies inside secured rooms. Sleeping residents, local predators and organized assaults are separate systems. Use quiet recovery periods, forecastable major threats and optional high-risk objectives. Late-game multi-boss waves are stress cases. Don't make every new wall trigger an equal increase in attackers. Clearing nearby nests and fortifying a road should buy real safety.

## 6. Weather and an evolving world

Try four seasons of 12 campaign days each. Use regional forecasts and short-term variation. Simulate weather from campaign time and seed even when the camera is elsewhere. Keep mechanics independent of optional visual effects. A desert winter and mountain winter should differ. Heat, wind, precipitation and exposure drive comfort. Rate clothing and armor by insulation, wind resistance, rain protection and ventilation. Wet insulation loses effectiveness. Show expected comfort before departure and allow seasonal outfit rules.

Indoors, room size, roof integrity, walls, open doors and heaters determine warmth and fuel use. Cover farms against frost, dry wet fuel and store food for lean periods. Tie weather to route availability, fields of fire and resource supply. Let players inspect why a room is cold.

**Longevity test** — At every stage, ask what new decision becomes possible. Early on, save a person and survive bad weather. Later, choose between deepening one town and running a second supply center. Reclaim a district, reconnect a trade road, suppress a breach, evacuate a city or fund a dangerous expedition. Let a stabilized region stay safer. New goals should follow from what players choose to undertake. Thousands of hours is an ambition that requires playtesting, not a consequence of a large map or slow XP.

## 7. First vertical slice after client validation

One founder, one regional diary, one recruit, one open field and one occupied ruin. Both sites accept the same building tools. Build an enclosed room, fuel it, grow food, automate 30 meals, lay a defensive line and switch to an away party. Change season, lose a route, face an attack and choose whether to return via Home Teleport. The destination follows the designated home. Show who can cast, what it costs and why anyone is blocked. Reload after a permanent death. The survivor, structures, weather, dropped gear and unfinished work must all agree.

Keep event-driven dialogue. Defer personality traits and detailed relationships. Preserve the MOBA as a working baseline. A game using Jagex property requires appropriate authorization as discussed in [the feasibility review](SURVIVAL_FEASIBILITY.md).

