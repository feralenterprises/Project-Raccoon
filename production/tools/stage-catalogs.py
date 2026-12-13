#!/usr/bin/env python3
"""Stage static catalog candidates from the pinned lane archive for local release review."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile

ACCEPTED_SHA256 = "1f6a821d37705b7c7acdca9d598c2c5e7f74f7462536c9bf0f9039086545cece"
ROOT = "R02-Lane-Inputs/"
CATALOGS = {
    "A/activity-catalog.json": None,
    "A/home-and-tools.json": ("scurriusMilestone", "rawTuna", "toolsActions"),
    "B/outfitter.json": ("encounters",),
    "B/boss-chronicle.json": ("encounters", "difficultyLabels"),
    "C/xp-modifiers.json": None,
    "C/xp-recipes.json": ("recipes", "cacheKeys"),
    "D/quest-and-pathfinder.json": ("nodes", "quests"),
    "E/friends.json": ("methods", "categories", "skillLabels", "featured",
                       "preparedPetSourceReferences", "spriteItems"),
    "shared/bank-and-capture.json": ("bankCatalog", "bankStates", "captureSources"),
    "shared/item-names.json": None,
}
TABLES = ("D/diary-tasks.tsv", "E/pet-catalogue.tsv")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def stage(archive, destination):
    if digest(archive.read_bytes()) != ACCEPTED_SHA256:
        raise ValueError("Lane archive does not match the pinned SHA-256")

    with ZipFile(archive) as source:
        checksums = {}
        for line in source.read(ROOT + "SHA256SUMS").decode().splitlines():
            checksum, name = line.split(maxsplit=1)
            checksums[name.lstrip("*")] = checksum

        def verified(name):
            raw = source.read(ROOT + name)
            if digest(raw) != checksums.get(name):
                raise ValueError(f"Catalog content failed its archive checksum: {name}")
            return raw

        staged = {}
        for name, fields in CATALOGS.items():
            data = json.loads(verified(name))
            if fields is not None:
                data = {key: data[key] for key in fields}
            if name == "shared/bank-and-capture.json":
                data["bankCatalog"] = [
                    {key: row[key] for key in ("id", "name", "category", "unitPrice")}
                    for row in data["bankCatalog"]
                ]
            staged[name] = (json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8")
        for name in TABLES:
            staged[name] = verified(name)

    destination.mkdir(parents=True, exist_ok=False)
    for name, contents in staged.items():
        path = destination / "trash-panda-tracker" / "catalogs" / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(contents)
        print(f"{digest(contents)}  {name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("destination", type=Path, help="new local resource directory")
    args = parser.parse_args()
    stage(args.archive, args.destination)
