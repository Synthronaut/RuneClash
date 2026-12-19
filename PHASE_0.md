# RuneClash | Phase 0 — Protect the project and prove the basics

**Decision date** 19 December 2026, local project time  
**Status** New content is on hold. This document records an initial inspection and a proposed work plan. Only the private recovery copy and planning work are authorized here. No gameplay changes, deletion of inherited content, public upload or engine change are implied.

## What we need to learn

Can one person select either survivor, trust the next click, let the other keep working, and come back after a save without losing anyone or anything? Can a developer locate the cause of the next broken interaction within one short investigation? These questions decide whether more investment is justified.

Keep the current Alter, RuneLite and revision 228 Survival setup for this assessment. Use Lumbridge and the route to Draynor for repeatable examples. Leave the rest of the world available. Separate what works at these locations from what has been established across other regions.

**Proposed budget** Start with 20 focused hours. Stop at hour 20 for a decision. Allow up to 20 more only for a specific, reproducible issue with a clear test and a plausible fix. This is a spending limit for investigation, not a delivery estimate. Record human time, model usage, actual charges where known and remaining unknowns after each session. Never spend a second session guessing at the same click.

## Baseline captured before this plan

| Check | Result |
|---|---|
| Private snapshot | `Documents/RuneClash-Recovery-20261219-060739/RuneClash` on the same drive. Parent folder access restricted to the current Windows account and SYSTEM. |
| Verification | All 51,073 files matched SHA-256, totaling 6,084,978,289 bytes. Only `rsprox/server.log` grew during copying. Its captured bytes were checked again against the live file. The sibling `recovery-check.json` explains the initial inventory difference in `verification.json`. `SHA256SUMS.txt` lists each file. |
| Git | Alter `9ddbbbe` and RuneLite `e303766` are shallow clones. Both copied repositories passed Git integrity checks. Local status and tracked differences matched. Alter had 88 changed tracked files and 31 untracked Colony Kotlin files. RuneLite had one modified tracked file. The workspace root had no Git repository. |
| Packaged files | Server SHA-256 begins `84C1E521483BC26E`. ColonyLocal plugin begins `4FA465A17489B5DA`. Existing server report begins `6AC6BB92501E638C`. The inspected Survival log began before the packaged server was rebuilt. |
| GitHub | Anonymous Git access succeeded with no advertised branches at inspection. No push or write-access test was performed. |
| Open checks | External dependencies, restore to another drive, isolated build and native client verification. This plan was written after the protected snapshot. |

## 0.1 • Protect the baseline | hours 0–3

1. Preserve the whole project privately outside the working tree. Include hidden and ignored files, both Git histories, client and server source, binaries, settings, documentation, saves and untracked files. Compare SHA-256 for each source file and copy. Recheck the source inventory for changes during copying. Check the integrity of both Git histories and compare uncommitted edits.
2. Keep the recovery copy untouched. Restore a disposable working copy from it for a clean-build drill. Use a separate OS profile or isolated directories for the launcher's shared settings and plugins. Verify the launcher and server resolve paths inside the test copy. Never let the drill open a real campaign. Keep another encrypted copy on a different device or trusted private backup service when available. A second folder on one drive cannot survive drive failure.
3. Inventory dependencies outside the project. The launcher uses a local Java 21 installation, RSProx launcher libraries, RuneLite libraries and a sideloaded plugin. Gradle 8.11 is cached locally. Record versions, hashes, origins and restore steps. Check for missing downloads with a clean offline build. Record anything that requires network access or an account. Keep credentials out of reports.
4. Keep a private local development history. Preserve Alter and RuneLite upstream history and local modifications, including new Kotlin files and the modified RuneLite ClientUI.java. Track root documentation, launch scripts and custom client sources too. A parent Git commit that merely points at the two nested repositories misses uncommitted work. Choose either private forks with pinned commits or a tested source-and-patch export with pinned upstream commits. Prove restoration in a fresh directory before relying on either.
5. Use a separate, clean export for [the public GitHub repository](https://github.com/Synthronaut/RuneClash). Review an explicit list of files, their contents, licenses and the entire outgoing history before any publication. Exclude saves, secrets, keys, local configuration, tickets, logs, usernames, caches, game assets, binaries and third-party material without clear rights. Do not point either upstream remote at the new repository. Never stage the entire project for a public push. Publication is a separate decision.
6. Give each change one owner, one branch and one rollback point. Serialize changes to shared handlers, save format, the deployed jars and test runtime. A second assistant can inspect a snapshot. Do not let two writers deploy over one game. Keep failing saves and builds private for reproducing defects.

**Exit evidence** Verified private copy, source and dependency inventory, matching restored edits, successful isolated build and a disposable launch. Report each separately. A verified copy alone leaves build and launch recovery open.

## 0.2 • Establish what is running | hours 3–5

Use [Play Survival.cmd](Play%20Survival.cmd) as the entry point. Follow [ColonyClient.java](rsprox/colony/ColonyClient.java) to the packaged server and the plugin actually loaded. The root includes older builds and other caches. Check [colony.yml](alter/colony.yml) and the running server's revision before interpreting IDs.

- Record server and client plugin hashes, Java and Gradle versions, upstream commits plus local changes, configuration, fixture ID and process start time. A jar rebuilt after startup does not prove the running process loaded it.
- Inspect [BuildClient.ps1](rsprox/colony/BuildClient.ps1) and [the server build override](rsprox/colony/build.gradle) before using them. They write into the launch directory. Build only in the isolated copy, starting with clean test output. Verify the staged jar and sideloaded plugin match the intended build.
- Start with the recorded [server tests](alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonyCoreMechanicsTest.kt). Run them again against that source snapshot. Preserve test counts, skips, assertions and errors. Test fixtures must have separate ports, order files, saves and logs. Never stop a running user session.
- Run [PartyCheck](rsprox/colony/PartyCheck.java) in an isolated native client with disposable worlds. Its engine scenario contains a real hover and click on Big bones. Other scenarios call menu actions directly. Label each path. Require the expected assertions and completion marker, then inspect exceptions and screenshots. A login proves only that the game started.
- Keep one solo fixture, one two-survivor fixture with identical current and maximum HP but visibly different kits, and one disposable save for reload, death and migration. Use fixed coordinates and inventory counts. Reset before each independent test.

**Exit evidence** One build record that connects every result to the tested code. Mark an unavailable check as blocked with its reason.

### Phase 0.2 handoff · December 19

See the [coordination board](AGENT_SYNC.md) for the reconciled build and [testing guide](tools/phase0/README.md#permanent-death-and-optional-recovery) for the death acceptance matrix. The two clean builds matched and 32 server tests passed twice. The full client run had eight passes, one failure and one blocked check. The subsequent control audit is recorded below.

Treat permanent death, voluntary movement, selective recovery and persistence as separate checks. Save and reopen a world where the player leaves everything. Separately test a player-directed recovery and reopen that world. Neither scenario revives the deceased. A failed approach cannot establish that memorials or saves are broken.

## 0.3 • Decide how control should work | hours 5–8

**Decision.** Keep direct control of every survivor through one session. Personal queues, work priorities and shared production orders are requirements for later milestones. See [Survivor control and colony orders](SURVIVOR_CONTROL.md) for the 10,000-arrow planning example and [test instructions](tools/phase0/README.md#phase-03-control-evidence) for the audit.

### Why one person still needs several characters

The current game has one human connection. [ColonyRoster](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyRoster.kt#L90) registers a separate Alter Player for each survivor. Each one owns their location, backpack, equipment, skills and actions. The connected observer follows the selected body. [Player.kt](alter/game-server/src/main/kotlin/org/alter/game/model/entity/Player.kt#L124) changes who receives panel updates. [SynchronizationTask](alter/game-server/src/main/kotlin/org/alter/game/task/SynchronizationTask.kt#L37) follows the body after movement.

| Design | What it gives us | Main cost | Phase 0 decision |
|---|---|---|---|
| One connection, direct control of any survivor | Existing switching, individual progression, offscreen work and continuity when the founder dies | Keep selection, camera and input in sync | Selected |
| One permanent leader with autonomous companions | Familiar direct control for the leader | Companions still need inventories, navigation, combat, orders and succession. Direct intervention becomes limited | Ruled out by the requirement for direct control of everyone |
| Swap everyone's data into a single body | One active avatar for the client | Pending actions, targets, damage, ownership, movement and death can follow the wrong survivor. Other bodies still need simulation | Avoid copying character state on selection |

A leader can be the default selection without changing the underlying system. Autonomy is a separate choice. A survivor can continue an assigned task after the camera moves away.

### The switching risk to test first

[PartyControls](rsprox/colony/PartyControls.java#L234) sends selection through an order file. [ColonyParty](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyParty.kt#L338) reads sequenced orders and publishes status. Native game clicks travel over the game connection. [OpObjHandler](alter/game-server/src/main/kotlin/org/alter/game/message/handler/OpObjHandler.kt#L25) uses the selected survivor when it receives a pickup.

The client already checks acknowledgement, selection, HP and camera readiness. Equal HP cannot establish whose backpack is visible. A click arriving during a switch is a **risk to reproduce**, not a confirmed explanation for any earlier failure.

**Control requirements**

- Camera, menus and selection belong to the session. Inventory, position, interaction range, action queues, damage and rewards belong to a stable survivor ID. A change of row number must never transfer ownership.
- Identify the survivor at the point an order is accepted. A delayed action either stays with that survivor or cancels for a recorded reason. It never migrates to the next selection. Never let the observer receive loot or take a turn as a fallback during a selection gap.
- During a switch, reject ambiguous actions with a visible reason. Resume after selection and the relevant panels agree. Validate again at execution. Define what happens to an open dialogue, dragged item, held spell and menu.
- Use the same eligibility, distance, inventory and outcome checks for manual and autonomous actions. A manual instruction interrupts only the intended survivor's conflicting work.
- Exercise A → B → A, immediate click before acknowledgement, delayed panel updates, detached camera, same-slot items, death during switching and offscreen completion. Repeat with both survivors at the same HP. Record the acting ID and inspect both inventories.

**Exit evidence** A trace for an accepted action, a rejected stale action and a continuing offscreen job. If a click affects the wrong survivor, stop widening coverage until the cause is isolated.

## 0.4 • Audit the interaction families | hours 8–13

### Evidence standard

Use one row per behavior and variant, such as an ordinary altar at full Prayer. Record the build, location and floor, object or item ID, menu option, acting survivor, initial state, expected outcome, source of expectation, actual result, last successful step, evidence link, severity and next test.

Keep **availability** (missing data, data present but disconnected, unhandled, supported, intentionally excluded) separate from **evidence** (source inspected, server test, native menu invocation, native mouse, reload, repeat run). Use pass, fail, blocked or untested for each check. A server pass does not change a native result. Count repeats separately from distinct variants.

1. From the active 228 cache, list the interactive objects, ground items, inventory items, NPCs and interfaces in the pilot area. Separate placements, unique IDs and unique action variants. A thousand identical trees should not hide one unusable gate.
2. After plugins initialize, capture the handlers actually registered, generic fallbacks, transformations, suppressed registration errors and duplicates. Compare them to the visible options. Include item-on-object and item-on-item separately. Inspect the static placement file and trace one entry outside Lumbridge from data to world to client. Do not bulk-enable unverified records.
3. On the isolated build, trace the input, menu action, server receipt, selection at acceptance, job interruption, route, collision, eligibility, committed change, visible update and saved state. Use a short local correlation ID and tick. Log a reason for every early return. Exclude chat content, authentication, personal names and session credentials.
4. Compare normal and failed actions. Stop after 30 minutes of an unexplained symptom and identify the missing observation. Add a diagnostic or narrow the reproduction before changing behavior. When several cases fail at the same step, investigate that shared step first.
5. Select representative variants plus one unfamiliar example outside the pilot for each broad rule. Publish counts with explicit denominators for the tested area only. Never infer world coverage from definition counts.

### Starting evidence from this review

The original review had only seven server checks. The December 19 handoff supersedes that count. Direct server calls and native clicks provide different evidence. Keep them separate.

| Priority and family | Evidence or gap | Next decisive test |
|---|---|---|
| P0 • Selection and ownership | One session, independent players. Selection and native actions travel separately. | Switch during movement, pickup and eating. Check both characters and the ground after each event. |
| P0 • Save and reload | The server passed a plane 1 and 3,005 ground items check. Native save, reload, migration and malformed save checks passed on separate fixtures. | Repeat the large upstairs case in the client. Verify focus, positions, items and jobs. |
| P0 • Item conservation | Server test gains one bowl, pot, table knife, jug and floor knife in specific cases. | Click through the native scene. Count inventory plus ground before and after. Test a wall, full pack, partial stack, repeated click, simultaneous claims, cancellation, death loot and reload. |
| P0 • Pause and death | [Orders](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyParty.kt#L458) and [settlement planning](alter/game-server/src/main/kotlin/org/alter/game/service/GameService.kt#L182) gate different work. Full safety is unproven. | Record movement, damage, projectiles, poison, timers, NPCs, jobs and clock for 20 ticks under each mode. Ensure resume fires nothing twice. Record whether combat pause is safe before relying on it. |
| P1 • Movement and access | Server test checks one staircase and selected door changes. [Fallbacks](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWorldObjectsPlugin.kt#L57) infer door pairs and landings. [Automation](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyNavigation.kt#L25) rejects upper floors. | From both sides open, walk through, close and verify blockage. Test both door halves, a gate, ladder, stairs, blocked landing and return trip. Compare manual and worker routes. |
| P1 • Static loot | The server indexed 1,963 unique placements across 1,301 chunks. | Sample outside the starting area. Check depletion, duplicate prevention, expiry and reload independently of Take. |
| P1 • Prayer | Depleted, full and boosted altar cases passed on the server. | Repeat in the native client and check bone offering separately. |
| P1 • NPCs and UI | Existing checks cover Hans's Age option, Cook dialogue and direct shop opening. | Start dialogue with a real click, advance it, switch focus, cancel, leave range and resume. Never redirect an answer to the wrong survivor. |
| P1 • Inventory and combat | Equipment, food, potions, ammo, spell and combat paths exist. Broad correctness remains unknown. | Equip, unequip with a full backpack, eat at full and low HP, deplete ammo or runes, change target, interrupt and reload. Check costs, timing and actor. |
| P1 • Colony work | [Woodcutting](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWoodcutting.kt#L28) has two log plans and a fixed store. The Draynor encounter has saved stages. | Keep one worker hauling while the other travels. Cancel and resume, block a route, recruit once, reload, verify no duplicate cost or reward. |
| P2 • Production and building | Specific water and dough checks passed. Other gathering, processing, claims and walls need current evidence. | Sample one source → tool → material → product path. Test requirements, interrupted work and resource counts. Check collision and restoration for one existing wall. |
| P1 • Give and swap | Server checks passed for handoff, partial stacks, doses and full-pack swaps. | Verify player-directed transfers in the native client. Extend to named remains when available. |

P0 means wrong ownership, loss, duplication, a broken campaign or unsafe permanent death. P1 blocks a core interaction. P2 limits coverage or polish. Escalate any row that can corrupt a save or silently move resources to the wrong person.

### Fidelity example • Ordinary altar 409 at (3222, 3215, 0)

[The current handler](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyGatheringSkillsPlugin.kt#L300) gates the kneeling animation on depleted Prayer. [The audit suite](alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonyPhase0AuditTest.kt#L217) also checks full and boosted states. Native click verification remains open.

| Initial state | Expected RuneClash behavior | Observe |
|---|---|---|
| 2/10 or 9/10, reachable | Restore to 10 once and play the successful action | Points, message, animation, timing and selected survivor |
| 10/10, reachable | Explain that Prayer is already full. No kneeling or recharge effect | No success animation, success text, XP or points added |
| Above ordinary maximum | Preserve the boost. No ordinary refill | No accidental reduction. Verify special altar rules separately |
| Blocked or interrupted before arrival | No recharge | Route feedback and absence of delayed changes |
| Rapid second click or switch | Never recharge another survivor | Both characters' points and messages, including after the next tick |

The [OSRS Wiki altar reference](https://oldschool.runescape.wiki/w/Altar) describes normal recharge and special cases. [Player reports](https://www.reddit.com/r/osrs/comments/1ly6ie8/) corroborate the full-points restriction. The exact historical wording, sound, drain timer and animation timing remain unverified for revision 228. Treat no kneeling at full points as the owner's acceptance criterion. Document intentional RuneClash differences, such as progression rates, separately from verified reference behavior. For disputed cases seek dated evidence or a directly observed reference before claiming exact parity.

## 0.5 • Reproduce, prioritize and decide | hours 13–20

Use hours 13–17 for the critical cases above. Use hours 17–20 to repeat the failures, identify shared causes and estimate the remaining work. If time runs out, label incomplete rows untested. No new content or open-ended repair work enters this window.

### What stays in scope

- **Keep and verify** movement, collision, doors, ladders, stairs, pickup and drop, inventory, equipment, interactions between items and objects, combat, prayer, skilling, crafting, survivor autonomy, storage, construction, saving and loading.
- **Keep for later** survivor-to-survivor item sharing, original colony objectives, regional achievements and the minimum dialogue needed for new encounters. The [Draynor encounter](alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyRecruitment.kt) is useful evidence for staged progress and one-time rewards.
- **Exclude from parity work** Jagex's original quests and achievement diaries, MMO trade negotiations, Grand Exchange, global banking, traditional shops, membership, matchmaking, civilian population restoration, quest prerequisites, most minigames and exhaustive boss or item recreation. Keep inherited code available until dependencies have been traced. Exclusion does not authorize deletion.

### Survivor sharing remains a requirement

One person should be able to direct a nearby handoff during combat. The existing admin give command creates items and cannot establish that a handoff is safe. Record the following future acceptance tests now.

- A carries 100 arrows, B carries 5. Give 30. Expect 70 and 35, with 105 total. Repeat for runes, a portion of a food stack where applicable, individual food items and a partially used potion. Preserve doses, charges and other relevant metadata.
- Transfer a newly looted weapon. Distinguish handing over an item from equipping it. Check requirements when equipping. A proposed swap with two full inventories must exchange both items together or change neither.
- A failed handoff must leave both inventories unchanged. Cover insufficient quantity, full recipient, missing stack, death, movement, obstructed reach, selection change, repeated input and save/reload. A successful transfer happens exactly once. No requirement for a second human to accept.
- **Proposed defaults to decide later** Require local reach on the same floor, allow a handoff during combat, and preserve existing attack and consumption delays. Decide exact range, movement, action cost, equipped-item handling and who pauses work before implementation.

### Phase 0 decision at hour 20

| Decision | Evidence |
|---|---|
| Continue with the existing control model | Recovery drill succeeds, both survivors can be controlled predictably, core actions work through native input, reload preserves state, critical cases repeat on the same build and no known P0 failure remains. |
| Extend investigation once, up to hour 40 | A specific blocking failure is reproducible. Its cause is narrowed to a shared component, with a named test, cost cap, rollback and proposed repair. Obtain approval before code changes. |
| Pause further spending | Critical data or ownership failures remain unexplained, the build cannot be reproduced, or routine interactions still require isolated guesses after the cap. Compare a fixed-leader design against exactly the same scenarios before considering a rewrite. |

**Minimum repeatable demonstration** In a disposable campaign, collect a table item and a floor item, open and traverse a door, climb and return, test depleted and full Prayer, switch between two survivors, let one continue a job, save one upstairs, reload, and compare both inventories, locations, focus and the ground. Repeat from a fresh start and a saved start. Record failures even if a later run succeeds.

**Deliverables for the decision** Recovery and build evidence, interaction register with counts and unknowns, a small set of reproducible failures, a ranked list of shared repairs with costs, and a recommendation. Record whether each result came from inspection, server tests, an invoked client menu, a native mouse click or a reload. Do not mark the whole phase passed on the basis of a single successful run.

### Handoff for each approved repair

Record the observed failure, intended rule, supporting evidence and scope. Name the affected files and the systems that must stay unchanged. Establish a failing check, make the smallest shared correction, test the original case plus a different object or location, rerun the affected server and native scenarios, and record the rollback reference. Ask for approval under [the project workflow](AI_MUST_READ.md) before implementing changes. Keep new content frozen until the owner reviews the outcome.
