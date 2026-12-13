#!/usr/bin/env python3
"""Stage the exact 75 runtime PNGs locally for comparison with the construction kit."""
import argparse
import csv
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile


def stage(runtime_path, kit_path, output):
    with ZipFile(kit_path) as kit, ZipFile(runtime_path) as runtime:
        manifest = csv.DictReader(io.StringIO(kit.read("manifest.csv").decode("utf-8-sig")))
        core = {entry["filename"]: entry for entry in manifest if entry["id"].startswith("PR-")}
        paths = [info.filename for info in runtime.infolist() if not info.is_dir()]
        if len(core) != 75 or len(paths) != 75 or set(paths) != core.keys():
            raise ValueError("runtime art inventory differs from the 75 core construction kit entries")
        assets = {}
        for name in paths:
            row = core[name]
            if Path(name).name != name or not name.endswith(".png"):
                raise ValueError(f"invalid runtime art name: {name}")
            png = runtime.read(name)
            if not png.startswith(b"\x89PNG\r\n\x1a\n") or hashlib.sha256(png).hexdigest() != row["production_sha256"]:
                raise ValueError(f"art bytes differ from the kit manifest: {name}")
            w, h = (int.from_bytes(png[i:i+4], "big") for i in (16, 20))
            assets[name] = (png, dict(name=row["id"], path=name, sha256=row["production_sha256"],
                                      category=row["family"], w=w, h=h))
    root = output / "trash-panda-tracker" / "art"
    root.mkdir(parents=True, exist_ok=False)
    entries = []
    for name, (png, entry) in sorted(assets.items()):
        (root / name).write_bytes(png)
        entries.append(entry)
    (root / "art-index.json").write_text(json.dumps({"schema": "raccoon-art-index/1", "entries": entries}), encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("runtime_zip", type=Path)
    parser.add_argument("construction_kit_zip", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    stage(args.runtime_zip, args.construction_kit_zip, args.output)
