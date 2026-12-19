# RuneClash Phase 0.2 testing

Double-click [Phase 0 Tests.cmd](../../Phase%200%20Tests.cmd) in the project root. Leave the desktop unlocked and avoid clicking in the temporary game windows. Watch for the path to `REPORT.md` near the end. Allow roughly 10–20 minutes on the development PC, depending on other builds. Exit code 0 means all requested checks passed. A failed assertion or a blocked check returns a nonzero code.

The project is still under a content freeze for this audit. This command builds in `.phase0` and opens disposable windows. It never installs the result into the playable folder. A run can use several GB of disk. Keep failed runs private. They contain runtime configuration, guest material, local paths, synthetic worlds, screenshots and logs. After a run has finished, its generated folders can be removed if the evidence is no longer needed.

## Requirements

Use the existing Windows desktop installation, Git, Python 3.11 or later, Microsoft JDK 21 and Gradle 8.11 with the local Gradle dependencies and JDK 17 toolchain available. Set `RC_JAVA_HOME` to the JDK 21 folder if it differs from the Play Survival installation. The build expects the two restored source trees, local Alter revision 228 data, monster data and private configuration, plus the existing RSProx and RuneLite repositories and client caches. [Source recovery](../../README.md) covers the public part. A clone by itself lacks those private inputs.

Gradle runs offline with its build cache disabled. The native client can still try external services such as price lookups. The server tests use port 44699 and the disposable client uses port 44697. The ordinary game uses 43597. A busy test port blocks the run. Let the other session finish. Never kill a process to free a port. The client runner takes an exclusive lock and limits termination to the Windows job it starts.

## Smaller runs

Run these commands in PowerShell from the project root. Replace RUN_ID with the printed directory name, for example the name immediately under `.phase0`.

```powershell
python -B tools/phase0/run.py build
python -B tools/phase0/run.py verify
python -B tools/phase0/run.py native --build RUN_ID --cases solo equal engine
python -B tools/phase0/run.py native --build RUN_ID --cases equal control
python -B tools/phase0/run.py native --build RUN_ID --cases save2 migration death2 invalid
python -B tools/phase0/run.py report --build RUN_ID
```

`build` compiles once and runs the server checks. `verify` compiles twice from one input snapshot and compares the results. `native` tests an existing build. `all` combines verification with the default client suite. `report` only regenerates the local report from completed results. Each client invocation creates a separate suite. Prerequisites run automatically within that suite. A dependent check stays blocked when its prerequisite fails.

## How to interpret a result

| Check | What it measures |
| --- | --- |
| Server | Gradle discovers the Colony test suites and runs each in its own JVM. These call the server directly. A missing suite, skipped assertion, error or failure prevents a pass. |
| menu | Opens the launcher, exercises founder and world creation, captures four screenshots and requires the menu completion marker. No login. |
| solo | Checks one founder at (3222, 3218), 10/10 HP, trout and bronze axe. |
| equal | Switches 1 → 2 → 1 by keyboard at 20/20 HP. Checks positions, food in slot zero, weapons and the selection token. Detaches the camera, starts a switch and checks that the plugin consumes inventory and world presses before acknowledgement, then verifies both kits again. |
| control | Optional Phase 0.3 diagnostic. Issues one log target, changes focus, replays the old order file, watches the unselected worker and verifies delivery, stock and XP. |
| engine | Uses test commands and a direct Drop action to stage Big bones at (3224, 3218). Steps aside, checks the native Take option, sends a mouse click through the game canvas, then checks the backpack and ground. No direct Take fallback. Potion, herb and magic checks also run. The report lists evidence of the transfer separately if a later assertion fails. |
| save1, save2 | Creates a disposable world, performs actions, exits and verifies selected saved state in another client process. |
| migration | Builds a synthetic v1 world from save1, loads it, checks the v3 result and compares the preserved v1 bytes. |
| death, death2 | Legacy diagnostic. The script inflicts damage, simulates a player ordering Elin to walk near the body, expects a visit flag, directly invokes Take on ordinary bones, then saves. The dependent check reopens that world, checks death records and the unclaimed axe, then tests a poison death. A failed approach blocks that reload. |
| invalid | Creates a malformed world, requires the rejection marker and checks the original file hash. |

The optional `panels`, `persistence` and `persistence2` cases are outside the default run. Synthetic input can expose a failure in the test itself. Compare screenshots, positions and client and server logs before diagnosing gameplay. A successful staged pickup cannot establish that monster drops appear correctly, that all items work, or that behavior matches OSRS.

## Phase 0.3 control evidence

Build once, then run the `equal control` command above against that build. Search the Gradle log and the case-specific client logs for `ControlTrace`. The [control decision](../../SURVIVOR_CONTROL.md) explains the work-order goal and its limits.

- The server case in `ColonySystemsAuditTest` simulates a gap in selection and a switch after the pickup handler accepts an action. It checks both inventories, observer inventory and the ground. Removing an actor at the end exercises stable IDs after a roster change.
- The client checks include real plugin input handlers and a deliberate duplicate order. Consuming a press is evidence at the input boundary. Rejecting an old order is evidence for the sequenced file channel. Neither establishes behavior for an already transmitted native click delayed across a switch.
- After a successful native control case, the runner automatically uses the disposable trio's status file to replay a delayed inventory token and a death-related roster change against the compiled client plugin. The replay simulates the client and calls the real status reader. Inspect `control/replay/replay.log`. It cannot establish how an actual fatal hit and a network packet interleave.
- Record selected ID, worker ID, command sequence, acknowledgement, stock, delivery and XP. If an action affects the wrong survivor, isolate that case before expanding coverage.

To investigate an intermittent `party.txt` publish failure, run `java tools/phase0/diagnostics/StatusProbe.java` with Java 21 from the project root. This standalone stress test uses its own temporary files and compares 1,000 atomic replacements before, during and after continuous reads. Its failure rate does not estimate the frequency in the game.

## Permanent death and optional recovery

These are acceptance requirements. The current `death` and `death2` scripts cover only part of them. Test each row independently with fresh disposable worlds. Record the input path, survivor IDs, item identities and counts, location, and state before and after reopening. Report unsupported cases separately from failed assertions.

| Scenario | Required result |
| --- | --- |
| Leave everything | Kill Rowan with no orders queued. Verify permanent roster removal, death cause, map marker, gear and a single set of named remains. Elin receives no automatic approach or loot order. Save and reopen immediately. Rowan stays dead and the drops remain available. This check must run even if commanded movement fails. |
| Player-directed movement | Select Elin and click a clear nearby tile. Record the camera, projected tile, actual menu option, selection acknowledgement, order and destination. A failed click is a movement investigation. Walking past the remains must neither collect them nor unlock a memorial. |
| Choose what to take | In separate trials take only the axe, only `Bones - Rowan`, or both. Use a native Take click and check the selected inventory and ground counts. No separate visit is required. A full pack, interrupted route or switch must never delete, duplicate or redirect loot. |
| Identify remains | Place ordinary bones and two survivors’ remains on the same tile. Check ground labels and inventory names. Keep distinct survivor IDs even for identical display names. Ordinary bones and another survivor’s remains cannot satisfy Rowan’s memorial. |
| Save after recovery | Hand the remains to another survivor, store, withdraw, drop and collect them again. Reopen at each stage. Exactly one matching set must exist. Unclaimed equipment stays on the ground within its lifetime. Recovery always refers to belongings and remains. Rowan stays dead. |
| Build at base | Reject missing or mismatched remains. Cancellation or failure preserves the item and XP. Success consumes Rowan’s remains once, creates his tombstone and grants the recorded affinity XP once. Repeat the request and reopen the save to rule out duplication or resurrection. |

The game currently associates ordinary item 526 with a death location. Named identity, end-to-end transfers of identified remains and tombstone construction remain open. A legacy recovery flag alone cannot pass these checks.

## Evidence

[Play Survival.cmd](../../Play%20Survival.cmd) normally launches [ColonyClient](../../rsprox/colony/ColonyClient.java), which starts the server from its own folder and loads a sideloaded client plugin. The runner follows that Java entry point directly in a clean directory. It recompiles Draft, the launcher and the plugin. It uses the existing server build override and normalizes archive timestamps and order. The live launcher and installed plugin stay in place.

- `inputs.json` hashes the staged inputs before the port substitution. `libraries.json` lists local launcher and client JAR hashes. `build.json` records source revisions, dirty status, runner and config hashes, tool versions, compiled outputs, test names and outcomes. The staged inputs include uncommitted changes.
- `comparison.json` compares the two clean builds on this installation. The matching `-repeat` directory contains the second build. The Gradle log and the XML under `alter/game-plugins/build/test-results/test` contain full diagnostics.
- `qa-*/summary.json` and individual `result.json` records link the tests to the build hash. In-game checks require a fresh completion marker, the intended profile and loaded plugin path, matching plugin hash, a clean launcher exit and server startup on the expected revision and port. Guest client caches are discarded after verification. The case screenshots, logs and test saves remain.
- **Fail** means an assertion or validation failed. **Blocked** means the runner lacks evidence, such as a prerequisite, a completion marker or a verified process. A running or interrupted case is never a pass. Cache overlay warnings are counted separately.
