# RuneClash

This repository preserves the project source, local server and client changes, tests, build scripts and design notes. New gameplay work is on hold during [Phase 0](PHASE_0.md).

## Recover the source

Use Git and Python 3 in a fresh directory. A short path is helpful on Windows.

```powershell
git clone https://github.com/Synthronaut/RuneClash.git
Set-Location RuneClash
python tools/source_backup.py --restore
git status --short
```

The root repository stores the actual changed files under `alter/` and `runelite/`. The recovery script fetches the pinned upstream commits into separate nested checkouts and fills in missing files. It refuses to reinitialize an existing checkout. The nested repositories will show the RuneClash edits relative to upstream. Their licenses are preserved in [Alter](alter/LICENSE) and [RuneLite](runelite/LICENSE).

This is a source backup. A playable installation also needs the local Java 21 and Gradle 8.11 setup, external client libraries, authorized revision 228 data, local monster data and private configuration. The public repository excludes caches, extracted assets, saves, secrets, logs, machine-specific deployment settings and compiled builds. Keep those outside the public history.

## Review later changes

Run `python tools/source_backup.py` for an inventory of common new source files, then review `git status` at the root and inside both upstream repositories. The root ignores new files by default to protect private runtime data. Inspect new files individually. Use `git update-index --add -- relative/path` from the root for a reviewed new source file, including one inside a nested repository. Use `git add -u` for reviewed changes to existing files. Check `git diff --cached` before committing and pushing. Upstream deletions, renames or version changes require updating the recovery procedure.

The [Survival controls](rsprox/colony/CONTROLS.md) describe the local build and test setup. Restoring source does not launch the game.

## Phase 0 testing

On the configured development PC, run [Phase 0 Tests.cmd](Phase%200%20Tests.cmd) to compare two clean builds, run server checks and open disposable client worlds. The [testing guide](tools/phase0/README.md) explains the prerequisites, individual checks and local reports.
