# Design direction as of December 18, 2026

## Mandatory instructions for every AI agent

**Follow the user's explicit instructions. Do not reinterpret the goal, invent requirements, or substitute your own approach.** If an instruction is unclear, ask before acting.

Read the [shared handoff](AGENT_SYNC.md) and check Git status before editing shared files, rebuilding or deploying. For death and remains, follow the [current acceptance criteria](tools/phase0/README.md#permanent-death-and-optional-recovery).

1. Before making changes, explain exactly what you propose to do, which files and systems you will touch, what you will run or launch, and how you will verify the result.
2. Wait for the user's explicit approval of that plan. Discussion, enthusiasm, silence, and items in a design document do not authorize implementation.
3. Perform only the approved work. If a blocker requires a different approach, stop, explain the blocker and proposed change, and wait for approval. Do not build a substitute to demonstrate progress.
4. Build on the existing RuneClash infrastructure, Alter server, RuneLite client, and RuneScape world. Keeping the colony project separate does not authorize a replacement engine, custom renderer, standalone imitation, or invented map. Any departure requires explicit approval.
5. Report what actually ran in the native client. Identify offline checks, simulations, and unverified claims separately.

These instructions take precedence over conflicting proposals in earlier project notes.

The user chose a single-player survival colony pivot. See [COLONY_DESIGN.md](COLONY_DESIGN.md) for the target (including the newly documented **Future Roadmap: Autonomous Travel, Emergency Recall & Memorials** section covering World Map Auto-Run with Agility shortcuts, Emergency Recall `> 150` tiles, Death Map Markers, detailed Chat Cause of Death, and Tombstone Memorials), [SURVIVAL_FEASIBILITY.md](SURVIVAL_FEASIBILITY.md) for the assessment, and [rsprox/colony/CONTROLS.md](rsprox/colony/CONTROLS.md) for the live implemented features, file inventory, build instructions, and verified `PartyCheck` tests. Note: the user approved a `6,000`-tick (`30m` Day / `30m` Night, `15`-day seasons) clock standard in `ColonyClock.kt`, superseding the older `12`-day / `12`-min draft proposals. The current playable build in the root remains the MOBA described below. Its arena, fixed plots and match economy are not requirements for the colony game.

## Survival construction handoff

**User correction, December 19.** Game menus belong inside the existing RuneScape menu block. Use the native tab, frame, fonts, button states and widget hierarchy. Do not draw floating replacement panels over gameplay. Build uses the lower-left stone beside Survivors. World-space previews belong on the terrain.

Read [CONSTRUCTION_SYSTEMS.md](CONSTRUCTION_SYSTEMS.md) before work on settlements, housing, home travel, structures, doors, hauling or storage. It records the revision 228 investigation, decisions, open balance proposals and acceptance tests for 2.0 and 2.1. The user subsequently approved 2.0 and 2.1 together, plus the bottom-left Build tab. See the implementation record at the top of that document and the playable controls. Further milestones require their own plan and approval. Coordinate shared files and test runtimes with Gemini. Never stop someone else's client or server.

# Active project as of December 15, 2026

The user retired the Godot build and switched to the supplied Alter revision 228 server and RuneLite installation. See CASTLE_WARS.md. Work in `alter/` and `rsprox/`. The earlier engine requirements below and the Godot instructions in HANDOFF.md have been superseded.

## Historical instructions for the retired prototype

1. **Engine**: **Godot 4.8 (.NET / C#)** in `game/`. No browser game, no RuneLite/RSProx, no full OSRS world/Lumbridge.
2. **Only the User's MOBA**: Build **only** RuneClash — custom login/matchmaking/class-select screens, locked-down competitive client, and the user's MOBA map (from `MATCH_DESIGN.md`, `SKILLS.md`, `ECONOMY.md`, `ENCOUNTERS.md`, `TECHNICAL.md`).
3. **1:1 OSRS Feel & Assets**:
   - **Camera**: Exact OSRS camera (middle-drag / arrow keys, scroll zoom, pitch limits).
   - **Movement**: Exact OSRS 600 ms tick movement & tile pathfinding.
   - **Menus & HUD**: Exact OSRS-style HUD & right-click context menus using `assets/sprites/*.png`.
   - **Assets**: Use the real decoded OSRS Build 241 `.glb` models, `.png` sprites, `.wav` sounds, `.mid` music, and `items.json` / `selected_items.json` stats.
4. **Never say it's done when it's not done.** No placeholders, no shortcuts.
