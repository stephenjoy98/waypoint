"""Writes manifest.json for a folder of map packs: the data version, the pack format (schema) and a SHA-256 for every
pack.json and marker picture. The app compares the manifest bundled in its assets (app/src/main/assets/packs) with
the one on the repository's `data` branch, and downloads only the files that changed (pack/PackData.kt).

    python3 -I tools/data_manifest.py DIR [--version N]

N is the data version, a number that only grows: by default the time now, as yyyymmddHHMM in UTC. build_packs.py
--items writes the bundled one; the "Collectible updates" workflow writes the data branch's.
"""
import argparse
import datetime
import hashlib
import json
import os

# The pack format the app reads. Raise it (in the app's PackData.SCHEMA too) when pack.json changes in a way older
# versions of the app can't read: they then keep the packs they have until they're updated.
SCHEMA = 1


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 16), b""):
            h.update(block)
    return h.hexdigest()


def write(folder, version=None):
    version = version or int(datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%d%H%M"))
    files = {}
    for root, _, names in os.walk(folder):
        for name in sorted(names):
            if name == "pack.json" or name.endswith(".png"):
                path = os.path.join(root, name)
                files["packs/" + os.path.relpath(path, folder).replace(os.sep, "/")] = {
                    "sha256": sha256(path), "size": os.path.getsize(path)}
    manifest = {"schema": SCHEMA, "version": version, "files": dict(sorted(files.items()))}
    with open(os.path.join(folder, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=1)
        f.write("\n")
    return manifest


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("dir")
    ap.add_argument("--version", type=int)
    args = ap.parse_args()
    m = write(args.dir, args.version)
    print(f"manifest.json: version {m['version']}, {len(m['files'])} files")
