#!/usr/bin/env python3
"""Verify the original Pathfinder inputs and open their exact private bundle revisions."""
import argparse
from hashlib import sha256
from pathlib import Path
import subprocess
import zipfile

ENGINE_ARCHIVE = {
    2: ("be2f8fdb6ad3e5ccb4d26c44f4f7a1f1c7570e6b77c1b8db8d63f564e8a1ef03",
        "870a5ae1c436abf509d1df330609e3fde03553bc", "pathfinder-engine.bundle"),
    3: ("926fef71f8347b21647abebf955a0167706fb586e043e104c22ee16881a20b4d",
        "c166175b6de41bffe1b4a25d9e009daa402d9e52", "pathfinder-engine-003.bundle"),
}
SIM005 = "010773e7fbd35f48dc482eae67ed9196ac7d0c4ace68d23e6cf1a68f9a1a178d"
SIM006 = "15d23c288e9a73396ba2b1c3f579b3135b0fbcb6e663ed7ba3318c9c0de1b029"


def recover(archive, digest, destination):
    actual = sha256(archive.read_bytes()).hexdigest()
    if actual != digest:
        raise ValueError(f"{archive.name}: expected {digest}, got {actual}")
    with zipfile.ZipFile(archive) as package:
        bad_member = package.testzip()
        if bad_member:
            raise ValueError(f"{archive.name}: CRC failed for {bad_member}")
        package.extractall(destination)


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--engine003", type=Path, required=True)
    parser.add_argument("--engine002", type=Path)
    parser.add_argument("--sim005", type=Path)
    parser.add_argument("--sim006", type=Path)
    parser.add_argument("--out", type=Path, required=True, help="new directory outside Raccoon's checkout")
    args = parser.parse_args()
    out = args.out.resolve()
    try:
        out.mkdir()
        for number in (2, 3):
            archive = getattr(args, f"engine00{number}")
            if archive is None:
                continue
            digest, revision, bundle_name = ENGINE_ARCHIVE[number]
            recover(archive, digest, out)
            bundle = out / f"FERAL-PF-ENGINE-00{number}" / bundle_name
            checkout = out / f"engine00{number}"
            branch = f"research/pathfinder-engine-00{number}"
            subprocess.run(["git", "clone", "--quiet", "--branch", branch, str(bundle), str(checkout)], check=True)
            git("-C", str(checkout), "fsck", "--strict")
            if git("-C", str(checkout), "rev-parse", "HEAD") != revision:
                raise ValueError(f"{branch}: wrong revision")
            print(f"{checkout} {revision}")
        for archive, digest in ((args.sim005, SIM005), (args.sim006, SIM006)):
            if archive is not None:
                recover(archive, digest, out)
                print(f"{archive.name} {digest}")
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
