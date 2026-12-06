#!/usr/bin/env python3
"""PF-N01-B opt-in, pinned-source producer boundary verification. Never starts a client or edits a git ref."""
import argparse, hashlib, json, os, pathlib, shutil, subprocess, tempfile, zipfile

HERE = pathlib.Path(__file__).resolve().parent
PACKAGE = "com.feralenterprises.raccoon.pathfinder.nativebridge."
EXPECTED_JAR = "717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c"
def run(args, **kwargs):
    subprocess.run([str(x) for x in args], check=True, **kwargs)
def blob_sha(data):
    return hashlib.sha1(b"blob " + str(len(data)).encode("ascii") + b"\0" + data).hexdigest()
def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--java-home", default=os.environ.get("JAVA_HOME"))
    parser.add_argument("--repository", default=str(HERE.parents[2]))
    parser.add_argument("--pinned-root", type=pathlib.Path, help="Optional already-materialized exact blobs; each is hash checked")
    parser.add_argument("--output", type=pathlib.Path)
    args = parser.parse_args()
    if not args.java_home:
        parser.error("Set JAVA_HOME or --java-home to Temurin 11.0.33+10")
    jdk = pathlib.Path(args.java_home) / "bin"
    exe = ".exe" if os.name == "nt" else ""
    java, javac, jdeps = [jdk / (x + exe) for x in ("java", "javac", "jdeps")]
    version = subprocess.check_output([str(java), "-version"], stderr=subprocess.STDOUT, text=True)
    if "Temurin-11.0.33+10" not in version:
        raise RuntimeError("Expected Temurin 11.0.33+10")
    print(version, flush=True)
    output = args.output or pathlib.Path(tempfile.mkdtemp(prefix="pf-n01-b-"))
    output.mkdir(parents=True, exist_ok=True)
    source = output / "source"
    if source.exists():
        raise RuntimeError("Use a fresh output directory; prior verification source would be overwritten")
    source.mkdir()
    manifest = json.loads((HERE / "sources.json").read_text(encoding="utf-8"))
    for entry in manifest:
        relative = pathlib.PurePosixPath(entry["path"])
        if relative.is_absolute() or ".." in relative.parts:
            raise RuntimeError("Unsafe source path")
        data = (args.pinned_root / entry["path"]).read_bytes() if args.pinned_root else subprocess.check_output(
            ["git", "-C", args.repository, "show", entry["ref"] + ":" + entry["path"]])
        if blob_sha(data) != entry["sha"]:
            raise RuntimeError("Pinned Git blob mismatch: " + entry["path"])
        dest = source / entry["path"]
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    print("Pinned project-owned source blobs: %d matched" % len(manifest), flush=True)
    engine = source / "research/pathfinder-engine/engine"
    classes = output / "engine-classes"
    empty = output / "empty"
    classes.mkdir(); empty.mkdir()
    run([javac, "--release", "11", "-encoding", "UTF-8", "-Xlint:all", "-Werror", "-implicit:none",
         "-sourcepath", empty, "-classpath", empty, "-d", classes, *sorted((engine / "src/main/java").rglob("*.java"))])
    (classes / "META-INF").mkdir()
    (classes / "numeric").mkdir()
    shutil.copyfile(source / "LICENSE", classes / "META-INF/LICENSE")
    shutil.copyfile(engine / "package/numeric/NOTICE", classes / "META-INF/NOTICE")
    shutil.copyfile(engine / "data/numeric/firemaking-owned-stock.json", classes / "numeric/firemaking-owned-stock.json")
    (classes / "META-INF/MANIFEST.MF").write_bytes(
        b"Manifest-Version: 1.0\r\nMain-Class: pf.NumericMain\r\nImplementation-Title: pathfinder-numeric\r\nImplementation-Version: pathfinder.numeric/1\r\n\r\n")
    entries = sorted(p.relative_to(classes).as_posix() + ("/" if p.is_dir() else "") for p in classes.rglob("*"))
    expected = (engine / "package/numeric/ALLOWLIST").read_text().splitlines()
    if entries != expected:
        raise RuntimeError("Engine closure differs from accepted 17-entry allowlist")
    artifact = output / "pathfinder-numeric.jar"
    # Portable test transport. This is NOT the accepted Info-ZIP archive and is never published.
    with zipfile.ZipFile(artifact, "w") as archive:
        for name in ["META-INF/", "META-INF/MANIFEST.MF"] + [n for n in entries if n not in ("META-INF/", "META-INF/MANIFEST.MF")]:
            directory = name.endswith("/")
            info = zipfile.ZipInfo(name, (2000, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = (0o40755 << 16 | 0x10) if directory else (0o100644 << 16)
            archive.writestr(info, b"" if directory else (classes / name).read_bytes(),
                            compress_type=zipfile.ZIP_STORED if directory else zipfile.ZIP_DEFLATED)
    digest = hashlib.sha256(artifact.read_bytes()).hexdigest()
    modules = subprocess.check_output([str(jdeps), "--print-module-deps", str(artifact)], text=True).strip()
    if modules != "java.base":
        raise RuntimeError("Numeric artifact dependency changed: " + modules)
    print("Portable numeric test JAR: 17 allowlisted entries, java.base only; SHA-256 " + digest, flush=True)
    print("Accepted Info-ZIP digest reproduced: " + str(digest == EXPECTED_JAR) + " (packaging identity is not claimed)", flush=True)
    generated = output / "generated"
    generated.mkdir()
    plugin = (source / "playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java").read_text(encoding="utf-8")
    start = plugin.rindex("\tstatic LiveObservation observe(Client client, Map<Integer, Long> bank, Instant bankAt, String bankAccount,")
    end = plugin.index("\n\t/** Native item naming check", start)
    fragment = plugin[start:end]
    if fragment.count("static LiveObservation observe(") != 1 or "boolean invEmpty, Instant now)" not in fragment:
        raise RuntimeError("Pinned observe extraction boundary changed")
    extracted = generated / "PinnedObserver.java"
    extracted.write_text("package com.feralenterprises.raccoon.pathfinder.nativebridge;\n"
        "import java.util.*; import java.time.Instant;\n"
        "import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;\n"
        "import static com.feralenterprises.raccoon.pathfinder.nativebridge.ObserverDoubles.*;\n"
        "final class PinnedObserver {\n" + fragment + "\n}\n", encoding="utf-8")
    print("Actual observe/read/items method bodies compiled unchanged; SHA-256 " +
          hashlib.sha256(fragment.encode("utf-8")).hexdigest(), flush=True)
    fixture = source / "src/r02/java/com/feralenterprises/raccoon/playtest/r02/fixture"
    host = source / "src/r02/java/com/feralenterprises/raccoon/playtest/r02/host"
    native = source / "research/pathfinder-native"
    host_sources = [host / (name + ".java") for name in ("AccountStore", "BankCapture", "LiveObservation", "LiveSnapshots", "LiveDispatch", "ClientPhase")]
    native_sources = list((native / "src").rglob("*.java"))
    tests = source / "src/r02test/java/com/feralenterprises/raccoon/playtest/r02/acceptance/BankCaptureTests.java"
    test_classes = output / "producer-classes"
    test_classes.mkdir()
    sources = [*fixture.rglob("*.java"), *host_sources, *native_sources,
               *HERE.joinpath("src").rglob("*.java"), extracted, tests]
    run([javac, "--release", "11", "-encoding", "UTF-8", "-Xlint:all", "-Werror",
         "-classpath", classes, "-sourcepath", empty, "-d", test_classes, *sources])
    cp = os.pathsep.join([str(test_classes), str(artifact)])
    run([java, "-Djava.awt.headless=true", "-cp", cp, PACKAGE + "NativeEvidenceAdapterTests", artifact])
    run([java, "-Djava.awt.headless=true", "-cp", cp, "com.feralenterprises.raccoon.playtest.r02.acceptance.BankCaptureTests"])
    run([java, "-Djava.awt.headless=true", "-cp", cp, PACKAGE + "ProducerQualificationTests", output])
    (output / "RESULT.json").write_text(json.dumps({
        "canonical": "095348b27daaa56fcdde5569394c38c8a86aa898", "source_blobs": len(manifest),
        "engine_source": "96f3919c1443e4b0f304d54ac2a474c973d204ec",
        "test_jar_sha256": digest, "accepted_jar_sha256_reproduced": digest == EXPECTED_JAR,
        "native_admission": "BLOCKED", "live_client": False
    }, indent=2) + "\n", encoding="utf-8")
    print("Verification completed; native wiring/admission still BLOCKED. Outputs: " + str(output), flush=True)
if __name__ == "__main__":
    main()
