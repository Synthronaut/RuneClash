# RuneClash | From first cut to final siege

Working design for a 5v5 match. The combat reference is **Old School RuneScape (OSRS) members’ PvP**, including manual switches and prayers. The visual reference is **RuneLite with 117 HD**. Use [117 HD’s rendering guide](https://github.com/RS117/RLHD/blob/master/settings-guide.md) to check terrain blending, object textures, shadows, local lighting and water. Compare at actual gameplay zoom with the inventory open.

The battlefield is diamond-shaped, with bases in the southwest and northeast corners. Follow the [Dota lane layout](https://media.esports.gg/uploads/2022/11/Dota-2-Map-Lanes-1-1024x1024.jpg) for a diagonal middle lane and two outer routes that turn around the other corners. The three routes in controls/field.mjs are preliminary waypoints.

Right-click the ground or minimap to move. Left-click or drag on the minimap to pan independently of the character. Edge scrolling pans, middle drag rotates and tilts, and the wheel zooms. Keep the camera where the player leaves it. Show the current tile and destination separately, following [RuneLite tile indicators](https://github.com/runelite/runelite/wiki/Tile-Indicators).

Keys 1–4 open Combat, Inventory, Prayer and Magic. Keys 5–6 open Equipment and Skills. Click the item to switch weapons or eat, and click the special attack bar to arm it. Typing in chat must never activate a shortcut.

**The promise** — A player who made the team’s first bows can win the final fight with one of them. Every player has a full combat interface, and every player can train any trade. No hero draft or fixed jobs.

## 1. What must feel familiar in a duel

The linked OSRS mechanics below are reference behaviour. Exact ordering and item exceptions need comparison against recorded play before claiming parity.

| System | Behaviour to preserve |
| --- | --- |
| Clock and inputs | The server advances every [600 ms](https://oldschool.runescape.wiki/w/Game_tick). Accept clicks between updates. Preserve ordered inputs, including several legal inventory and prayer actions in a single tick. Render movement smoothly between authoritative positions. |
| Movement | Click a tile to travel. Walk one step or run two per tick, including diagonals. Respect [run energy](https://oldschool.runescape.wiki/w/Energy), weight, Agility, collision and corners. Keep the true tile distinct from the animated model. Let players share tiles, including [stepping under](https://oldschool.runescape.wiki/w/Free-to-play_PvP_techniques) a frozen target. |
| Targeting | Click an opponent to approach and keep attacking. Repath when the target moves. Ground clicks interrupt pursuit. Check [range](https://oldschool.runescape.wiki/w/Attack_range) and [line of sight](https://oldschool.runescape.wiki/w/Line_of_sight) separately. Ordinary melee needs cardinal adjacency. A fence can block walking but permit a shot. |
| Attack timing | Track the [next legal attack tick](https://oldschool.runescape.wiki/w/Attack_speed) from the attack made. Changing equipment does not erase its delay. Resolve [hit delay](https://oldschool.runescape.wiki/w/Hit_delay) separately, including projectile distance and [player processing priority](https://oldschool.runescape.wiki/w/Player_identification_number). |
| Damage | Preserve [accuracy then damage](https://oldschool.runescape.wiki/w/Successful_hit), misses, spell splashes, maximum hits and equipment bonuses. Use the appropriate [attack and defence stats](https://oldschool.runescape.wiki/w/Attack_types) for each style. Derive matchups from gear and levels. |
| Player decisions | Keep the [28-slot inventory](https://oldschool.runescape.wiki/w/Interface), worn gear, manual switches, tab hotkeys, attack styles, spell selection, runes, ammunition, potions and [special attack energy](https://oldschool.runescape.wiki/w/Special_attacks). A second style costs inventory space that could hold food or cargo. |
| Survival | Keep prayer drain, flicking, one overhead protection style at a time and the ordinary [40% PvP reduction](https://oldschool.runescape.wiki/w/Protection_Prayers). Preserve [food and potion timing](https://oldschool.runescape.wiki/w/Combo_food), [freeze duration, distance checks and immunity](https://oldschool.runescape.wiki/w/Freeze). A frozen player can still attack, pray, eat and switch equipment. |

### First timing test

Use two stationary players already in valid melee and bow range, with the attacker ready. Record actions and damage separately.

| Tick | Input or event | Expected result |
| --- | --- | --- |
| 0 | Fire a [shortbow on Rapid](https://oldschool.runescape.wiki/w/Shortbow) | Next ordinary attack becomes available at tick 3. Log the arrow’s impact separately. |
| 1 | Equip a scimitar and select the opponent | No early melee attack. |
| 2 | Remain in melee range | Still waiting. |
| 3 | Melee attack starts | Next ordinary attack becomes available at tick 7. |
| 4–6 | Switch back to the shortbow on Rapid and retarget | The scimitar’s four-tick interval still applies. |
| 7 | Fire again | Next ordinary attack becomes available at tick 10. |

Repeat with food during the active cooldown. Check a standard three-tick food, a two-tick combo food, then both in sequence. Compare with eating after standing idle. Repeat at different distances, reverse priority, and test switching protection around the attack roll. Log input order, true tiles, target, equipment, active prayers, cooldowns, rolls, queued hits and resulting HP on every tick. Use repeatable random seeds for debugging.

## 2. Two towns and a draft

The closest starting point is [Castle Wars](https://oldschool.runescape.wiki/w/Castle_Wars). Keep its team colours, sorties, breakable routes and improvised defences. Each side grows a settlement around a keep. Destroy the enemy core to win. Everyone starts fresh each match.

**Current direction.** Keep familiar multicombat, lethal ambushes, a starter kit draft, player-built production, a shared guild chest, item-only costs and boss attempts from the first tick. Team names, lore, resource placement, skill cape powers and Sailing are deferred. No hero abilities, shops, money or direct trade interface.

### Equipment you can read

Use three basic tiers, including the starting kit. Each row shares combat stats, weight, Prayer bonus, requirements, repair cost and parchment recipe. Give the two teams equal access to every fighting style. The paired appearances are real Old School references. The equalised values and match timing are RuneClash proposals.

| Tier | Team A plate | Team B plate | First availability goal |
| --- | --- | --- | --- |
| I | Black | White | On melee players at spawn. Remove the OSRS [white Prayer difference](https://oldschool.runescape.wiki/w/Platebody) |
| II | Adamant | Proselyte | Around 3–5 minutes. Equalise [Prayer and weight](https://oldschool.runescape.wiki/w/Proselyte_armour) |
| III | Rune | Gilded | Around 7–10 minutes. [Gilded plate](https://oldschool.runescape.wiki/w/Gilded_platebody) already has rune defences and requirements |

**Read the team even in starter clothes.** Give Team A dark trim and a split-tail back panel, Team B pale trim and a straight hem. Use the same distinction on robes, leather, shields and bows. Keep a matching overhead shape visible even when undressed. Preserve specialist silhouettes and the equipped weapon through every switch. Test recognition with colour disabled. Starter melee plate should never be mistaken for late-game specialist armour.

Reuse the three bands for leather and robes. Allocate a single shared recipe per style per tier. An iron bar is a crafting input, not a fourth tier. Advance through iron, adamantite and runite for metal. Use common hides, reinforced hides and dragonhide for ranged. Use cloth, enchanted cloth and rare woven cloth for magic. Skip any tier a team can afford to bypass.

**Specials overlap basic upgrades.** Target a first special at minutes 5–8 using a rare outskirts component or a crafted equivalent. Try a [dragon dagger](https://oldschool.runescape.wiki/w/Dragon_dagger) style double strike or [magic shortbow](https://oldschool.runescape.wiki/w/Magic_shortbow) style rapid pair. A mage can instead invest in control spells. Test one player with a signature set effect by minutes 12–18. Use a prototype-specific eligibility threshold if OSRS requirements delay that first fight. The clock never unlocks gear on its own.

From that point the interesting choices are sustain, burst, control and risky switches. Keep Bandos, Armadyl, Barrows sets and fortified Masori as distinct goals. See [encounter progression](ENCOUNTERS.md) for sources and alternatives.

### The draft

Reveal the boss pools and terrain conditions first. Give each team 30 seconds to discuss. Then use ten public picks in the order **A · BB · AA · BB · AA · B**, 12 seconds per selection, followed by 20 seconds for teammates to exchange whole kits. Alternate first pick between matches. Let both teams select the same kit, once per team. Test without bans first. A timeout uses the player's next available preference.

Everyone starts at 10 Hitpoints, with other skills at 1 before the loadout and specialties. Each kit includes a fighting style, supplies and five linked specialties. See [all 23 skills, eight kit packages and XP tests](SKILLS.md). All characters can pivot. Where the draft readies a team for its opening, absent tools cost a short workbench detour.

A Town builder and Enchanter can rush a furnace and [sapphire rings](https://oldschool.runescape.wiki/w/Sapphire_ring). An Outrider might use Agility to scout the gold supply. A Forester can claim a cleared beacon. Check whether any one draft becomes compulsory.

### Building a town

Start with a small keep, respawn courtyard, protected 12-slot guild chest and permanent starter workbench. Each slot holds one item type with a visible stack limit. Reserve a separate small delivery tray for construction supplies and returning boss loot so a full bank cannot stop recovery. Depositing secures storage only. Protection for a future trip requires the parchment workshop. Show reservations and allow unused orders to expire.

- **First build.** Gather timber, clay and stone with hand tools. Use kit tools or make them at the starting bench. A campfire can bake clay. Build a clay furnace and stone anvil without metal fasteners. Smelt the first bars, then smith nails and improve both stations. Build the parchment workshop early from stone and planks with a hammer. A builder's nails save time. This chain works with no specialist picks.
- **First street.** Add a spinning wheel, tannery, rune altar, kitchen and herb plots. Put useful stations within a few steps of the bank. Prioritising a forge delays leather and bowstrings. A bare camp can still cook on a fire, gather, fletch shafts and build.
- **Expansion.** Upgrade shared storage from 12 to 24 to 48 slots. Add walls, gates and specialist workshops around the existing protected re-gearing area. Carry supplies to the front at personal risk. Only the home workshop can protect items.
- **Raiding.** Damage shows up as cracked masonry, smoke and gaps in cover. A destroyed workshop stops new production. Return unfinished inputs once to the bank or a locked overflow queue. Ruined bank wings block new deposits above remaining capacity. Existing contents can always be withdrawn. The starting bank survives.
- **Rebuilding.** Keep foundations, station recipes and skill XP. Test reconstruction at half the first material cost. Anyone can repair, interrupted by damage. Never require a station to rebuild itself. Keep at least one route through each settlement. Core damage persists.

## 3. The rhythm of a match

Target about an hour. Test a longer version reaching 90 minutes if the additional time creates more consequential expeditions and counterattacks. These windows describe likely decisions. Gear, preparation and confidence determine access. A prepared team can attempt any live encounter early.

| Time | Main decision | Opportunity for the other team |
| --- | --- | --- |
| Draft | Signal a rush, an early boss attempt or a production plan | Counterpick, scout or bluff |
| 0–5 min | Establish the first stations, contest waves, attempt any region opener or rush tier II | Intercept a shipment or develop uncontested |
| 5–10 min | Build a special weapon, finish a basic set or fight for a Slayer task and a genie | Pressure another region or disrupt the forge |
| 10–20 min | Choose a first set effect, high-level potion route or advanced runes | Raid the herb supply or contest the crypts |
| 20–35 min | Escort a specialist for rare ingredients and tackle later bosses | Ambush the returning players or take another region |
| 35–50 min | Complete multiple specialties, fortify gear, stock replacements or breach the town | Force a retreat, recover a shipment or launch a counterattack |
| 50–60 min | Convert late builds into an organised push | Hold a choke and punish overstretched attackers |
| 60–90 min if needed | Escort increasingly frequent siege waves and cut repair supplies | Hold a breach and attack the exposed enemy settlement |

**Waves buy working time.** Test the first wave at tick 150 (90 seconds), followed by waves every 100 ticks (60 seconds). A cleared wave buys time for an expedition. Enemy waves threaten buildings even if nobody escorts them. Test full core damage with an allied wave nearby and reduced damage otherwise. Let the faster team finish early. Increase siege pressure after minute 60 if neither side can finish.

### An expedition worth fighting over

Three players leave town. The first holds a dragon's attention, the second watches the approach and the third mines. A guarded beacon they claimed goes dark. Did it expire, or did someone extinguish it? The miner has enough ore for a first upgrade. They can leave now, stay for a second batch or have the escort take the next load. At home, the remaining two players can push a wave or meet the returning group. The opposing team can ambush them, take an inferior but safer deposit, or exploit the empty side of town.

Give every essential resource at least two geographically separate sources, plus a slower substitute for missing upgrades. Make the richest routes easier to read and contest. A team controlling one mine should earn a faster upgrade. Controlling every route should leave its own town exposed.

### The ranger’s first order

A starting ranger has ammunition for several early exchanges. Keeping them supplied needs an economy. Use [Fletching](https://oldschool.runescape.wiki/w/Fletching) for the bow and shafts, Crafting for string and leather, hunting for feathers and hides, and [Smithing](https://oldschool.runescape.wiki/w/Arrowtips) for tips. Let players pin orders and contribute independently. Allow a solo generalist to complete the chain.

Making shafts should unlock basic bows, smelting a first batch should unlock basic arrowtips and preparing hides should unlock spinning. Try supplying a second ranger within five minutes without drafting a ranger. If logs are contested, the smith can switch to throwing knives. If construction needs the timber, delaying a bow upgrade can save a gate.

### Skilling that rewards decisions

- **Woodcutting and Mining** — Keep familiar repeated actions, XP drops and level milestones. Add shared harvesting windows like [Forestry](https://oldschool.runescape.wiki/w/Forestry). Decide whether to bring help for a faster haul or leave someone watching the approach.
- **Fishing, Cooking, Farming and Herblore** — Produce ordinary food, combo food and potion doses. Plant before an expedition and decide when to return. Make food valuable enough that forcing an opponent to eat can win control of a resource.
- **Magic and Runecraft** — Craft rune supplies in batches. The same player who binds an enemy courier needs to budget casts for the defence at home.
- **Hunter and Slayer** — Tend bird houses for nests, catch butterflies, earn passive Slayer XP and contest a public hunt every five minutes. Allow skilled players to attempt difficult camps early. Preserve legitimate safespots and give high-tier guards varied attacks. Display danger before a player commits.
- **Construction** — Anyone can patch a structure. Specialists unlock a choice of production, protection or defence on limited plots. Let builders repair crossings and forward stations between fights. Give every building a clear footprint, projectile rules and a route around it. Taking damage interrupts repairs. No repairs to the core.

### Support during a fight

Use [Castle Wars bandages](https://oldschool.runescape.wiki/w/Bandages) as the low-level entry point. A skiller can spend a bandage on an adjacent ally. Test an 8 HP heal with a shared three-tick delay on receiving another bandage and a three-tick attack delay for the helper. Preserve the recipient's own food timing. Track whether five helpers can create an unintended burst heal.

At higher levels, pick a spellbook when banking. The standard book offers snares and teleport blocking, the Ancient spellbook offers area control, and the [Lunar reference](https://oldschool.runescape.wiki/w/Lunar_spells) offers health transfer, potion sharing and Vengeance Other. Keep book choices meaningful. A teleport block needs a purpose, so test an interruptible return spell that cannot carry fresh resources or boss loot. Reward useful support with XP. Keep a full combat kit optional for a skiller. Look for natural chances to rotate between town and field every few minutes.

### Bosses throughout the game

Each of three regions opens with its own first boss live from tick one. Each kill advances that region after a public countdown. A five-player rush can succeed, waste resources or wipe. No guaranteed valuable drop. See [boss orders, item sources, safeguards and event rules](ENCOUNTERS.md).

## 4. What to test before drawing the map

1. **Duel.** Reproduce the tick tests above on a plain grid. Resolve discrepancies against recorded Old School fights.
2. **Five against five.** Leave coordinated kills lethal. Check that target selection works on stacked tiles, hidden enemies stay hidden and turns feel responsive. Start with familiar freeze durations. Change them only if playtests show a specific problem.
3. **One playable route.** Add two keeps, an upgradeable bank, a buildable furnace and anvil, one ranger chain, one minor boss, a parchment workshop, a guarded beacon and a mine with two exits. Try a rush, a boss opening and an economy opening. Test the same tasks with no specialist kits.
4. **Route count.** Compare two and three routes with the same wave schedule. Measure how often players can leave to skill, defend a shipment or threaten another objective. A clear 40-step path takes 20 running ticks, or 12 seconds.
5. **Full matches.** Compare 60- and 90-minute pacing. Log the draft, first boss, first shipment, recoveries after wipes, structures rebuilt and the last meaningful lead change. Ask which activity players felt trapped doing, and which decision changed the result.

See [Economy and field tests](ECONOMY.md) for item loss, single-use protection and recovery, and [PC performance and vision](TECHNICAL.md) for the server, fog and measurement plan.

## Research behind the match rules

[Dota lane creeps](https://liquipedia.net/dota2/Lane_Creeps) put recurring pressure on a team’s time. Valve’s [New Frontiers update](https://www.dota2.com/newfrontiers) shows how neutral objectives can redistribute power to a less wealthy teammate. Its [7.42 siege changes](https://www.dota2.com/patches/7.42) illustrate how wave composition can change late-game pressure.

OSRS already connects many of these activities. [The Gauntlet](https://oldschool.runescape.wiki/w/The_Gauntlet) puts preparation under time pressure. [Chambers of Xeric](https://oldschool.runescape.wiki/w/Chambers_of_Xeric) supports shared supplies and growing herbs. [Castle Wars](https://oldschool.runescape.wiki/w/Castle_Wars) lets players reshape routes. [Soul Wars](https://oldschool.runescape.wiki/w/Soul_Wars) ties gathered resources to the opposing objective. [Leagues](https://oldschool.runescape.wiki/w/Leagues) offers a precedent for faster progression.
