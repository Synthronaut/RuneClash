# RuneClash | PC performance and vision

The goal is immediate feedback, smooth motion and consistent Old School timing on modest PCs. These are proposed acceptance tests. No performance measurements exist yet.

## Three different clocks

1. **Input.** Read clicks continuously, show a destination or selection immediately and send ordered commands promptly. Preserve valid combinations entered between two updates. Test clicking inventory items, prayers and a target in rapid succession. The UI distinguishes an accepted click from a confirmed outcome.
2. **Game rules.** One authoritative server advances the match every 600 ms. Resolve tile movement, tick timers, attacks, visibility, production, deliveries and death there. Validate ordering against duel recordings. Keep all gameplay timers in ticks. Replaying inputs with the same initial state, priority sequence and random seed should reproduce the same state after every tick.
3. **Display.** Draw as fast as the user's settings and display permit. Animate between positions and keep an optional true-tile marker. Camera motion, cursor feedback, inventory interactions and scrolling never wait for combat ticks. At 120 FPS the display draws about 72 frames during one game tick. It still grants the same number of actions as a 60 FPS client.

Keep the rules independent of the renderer. A headless match can run without graphics for repeatable tests. A PC and a later mobile client send the same individual commands. Plan for touch target selection on stacked tiles, scalable inventory and prayer panels, and no hover-only actions. Do not combine a gear switch and attack into one mobile action.

## Fog of war and guarded beacons

All five teammates share direct sight. Test 12 tiles around each player and local sight inside the home courtyard. The only placeable territorial vision comes from a fire on a fixed, guarded site. Ordinary cooking fires, waves and workshops grant no remote vision. No portable wards, concealed markers, detection tools or invisibility system in this version.

1. **Guarded.** The PvE guardian is alive. Anyone can attack it, and nobody can light the beacon. A high Firemaking level alone cannot skip the fight.
2. **Cleared.** When the guardian dies the site is neutral. Either team may spend one log and use a tinderbox at the hearth. Try a three-tick interaction interrupted by damage or movement. Confirm level, position, fuel and ownership again on completion. Only a successful lighting consumes fuel.
3. **Lit.** Share sight around the beacon, subject to terrain. Start with the same ten-tile radius for every log. Fuel buys duration. Scouting the site reveals its owner, fuel, time left and level to extinguish. No remote top-ups. When a burn ends, the site must go dark before it can be relit. No automatic renewal.
4. **Contested.** An adjacent enemy with at least the log's Firemaking requirement can extinguish it in three uninterrupted ticks. Snuffing requires no fuel. The site goes dark immediately. Bringing a tinderbox and log allows a separate action to take it over. A lower-level opponent can guard the approach, wait it out or contest another route.
5. **Dark.** On expiry or extinguishing, allow 30 ticks to relight before the guardian returns. After natural expiry leave the site dark for the first five of those ticks so an opponent can move in. After the initial clear allow 100 ticks for the first lighting. Try a longer initial window if the guardian keeps returning before a team can get there. At a simultaneous expiry and action, expire the old claim first, then validate interactions in server priority order.

| Log | Firemaking to light or extinguish | Proposed lifetime |
| --- | ---: | ---: |
| Logs | 1 | 200 ticks / 2 min |
| Oak | 15 | 300 ticks / 3 min |
| Yew | 60 | 500 ticks / 5 min |
| Magic | 75 | 650 ticks / 6 min 30 s |
| Redwood | 90 | 800 ticks / 8 min |

Keep [OSRS Firemaking levels](https://oldschool.runescape.wiki/w/Firemaking) including [magic](https://oldschool.runescape.wiki/w/Magic_logs) and [redwood](https://oldschool.runescape.wiki/w/Redwood_logs). The times are match rules. A yew fire covers one Slayer cycle. A redwood can cover a contract and a later lamp contest depending on when it is lit. The 15–60 gap makes ordinary fires and oak patrols important for training. Give Firemaking XP for productive furnace loads, cooking fires and first lighting of a newly cleared beacon. No farming XP by relighting the same site.

Every log competes with another use. Normal logs become shafts, oak becomes planks, yew becomes bows, magic can protect a whip, and redwood can reinforce a gate. Track how often the losing team has no qualified extinguisher, the longest continuous claim and minutes spent tending fires. If one site locks down every viable route, add a bypass before shortening all burns.

Use separate tile properties for movement, projectile blocking and sight. A low fence can stop walking while allowing sight and shots. A town wall blocks all three until breached. Shared sight never grants permission to shoot through a wall.

The server computes visibility and sends each team only permitted information. Clear live targeting when sight is lost. Pursuit may continue to the last seen tile. Already committed hits resolve. Remember scouted terrain and stale building states. Public boss availability never discloses an unseen fight. Signal loss of friendly sight without revealing the enemy responsible.

Test a two-step run across a sight boundary, a door opening, stacked characters, simultaneous lighting, an extinguish attempt on the expiry tick, a lost beacon during a shot and a reconnect. Check the actual team messages for hidden positions, paths, equipment, sounds and target IDs.

## Performance targets for the first build

The published [Dota 2](https://store.steampowered.com/app/570/Dota_2/) and [OSRS](https://store.steampowered.com/app/1343370/Old_School_RuneScape/) specifications give starting references. Test actual hardware. Pick at least one older integrated-graphics laptop and one modest desktop, record their CPUs, GPUs, RAM, driver versions and power settings, and keep those machines as repeatable baselines.

| Test | Provisional pass condition |
| --- | --- |
| Older laptop, 8 GB system RAM, integrated graphics, 720p low | 60 FPS target, 95% of frames within 16.7 ms |
| Modest desktop, 1080p low | 120 FPS target, 95% of frames within 8.4 ms |
| High-refresh stretch goal | 144 FPS with 95% of frames within 7 ms on supported hardware |
| Local input | Click indicator on the next rendered frame, including during a siege |
| Server | 99% of simulation steps under 60 ms of CPU work per match, zero missed 600 ms deadlines under the defined test load |
| Stability | Replay 9,000 ticks (90 minutes). No steady growth in memory after warm-up. Match checksums agree across frame caps |

Use the same worst-case replay for each build. Include all ten players switching gear, overlapping spells, a crowded wave, a boss, a fully upgraded town, an opening gate, a collapsed workshop, dropped items and multiple changing vision sources. Log median, 95th and 99th percentile frame times, worst hitches, memory, network bytes and missed actions. Test normal connections, variable delays, packet loss and reconnection.

Begin with simple 3D meshes, shared materials, repeated scenery drawn in batches, inexpensive lighting, limited particles and adjustable shadows. Keep prayer icons, tile indicators, target selection and danger cues readable at every quality level. Recalculate vision only where a source or blocker changed, checking the result against a simple full calculation. Profile before adding complexity.

Choose an engine after a small PC benchmark demonstrates reliable input ordering, clear combat UI, headless simulation and acceptable low-end frame times. Leave the final map, art pipeline and mobile release schedule open.
