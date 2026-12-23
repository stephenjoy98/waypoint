"""Says what changed in the bundled map packs since a git revision, checks the change looks sane, and (with --release)
bumps the patch version and writes the CHANGELOG entry for it. Used by the "Collectible updates" workflow
(.github/workflows/sources.yml) after tools/build_packs.py --items has re-read the source sites.

    python3 -I tools/pack_changes.py [--since REV | --old-dir DIR] [--release]

Prints a summary and exits 0 when the items changed, 3 when they didn't (only pictures re-encoded, say), and 2 when
the change fails the checks: a collection gone with its things, or a game or collection that lost too many of its things at once
(moving to another collection isn't losing), which is more likely a site that changed its format or was half down than a real update.
"""
import argparse
import datetime
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACKS = "app/src/main/assets/packs"
GAMES = {"gta6": "GTA VI", "gta5": "GTA V", "gta4": "GTA IV", "gta4-tlad": "The Lost and Damned",
         "gta4-tbogt": "The Ballad of Gay Tony"}
# A game may lose this share of its things in one update, and a collection of 20 or more this share of its own.
MAX_GAME_DROP = 0.05
MAX_COLLECTION_DROP = 0.25
# A collection may go entirely when no more of its things than this go with it, rather than to another collection.
MAX_GONE = 5


def collections(pack):
    """collection id -> (name, {item key: item}) for a parsed pack.json."""
    out = {}

    def walk(o):
        if isinstance(o, dict):
            if "items" in o and "id" in o and isinstance(o["items"], list):
                out[o["id"]] = (o.get("name", o["id"]), {it[0]: it for it in o["items"]})
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for v in o:
                walk(v)
    walk(pack)
    return out


def load(path, rev=None, old_dir=None):
    if old_dir is not None:
        # path is "app/src/main/assets/packs/<game>/pack.json"; old_dir holds "<game>/pack.json".
        p = os.path.join(old_dir, os.path.relpath(path, PACKS))
        if not os.path.exists(p):
            return {}
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    if rev is None:
        with open(os.path.join(ROOT, path), encoding="utf-8") as f:
            return json.load(f)
    try:
        text = subprocess.run(["git", "-C", ROOT, "show", f"{rev}:{path}"], check=True, capture_output=True, text=True).stdout
    except subprocess.CalledProcessError:
        return {}
    return json.loads(text)


def compare(rev, old_dir=None):
    """Per game: (added, removed, changed, problems, lines) between rev (or the packs in old_dir) and the working tree."""
    report = {}
    for game in GAMES:
        path = f"{PACKS}/{game}/pack.json"
        if not os.path.exists(os.path.join(ROOT, path)):
            continue
        old, new = collections(load(path, rev, old_dir)), collections(load(path))
        lines, problems = [], []
        added = removed = changed = 0
        old_total = sum(len(i) for _, i in old.values())
        new_total = sum(len(i) for _, i in new.values())
        # Where each thing is now. One that only moved to another collection isn't lost: it keeps its id, so also its tick.
        still = {k for _, items in new.values() for k in items}
        for cid, (name, items) in old.items():
            if cid not in new:
                gone = [k for k in items if k not in still]
                removed += len(gone)
                lines.append(f"{name}: collection gone, {len(gone)} removed, {len(items) - len(gone)} moved to another collection")
                if len(gone) > MAX_GONE:
                    problems.append(f"{GAMES[game]}: the collection {name} ({cid}) is gone")
        for cid, (name, items) in new.items():
            before = old.get(cid, (name, {}))[1]
            a = [k for k in items if k not in before]
            r = [k for k in before if k not in items]
            c = [k for k in items if k in before and items[k] != before[k]]
            lost = [k for k in r if k not in still]
            added += len(a); removed += len(lost); changed += len(c)
            if len(before) >= 20 and len(lost) - len(a) > MAX_COLLECTION_DROP * len(before):
                problems.append(f"{GAMES[game]}: {name} went from {len(before)} to {len(items)}")
            parts = []
            if not before and items:
                parts.append(f"new collection, {len(items)}")
            else:
                if a: parts.append(f"{len(a)} added")
                if lost: parts.append(f"{len(lost)} removed")
                if len(r) > len(lost): parts.append(f"{len(r) - len(lost)} moved to another collection")
                if c: parts.append(f"{len(c)} updated")
            if parts:
                lines.append(f"{name}: {', '.join(parts)}")
        if old_total and old_total - new_total > MAX_GAME_DROP * old_total:
            problems.append(f"{GAMES[game]} went from {old_total} to {new_total} things")
        report[game] = (added, removed, changed, problems, lines)
    return report


def bump(version):
    major, minor, patch = (int(x) for x in version.split("."))
    return f"{major}.{minor}.{patch + 1}"


def release(report):
    props = os.path.join(ROOT, "gradle.properties")
    text = open(props, encoding="utf-8").read()
    version = re.search(r"^appVersion=(.+)$", text, re.M).group(1).strip()
    new = bump(version)
    open(props, "w", encoding="utf-8").write(re.sub(r"^appVersion=.+$", f"appVersion={new}", text, flags=re.M))
    bullets = []
    for game, (_, _, _, _, lines) in report.items():
        if lines:
            shown = lines[:8] + ([f"and {len(lines) - 8} more collections"] if len(lines) > 8 else [])
            bullets.append(f"- {GAMES[game]}: " + "; ".join(shown) + ".")
    entry = (f"## [{new}] - {datetime.date.today().isoformat()}\n\n### Changed\n\n"
             "- Collectibles brought up to date with the source sites (checked automatically):\n"
             + "\n".join("  " + b for b in bullets) + "\n\n")
    log = os.path.join(ROOT, "CHANGELOG.md")
    text = open(log, encoding="utf-8").read()
    i = text.index("\n## [") + 1
    open(log, "w", encoding="utf-8").write(text[:i] + entry + text[i:])
    return new


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--since", default="HEAD")
    ap.add_argument("--old-dir", help="compare with the packs in this folder (the data branch's) rather than --since")
    ap.add_argument("--release", action="store_true", help="bump the patch version and write the CHANGELOG entry")
    args = ap.parse_args()
    report = compare(args.since, args.old_dir)
    for game, (a, r, c, problems, lines) in report.items():
        if lines:
            print(f"{GAMES[game]}: {a} added, {r} removed, {c} updated")
            for line in lines:
                print(f"  {line}")
    problems = [p for v in report.values() for p in v[3]]
    if problems:
        print("\nNot publishing; this looks like a broken source rather than an update:", *problems, sep="\n  ")
        return 2
    if not any(v[4] for v in report.values()):
        print("No collectibles changed.")
        return 3
    if args.release:
        print(f"\nVersion {release(report)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
