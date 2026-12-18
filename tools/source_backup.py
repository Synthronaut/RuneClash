"""Report new source files, or restore pinned dependencies into a fresh clone."""
import argparse
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
BASES = {
    "alter": ("https://github.com/AlterRSPS/Alter.git", "9ddbbbe3bdf47d79ff919a12d01ce1a7e6be6169"),
    "runelite": ("https://github.com/runelite/runelite.git", "e30376689bfe344d0cbc0e97cc1ba03a644f9de9"),
}


def git(folder, *args, data=None):
    return subprocess.run(["git", "-C", str(folder), *args], input=data,
                          stdout=subprocess.PIPE, check=True).stdout


def names(folder, *args):
    return set(git(folder, *args, "-z").decode("utf-8").split("\0")) - {""}


def restore():
    if git(ROOT, "status", "--porcelain"):
        raise SystemExit("Restore into a fresh, clean clone.")
    for name in BASES:
        folder = ROOT / name
        if (folder / ".git").exists() or folder.is_symlink():
            raise SystemExit(f"Refusing to alter an existing checkout at {folder}")
    for name, (url, pin) in BASES.items():
        folder = ROOT / name
        git(folder, "init", "-q", "-b", "upstream-base")
        git(folder, "config", "core.longpaths", "true")
        git(folder, "remote", "add", "origin", url)
        git(folder, "fetch", "--depth=1", "--no-tags", "origin", pin)
        if git(folder, "rev-parse", "FETCH_HEAD").decode().strip() != pin:
            raise SystemExit(f"Unexpected commit for {name}")
        git(folder, "update-ref", "HEAD", pin)
        git(folder, "read-tree", pin)
        # Keep every existing RuneClash overlay file intact.
        missing = git(folder, "ls-files", "-d", "-z")
        git(folder, "checkout-index", "-z", "--stdin", data=missing)
        if git(folder, "ls-files", "-d"):
            raise SystemExit(f"Missing files in {name}")
        print(f"Restored {name} at {pin}")


def audit():
    tracked = names(ROOT, "ls-files")
    review = set()
    for name, (_, pin) in BASES.items():
        folder = ROOT / name
        if not (folder / ".git").exists():
            raise SystemExit("Missing upstream checkout. Use --restore in a fresh clone.")
        if git(folder, "rev-parse", "HEAD").decode().strip() != pin:
            raise SystemExit(f"Review the upstream pin for {name} before backing up.")
        changed = names(folder, "diff", "--name-only", "HEAD")
        changed |= names(folder, "ls-files", "--others", "--exclude-standard")
        for path in changed:
            if path.endswith((".kt", ".kts", ".java", ".gradle")):
                review.add(f"{name}/{path}")
    for top in ("rsprox", "game", "tools", "cachelab", "controls", "website", "release"):
        for path in (ROOT / top).rglob("*"):
            rel = path.relative_to(ROOT)
            if set(rel.parts) & {"node_modules", "bin", "obj", "build", ".godot", "staging", "saves", "assets", "launcher"}:
                continue
            if path.is_file() and path.suffix in {".java", ".kt", ".mjs", ".js", ".cs", ".py", ".ps1", ".gradle", ".tscn"}:
                review.add(rel.as_posix())
    for path in sorted(review - tracked):
        print("Review untracked source:", path)
    print(f"Root repository tracks {len(tracked)} files. Inspect git status and review new files before staging.")
    if review - tracked:
        raise SystemExit(1)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--restore", action="store_true", help="Fetch missing upstream files into a fresh clone")
    if parser.parse_args().restore:
        restore()
    audit()
