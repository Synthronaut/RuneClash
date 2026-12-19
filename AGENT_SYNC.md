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
- **2026-12-19 02:34 PM (Gemini):** Fixed all **Magic, Vengeance, Ancient Magicks, Curses, Hearts, Venom, Antifire/Dragonfire, & Food-Facing** gaps in the rev 243 sandbox (`upgrade/alter-243`; live rev 228 and all 6 Construction files untouched).
  - **Core fixes:**
    1. `MagicSpells.kt`: changed `canCast` level check from `getBaseLevel(Skills.MAGIC)` to `getCurrentLevel(Skills.MAGIC)` so Magic boosts unlock higher spells and drains restrict casting.
    2. `Foods.kt`: removed `p.resetFacePawn()` on eat so eating mid-combat keeps facing your target.
    3. `Poison.kt`, `PoisonPluginPlugin.kt`, `mechanics/poison/PawnExt.kt`, `ColonyPotionsPlugin.kt`: `Poison.isImmune` now respects active antipoison immunity (`POISON_TICKS_LEFT_ATTR < 0`); added escalating **Venom** (`6 -> 8 -> ... -> 20` every `30` ticks via `VENOM_TIMER`, `HitType.VENOM`, venom orb); ordinary antipoison/superantipoison/antidote/sanfew downgrade active Venom to Poison `6`, while Anti-venom / Anti-venom+ / Extended anti-venom+ cure Venom completely and grant venom immunity (`VENOM_IMMUNITY_TICKS_ATTR`).
  - **New [ColonyMagicEffectsPlugin.kt](upgrade/alter-243/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyMagicEffectsPlugin.kt) + hooks:**
    - **Lunar Vengeance:** lvl 94 Magic, runes (`4 Astral, 2 Death, 10 Earth`), `50`-tick (30s) cooldown, varbit `2450`, **75% recoil** wired in `combat/PawnExt.kt` (`"Taste vengeance!"`), cleared on death.
    - **Imbued Heart (`20724`) & Saturated Heart (`27641`):** `+10%+1` (`700`-tick CD) / `+10%+4` (`500`-tick CD + divine Magic lock).
    - **Standard Curses & Freezes (`Confuse`, `Weaken`, `Curse`, `Vulnerability`, `Enfeeble`, `Stun`, `Bind`, `Snare`, `Entangle`):** routed cleanly inside `CombatSpellsPlugin.kt` (zero duplicate spell bindings — caught `Spell is already bound` errors in test log).
    - **Ancient Magicks & Sanguinesti (`MagicCombatStrategy.kt`):** Ice freeze (`8/16/24/32` ticks + freeze immunity), Blood 25% heal, Smoke poison (`2/4`), Shadow Attack drain (`10%/15%`), 3×3 Burst/Barrage AoE splash (up to 8 nearby NPCs), Sanguinesti 1/6 chance 50% heal.
    - **Dragonfire mitigation (`ColonyMagicEffects.mitigateDragonfire`):** `0` with Super Antifire or Shield+Antifire, capped `10` with Shield or Antifire alone, raw `65` with neither.
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyMagicAndDebuffsTest` **5/5 PASS** (`-Dcolony.port=43633`, 0 duplicate spell errors), `ColonyConsumablesTest` **3/3 PASS** (`-Dcolony.port=43631`, 0 failures, 0 errors).
  - **Built sandbox server jar (copied cleanly; `ColonyLocal.jar` unchanged at `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,603,244` bytes, SHA-256 `13434E1D0D03C73B59D422BCF08FB3EA7F3105562C4D6FD1752E833A285323BA`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
- **2026-12-19 02:23 PM (Gemini):** Completed **Consumables, Buffs/Debuffs, & Stat Decay Overhaul** in the rev 243 sandbox (`upgrade/alter-243`; live rev 228 and all 6 Construction files untouched).
  - **Root-cause bugs fixed:**
    1. Added missing stat boost decay (`100` ticks, `150` with `Preserve`), drained stat recovery (`100` ticks, `50` with `Rapid Restore`), passive HP regen (`100` ticks, `50` with `Rapid Heal`), `DIVINE_POTION_TIMER` (500-tick lock + reset on expiry), `ANTIFIRE_TIMER` (decrement + 50-tick warning + expiry), `STAMINA_BOOST` expiry varbit `25`, `PRAYER_REGEN_TIMER`, `MENAPHITE_REMEDY_TIMER`, and `DELAYED_HEAL_TIMER` in new [ColonyStatDecayPlugin.kt](upgrade/alter-243/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyStatDecayPlugin.kt) (initialized on survivor spawn in `ColonyRoster.kt` and cleared on death).
    2. Fixed Run Energy scale bug in `ColonyPotionsPlugin.kt` (was clamping to `100.0` instead of `0..10000` scale; Energy `+1000`, Super Energy `+2000`, Stamina `+2000` + `STAMINA_BOOST = 200` + varbit `25`).
    3. Fixed `curePoison` to start `POISON_TIMER` so immunity ticks down/expires; added Super Restore stat recovery to `Sanfew serum`.
    4. Fixed `Foods.kt` & `ColonyConsumablesPlugin.kt` additive `ATTACK_DELAY` (`+3` normal, `+2` Karambwan) and safe `timers.has(ATTACK_DELAY)` guard (caught `TimerMap.get()` NPE in test).
  - **Expanded catalog (verified against rev 243 `item.rscm`):**
    - `ColonyPotionsPlugin.kt`: **196** potion dose IDs (all 8 Divine potions with 10 HP cost & 500-tick lock, Combat, Restore, Blighted super restore, Zamorak/Ancient/Forgotten brews, Guthix rest → empty cup `1980`, Prayer regeneration potion `30125..30134`, Menaphite remedy `27202..27211`, Antidote+/++, Anti-venom+/Extended anti-venom+, Extended/Super/Extended Super antifire, Agility/Fishing/Hunter potions).
    - `ColonyConsumablesPlugin.kt`: **66** consumable IDs (multi-bite Cakes, Pizzas, Pies with skill boosts & Pie dish `2313`, Varlamore delayed-heal Hunter meats `29128..29152` + Moonlight antelope poison cure, Potatoes, Stews, Blighted manta/angler/karambwan, Purple sweets, Jug of wine, Beer, Dwarven stout, Wizard's mind bomb, Chef's delight, Dragon bitter).
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyConsumablesTest` **3/3 PASS** (`-Dcolony.port=43631`, `196` potion IDs + `66` consumable IDs verified), `ColonyCombatAndSkillingTest` **5/5 PASS** (`-Dcolony.port=43621`, 0 failures, 0 errors).
  - **Built sandbox server jar (copied cleanly; `ColonyLocal.jar` unchanged at `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,584,660` bytes, SHA-256 `301AA5032ED1F7AB42F08C2544AD13FAA92AE6980E1A34C39E3124775E45F1A1`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
- **2026-12-19 02:16 PM (Gemini):** Implemented **Physical Storage** (location-bound chests, native OSRS `12`/`15` UI, direct equip/unequip, atomic reservations, local-only autonomous base pulling, ledger, & save persistence) in the rev 243 sandbox (`upgrade/alter-243`; live rev 228 and all 6 Construction files untouched).
  - **Server container binding (`Player.kt`, `IfButtonDHandler.kt`):** Added `bindPhysicalStorage`/`unbindPhysicalStorage` binding a physical chest's `ItemContainer` directly to `Player.bank` (`BANK_KEY = 95`), switched `syncDirtyPanels()` to `writePanel(...)` for `95`, closed/unbound chests on survivor switch, and routed paused drag swaps on `12`/`15` to `controlledSurvivor`.
  - **Native OSRS chest UI (`Bank.kt`, `BankPlugin.kt`, `BankBoothsPlugin.kt`, `BankerPlugin.kt`):** Set physical chest title/tooltip and forced `bank.dirty` on open; prevented attributed items (`ItemAttribute.FALLEN_SURVIVOR_ID`) from merging into ordinary bone stacks on deposit/withdraw; removed debug spam; guarded `activeStorageId` in `colonyMode`; fixed RSProt 1-based `opt` for direct equip/unequip (`15:4` + `12:76..86`); disabled vanilla global bank access on booths/bankers in `colonyMode` (opens a local physical chest only if registered at/near that booth).
  - **Core system & wiring (`ColonyStorage.kt`, `ColonyStoragePlugin.kt`, `ColonyWoodcutting.kt`, `ColonyCommands.kt`, `ColonySave.kt`, `ColonyParty.kt`):** Physical world chests using object `4483` (cache actions verified: `[Use, Collect]`), reach enforcement + auto-close on move/death, atomic reservations + `planBasePull(...)` (strictly local radius, rolls back on shortfall, auto-releases on cancel/death), woodcutting `onStoreDeliver` depositing harvested logs into Home Stockpile Chest, `/storage`, `/ledger [item]`, `/chest [name]`, `/openstorage` commands, and full `storage.chests` persistence in `world.dat` (including `:F<fallenId>`).
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyStorageTest` **PASS** (`-Dcolony.port=43629` — locality, direct equip, `FALLEN_SURVIVOR_ID` preservation, reservations, death conservation, ledger, save/reload), `ColonyCoreMechanicsTest` **7/7 PASS** (`-Dcolony.port=43611`, 0 failures, 0 errors).
  - **Built sandbox server jar (copied cleanly; `ColonyLocal.jar` unchanged at `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,548,410` bytes, SHA-256 `E83B13D1FC479272BC3D010DC2DA6A1A1ACCC61EC9CD3A8FE24740B05147AB9D`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
  - **Remaining next steps:** Stage 3 cutover (merge rev 243 sandbox into live `alter/` + `rsprox/colony/`) after user live play-test sign-off.
- **2026-12-19 02:04 PM (Gemini):** Wired **Crystal Armor + Bowfa**, **Wilderness +50% PvM Weapons**, and **Wilderness / Crystal Bosses** in the rev 243 sandbox (`upgrade/alter-243`; live rev 228 and all 6 Construction files untouched).
  - **Crystal Armor + Bowfa (`CombatConfigs.kt`, `RangedCombatStrategy.kt`, `RangedCombatFormula.kt`):** Bow of faerdhinen (`25865` + corrupted variants) fires ammo-free at range 10; Crystal armor set bonus applies helm (+5% acc / +2.5% dmg), body (+15% acc / +7.5% dmg), legs (+10% acc / +5% dmg) → full set **+30% accuracy / +15% max hit** when wielding Bowfa or Crystal bow.
  - **Wilderness +50% PvM Bonus (`MeleeCombatFormula.kt`, `RangedCombatFormula.kt`, `MagicCombatFormula.kt`):** `Viggora's`/`Ursine chainmace`, `Craw's`/`Webweaver bow` (ammo-free range 10), and `Thammaron's`/`Accursed sceptre` deal **1.5× accuracy and max hit** vs NPCs while inside the Wilderness (`getWildernessLevel() > 0`).
  - **Bosses & Drops (`ColonyRev243BossesPlugin.kt`):** Added combat defs, loot tables, and spawns for **Vet'ion (`6611`)** (Voidwaker blade `27684`), **Venenatis (`6610`)** (Voidwaker gem `27687`), **Callisto (`6609`)** (Voidwaker hilt `27681`), **Revenant dragon (`7940`)** (all 6 Wilderness weapons + Voidwaker `27690`), and **Corrupted Hunllef (`9035`)** (Bowfa `25865`, Blade of saeldor `23995`, Crystal helm/body/legs `23971`/`23975`/`23979`).
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyRev243ContentTest` **5/5 PASS** (`43627`, 0 failures, 0 errors), `ColonyCombatAndSkillingTest` **5/5 PASS** (`43621`, 0 failures, 0 errors).
  - **Built sandbox server jar (copied cleanly; `ColonyLocal.jar` unchanged at `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,507,707` bytes, SHA-256 `B2ECA89891DE8ECA9A7F49AC2A2BF0DDEFF98913A4FB644A3BB69B5CFD002E53`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
  - **Remaining next steps:** (1) Colony Demand Orders & Physical Storage Ledger, (2) Stage 3 cutover after user live play-test sign-off.
- **2026-12-19 02:00 PM (Gemini):** Wired **rev 243 Bosses & Endgame Gear** in the rev 243 sandbox (`upgrade/alter-243`; live rev 228 and all 6 Construction files untouched).
  - **Bosses ([ColonyRev243BossesPlugin.kt](upgrade/alter-243/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyRev243BossesPlugin.kt)):** Registered `NpcCombatDef` stats, authentic `LootTable`s, and Gielinor spawns for **Yama (`14176`)** at Demonic Ruins (drops Oathplate helm/chestplate/platelegs + **Soulflame horn `30759`** + Rigour/Augury scrolls), **Doom of Mokhaiotl (`14707`)** in Deep Taverley (drops **Eye of Ayak `31113`**, **Confliction gauntlets `31106`**, **Avernic treads `31088`/`31097`**), **Branda the Fire Queen (`14148`)**, and **Eldric the Ice King (`14147`)** in Edgeville Dungeon (drop **Twinflame staff `30634`**, **Earthbound tecpatl `30957`**, Preserve/Piety scrolls).
  - **Gear & Special Attacks:**
    - `Eye of Ayak (31113)`: 3-tick powered magic wand (`CombatConfigs.kt`, `MagicCombatFormula.kt`, `MagicCombatStrategy.kt`), plus 50% spec lowering target Magic level (`ColonySpecialAttacksPlugin.kt`).
    - `Confliction gauntlets (31106)`: +15% magic accuracy passive (`MagicCombatFormula.kt`).
    - `Earthbound tecpatl (30957)`: double-hit melee attack (`MeleeCombatStrategy.kt`).
    - `Soulflame horn (30759)`: 25% spec guaranteed-accuracy empowered strike (`ColonySpecialAttacksPlugin.kt`).
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyRev243ContentTest` **3/3 PASS** (`43627`, 0 failures, 0 errors), `ColonySpecialAttackTest` **5/5 PASS** (`43619`, 0 failures, 0 errors).
  - **Built sandbox server jar (copied cleanly; `ColonyLocal.jar` unchanged at `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,503,216` bytes, SHA-256 `F944E2829A09F65DFBD49FBBD581B153CE35CF0CD0EECA3130F1131561D7D1DB`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
  - **Remaining next steps:** (1) Colony Demand Orders & Physical Storage Ledger, (2) Stage 3 cutover after user live play-test sign-off.
- **2026-12-19 01:55 PM (Gemini):** Implemented **World Map Auto-Run (with Agility shortcuts) & Base Emergency Recall (`> 150` tiles)** in the rev 243 sandbox (`upgrade/alter-243` and `upgrade/rsprox/colony`; live rev 228 and all 6 Construction files untouched).
  - **Server ([ColonyTravelAndRecall.kt](upgrade/alter-243/game-plugins/src/main/kotlin/org/alter/plugins/content/runeclash/ColonyTravelAndRecall.kt)):** Bidirectional Agility shortcut registry (Falador wall lvl 5, Varrock tunnel lvl 21, Al Kharid stepping stone lvl 31, Lumbridge stile lvl 1, River Lum stepping stones lvl 15). Multi-hop waypoint auto-run (48-tile hops, auto-enables Run mode, checks Agility level & item requirements, awards Agility XP on traversal). Emergency Recall checks Chebyshev distance `> 150` from base anchor, prioritizes Teleport Tablet `8013` → Home spell `31` → Home Teleport `7` (when pad exists & out of combat), and falls back to overland auto-run with shortcuts.
  - **Wiring (`ColonyParty.kt`, `ColonyCommands.kt`, `GatheringMap.java`):** Added `"recall"` / `"autorun"` orders, `/recall` & `/autorun <x> <z>` commands, a `"Recall"` button in the World Map Settlement panel, and Shift-click on the World Map to auto-run the selected survivor.
  - **In-engine server test (rev 243 sandbox):** `ColonyTravelRecallTest` **2/2 PASS** (`43625`, 0 failures, 0 errors).
  - **Built sandbox jars (copied cleanly):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,493,057` bytes, SHA-256 `71A962B8B71032BA91B1D9FAA923930164546A9405FB4DE61A24D83CCC4796B5`.
    - `upgrade/rsprox/colony/ColonyLocal.jar`: `140,172` bytes, SHA-256 `930F3E8A05F0B940F4010193757904D3967BEE4F184E100D833F5A3989ECEBE5`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
  - **Remaining next steps:** (1) Colony Demand Orders & Physical Storage Ledger, (2) Wire new rev 243 bosses & gear (`Oathplate`, `Soulflame horn`, `Yama`, `Doom of Mokhaiotl`, `Eye of Ayak`, `Confliction gauntlets`, `Avernic treads`, `Royal Titans`), (3) Stage 3 cutover after user live play-test sign-off.
- **2026-12-19 01:50 PM (Gemini):** Implemented **Named Fallen Remains (`Bones - <Name>`) & Tombstone Memorials** end-to-end in the rev 243 sandbox (`upgrade/alter-243` and `upgrade/rsprox/colony`; live rev 228 and all 6 Construction files untouched).
  - **Server identity & conservation:** Added `ItemAttribute.FALLEN_SURVIVOR_ID` + public `GroundItem.getAttr`/`putAttr`. Tagged fallen survivor bones (`526`) with the unique `SurvivorProfile.id` on death (and kept `persistenceTier = 3` / `expireCampaignTick = -1` on death, re-drop in `InventoryPlugin.kt`, and save/reload in `ColonySave.kt`). Matched ground pickup in `ColonyParty.kt` strictly by `FALLEN_SURVIVOR_ID` (ordinary bones never trigger recovery). Blocked burying or altar-offering named remains in `ColonyPrayerBonesPlugin.kt`.
  - **Tombstone Memorials (`ColonyMemorials.kt` + `/memorial` in `ColonyCommands.kt`):** Enforces exact `FALLEN_SURVIVOR_ID` match (ordinary bones & mismatched IDs rejected even with identical display names), consumes remains once, spawns `DynamicObject(12731)`, awards exact `memorialXp` to the deceased's affinity skill once, blocks duplicates/resurrection, and persists/respawns across save/reload.
  - **Client labels (`PartyControls.java` + `ColonyLocalPlugin.java`):** Published `|remains|<inv>|<ground>` in `party.txt` and added `MenuEntryAdded` target rewriting to display `Bones - <Name>` in both inventory and ground right-click menus.
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyMemorialTest` **2/2 PASS** (`43623`, 0 failures, 0 errors), `ColonyCoreMechanicsTest` **7/7 PASS** (`43611`, 0 failures, 0 errors).
  - **Built sandbox jars (copied cleanly):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,475,406` bytes, SHA-256 `47E62E29A384456487A894444E138954D6CC071ACC70B56DEB08E24620CCD96D`.
    - `upgrade/rsprox/colony/ColonyLocal.jar`: `140,075` bytes, SHA-256 `18CFAD10A45101EB999566652AD1C1128719AA50AE7C75631DB4DBC1D13D8635`.
  - **Live native client test:** Pending user play-test via `Play Survival 243 (Sandbox)`.
- **2026-12-19 01:42 PM (Gemini):** Fixed all **10 live playtest bugs** in the rev 243 sandbox (`upgrade/alter-243` and `upgrade/rsprox/colony`; live rev 228 and all 6 Construction files untouched).
  - **Logout stone misfire & black-screen hang:** Removed `"Logout"` from `ColonyLocalPlugin.java`'s `MenuOptionClicked` trigger so clicking the bottom-right Logout stone tab opens panel `182` normally; only `182:8` triggers save/cover/exit, with a 3.5s safety fallback Timer to `returnToMenu("logout")`.
  - **Camera scroll zoom:** Kept `CameraPlugin` in `disableStockRuneLitePlugins()` and set `Varbit.DISABLE_ZOOM = 0` in `ColonyParty.kt`.
  - **Skill Overview (`860`):** Opened native `860` directly from `SkillGuidesPlugin.kt` in `colonyMode` (skipping incomplete `119` scroll). Set `SHOW_WIKI_ENTITY_LOOKUP = 0`, added recursive cleanup in `PartyControls.java` to hide Wiki links / Quest XP tab / strip `"Members Only"`, and added top-bar drag-to-move (`guide860DragRect` + `mouseDragged`).
  - **Base Tether font:** Switched to `FontManager.getRunescapeFont()` in `PartyControls.java`.
  - **Emotes (`216`) & Run toggle (`160:27/28`):** Routed `216` and `160:27/28/35/36` to `controlledSurvivor` in `IfButton1Handler.kt`, bound both `160:27` and `160:28` in `RunEnergyPlugin.kt`, and synced `Varp.RUN_MODE_VARP` back to the observer in `RunEnergy.kt`.
  - **Melee wall/door LOS:** Restricted distance shortcut in `CombatPlugin.kt` to `attackRange > 1` with `rayCast` so melee strictly obeys `reachStrategy.reached`.
  - **Firemaking animation & step-off:** Changed `lightFire` in `ColonyProcessingSkillsPlugin.kt` to wait 4 ticks on anim `733`, clear anim, `FORCED_WALK` to first walkable cardinal tile (instead of teleporting), wait 1 tick, and face the fire.
  - **Pickpocketing moving NPCs:** Added per-tick `reachStrategy.reached` early-stop and stacked-tile step-off in `PawnPathAction.kt`, plus `npc.stopMovement()` in `PickpocketPlugin.kt`.
  - **Focus/Affinity XP multiplier:** Added `World.colonyXpMultiplier` hook in `World.kt`/`Player.addXp` wired in `ColonyParty.kt` (base `4.0x`, Focused `6.0x`, Focused+Affinity `7.5x` per `COLONY_DESIGN.md`).
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyCoreMechanicsTest` **7/7 PASS** (`43611`, 0 failures, 0 errors), `ColonyCombatAndSkillingTest` **5/5 PASS** (`43621`, 0 failures, 0 errors).
  - **Built sandbox jars (copied cleanly):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,460,567` bytes, SHA-256 `C343F732387812134348A69A445E34A9353F06D965B85A49A7F5E6BE99400CB1`.
    - `upgrade/rsprox/colony/ColonyLocal.jar`: `138,862` bytes, SHA-256 `BD9966DAC1113244A7480752AD5759CD9F1FBD633AE8088E763DA056E3B507EE`.
  - **Live native client test:** Pending user re-test via `Play Survival 243 (Sandbox)`.
- **2026-12-19 01:25 PM (Gemini):** Stripped RuneLite UI chrome and stock non-rendering plugins in the rev 243 sandbox ([ColonyLocalPlugin.java](upgrade/rsprox/colony/ColonyLocalPlugin.java)).
  - Disabled `enableCustomChrome` and `enableTrayIcon`.
  - Injected `PluginManager` and added `disableStockRuneLitePlugins()` to disable/stop all stock RuneLite plugins except rendering-only plugins (`GpuPlugin`, `HdPlugin`, `StretchedModePlugin`, `AnimationSmoothingPlugin`, `LowDetailPlugin`).
  - Added `hideRuneLiteChrome(Container)` called from `applyFullscreen()` to hide `Sidebar` and `ClientToolbarPanel`.
  - **Built sandbox client:** `upgrade/rsprox/colony/ColonyLocal.jar` (`137,459` bytes, SHA-256 `05CADEEF3CF449458949614FF59F23C3F3076F6124DFCE512792801D9B05C9A7`). Verified `ColonyClient --check` exited `0` (`Survival configured for local play.`). Live native client test pending user relaunch.
- **2026-12-19 01:12 PM (Gemini):** Updated rev 243 sandbox logout & launcher loop so clicking Logout immediately saves, stops the server, and returns straight to `ColonyMenu` with zero confirmation dialogs and zero OSRS login screen flash.
  - [ColonyLocalPlugin.java](upgrade/rsprox/colony/ColonyLocalPlugin.java): Disabled RuneLite `warningOnExit` (`NEVER`) and `loginscreenplugin` (`false`). Added `MenuOptionClicked` handler on `182:8` (`"Save & Return to Menu"` / `"Save & Logout"` / `"Logout"`) to immediately hide the heavyweight AWT `Canvas` and show the Survival cover before the server `Logout` packet arrives. Writes `return-to-menu.flag` on logout or `Return to Menu` button click and exits immediately without prompting.
  - [PartyControls.java](upgrade/rsprox/colony/PartyControls.java): Relabeled widget `182:8` to `"Save & Return to Menu"` and updated logout panel text to `"Save your world and return to the Survival menu."`.
  - [ColonyClient.java](upgrade/rsprox/colony/ColonyClient.java): Added `stopServer()` and looped normal play around `ColonyMenu` → `server()` → RuneLite → `waitForGame()` → `stopServer()`, reopening `ColonyMenu` whenever `return-to-menu.flag` is present.
  - **Built sandbox client:** `upgrade/rsprox/colony/ColonyLocal.jar` (`136,550` bytes, SHA-256 `DC7C4C5BBA9015205E79EBED65717AD69164C819A30CCBA45E2F4DFCE8F30149`). Verified `ColonyClient --check` exited `0` (`Survival configured for local play.`). Live native client test pending user re-test.
- **2026-12-19 01:10 PM (Gemini):** Fixed the **rev 243 sandbox ground-click disconnect** and **vanilla OSRS login screen bounce** inside `upgrade/alter-243` and `upgrade/rsprox/colony` (live rev 228 and all 6 Construction files untouched).
  - **Root cause 1 (ground-click disconnect):** `SetMapFlag` has no registered encoder in `osrs-243-desktop`; Netty threw `EncoderException` and dropped the socket on the first walk click. Migrated `SetMapFlag` → `SetMapFlagV2` (absolute world `CoordGrid` coords + `SetMapFlagV2.RESET`) and `UpdateRebootTimer` → `UpdateRebootTimerV2` across `PawnMoveExt.kt`, `PlayerExt.kt`, `ObjectPathAction.kt`, `Player.kt`, and `World.kt`.
  - **Decoder parity:** Added `OpLocV2Handler`, `ExamineLocV1Handler`, and `OpLocTV2Handler` alongside existing V3/V2 listeners in `NetworkServiceFactory.kt` so both overworld and world-entity object interactions decode in rev 243.
  - **Root cause 2 (`"Invalid username or password"` + vanilla OSRS login screen):** `PlayerSaving.joinLocalArena` previously deleted `local-play.ticket` on first login, so any reconnect failed with `INVALID_CREDENTIALS`. Retained the active single-player colony session in memory for reconnects during the same server run. Updated `upgrade/rsprox/colony/ColonyLocalPlugin.java` to keep `ticket`, auto-reconnect up to 3 times with a Survival cover, guard `showCover()` with `coverBuilt`, and hide the heavyweight AWT `Canvas` whenever showing the Survival cover so OSRS's vanilla login screen cannot bleed through on Windows.
  - **In-engine server tests (rev 243 sandbox, separate JVMs):** `ColonyCoreMechanicsTest` **7/7 PASS** (`43611`, 0 failures, 0 errors), `ColonySpecialAttackTest` **5/5 PASS** (`43619`, 0 failures, 0 errors).
  - **Built sandbox jars (copied cleanly, live rev 228 untouched):**
    - `upgrade/rsprox/colony/game-server-0.0.5-all.jar`: `78,457,620` bytes, SHA-256 `5CC5D7C214867938485068E2AF20FB23906878B30ABB543CE7F1D8F1441438AD`.
    - `upgrade/rsprox/colony/ColonyLocal.jar`: `136,068` bytes, SHA-256 `C6A0452A2FEF763AF02FAD32F25A86437798DAA28E658841BCE60316637A61F2`.
  - **Live native client test:** Pending user re-test via `Play Survival 243 (Sandbox)`.
- **2026-12-19 12:15 PM (Gemini):** Completed **Stage 1 (Server)** and **Stage 2 (Client + RSProx)** of the **Rev 243 (Dec 2026) upgrade** inside the isolated `C:\Users\Dev\Documents\RuneClash\upgrade\` sandbox. Live rev 228 (`alter/`, `rsprox/colony/`) and all 6 Construction files remain untouched.
  - **Cache (shared filestore decoder updates in `alter/plugins/filestore` — backwards-compatible with rev 228):**
    - `SequenceDecoder.kt` (rev 226+ `verticalOffset`, opcodes `18`/`19`), `ScriptVarType.kt` (`DBTABLE(118)`), `DBTableDecoder.kt`/`DBRowDecoder.kt` (`INTEGER` fallback), plus `NPCDecoder`/`ItemDecoder`/`ObjectDecoder`/`Parameterized`/`ReadOnlyCache`/`NewerOpcodes`.
    - All 12 decoders load rev 243 (`35,096` items, `17,028` NPCs, `63,947` objects, `15,312` anims, `5,995` enums, `19,945` varbits, `4,052` structs, `275` DB tables, `17,261` DB rows) with `0` errors and `0` garbled names (`upgrade/probe-243.txt`).
    - Confirmed rev 243 Index 5 maps are unencrypted direct region-ID archives (`archive = regionId`, file `0` = terrain, file `1` = locations).
  - **Stage 1 — Rev 243 Server (`upgrade/alter-243/`, `osrs-243-api:1.0.0-ALPHA-20261211` + `osrs-243-desktop`):**
    - Migrated 28 `:game-server` files + `PlayerExt.kt` (`IfSetEventsV2`, `UpdateInvFull`, `UpdateRunEnergyV2`) + `ColonyRoster.kt`/`Practice.kt` + all 6 test suites.
    - Fixed `WeaponCategory.kt` fallback (`return 0` for new rev 243 category `2294`), `DefinitionSet.kt`/`XteaKeyService.kt` direct region-ID Index 5 lookup, and headless arrow free-slot check in `upgrade/alter-243`'s `ColonyProcessingSkillsPlugin.kt`.
    - **Server tests (in-engine, separate JVMs — 34/34 PASS, 0 failures, 0 errors, 0 skipped):** `ColonySpecialAttackTest` 5/5 (`43619`), `ColonySystemsAuditTest` 5/5 (`43617`), `ColonySkillGuideTest` 5/5 (`43615`), `ColonyCoreMechanicsTest` 7/7 (`43611`), `ColonyPhase0AuditTest` 7/7 (`43613`), `ColonyCombatAndSkillingTest` 5/5 (`43621`).
    - **Sandbox server jar:** `upgrade/alter-243/game-server/build/libs/game-server-0.0.5-all.jar` & `upgrade/rsprox/colony/game-server-0.0.5-all.jar` — `78,447,540` bytes, `12/19/2026 12:13:08`, SHA-256 `677F7A833E3C4F5CFECD9E35E50FF9F13F46B476E6AF48B233FC4D0530ACC204`.
  - **Stage 2 — Rev 243 Client & RSProx (`upgrade/rsprox/colony/`):**
    - Compiled `upgrade/rsprox/colony/ColonyLocal.jar` cleanly against **RuneLite `1.13.10`** (rev 243) in `upgrade/rl-243-cp/` (`135,667` bytes, zero errors).
    - Appended target `id: 2` (`RuneClash 243 (Sandbox)`, `https://client.blurite.io/jav_local_243.ws`, `revision: 243`) to `~/.rsprox/proxy-targets.yaml` (backup at `upgrade/proxy-targets.yaml.bak`); left `id: 1` (`228.2`) intact.
    - Verified `ColonyClient --check` exits `0` (`Survival configured for local play.`).
    - Added launcher `upgrade/Play Survival 243 (Sandbox).cmd`.
  - **Next (before Stage 3 cutover):** User live play-test via `upgrade/Play Survival 243 (Sandbox).cmd` to verify visuals, camera, right-click menus, overlays, build tab, and combat/projectiles.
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
