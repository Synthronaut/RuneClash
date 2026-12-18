# Survival | Construction, settlement claims and the living world

**Status · 18 December 2026 · 2.0 and 2.1 implementation record.** The user approved these phases together, including the Build tab left of Survivors. The record here supersedes the investigation's descriptions of the pre-change code below. See [Controls](rsprox/colony/CONTROLS.md) for play instructions. Follow [the approval workflow](AI_MUST_READ.md) for further work.

### Working implementation

- **Location and ownership.** A save has zero or one standard. The single claim has ID 1 when founded. Its epoch changes on movement. The separate revision advances on committed changes. The boundary is a 12 × 12 rectangle with connected 8 × 8 surveys. Each square runs from centre minus half the width through centre plus half the width minus one. The outlines describe jurisdiction. Water, bridges, unsupported regions and obstructions remain subject to separate placement checks. The direct builder must be within 12 tiles of the target, on the surface, and able to reach the work position. This proximity check does not apply to gathering.
- **Planning.** The hidden chat stone supplies the Build button. RuneLite projects clicks onto the real scene. The observer sends a sequence-numbered `look` request and then a `site` order with rotation, revision, bounded name, stable actor ID and coordinates. The server quotes the actual duration and preferred return pad. It rechecks on submission and completion. Blueprints and queues are future work. The single active job can survive a save. No inventory is taken before completion. Walking to the work tile is separate from the quoted time. The current tuning is 6 ticks for standard, survey or wall, 4 for other work, 1 for rename. Divide by 1 + current Construction / 60 and round up. Wall work earns 12 Construction XP, repairs and surveys 8 each. Intact dismantling yields shafts to prevent repeated XP from recycling one log.
- **Travel.** Return eligibility is personal. A Home cast binds to the original survivor and epoch, then checks movement, HP, combat, travel rules, payment and landing again. It prefers the pad, then checks adjacent reachable alternatives. It never moves the stockpile or grants immunity. Paid casts, tablets and free returns share destination checks. In-progress casts do not resume after disconnect. Deadlines do. Ordinary destination spells still use their existing metadata and routes.
- **Retired housing.** Survival excludes the 20 exact placements in the register below during static population and replays their deletions to new viewers. Object actions reject the larger family including morphs, and stale interface 370 actions are blocked. The four Home buttons and 218:31 use the new return service. On 149, tablet 8013 accepts Break, Drop and Examine. The inventory guard rejects Inside, Outside and Group. Construction remains a skill. No ordinary town destination, respawn or global RuneLite profile is redirected.
- **Collision.** Supported shapes are standard 7138 at shape 10 and straight wall 5053 at shape 0. Joined edges may use a neighboring anchor when the first wall slot is occupied. Edges are undirected. Repair of an original cancels precisely its cached deletion, restores the static object and sends an add packet to current viewers. The original must match the saved location, rotation and ID. The ordinary-wall test accepts noninteractive, solid, non-transforming straight walls named Wall plus verified unnamed IDs 1631, 1902 and 1911. Compound walls, doors, bridges and ambiguous slots stay protected. Damage and dismantling are direct testable worker actions. No siege AI is implied.
- **Save and protocol.** Version 3 adds `claim.*`, `return.deadlines` and `edits.*`. A breached original stays recorded even at zero HP. Player structures survive moving the standard. Authoritative deltas are restored for affected regions during load. Runtime references and zone updates never enter the save. The client receives field 17 (`site3`) after the existing tether, ahead of tagged fallen records. The general world clock and weather remain separate.

### Verification and boundaries

The local integration gates run through `PartyCheck` on a separate desktop in RuneLite connected to Alter. Never point them at a player's campaign. Use an empty disposable world for `build` and reopen it as `build2`. `tablet` uses the same saved world while Rowan's personal cooldown remains active. `migration` expects copies of the established v1 or v2 three-person QA fixture. `invalid` expects a deliberately rejected file. Check the original bytes after rejection.

The `masonry` gate requires a temporary session without a world ID. It calls a test-only server fixture through the real client inbox. It tests registered cache deletions, an unrelated portal, opposing and diagonal collision, a two-tile footprint, projectile sight, repeated removal and repair, an original Lumbridge wall and cast accounting. Direct server calls in this gate do not establish that a human clicked every book or that every monster path behaves correctly.

Remaining verification includes the 115 unresolved offline archives, map icon and third-party plug-in behavior at every portal, live hostile pursuit and swimming, all alternative spell and item menu paths, and large-world performance. Eager restore, rectangular surveys, direct inventory costs and a single builder are current limits. Arbitrary outline editing, automatic material fetching, storage, room detection, automatic doors and raids belong to later phases.

## What the player should experience

A survivor finds an abandoned farm, stakes a claim beside its well and draws an entire settlement over the ruins. The old kitchen wall becomes part of the perimeter. One worker brings planks from a chest. Another forges hinges. The builder leaves a way out, finishes the gate and moves on. A raid breaks through the **old** wall. The room becomes exposed, the cook can no longer reach the chest, and a returning expedition must land on the clear side of the standard. On reload that breach, the missing planks and the unfinished gate must agree.

**Decisions to preserve**

- The home is a real settlement in Gielinor. Retire instanced housing and its public entry points in Survival. Preserve the Construction skill, useful models, other game modes and unrelated portals.
- Allow ambitious plans immediately. Permanent expansion requires a boundary, real work and exposure to danger. Scouting, resource trips and expedition camps remain possible outside it. Claiming land grants no immunity.
- Use **blueprints**. Workers choose, reserve, collect, carry, assemble and repair. Personal inventories and local supplies matter. No routine manual packing.
- Allow damage, repair, destruction and dismantling of player construction and original architecture. Old and new walls form one barrier. Ordinary doors should open along routes throughout the world. Respect locks, special conditions and permissions.
- Start with a physical storage chest, automatic organization and a few custom tabs. Keep remote supplies physically remote. Beds are buildable. Defer sleep schedules, compulsory rest and sleep penalties.
- Numerical tuning, site treatments and the implementation stages below are proposals. No survivor-count cap, Construction-based land cap or mandatory chest progression has been decided.

## Claims and growth

**Recommended first experiment.** Use one settlement standard and connected surveyed land. Draw a compact initial claim of up to 144 usable tiles around the standard, with a 12 × 12 default outline that can be reshaped around buildings. Preview the exact boundary, entrances, obstructions, unclaimed sections and teleport landing. A claim may incorporate standing buildings. It never removes collision or grants ownership of everything behind a locked door.

Extend the outline by placing a survey stake at a reachable frontier. Each completed extension adds up to 64 adjacent tiles. Require a delivered stake kit, a survey on foot and a walkable supply route. Show the quoted materials, worker travel and exposed perimeter before confirming. A thin line across the map should cost more work per useful building than a compact farm. Charge by newly surveyed area and exposed edges, with a minimum kit per extension. Allow fill-in and reshaping without double charging old tiles. No fixed maximum city size. Treat 144 and 64 as test values, independent of engine chunks.

| Growth rule | Benefit | Risk | Recommendation |
|---|---|---|---|
| Construction level controls area | Clear progression | One specialist becomes a land license | Use skill for better stake kits, difficult foundations and faster work |
| Living headcount controls area | More hands support a town | Death could invalidate a wall during a raid | Let survivors increase throughput naturally |
| Connected survey and supply | Geography, routes and defense matter | Repetitive staking at city scale | Queue boundary drags and let workers install a batch |

**Failure policy.** A dead builder, lost stake or broken route never deletes a completed district. Flag it as cut off, suspend dependent expansion, leave repairs and evacuation possible. No free supplies or passive safety. Long walls consume labour, resources, patrol coverage and repair time. Enemies can approach from uncontrolled land. Early danger should come from what the colony cannot yet defend. Avoid an automatic raid multiplier per tile.

**Build anywhere policy.** The player may draft on explored suitable ground outside the claim. Show those blueprints as awaiting survey. A small field camp, route marker, emergency barrier and expedition cache are proposed exceptions. City construction requires claimed ground. Terrain, elevation, clearance, access, doors, resources and safety remain separate checks. A wall on a shared border needs one authorized side and must respect adjacent occupancy. No remote claiming through fog or by moving the camera. Later support outposts, disconnected islands and other floors with explicit connections. The starting stake must be obtainable by every background without a functioning bank.

**Moving home.** A settlement has a permanent ID, name, one designated standard and a separate arrival tile. Move the standard locally only after validating and preparing its replacement. For long-distance resettlement, physically travel, found the new site and confirm which becomes home. Leave old structures, stock and work orders in place. Future outposts do not multiply free teleport destinations. A destroyed standard disables return until repaired or replaced. Existing land and goods survive. No automatic fallback to a different city.

## Read-only findings from this checkout

Paths below use these roots. All coordinates are Alter **x, z, plane**. RuneLite calls the north coordinate y.

| Prefix | Source |
|---|---|
| G | [Alter game server](alter/game-server/src/main/kotlin/org/alter/game) |
| P | [Content plugins](alter/game-plugins/src/main/kotlin/org/alter/plugins/content) |
| C | [Survival content](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash) |
| R | [Local RuneLite integration](rsprox/colony) |

### Housing and travel audit

[G/Launcher.kt](alter/game-server/src/main/kotlin/org/alter/game/Launcher.kt) selects `alter/colony.yml` and `alter/data/cache` for Survival. Keep the shared cache and MOBA cache intact. PluginRepository scans plugin classes and skips configured entity spawning in colony mode. That skip does **not** remove cached scenery or prevent all button and item bindings. The reviewed content contains an empty HouseOptionsPlugin with commented handlers, legacy settings constants, and arena construction costs. No complete active Survival POH instance builder was found. Do not remove the general instance allocator or C/Construction.kt.

[C/ColonyMagicPlugin.kt](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyMagicPlugin.kt) binds matching named teleports, then handles names containing Home Teleport with a hard-coded (3222,3218,0) and Lumbridge message. P/magic/teleports/TeleportSpell.kt has fixed destination areas and no Teleport to House entry. P/magic/MagicSpells.kt reads cache enum 1981 and child enums 1982–1985. The local cache yielded these bindings.

| Entry | Metadata item | Widget | Replacement |
|---|---:|---|---|
| Lumbridge Home Teleport | 9712 | 218:7 | Settlement Home |
| Edgeville Home Teleport | 11142 | 218:103 | Settlement Home |
| Lunar Home Teleport | 11143 | 218:104 | Settlement Home |
| Arceuus Home Teleport | 21835 | 218:148 | Settlement Home |
| Teleport to House | 8828 | 218:31 | Faster settlement return, standard book, Magic 40, one law, one air and one earth rune per local metadata |
| Teleport to house tablet | 8013 | Inventory 149 | Consume one for a personal return. Audit Break, Inside, Outside, Group and Drop individually |

**Return rules.** Before the first claim, recommend disabling settlement returns with a clear explanation. Keep the ordinary Lumbridge destination spell separate. A standard is a physical object, so arrival must use an adjacent traversable, unoccupied tile with a legal exit inside the claim. Recheck on completion. Prefer the designated pad, then a bounded ordered list of reachable alternatives on the same side of barriers. If none works, cancel without charging. Do not promise safety from monsters. Bind the cast to survivor ID, settlement ID and anchor revision. Switching focus must never change the caster. A move or destruction mid-cast invalidates it. Return only the caster and carried gear. Reconcile active work, cargo and reservations first. A teleport cannot count as a storage delivery.

**Cast integrity.** P/magic/PawnExt.kt checks arena status, locks and Wilderness restrictions. Its generic animation queue grants damage immunity and clears hits. It does not establish the desired raid escape rules. Propose a longer, interruptible, rune-free Home channel with an individual persisted cooldown, a faster paid spell and a quick tablet. Choose timing in playtests. Check damage, combat, location, spellbook, runes including staff substitutions, restrictions, active reservations and cooldown before committing. Avoid a free immunity window. Do not clear pending damage. Commit payment, movement, XP and cooldown once, together, on successful resolution. Invalid, interrupted or repeated requests spend nothing. Store deadlines in campaign ticks. Do not let debug clock changes bypass them.

**Retirement checklist**

- Route the above buttons through one campaign service. G/message/handler/IfButton1Handler.kt selects the controlled survivor for 218 and 149. Inspect alternate menu operations, spell filters, autocast paths, tooltip text, settings, keyboard bindings and every book. Preserve existing alchemy and ordinary teleport spells. Cover stale menu actions on the server.
- P/items/consumables/teletabs/TeleportTabPlugin.kt lists regional redirects but no basic 8013 entry. Inspect P/interfaces/gameframe/tabs/inventory/InventoryPlugin.kt and enum 4303 before binding. Preserve legal Drop and Examine. Hide or reject Inside, Outside and Group modes. Never duplicate a teleport or convert a drop into a cast. Keep redirect scrolls, named town tablets and regional spells separate. Gate ordinary destinations on a physical visit in the later travel milestone. Decide personal versus shared attunement then. An explored 8 × 8 cell or map pin alone is insufficient.
- Inspect HouseOptionsPlugin, OptionsTab, OptionsTabFirstPlugin and actual rev 228 widgets together. The sources mention different component numbers. Remove obsolete build mode, house location, room count, permissions, outside arrival and servant controls or repurpose them for settlement management. Review POH dialogues, estate agents, construction cape, rewards, minigame/group options, commands, login/respawn hooks, room hotspots, house tabs, redirects, examine text and unlock messages. Record absent, disabled, redirected or retained for each. Do not redirect respawn into a permadeath bypass.
- Audit RuneLite POH overlays, timers, menu-entry swaps, plugin-added icons, minimap scenes, world-map labels, hints and discovery markers. The checkout’s MenuEntrySwapperPlugin swaps portal Enter to Home, Build mode or Friend's house. Check installed behavior in the local Survival client. Never change the user's global RuneLite profile to fix a Survival-only entry.
- Remove the physical portals **and their advertisement boards** through campaign world changes. Prefer collapsed arches and torn notices explaining the Breach. An inert ruin or removed object is acceptable where no suitable model exists. No functional private instance, friend visit or free portal network. Keep unrelated portals intact. Preserve old portal locations as possible story sites.

### Portal placement register

I read the local revision 228 cache with the existing cachelab reader, checked object actions, morph children and advertisements, then decoded location records using the layout in RegionLoader.kt. Of 2,365 named location archives encountered, 2,250 decoded and **115 failed** in this offline pass. All 115 failures had matching terrain archives and none had a matching mapsquare entry in the local backup index. These ten pairs are confirmed in decoded records. All were plane 0, shape 10. Coordinates below are raw anchors before bridge adjustment. Do not infer ten distinct playable towns. Reconcile unresolved archives, transformed variants and any instanced copies before declaring complete coverage.

| Portal ID | x, z | Rotation | Board ID | Board x, z | Rotation |
|---:|---|---:|---:|---|---:|
| 55353 | 1420, 2962 | 0 | 55352 | 1425, 2964 | 2 |
| 28822 | 1740, 3515 | 1 | 37386 | 1741, 3514 | 3 |
| 15482 | 2542, 3097 | 2 | 37389 | 2541, 3097 | 0 |
| 15480 | 2668, 3629 | 0 | 37387 | 2667, 3630 | 2 |
| 15481 | 2755, 3176 | 1 | 37388 | 2756, 3175 | 3 |
| 15477 | 2891, 3463 | 1 | 37384 | 2892, 3468 | 3 |
| 15482 | 2926, 4697 | 2 | 37389 | 2925, 4697 | 0 |
| 15478 | 2951, 3222 | 1 | 29091 | 2952, 3221 | 3 |
| 34947 | 3237, 6077 | 2 | 37390 | 3242, 6076 | 1 |
| 15479 | 3338, 3001 | 0 | 37385 | 3337, 3002 | 2 |

Parent 15482 has a null name and transforms via varbit 4153 to 30172 or 30173. Include both states and respect the original parent footprint. Most parent definitions are 5 × 2, while 55353 is 5 × 1. Check rotated footprints, nearby approach tiles and the surviving map icon separately. Select by placement identity, including original ID, plane, anchor, shape and rotation. Apply a second server-side action guard by family for unknown placements. Never remove every object named Portal.

## Architecture and implementation sequence

### Phase 2.0 · A claimed home and retirement of private housing

1. **Define campaign ownership.** Add C/ColonySettlement.kt with an unclaimed state, settlement ID, name, standard placement, landing, connected boundary, revision and per-survivor return state. C/ColonyParty.kt owns it for the session. Give the founder access to the first basic stake irrespective of background. Require a living survivor to visit and complete a timed placement. Validate support, reach, empty footprint, actual plane, corners, escape route, claim connectivity and discovery on Alter’s tick. Reject special/instance areas until validated. Fail without consuming a kit. The observer never claims or casts. Show a cancellable preview before committing a relocation.
2. **Separate home from supplies.** C/ColonyWoodcutting.kt currently stores both log counts at (3222,3218,0), routes back to that exact tile and checks proximity for withdrawal. C/ColonyParty.kt publishes that coordinate in field 10. R/GatheringMap.java calls it both Home Anchor and Stockpile. Preserve the old stockpile as a separate physical point during migration. Keep every item where it was. Rebind destinations via a storage lookup when local chests arrive. Do not move supplies when home changes.
3. **Version the save and the client contract.** C/ColonySave.kt currently accepts v1 and v2. Introduce v3 with named sections for claims, return deadlines and a world-edit section initially empty. Upgrade every v2-specific branch deliberately. Normalize v1 IDs once. Existing worlds begin unclaimed with a free first stake, unchanged roster, focus, inventory, prayer, equipment, discovery, weather, clock and log stock. Validate the entire graph and preserve a byte-identical versioned backup before an atomic write. Unknown versions, invalid bounds, duplicates and missing references fail closed. Never overwrite a failed load. Represent plane explicitly. A future off-plane release must also migrate survivor tiles, currently saved as x and z.
4. **Connect the map.** Add Claim, Name, Preview, Confirm, Relocate and Show boundary to R/GatheringMap.java and route through R/PartyControls.java. Use distinct icons for standard, return tile, chest and proposed boundary. C/ColonyRegistry.kt records shared plane-zero 8 × 8 explored cells. Confirm physical presence separately. Preserve all existing party snapshot fields including time and weather. Append a tagged settlement section. Keep large geometry out of the per-tick snapshot. The current inbox accepts five tokens and files under 100 bytes. Use small ID-addressed orders plus bounded session-scoped payloads for names and shapes. Validate sequence, actor ID, world, revision, size and coordinates before applying. Duplicate delivery is harmless. Include rejection reasons and reconcile stale previews.
5. **Bind personal returns.** Add C/ColonyHomeTravel.kt and wire C/ColonyMagicPlugin.kt, the tablet and a campaign callback with cleanup on logout. Reuse existing spell metadata, inventory routing and the stable player body. Review G/model/World.kt, G/message/handler/IfButton1Handler.kt, P/magic/{PawnExt,MagicSpells}.kt and P/interfaces/gameframe/tabs/inventory/InventoryPlugin.kt. Make changes there only where existing hooks cannot express the policy. Protect other modes. Add explicit failure messages for missing claim, interrupted cast, insufficient resources and blocked landing.
6. **Close house entry points.** Audit and suppress the listed UI, commands, interactions, portal family and boards in Survival. Use the known-placement list for positive tests, unrelated portals for negative tests. Start 2.0 with the smallest useful part of 2.1's placement service for the physical standard and portal/board removals, including exact identity checks, collision, persistence and revisit handling. The same service expands to walls in 2.1. Never ship a map-only standard. Require all confirmed house sites to pass before enabling construction for players. Track unresolved regions separately until audited.

**2.0 acceptance in real RuneLite.** Start unclaimed on a disposable world. Reject a remote camera claim, water, blocked escape and repeated requests. Establish a home away from Lumbridge with an actual survivor. Verify the map distinguishes the old supplies and the new return tile. Switch survivors during a cast. Exercise all four Home buttons, the paid spell with and without staff substitution, denied casts, tablet actions and normal Lumbridge teleport. Test a full landing area, damage interruption, relocation mid-cast, logout, death, cooldown persistence, lost standard and out-of-date orders. Verify exact deltas in the caster's own inventory and no movement of other survivors or cargo. Load v1/v2 copies, round-trip v3 and reject corrupted inputs. Confirm all old entry actions fail safely with no instance allocated.

### Phase 2.1 · Persistent objects, collision and the first breach

**What exists.** [G/model/World.kt](alter/game-server/src/main/kotlin/org/alter/game/model/World.kt) shares a CollisionFlagMap across step, line and route validators. Its spawn replaces the first object of the same type at the anchor. [G/model/region/Chunk.kt](alter/game-server/src/main/kotlin/org/alter/game/model/region/Chunk.kt) changes clipping on add/remove, sends LocAddChange/LocDel and retains updates for later viewers. Removing a static object records a deletion. Adding a static object assumes the client already drew it from cache. Re-adding that static entity alone cannot be relied on to undo a deletion for either current or returning viewers. LocDel identifies the local tile, shape and rotation without an object ID. LocAddChange currently exposes all operations. Guard identity before every removal. A stale remove can clear clipping even when the entity is absent.

**Load order.** G/model/region/ChunkSet.kt creates regions on demand. G/fs/DefinitionSet.kt allocates collision, processes blocked terrain and bridges, then adds static locations. Chunk creation can recurse during region loading. The active-region set is updated before decoding succeeds, and removing an individual chunk does not reset that set. Presence in the set cannot certify a complete region. Handle already-loaded areas at campaign attach and lazily loaded areas after successful static population. Never apply the delta recursively in getOrCreate. Keep failed regions unavailable for placement. Use an explicit successful-load signal and a per-load generation.

**Proposed module boundaries and order**

1. **Catalog and baseline.** Add C/ColonyStructureCatalog.kt for immutable definitions covering cache ID, shape, rotation, footprint, scene layer, model, interactions, movement, projectiles, shelter, HP, salvage and repair. Resolve changed static locations by original placement key. Store only changed entries. Identify overlapping occupants, doors, supports and cross-border contributors before committing. No global rewrite of a cache definition. Validate actual model availability and landscape in the installed revision.
2. **Persist world edits.** Add C/ColonyWorldEdits.kt for stable structure IDs, site owner, plane, anchor, orientation, lifecycle, HP, progress, revision and original-placement suppression or replacement. Index by touched chunk and canonical edge. Extend C/ColonySave.kt’s v3 section. Never persist runtime references or packets. Store only the final change per identity. A repaired original must reappear exactly once. Distinguish the shared post-Breach baseline (retired portals/boards) from per-save damage and construction. Reject mismatched originals after a cache change until reconciled. Never delete an unrelated occupant.
3. **Apply edits transactionally.** Add C/ColonyPlacement.kt. At each server tick, preflight all tiles, sides, rotated extents and swing space. Require complete neighboring regions. Validate resource ownership and a clear work tile. Capture affected state, replace only expected occupants, update collision and viewer deltas, then publish a new version. Revert or resynchronize on failure. Consume materials, award XP or emit salvage only once per committed transition. Reserve blueprints separately. No solid walls during planning. Run the existing 2.0 standard and portal cases through every regression pass.
4. **Compose collision.** Use G/model/collision/CollisionFlagMapExtensions.kt. Straight wall orientation 0/1/2/3 corresponds to west/north/east/south. Store the edge once as an ordered pair of adjacent coordinates including plane. Include both tile sides and projectile flags. Distinguish edge walls, L pieces, diagonal corners, centrepieces, scenery and ground decorations. Snap to existing edges and prohibit duplicate equivalent edges from either side. Encode two connected edges with a supported corner or compatible neighboring anchor. Two arbitrary same-shape objects on one tile are unsafe. Reject unrepresentable layouts visibly. A geometrically sealed corner must resist diagonal movement from both directions.
5. **Preserve neighboring blockers.** Collision bits are shared. Removing one object can clear a bit another still needs. Track contributing masks or deterministically recompose touched cells from terrain and remaining static and dynamic contributors, including adjacent anchors and unrelated temporary objects. Use one writer and one tick transaction. A full baseline mask already containing a demolished wall would incorrectly resurrect it. Do not blanket-clear a tile or apply collision twice. Handle bridge-adjusted levels, rotated footprints, multi-part doors and projectile sight separately. Check G/model/World.kt canTraverse’s default size of one and separate swimming branch against larger or special attackers.
6. **Synchronize views and paths.** Use DynamicObject and existing zone updates. Review G/model/region/Chunk.kt, ChunkSet.kt, G/fs/DefinitionSet.kt, G/model/entity/Player.kt and the two location update encoders for narrowly scoped hooks. Cache a compact final state per affected scene slot. Explicitly refresh restored originals for current viewers and reconcile any queued static deletions for new viewers. The invisible observer can arrive from anywhere. Recheck after region swaps, focus changes and reopening a world. Clear session state on close.
7. **Invalidate routes.** C/ColonyNavigation.kt uses surface A*, stepValidator and smartRouteFinder for object approaches. MovementQueue.cycle checks both walking and running steps with World.canTraverse and clears blocked paths. G/model/move/{ObjectPathAction,PawnPathAction}.kt take other paths. Replan affected tasks against a changed edge or stop with a reason. Keep destinations, reservations and carried cargo consistent. Test player movement, autonomous travel, direct interaction, hostile pursuit and projectile trajectories separately.
8. **Prove it before scaling.** Use a narrow, QA-only placement/damage/repair/dismantle command harness through R/PartyCheck.java on the real server and client. No instant producer in normal gameplay. This phase proves the underlying state changes. The full blueprint editor and autonomous economy follow.

**2.1 acceptance in real RuneLite.** Use a fresh field, an existing town building and a wall that crosses an 8-tile chunk and a 64-tile region seam. Join new masonry to a standing wall. Try every rotation, corner and diagonal, walking and running, a pursuing creature, large footprints and ranged attacks. Break the original wall while a route is active. Confirm the opening becomes usable, then repair and block it again. Dismantle a player segment, preserve nearby terrain and clipping, and reject duplicate salvage. Check repeated cycles for ghost walls, growing update lists or stale interactions. Switch to a distant survivor, return, save, restart and repeat in a second world. Check every registered portal/board, both 15482 states and an unrelated portal. Record server masks, native object visibility, paths, timing, save size and client frame behavior. Isolate unrelated startup failures from construction test results.

## Player-facing systems that depend on 2.0 and 2.1

### Revision 228 object shortlist

| Role | Cache candidates | Checks before use |
|---|---|---|
| Settlement standard | Banner 7138, model 25045, shape 10, 1 × 1 | Blocks movement and projectiles. Keep the teleport pad separate. Inspect heraldry and scale in RuneLite |
| First wall and corner | Wall 5053, models 634 and 574 at shapes 0 and 2 | Both shapes exist in the cache. Prefer over 1597, which has a Push action. Check rotations, joints, adjacent statics and height |
| Ordinary hinged door | 1535 closed and 1536 open, model 9476 at shape 0 | Existing pair in single-doors.json. Verify the moved anchor and both sides of the passage |
| Bed | 417, model 1256, shape 10, 1 × 2 | Check footprint and orientation. Furniture only |

These are candidates for reuse in the supplied game. A model ID alone does not supply a server object, valid scene shape, access policy or collision. Use the actual object definition and verify behavior with the installed client. The checkout's client source can differ from the installed API.

### 2.2 · Blueprints

Use a RuneLite overlay for valid, blocked and awaiting-survey previews, with icons and text alongside color. Use the native scene projection, camera, floor and mouse capture already in R/PartyControls.java. Preserve menus, item drag, Escape and movement controls. Support individual placement, drag runs, rectangles, floors, roofs, roads, plots, rotation, mirroring, copied rooms, bulk priority, moving and cancelling plans. A completed building requires dismantling and transport to relocate. Preview the cost by material, existing stock, missing components, work time, routes, access and risk. Persist unfinished plans and delivered items. Save locally named templates without copying stock or site IDs.

**Lifecycle.** Planned → awaiting survey/materials/access → reserved → hauling → staged → constructing → complete. Parallel states include suspended, damaged, breached, dismantling, rubble and salvaged. Show the actual bottleneck. Reserve space without blocking real movement. Use non-solid intermediate art where valid. The final solid stage rechecks occupancy and exit routes. Build far sides first and leave an exit until the last worker and required materials are out. Reject entombment, accidental door sealing and unreachable interaction squares. Dependencies should preserve an escape route even when another builder commits a neighboring task.

### 2.3 · Doors throughout the world

P/objects/door/DoorService.kt loads **8 single pairs and 4 double-door sets** from alter/data/cfg/doors. DoorPlugin handles explicit open/close operations. [WorldExt.kt](alter/game-api/src/main/kotlin/org/alter/api/ext/WorldExt.kt) can rotate and move a door to a different anchor. The cache contains 1,243 definitions whose names include door or gate and have Open or Close. These include variants, locked and special sites. This count does not represent 1,243 safe automatic doors.

Build a reviewed registry of door families with site exceptions, state pairs, hinges and restrictions. Use an ordinary-door whitelist first. Expand toward world coverage with a report of unclassified doors. Never infer access from a name or consecutive IDs. Treat an authorized closed door as a possible **action** in the planner. Reach the near side, reserve the swing, validate again, open both leaves atomically if needed, continue the route, then close once traffic clears. Use a short shared passage window to avoid repeated toggling. No clipping through a still-closed door, free lock bypass, forced closure on an occupant or permanent global collision change for route planning.

Use the same policy for ground walks, scouting, hauling, interaction paths and permitted NPCs. Ordinary public doors restore their prior state as configured. Settlement doors support automatic, always open, locked, friendly only and lockdown during raids. Hostiles seek an open route or attack the door. Keep locked, quest, puzzle, one-way, security and scripted doors under their own requirements. Audit special movement and line of sight. Persist player locks and damage separately from temporary passage reservations.

### 2.4 · One simple view of physical storage

**The first store is a chest.** Open it beside the survivor. The map may inspect stock and order transfers from afar. Keep deposits and withdrawals tied to real locations. Each settlement has one searchable ledger across its chests. A remote selection creates a hauling request or identifies the supplying chest. Never put a distant item directly into a survivor's pack. Avoid arbitrary item-type caps and repetitive manual sorting. Start with no gameplay slot ceiling for the chest, paginate the view and preserve actual stack/instance attributes. Backpacks remain ordinary RuneScape inventories.

| Visual candidate from the local cache | ID, model and footprint | Decision to test |
|---|---|---|
| Mage Arena bank chest at 2534,4711 | 26707, model 1226, 1 × 1 | First simple chest. Replace Use/Collect behavior |
| Lumbridge cellar chest at 3219,9623 | 12308 transforms via varbit 1850 to hidden or 12309, model 13651, 1 × 1 | Alternative. Use the visible form without quest, bank or shop actions |
| Gift of Peace at 1907,5222 | 20656, model 15567, 1 × 1 | Reinforced or ornamental chest |
| Grain of Plenty at 2021,5215 | 19000, model 5494, 2 × 2 | Larger grand-store candidate requiring expansion clearance |
| Box of Health at 2144,5280 | 23709, model 15885, 1 × 1 | Upgraded chest candidate |
| Cradle of Life at 2344,5214 | 23731, model 15848, 1 × 1 | Grand chest candidate |

These are definition and placement matches. Inspect native appearance, scale, sound and menu options before choosing art. The nearby Lumbridge bank table 15677 is a separate object. A chest upgrade preserves the same storage ID and all reservations. Improve protection, weatherproofing, fire resistance, preservation or access. A destroyed chest moves contents once to recoverable world cargo subject to damage rules. Never erase an entire network or duplicate items on repair.

**Organization.** All, Construction, Ores & Metals, Food, Farming, Weapons, Armour, Tools, Magic, Herblore, Crafting, Valuables and Other. Add two custom tabs initially with room for a third. Include search, favourites, quantity/value/name/rarity sorting, quick deposit, stock targets and available/reserved/in-transit counts. A custom tab is a saved filter or pinned reference, never a second copy. Keep classification automatic and deterministic. Show unavailable and unreachable stock separately.

P/interfaces/bank/{Bank,BankPlugin,BankTabs}.kt use native interfaces 12 and 15, player.bank, capacity, slots and tab varbits. P/objects/bankbooth/BankBoothsPlugin.kt still calls openBank. Existing bank visuals and interactions are reference material. Build a distinct settlement-owned inventory and evaluate the native grid with separate category filters or paging. Avoid coupling category count to bank tab limits. Audit booths, deposit boxes, bankers, commands, collect, PIN flows, item-on-object and access through saved UI. Ordinary universal banking stays retired in Survival. Vault scavenging by Thieving is a separate future use. Magical bank reclamation stays deferred.

**Stronghold of Security follow-up.** Retire or repurpose the account-security tutorial beneath Barbarian Village. Candidate use is a ruined underground refuge with a failed evacuation, survivors’ notes and one-time salvage. Inventory the entrance, floor transitions, question doors, reward scripts, emotes, prompts, map labels, skull sceptre destinations and alternate entrances. Keep this independent of borrowing a chest model. No new dungeon or tutorial removal in 2.0–2.1. This applies only to in-world tutorial content. Leave actual client/account security intact.

### 2.5 · Hauling and autonomous work

Use C/ColonyWoodcutting.kt as a reference for exact carried items, worker selection, interruption and rerouting. Its two species counters and one worker per plan cannot represent general storage. Keep the prototype stockpile until a one-time migration converts each counter to ordinary local items and retires that counter. Preserve personal logs even when identical to job cargo.

1. Filter by work priority, skill, tool, availability, current energy, reachable storage, safe route, stand tile and return path. Score urgency, distance, danger, existing cargo, nearby compatible tasks and fairness. Show why a job waits. Respect player Hold, explicit exclusions, manual actions and pause. Selecting a survivor alone keeps the current job.
2. A 100-section palisade becomes adjacent batches that fit the real backpack after personal gear and tools. Reserve item quantities by job, chest and worker. Account for stackability. Claim a work position. Avoid reserving the entire district for one worker. Allow a dedicated hauler to deliver while a builder works.
3. Walk to the correct chest, withdraw into the actual inventory, haul to reachable staging or assembly points, and consume once at defined build stages. Group nearby sections and bring useful supplies on the return trip. Use stable IDs and recheck every transfer on the server.
4. The invariant for one material is **physical stock + carried + staged + dropped + consumed = initial + produced − destroyed** within a closed test. Reservations only reduce availability. Outstanding production excludes incoming stock already counted. Cancellation releases unused reservations. Delivered material stays staged or becomes a return job. Death leaves recoverable cargo. A blocked path triggers a bounded replan. No item disappears on interruption, focus change, teleport, chest loss or reload.
5. Persist ownership, quantities, completed stages and work remaining. Validate and rebuild transient routes and leases on load. Reconcile concurrent orders, repeated packets, full packs, insufficient stock, stale claims and two builders trying to spend the same last plank. Resume without repeating XP or salvage awards.

### 2.6 · Time and specialist contributions

**Tuning proposal.** The original times were base assembly durations. Test half those values at the minimum qualifying level first. Higher Construction shortens the hands-on portion further. Travel, component manufacture and hauling remain separate. Time comes from recipe complexity, materials and assembly stages rather than volatile market prices.

| Piece | Required Construction | Earlier base | Trial base at requirement |
|---|---:|---:|---:|
| Fence | 1 | 4 s | 2 s |
| Floor | 3 | 5 s | 2.5 s |
| Wooden wall | 5 | 8 s | 4 s |
| Door | 8 | 12 s | 6 s |
| Chest | 10 | 15 s | 7.5 s |
| Palisade | 15 | 18 s | 9 s |
| Stone wall | 30 | 30 s | 15 s |
| Reinforced gate | 45 | 60 s | 30 s |
| Watchtower | 50 | 120 s | 60 s |
| Ballista | 65 | 180 s | 90 s |
| Fortress gatehouse | 80 | 300 s | 150 s |
| Defensive obelisk | 90 | 480 s | 240 s |

Provide a free basic cache or a level-1 improvised chest before the crafted chest unlock. A starter stake must never require materials locked inside the system it unlocks. Trial formula for qualified builders only, with a 600 ms simulation tick and neutral tool/condition factors of 1.

```text
skillSpeed = 1 + min(1, (Construction − requirement) / 50)
ticks = max(1, ceil(trialSeconds / (0.6 × skillSpeed × toolSpeed × conditionSpeed)))
```

A wooden wall takes 7 ticks at level 5 and 4 ticks at 55 with neutral equipment. One hundred palisade sections take 900 seconds of assembly at level 15 or 480 seconds at level 65 for one builder, plus logistics. Independent sections can be built concurrently. Measure time to first shelter, idle waiting, delivery distance and the proportion of play spent watching. Tune after measuring. Do not compensate for poor hauling by inflating XP. Award stage XP once and prevent build/dismantle loops from generating free materials or unlimited profit.

| Specialist | Work supplied |
|---|---|
| Construction | Foundations, assembly, repairs, structural upgrades |
| Woodcutting and Fletching | Logs, stakes, shaped timbers, bow arms and ammunition |
| Mining and Smithing | Stone, excavation, bars, nails, hinges and reinforcements |
| Crafting | Glass, ropes, leather, mechanisms, furnishings |
| Magic and Runecrafting | Enchantment, wards, rune supply and travel infrastructure |
| Farming and Herblore | Planting beds, living barriers, apothecaries and poisons |
| Firemaking and Cooking | Hearths, heat, ovens, smokehouses and preservation |
| Prayer and Slayer | Consecrated defenses and creature-specific countermeasures |
| Hunter and Thieving | Traps, alarms, locks and salvage access |
| Agility and future Sailing | Access routes, scaffolding, docks and maritime logistics |

A smith makes hinges, a crafter makes rope, and a builder installs the gate. Validate the relevant skill at each operation. Allow salvage or trade to substitute for manufacturing where appropriate. The builder need not personally master every supporting skill. Losing the smith stops new hinge production without disabling completed gates.

### 2.7 · Room enclosure and weather

Represent floor, roof cover and edge permeability independently. Flood-fill reachable interior cells against sealed edges with an exterior boundary. Unloaded neighbors mean unknown, never automatically sealed. Recompute only dirty connected spaces on placement, door use, breach or repair. Distinguish outdoors, roofed but exposed, enclosed but roofless, and enclosed shelter. Camera roof hiding has no simulation effect. Existing structures use the same graph. Verify roof data on bridges and upper floors before declaring them supported. Offer a read-only shelter query to the weather owner. Heat, smoke, fire, ventilation and workshop bonuses come later.

### 2.8 · Damage, repairs and salvage

Every player and original structure is a target in the long-term design. Track HP, material, resistances, repair costs, breach threshold, remaining supports, salvage yield and rubble. Model individual segments so a destroyed wall changes only its actual gap. Dismantling is deliberate, timed and usually yields more usable material than violent destruction. Persist removal of a native object, including state after loading an untouched region. Distinguish structural locations from terrain meshes, scripts and decorative assemblies. Model dependent roofs, upper floors, stairs and exits before expanding destruction to them. First support verified wall types and document unsupported cases. Never promise that every cache surface is already editable.

### 2.9 · Defenses and sieges

Use live paths to compare an open gate, a weak wall or a longer route around the perimeter. Track the attacker's width, reach, damage type and breach time. Reserve credible approach tiles, avoid spawning inside proven enclosures, and reconsider the route when blockers change. Perimeter doors, barricades, ditches, traps, towers, crewed and automatic ballistas, artillery, magical wards, fire defenses and repair crews share the same collision, supply and damage rules. Track ammunition, firing arcs, line of sight, timing, friendly exposure and maintenance even offscreen. A claim alone never makes a district safe.

## Test and handoff rules

Use the existing Survival-only JDK 21/Gradle 8.11 build and R/BuildClient.ps1 after separate implementation approval. No changes to shared cache files, MOBA deployment, Gemini's weather/monster systems or personal saves. Coordinate use of shared artifacts. Run disposable worlds on the existing isolated desktop with native RuneLite handlers, no foreground input. Recheck the menu, founder pair, 4/10 fixtures, journey, wood, panels, UI, save1/save2, time, chat and the current owner's additional regression tests. Record which build passed. A successful launch is insufficient.

For each changed system keep an impact list covering native inputs, alternate actions, world objects and transforms, menus and labels, commands, items, NPCs, routes, map markers, collision, saves, migrations, failure handling, mode isolation and native regression evidence. Separate design targets from installed results. The cache inventory above used read-only metadata and placement decoding. No server, client, builds, world changes or gameplay tests were run during this investigation.
