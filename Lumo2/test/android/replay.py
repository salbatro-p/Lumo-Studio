"""Build an isolated preview or regression APK. Never install over the editor or reuse its data."""
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET

TEST = Path(__file__).resolve().parent
APP = TEST.parents[1]
ANDROID = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", ANDROID)


def build(manual, projects, studio):
    suffix = "preview" if manual else "projectsqa" if projects else "quality" if studio else "replay"
    package = "ma.lumo.studio." + suffix
    version = "LM-001" if suffix == "replay" else "LM-002" if projects else "LUMO-2.1"
    output = APP / "out" / f"{version}-{suffix}.apk"
    output.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as folder:
        root = Path(folder)
        for name in ("src", "assets", "res"):
            shutil.copytree(APP / name, root / name)
        shutil.copy2(APP / "build.sh", root)
        manifest = ET.parse(APP / "AndroidManifest.xml")
        top = manifest.getroot()
        top.set("package", package)
        app = top.find("application")
        app.set(f"{{{ANDROID}}}label", "LUMO · " + suffix)
        activity = app.find("activity")
        activity.set(f"{{{ANDROID}}}name", "ma.lumo.studio.Main")
        # Keep the launcher. Do not intercept links, shares or text intended for 2.0.
        for intent in activity.findall("intent-filter"):
            if intent.find("action").get(f"{{{ANDROID}}}name") != "android.intent.action.MAIN":
                activity.remove(intent)
        if studio:
            ET.SubElement(app, "provider", {
                f"{{{ANDROID}}}name": "ma.lumo.studio.TestDocument",
                f"{{{ANDROID}}}authorities": package + ".documents",
                f"{{{ANDROID}}}exported": "false",
            })
            shutil.copy2(TEST / "TestDocument.java", root / "src/ma/lumo/studio")
        if projects:
            ET.SubElement(app, "provider", {
                f"{{{ANDROID}}}name": "ma.lumo.studio.TestAudio",
                f"{{{ANDROID}}}authorities": package + ".audio",
                f"{{{ANDROID}}}exported": "false",
            })
            shutil.copy2(TEST / "TestAudio.java", root / "src/ma/lumo/studio")
            for duration in (2, 3):
                subprocess.run([
                    "ffmpeg", "-v", "error", "-f", "lavfi", "-i",
                    f"sine=frequency={duration * 170}:duration={duration}",
                    str(root / f"assets/{duration}.mp3"),
                ], check=True)
        if not manual:
            test = "ProjectTest" if projects else "StudioTest" if studio else "ReplayTest"
            shutil.copy2(TEST / (test + ".java"), root / "src/ma/lumo/studio")
            ET.SubElement(top, "instrumentation", {
                f"{{{ANDROID}}}name": "ma.lumo.studio." + test,
                f"{{{ANDROID}}}targetPackage": package,
            })
        manifest.write(root / "AndroidManifest.xml", encoding="utf-8")
        subprocess.run(["bash", "build.sh"], cwd=root, check=True)
        apk, = (root / "out").glob("LUMO-*.apk")
        shutil.copy2(apk, output)
    print(output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--manual", action="store_true", help="Private phone build without instrumentation")
    mode.add_argument("--projects", action="store_true", help="LM-002 project library integration tests")
    mode.add_argument("--studio", action="store_true", help="Integration checks for LM-003 through LM-007")
    args = parser.parse_args()
    build(args.manual, args.projects, args.studio)
