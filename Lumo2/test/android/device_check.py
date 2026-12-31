"""Run the isolated LUMO 2.1 checks via adb. Never launch, clear or replace the editor."""
import argparse
import datetime
import hashlib
from pathlib import Path
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
TESTS = {
    "replay": ("LM-001-replay.apk", "ReplayTest", ("playback",)),
    "quality": ("LUMO-2.1-quality.apk", "StudioTest",
                ("cache", "lips", "card", "frames", "framing", "saved", "audio", "exports", "reopen")),
}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def package(folder, output):
    # Only the two disposable test APKs and the local runner are eligible for this archive.
    checksums = []
    with zipfile.ZipFile(output, "x", zipfile.ZIP_DEFLATED) as kit:
        for name, _, _ in TESTS.values():
            apk = folder / name
            checksums.append(f"{digest(apk)}  {name}")
            kit.write(apk, name)
        kit.writestr("SHA256SUMS", "\n".join(checksums) + "\n")
        for file in ("device_check.py", "DEVICE-AR.md"):
            kit.write(HERE / file, file)


def passed(phase, text):
    marker = "LM-001 PASS" if phase == "playback" else f"Studio {phase} PASS"
    return marker in text.splitlines() and not any(
        m in text for m in ("FAIL", "Process crashed", "INSTRUMENTATION_ABORTED")
    )


def run(args):
    folder = args.folder
    chosen = list(TESTS) if args.group == "all" else [args.group]
    checks = (folder / "SHA256SUMS").read_text(encoding="utf-8").splitlines()
    for group in chosen:
        name = TESTS[group][0]
        if f"{digest(folder / name)}  {name}" not in checks:
            raise ValueError(f"Unexpected file digest for {name}")
    if args.check_only:
        print("APK checksums OK")
        return

    command = ["adb"] + (["-s", args.serial] if args.serial else [])

    def adb(*parts, timeout=120):
        return subprocess.run([*command, *parts], timeout=timeout, check=True, text=True,
                              encoding="utf-8", errors="replace", stdout=subprocess.PIPE).stdout.strip()

    if adb("get-state") != "device":
        raise RuntimeError("One authorized Android test device is required")
    now = datetime.datetime.now(datetime.timezone.utc)
    path = Path.cwd() / now.strftime("lumo-test-%Y%m%d-%H%M%S.txt")
    print("Local results", path)
    with path.open("x", encoding="utf-8") as report:
        def record(message):
            print(message, flush=True)
            print(message, file=report, flush=True)

        record("LUMO 2.1 isolated checks " + now.isoformat())
        for prop in ("ro.product.model", "ro.build.version.release", "ro.build.version.sdk", "ro.kernel.qemu"):
            record(prop + " " + (adb("shell", "getprop", prop) or "unknown"))
        failures = []
        for group in chosen:
            name, test, phases = TESTS[group]
            record(name + " " + digest(folder / name))
            if "Success" not in adb("install", "-r", str(folder / name)):
                raise RuntimeError("Could not update " + name)
            for phase in phases:
                record("Running " + phase)
                output = adb("shell", "am", "instrument", "-w", "-e", "phase", phase,
                             f"ma.lumo.studio.{group}/ma.lumo.studio.{test}", timeout=900)
                record(output)
                if not passed(phase, output):
                    failures.append(phase)
                    # Avoid checking leftover files if this run failed to generate them.
                    if phase == "exports":
                        break
        if failures:
            raise RuntimeError("Failed tests " + ", ".join(failures))
        record("Automated checks passed. Manual device acceptance still required.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="adb target if several devices are connected")
    parser.add_argument("--folder", type=Path, default=HERE, help="Directory with test APKs")
    parser.add_argument("--group", choices=["all", *TESTS], default="all")
    action = parser.add_mutually_exclusive_group()
    action.add_argument("--pack", type=Path, help="Package prebuilt tests for private use")
    action.add_argument("--check-only", action="store_true", help="Verify files without using adb")
    args = parser.parse_args()
    if args.pack:
        package(args.folder, args.pack)
    else:
        run(args)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError, subprocess.SubprocessError) as e:
        sys.exit(str(e))
