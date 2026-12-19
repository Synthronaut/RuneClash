# RuneClash — Agent Coordination Board (`AGENT_SYNC.md`)

Shared lightweight handoff file between **Gemini** and **ChatGPT / Codex**. Read this and check `git status` before editing shared files or rebuilding jars.

## 1. Repository & GitHub Baseline
- [GitHub main](https://github.com/Synthronaut/RuneClash) contains the Phase 0.2 runner at `16b086c` and reconciled game source at `c42e691`. Read `git log -1` and check the remote before starting work.
- **What GitHub stores:** Root docs, launch scripts, custom client/launcher sources (`rsprox/`), and the **changed/added files** inside `alter/` and `runelite/` (restored over pinned upstream commits via `python tools/source_backup.py --restore`).
- **What stays local (excluded by `.gitignore`):** rev 228 cache, monster JSON data, saves, logs, jars/builds, local Java 21 / Gradle 8.11 setup.
- **Safety rules:**
  1. Never push saves, logs, caches, or secrets to GitHub.
  2. Never kill/close a running user game window or server.
  3. Never run two writers over the same file or deployed jar at once.
  4. Always separate **In-Engine Server Test** results from **Live Native Client** results.

### Current handoff · December 19

**Phase 0.3 decision.** Keep one session with independent survivors, direct control of anyone, personal queues, priorities and autonomous shared work. The [control plan](SURVIVOR_CONTROL.md) defines the requested 10,000 mithril arrow order and a proposed first 30-arrow demonstration. Production planning is future work. No gameplay change or deployment accompanied this audit.

- The [control checks](tools/phase0/README.md#phase-03-control-evidence) extend the server suite to 33 cases. In the server trace, Take with no actor left the item on the ground. After a valid request under ID 41, focus moved to 73 before completion. Counts for 41, 73 and observer were 1, 0 and 0.
- In native run `control-684cdfe`, Rowan issued a target of one log. The client switched to Briar in Varrock. A replay of sequence 1 after acknowledgement 2 did not increase the target. Elin delivered one log in Lumbridge and earned 100 Woodcutting XP. This demonstrates distant work on one specialized plan.
- The equal-HP fixture blocked inventory and scene presses before acknowledgement after camera detachment. Its assertions passed but `control-684cdfe` recorded one failed status file replacement, making the overall equal case fail. An offline replay held input when the inventory token lagged and cleared stale input when the roster shrank during a switch. Live death timing and delayed native packets remain open.
- The [Windows file diagnostic](tools/phase0/diagnostics/StatusProbe.java) reproduced AccessDeniedException during concurrent reads. Investigate party status publication before relying on it for additional commands. Preserve the distinction between file orders and native packets. No evidence yet ties this warning to the death approach failure.

Final local run `control-64cdf5c` passed 33/33 server tests, both targeted native scenarios and the offline roster replay. It had no status write errors and four cache overlay warnings. The compiled game, launcher and plugin outputs matched `control-684cdfe`. This was a targeted repeat, not a rerun of the entire Phase 0.2 client suite. The earlier file warning remains open. Review the control decision before beginning Phase 0.4.

### Phase 0.2 evidence before the control audit

The historical batches below have been included in source control. Check with other active writers before editing shared files.

- All 66 changed source and test files in `c42e691` matched the hashes from local run `1219-104806-9d01`. Two clean revision 228 builds matched all 21 output files. The same 32 server checks passed twice. The baseline includes Gemini's server batches and concurrent native Build tab work.
- The default native run passed eight checks, failed the commanded approach after death and blocked the dependent reload. A repeat reproduced the movement failure. Elin remained idle at (3222, 3221) after a test click toward (3225, 3218). Rowan died at (3224, 3218). Trace the actual click target, camera, control acknowledgement and server movement before attributing a cause. No automatic rescue or looting is expected.
- Both native Big bones clicks transferred the staged item. The repeat also reported a failed `party.tmp` to `party.txt` update, so the overall repeat engine case failed. Neither death run logged that error. Investigate independently. Cache overlay warnings for 12/89 remain open.
- [Permanent death and optional recovery](tools/phase0/README.md#permanent-death-and-optional-recovery) supersedes the old visit requirement. Named remains and memorial construction are pending. Server checks of the legacy behavior cannot close these requirements.
- The experimental revision 243 reader changes and `Rev243CacheProbeTest` are tracked. The local probe recorded `INIT_FAIL BufferUnderflowException`. It is outside the 32 tests. No upgrade is confirmed. Keep downloaded reference files, caches and logs private.

## 2. Historical file ownership · December 19 before reconciliation
- **ChatGPT / Codex uncommitted working tree (as of 2026-12-19 06:31 AM) — UNTOUCHED by Gemini:**
  - `AI_MUST_READ.md`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyParty.kt`
  - `alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonyCoreMechanicsTest.kt`
  - `rsprox/colony/CONTROLS.md`
  - `rsprox/colony/ColonyClient.java`
  - `rsprox/colony/PartyCheck.java`
  - `rsprox/colony/PartyControls.java`
  - `rsprox/colony/SettlementBuild.java`
- **Construction files — UNTOUCHED by Gemini:**
  - `ColonySettlement.kt`, `ColonyStructureCatalog.kt`, `ColonyPlacement.kt`, `ColonyWorldEdits.kt`, `ColonyHomeTravel.kt`, `SettlementBuild.java`
- **Gemini active batches (2026-12-19):**
  - `AGENT_SYNC.md` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonySave.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyGatheringSkillsPlugin.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyProcessingSkillsPlugin.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyStaticItemSpawnsPlugin.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWorldObjectsPlugin.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWorldInteractionsPlugin.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonySkillGuides.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyHandoff.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonySlayer.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyWoodcutting.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyRecruitment.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyLootPlugin.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyCommands.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/interfaces/gameframe/tabs/skills/skillguides/SkillGuide.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/interfaces/gameframe/tabs/skills/skillguides/SkillGuidesPlugin.kt`
  - `alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonyPhase0AuditTest.kt` (new)
  - `alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonySkillGuideTest.kt` (new)
  - `alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonySystemsAuditTest.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/combat/specialattack/weapons/ColonySpecialAttacksPlugin.kt` (new)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/combat/specialattack/SpecialAttacks.kt`
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/combat/specialattack/weapons/` (`DragonDaggerPlugin.kt`, `ArmadylGodswordPlugin.kt`, `AbyssalDaggerPlugin.kt`, `AbyssalBludgeonPlugin.kt`)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/combat/` (`CombatConfigs.kt`, `CombatPlugin.kt`, `formula/MagicCombatFormula.kt`, `strategy/MagicCombatStrategy.kt`)
  - `alter/game-plugins/src/main/kotlin/org/alter/plugins/content/interfaces/gameframe/tabs/combat_options/AttackTabPlugin.kt`
  - `alter/game-api/src/main/kotlin/org/alter/api/ext/PlayerExt.kt`
  - `alter/game-plugins/src/test/kotlin/org/alter/plugins/content/runeclash/ColonySpecialAttackTest.kt` (new)
  - `alter/game-server/src/main/kotlin/org/alter/game/model/region/ChunkSet.kt`
  - `alter/game-server/src/main/kotlin/org/alter/game/model/entity/Player.kt`
  - `alter/game-server/src/main/kotlin/org/alter/game/model/move/GroundItemRouteAction.kt`
  - `alter/game-server/src/main/kotlin/org/alter/game/plugin/PluginRepository.kt`
  - `alter/game-server/src/main/kotlin/org/alter/game/message/handler/` (`ClickMapHandler`, `IfButton1Handler`, `IfButtonTHandler`, `OpLocHandler`, `OpLocTHandler`, `OpNpcHandler`, `OpNpcTHandler`, `OpObjHandler`, `OpObjTHandler`, `OpPlayerHandler`, `ResumePCountDialogHandler`, `ResumePNameDialogHandler`, `ResumePObjDialogHandler`, `ResumePStringDialogHandler`, `ResumePauseButtonHandler`)

## 3. Phase 0 Priority Queue
| Priority | Area | Owner | Server-Tested | Live-Client-Tested | Notes |
|---|---|---|---|---|---|
| P0 | Save/reload floor height (`member.<id>.plane`) & remove 3,000 ground item cap | Gemini | PASS (3,005 items + plane 1) | Untested | `ColonySave.kt` |
| P0 | Selection gap & observer isolation + mid-dialogue `TriggerOnDialogAbort` | Gemini | PASS | Untested | All action/dialog handlers + `Player.kt` |
| P0 | Partial-stack static ground-item respawn conservation | Gemini | PASS (`left > 0` safe) | Untested | `GroundItemRouteAction.kt` |
| P0 | Settlement planning 20-tick freeze & action blocking | Gemini | PASS | Untested | `GameService` / handler gating |
| P0 | **Manual Pause (`P` key) full combat/NPC/timer freeze** | Gemini | PASS (20 ticks frozen, camera/storage/panel sync live) | Untested | `World.isColonyFrozen`, `GameService.kt`, `PlayerCycleTask.kt`, `ColonyParty.kt`, 15 handlers (`IfButton1Handler` allows `12, 15, 192` storage panels & UI chrome) |
| P0 | **Equal-HP survivor switch sync token (varp `3999`)** | Gemini | PASS (`UpdateInvFull(93)` before `VarpLarge(3999, id)`) | PASS for keyboard 1 → 2 → 1 and distinct kits. Mid-switch clicks untested | `Player.kt`, `ColonyParty.kt`, `PartyControls.java` |
| P1 | Combat & Death audit (melee, ranged ammo, magic runes, prayers, target switch, interrupt, death gear + memorial bones reload) | Gemini | PASS | Commanded approach failed twice. Reload blocked. Named remains pending | `ColonyCombatAndSkillingTest.kt` (no shops/town NPCs per owner) |
| P1 | Full skilling audit (WC, Mining, Fishing, FM+Cook on lit fire, Smelt+Smith, Fletch+Craft, Herblore+Potion drink) | Gemini | PASS | Untested | `ColonyCombatAndSkillingTest.kt` |
| P1 | Altar full-prayer & boosted-prayer fidelity (no kneel anim `645` at full/boosted) | Gemini | PASS (2/10, 10/10, 12/10) | Untested | `ColonyGatheringSkillsPlugin.kt` |
| P1 | Lazy global static ground item spawns (`item_spawns.yml`, 1,981 rows) | Gemini | PASS (1,963 unique / 1,301 chunks) | Untested | `ChunkSet.kt` + `ColonyStaticItemSpawnsPlugin.kt` |
| P1 | Global 2-tile gates, stiles, trapdoors, underground ladders (`z ± 6400`) | Gemini | PASS | Untested | `ColonyWorldObjectsPlugin.kt` |
| P1 | Iconic Lumbridge world loop (dairy cow, sheep, spinning wheel wool+flax, windmill multiloc `1781`→flour→dough→bread) | Gemini | PASS | Untested | `ColonyWorldInteractionsPlugin.kt` + `ColonyProcessingSkillsPlugin.kt` |
| P1 | Lumbridge → Draynor access & interaction audit | Gemini | PASS (65/66 bound) | Untested | Only `2881(Prison Gate):Open` unbound |
| P1 | **Skills tab hover XP, dynamic editable Skill Guides (`119`), & level-up/unlock chat** | Gemini | PASS (5/5 `ColonySkillGuideTest`) | Untested | `ColonySkillGuides.kt`, `SkillGuide.kt`, `SkillGuidesPlugin.kt`, `ColonyParty.kt`, `PartyControls.java` |
| P1 | **Batch 2A — Colony woodcutting & Draynor recruitment hardening** | Gemini | PASS (`ColonySystemsAuditTest`) | Untested | Dragon/Infernal/Crystal/3rd-age axes, reroute+blacklist & full-pack haul, floor-height guards on withdraw & Draynor recruitment |
| P1 | **Batch 2B — Survivor atomic item handoff & full-pack swap** | Gemini | PASS (`ColonySystemsAuditTest`) | Untested | `ColonyHandoff.kt`, `OpPlayerTHandler.kt` (`149:0` mid-combat safe), `/handoff`, `/swap` |
| P1 | **Batch 2C — Live Slayer task system & persistence** | Gemini | PASS (`ColonySystemsAuditTest`) | Untested | `ColonySlayer.kt`, `ColonyLootPlugin.kt`, `ColonySave.kt` (`member.<id>.slayer`), `/slayer` |
| P1 | **Special Attack Overhaul (rev 228 `Enum 906`) + Powered Staves + Twinflame Staff** | Gemini | PASS (5/5 `ColonySpecialAttackTest`) | Untested | Spec bar `593:37` + orb `Varbit 5314`, button `593:38`, all 262 non-shield `Enum 906` IDs, 4 legacy weapon fixes, Tumeken's Shadow / Sang / Accursed powered staves, Twinflame (`30634`) +40% echo hit |
| P1 | Native Build tab inside OSRS menu block | ChatGPT | N/A | In progress | `SettlementBuild.java`, `PartyControls.java` |

The entries below preserve earlier observations. Their pending commit lists and lock notes are historical.

## 4. Handoff Log
- **2026-12-19 10:21 AM (Gemini):** Completed the **Special Attack Overhaul** against rev 228 `Enum 906` + `Enum 1739` (`262` non-shield weapon IDs), fixed `593:37` bar / `Varbit 5314` orb hiding & `593:38` binding / unequip reset / Granite maul instant-hit / low-energy rejection, fixed 4 existing weapon plugins (DDS, AGS, Abyssal dagger, Abyssal bludgeon), wired powered staves (Tumeken's shadow 3x bonus, Sanguinesti, Accursed sceptre), and wired **Twinflame staff (`30634`)** +40% echo hit passive on Standard Strike/Bolt/Blast/Wave spells. All 6 Construction files untouched.
  - **Server tests (in-engine, separate JVMs — 32/32 PASS, 0 failures, 0 errors, 0 skipped):**
    - `ColonySpecialAttackTest`: **5/5 PASS** (`colony.test.port=43609`, `0.649s`)
    - `ColonySystemsAuditTest`: **3/3 PASS** (`colony.test.port=43607`, `0.437s`)
    - `ColonySkillGuideTest`: **5/5 PASS** (`colony.test.port=43605`, `0.74s`)
    - `ColonyCoreMechanicsTest`: **7/7 PASS** (`colony.test.port=43599`, `12.988s`)
    - `ColonyPhase0AuditTest`: **7/7 PASS** (`colony.test.port=43601`, `6.435s`)
    - `ColonyCombatAndSkillingTest`: **5/5 PASS** (`colony.test.port=43603`, `2.954s`)
  - **Built jar (`ColonyLocal.jar` unchanged from `08:33:26`):**
    - `rsprox/colony/game-server-0.0.5-all.jar`: `65,449,366` bytes, `12/19/2026 10:21:35`, SHA-256 `E5583769DBA6E4DA6CACBF6E94B3DCDFD8434ACC5C3B7DC68C12C5E8CACCC82D`.
  - **New files to review before GitHub commit:** `ColonySpecialAttacksPlugin.kt`, `ColonySpecialAttackTest.kt` (plus previous untracked batches).
  - **Pending user decision (post-rev-228 content):** Rev 228 cache stops at Feb 2025 (Royal Titans / `Twinflame staff`). May 2025+ content (`Oathplate`, `Soulflame horn`, `Yama`, `Eye of Ayak`, `Confliction gauntlets`, `Avernic treads`, `Earthbound tecpatl`) requires either Option A (OpenRune cache asset backporting into rev 228) or Option B (full protocol/revision upgrade to rev 231+).
- **2026-12-19 09:15 AM (Gemini):** Completed Engineering Batches **2A** (Woodcutting/Recruitment hardening), **2B** (atomic survivor item handoff & full-pack swap + native `OpPlayerT` mid-combat safety), and **2C** (live Slayer assignment, NPC death kill tracking, completion bonus/streak/points, Skill Guide live refresh, save/reload persistence, and `/slayer` `/handoff` `/swap` commands). All 6 Construction files untouched.
  - **Server tests (in-engine, separate JVMs — 27/27 PASS, 0 failures, 0 errors, 0 skipped):**
    - `ColonySystemsAuditTest`: **3/3 PASS** (`colony.test.port=43607`)
    - `ColonySkillGuideTest`: **5/5 PASS** (`colony.test.port=43605`)
    - `ColonyCoreMechanicsTest`: **7/7 PASS** (`colony.test.port=43599`)
    - `ColonyPhase0AuditTest`: **7/7 PASS** (`colony.test.port=43601`)
    - `ColonyCombatAndSkillingTest`: **5/5 PASS** (`colony.test.port=43603`)
  - **Built jar (`ColonyLocal.jar` unchanged from `08:33:26`):**
    - `rsprox/colony/game-server-0.0.5-all.jar`: `65,425,971` bytes, `12/19/2026 09:15:14`, SHA-256 `93F575E98E9250C21545A57E794AA1445B0B5FFEE3DBA93ED53C2F40DDE0F3FD`.
  - **New files to review before GitHub commit:** `ColonyHandoff.kt`, `ColonySlayer.kt`, `ColonySystemsAuditTest.kt` (plus previous untracked batch).
  - **Next:** Manual live-client play-test OR clean GitHub checkpoint (`python tools/source_backup.py`).
- **2026-12-19 08:33 AM (Gemini):** Implemented Skills tab (`320`) hover XP tooltip hardening (`Varbit 4181 = 0`), dynamic/editable native OSRS Skill Guides on interface `119` (with CS2 `2523` scrollbar, Slayer task top header, live survivor switch & kill refresh, Affinity/Focus highlight, pause-safe browsing, and `Switch View` to vanilla `860`), and level-up + unlock chat messages driven by the single `ColonySkillGuides` registry (`setLevelUpLogic` in `SkillGuidesPlugin.kt`). All 6 Construction files untouched.
  - **Server tests (in-engine, separate JVMs, separate from live client — 24/24 PASS):**
    - `ColonySkillGuideTest`: **EXIT=0** (5 test methods, `colony.test.port=43605`).
    - `ColonyCoreMechanicsTest`: **EXIT=0** (`colony.test.port=43599`).
    - `ColonyPhase0AuditTest`: **EXIT=0** (`colony.test.port=43601`).
    - `ColonyCombatAndSkillingTest`: **5/5 PASS**, `0` failures, `0` errors (`colony.test.port=43603`, 0 real `ERROR` log lines).
  - **Built & installed jars:**
    - `rsprox/colony/game-server-0.0.5-all.jar`: `65,402,284` bytes, `12/19/2026 08:33:23`, SHA-256 `C16F644D503CDA2199D6E38FC4F8B18C51C07BBBBC5AF9CDF4AC81C919E722C2`.
    - `rsprox/colony/ColonyLocal.jar` & `~/.rlcustom/sideloaded-plugins/ColonyLocal.jar`: `131,935` bytes, `12/19/2026 08:33:26`, SHA-256 `9D8B40AF3FC7E1907BBB90E9487C61F16314F114436C5A14234BD172426F447F`.
  - **New files to review before GitHub commit:** `ColonySkillGuides.kt`, `ColonySkillGuideTest.kt` (in addition to previous untracked batch).
  - **Next:** Manual live-client play-test via `Play Survival.cmd` (verify hovering skills for XP, clicking skills for dynamic `119` guide & scrolling, `Switch View` -> `860`, and level-up/unlock chat messages).
- **2026-12-19 08:14 AM (Gemini):** Completed P0 manual pause freeze, P0 varp `3999` equal-HP switch sync token, and full Combat / Death / Skilling audit (skipping shops/town NPCs per user direction; all 6 Construction files untouched).
  - **Server tests (in-engine, separate JVMs, separate from live client — 19/19 PASS, 0 `ERROR` logs):**
    - `ColonyCombatAndSkillingTest`: **5/5 PASS**, `0` failures, `0` errors (`colony.test.port=43603`).
    - `ColonyPhase0AuditTest`: **7/7 PASS**, `0` failures, `0` errors (`colony.test.port=43601`).
    - `ColonyCoreMechanicsTest`: **7/7 PASS**, `0` failures, `0` errors (`colony.test.port=43599`).
  - **Built & installed jars:**
    - `rsprox/colony/game-server-0.0.5-all.jar`: `65,368,126` bytes, `12/19/2026 08:14:31`, SHA-256 `2039EEF8FDB3B4209783C136876E7F8561199CF08BFFED6746923D5F29F941B1`.
    - `rsprox/colony/ColonyLocal.jar` & `~/.rlcustom/sideloaded-plugins/ColonyLocal.jar`: `131,921` bytes, `12/19/2026 08:14:34`, SHA-256 `28988393236CA85088B6237124FEF718635740E2464E41C795F282078DC7D8A1`.
  - **New files to review before GitHub commit (`python tools/source_backup.py`):** `AGENT_SYNC.md`, `ColonyStaticItemSpawnsPlugin.kt`, `ColonyWorldInteractionsPlugin.kt`, `ColonyPhase0AuditTest.kt`, `ColonyCombatAndSkillingTest.kt`.
  - **Note on shops/town NPCs:** Traditional shops/town NPCs are excluded from Survival scope and were skipped here.
  - **Next:** Manual live-client play-test via `Play Survival.cmd`.
- **2026-12-19 06:41 AM (Gemini):** First P0/P1 batch (`ColonySave.kt`, altar fidelity, lazy `item_spawns.yml`, 2-tile gates/stiles/trapdoors/underground ladders). `ColonyPhase0AuditTest` 4/4 PASS, `ColonyCoreMechanicsTest` 7/7 PASS, `placements=67 boundOpts=65 unboundOpts=1 gates=27 stiles=1 trapdoors=2 staticSpawns=1963 unboundSample=[2881(Prison Gate):Open]`. Jar `FF5100110F8675BB365CB4DE4CA4841F46B7897455C6EEE56768EAF8AFF22875`.
